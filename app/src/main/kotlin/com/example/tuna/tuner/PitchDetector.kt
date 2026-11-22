package com.example.tuna.tuner

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

data class PitchReading(
    val frequencyHz: Double?,
    val confidence: Float,
    val rmsLevel: Float,
)

interface PitchDetector {
    fun detect(samples: FloatArray, sampleRate: Int): PitchReading
}

class YinPitchDetector(
    private val minFrequencyHz: Double = 55.0,
    private val maxFrequencyHz: Double = 660.0,
    private val yinThreshold: Float = 0.22f,
    private val fallbackThreshold: Float = 0.33f,
    private val rmsThreshold: Float = 0.0001f,
) : PitchDetector {

    private var centeredBuffer = FloatArray(0)
    private var diffBuffer = FloatArray(0)
    private var cmndfBuffer = FloatArray(0)
    private var prefixSquares = DoubleArray(0)

    private var cachedFftSize = 0
    private var fftRe = DoubleArray(0)
    private var fftIm = DoubleArray(0)
    private var bitRev = IntArray(0)
    private var cosTable = DoubleArray(0)
    private var sinTable = DoubleArray(0)

    override fun detect(samples: FloatArray, sampleRate: Int): PitchReading {
        if (samples.size < 16 || sampleRate <= 0) {
            return PitchReading(frequencyHz = null, confidence = 0f, rmsLevel = 0f)
        }

        ensureCapacity(samples.size)

        var mean = 0.0
        for (i in samples.indices) {
            mean += samples[i]
        }
        mean /= samples.size

        var sumSquares = 0.0
        for (i in samples.indices) {
            val centered = (samples[i] - mean).toFloat()
            centeredBuffer[i] = centered
            sumSquares += centered * centered
        }
        val rms = sqrt(sumSquares / samples.size).toFloat()
        val rmsLevel = rmsToNormalizedLevel(rms)

        if (rms < rmsThreshold) {
            return PitchReading(frequencyHz = null, confidence = 0f, rmsLevel = rmsLevel)
        }

        val minLag = maxOf(2, floor(sampleRate / maxFrequencyHz).toInt())
        val maxLag = minOf(samples.size / 2 - 1, ceil(sampleRate / minFrequencyHz).toInt())
        if (maxLag <= minLag + 1) {
            return PitchReading(frequencyHz = null, confidence = 0f, rmsLevel = rmsLevel)
        }

        val windowSize = minOf(2048, samples.size - maxLag)
        if (windowSize < 64) {
            return PitchReading(frequencyHz = null, confidence = 0f, rmsLevel = rmsLevel)
        }

        computeDifferenceFunctionFft(windowSize = windowSize, maxLag = maxLag)

        cmndfBuffer[0] = 1f
        var runningSum = 0.0
        for (tau in 1..maxLag) {
            runningSum += diffBuffer[tau]
            cmndfBuffer[tau] = if (runningSum > 1e-12) {
                ((diffBuffer[tau] * tau) / runningSum).toFloat()
            } else {
                1f
            }
        }

        val bestTau = findBestLag(minLag = minLag, maxLag = maxLag)
            ?: return PitchReading(frequencyHz = null, confidence = 0f, rmsLevel = rmsLevel)

        val betterTau = interpolateParabolic(bestTau, maxLag)
        if (betterTau <= 0.0) {
            return PitchReading(frequencyHz = null, confidence = 0f, rmsLevel = rmsLevel)
        }

        val frequencyHz = sampleRate / betterTau
        if (frequencyHz < minFrequencyHz || frequencyHz > maxFrequencyHz) {
            return PitchReading(frequencyHz = null, confidence = 0f, rmsLevel = rmsLevel)
        }

        val confidence = (1f - cmndfBuffer[bestTau]).coerceIn(0f, 1f)
        return PitchReading(
            frequencyHz = frequencyHz,
            confidence = confidence,
            rmsLevel = rmsLevel,
        )
    }

    /**
     * Exact O(N log N) YIN difference function via two real signals packed into one Radix-2 FFT.
     */
    private fun computeDifferenceFunctionFft(windowSize: Int, maxLag: Int) {
        val totalSamples = windowSize + maxLag
        var fftSize = 1
        while (fftSize < totalSamples) {
            fftSize = fftSize shl 1
        }
        ensureFftBuffers(fftSize)

        prefixSquares[0] = 0.0
        for (i in 0 until totalSamples) {
            val sample = centeredBuffer[i].toDouble()
            prefixSquares[i + 1] = prefixSquares[i] + sample * sample
        }

        // Pack a[0..windowSize-1] into real part and b[0..totalSamples-1] into imaginary part
        fftRe.fill(0.0, 0, fftSize)
        fftIm.fill(0.0, 0, fftSize)
        for (i in 0 until windowSize) {
            fftRe[i] = centeredBuffer[i].toDouble()
        }
        for (i in 0 until totalSamples) {
            fftIm[i] = centeredBuffer[i].toDouble()
        }

        fft(fftRe, fftIm, fftSize, inverse = false)

        val halfN = fftSize ushr 1
        // k = 0 and k = halfN are purely real for real inputs a and b
        val a0 = fftRe[0]
        val b0 = fftIm[0]
        fftRe[0] = a0 * b0
        fftIm[0] = 0.0

        val aHalf = fftRe[halfN]
        val bHalf = fftIm[halfN]
        fftRe[halfN] = aHalf * bHalf
        fftIm[halfN] = 0.0

        for (k in 1 until halfN) {
            val mirror = fftSize - k
            val zRe = fftRe[k]
            val zIm = fftIm[k]
            val mRe = fftRe[mirror]
            val mIm = fftIm[mirror]

            val aRe = 0.5 * (zRe + mRe)
            val aIm = 0.5 * (zIm - mIm)
            val bRe = 0.5 * (zIm + mIm)
            val bIm = 0.5 * (mRe - zRe)

            // C[k] = conj(A[k]) * B[k], and C[N - k] = conj(C[k])
            val cRe = aRe * bRe + aIm * bIm
            val cIm = aRe * bIm - aIm * bRe

            fftRe[k] = cRe
            fftIm[k] = cIm
            fftRe[mirror] = cRe
            fftIm[mirror] = -cIm
        }

        fft(fftRe, fftIm, fftSize, inverse = true)

        val energy0 = prefixSquares[windowSize]
        val invSize = 1.0 / fftSize
        for (tau in 1..maxLag) {
            val energyTau = prefixSquares[tau + windowSize] - prefixSquares[tau]
            val crossCorrelation = fftRe[tau] * invSize
            diffBuffer[tau] = max(0.0, energy0 + energyTau - 2.0 * crossCorrelation).toFloat()
        }
    }

    private fun fft(re: DoubleArray, im: DoubleArray, size: Int, inverse: Boolean) {
        for (i in 0 until size) {
            val j = bitRev[i]
            if (i < j) {
                val tmpRe = re[i]
                val tmpIm = im[i]
                re[i] = re[j]
                im[i] = im[j]
                re[j] = tmpRe
                im[j] = tmpIm
            }
        }

        var len = 2
        while (len <= size) {
            val halfLen = len ushr 1
            val step = size / len
            var i = 0
            while (i < size) {
                for (k in 0 until halfLen) {
                    val twiddleIndex = k * step
                    val wr = cosTable[twiddleIndex]
                    val wi = if (inverse) sinTable[twiddleIndex] else -sinTable[twiddleIndex]

                    val evenIdx = i + k
                    val oddIdx = evenIdx + halfLen
                    val oddRe = re[oddIdx]
                    val oddIm = im[oddIdx]

                    val tRe = oddRe * wr - oddIm * wi
                    val tIm = oddRe * wi + oddIm * wr
                    val evenRe = re[evenIdx]
                    val evenIm = im[evenIdx]

                    re[evenIdx] = evenRe + tRe
                    im[evenIdx] = evenIm + tIm
                    re[oddIdx] = evenRe - tRe
                    im[oddIdx] = evenIm - tIm
                }
                i += len
            }
            len = len shl 1
        }
    }

    private fun findBestLag(minLag: Int, maxLag: Int): Int? {
        var tau = minLag
        while (tau < maxLag) {
            if (cmndfBuffer[tau] < yinThreshold) {
                while (tau + 1 < maxLag && cmndfBuffer[tau + 1] < cmndfBuffer[tau]) {
                    tau++
                }
                return tau
            }
            tau++
        }

        var globalBestTau = -1
        var globalBestValue = fallbackThreshold
        for (candidate in minLag until maxLag) {
            val value = cmndfBuffer[candidate]
            if (value < globalBestValue &&
                value <= cmndfBuffer[candidate - 1] &&
                value <= cmndfBuffer[candidate + 1]
            ) {
                globalBestValue = value
                globalBestTau = candidate
            }
        }

        return if (globalBestTau != -1) globalBestTau else null
    }

    private fun interpolateParabolic(tau: Int, maxLag: Int): Double {
        if (tau <= 1 || tau >= maxLag) return tau.toDouble()
        val yPrev = cmndfBuffer[tau - 1].toDouble()
        val yCurr = cmndfBuffer[tau].toDouble()
        val yNext = cmndfBuffer[tau + 1].toDouble()
        val denominator = yPrev - 2.0 * yCurr + yNext
        val shift = if (abs(denominator) > 1e-12) {
            ((yPrev - yNext) / (2.0 * denominator)).coerceIn(-0.5, 0.5)
        } else {
            0.0
        }
        return tau + shift
    }

    private fun ensureCapacity(sampleCount: Int) {
        if (centeredBuffer.size < sampleCount) {
            centeredBuffer = FloatArray(sampleCount)
        }
        val neededLagSize = sampleCount / 2 + 2
        if (diffBuffer.size < neededLagSize) {
            diffBuffer = FloatArray(neededLagSize)
            cmndfBuffer = FloatArray(neededLagSize)
        }
        if (prefixSquares.size < sampleCount + 1) {
            prefixSquares = DoubleArray(sampleCount + 1)
        }
    }

    private fun ensureFftBuffers(fftSize: Int) {
        if (cachedFftSize == fftSize) return
        cachedFftSize = fftSize
        fftRe = DoubleArray(fftSize)
        fftIm = DoubleArray(fftSize)
        bitRev = IntArray(fftSize)
        val half = fftSize ushr 1
        cosTable = DoubleArray(half)
        sinTable = DoubleArray(half)

        val logN = Integer.numberOfTrailingZeros(fftSize)
        for (i in 0 until fftSize) {
            bitRev[i] = Integer.reverse(i) ushr (32 - logN)
        }
        val angleStep = 2.0 * PI / fftSize
        for (k in 0 until half) {
            val angle = angleStep * k
            cosTable[k] = cos(angle)
            sinTable[k] = sin(angle)
        }
    }

    private fun rmsToNormalizedLevel(rms: Float): Float {
        val db = 20f * log10(maxOf(rms, 1e-6f))
        return ((db + 86f) / 80f).coerceIn(0f, 1f)
    }
}
