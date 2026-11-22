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
    val rms: Float = 0f,
)

interface PitchDetector {
    fun detect(samples: FloatArray, sampleRate: Int): PitchReading
}

class YinPitchDetector(
    private val minFrequencyHz: Double = 65.0,
    private val maxFrequencyHz: Double = 420.0,
    private val yinThreshold: Float = 0.14f,
    private val fallbackThreshold: Float = 0.20f,
    private val rmsThreshold: Float = 0.0003f,
) : PitchDetector {

    private var centeredBuffer = FloatArray(0)
    private var diffBuffer = FloatArray(0)
    private var cmndfBuffer = FloatArray(0)
    private var prefixSquares = DoubleArray(0)

    private var cachedEffectiveSampleRate = 0.0
    private var hpfB0 = 0.0
    private var hpfB1 = 0.0
    private var hpfB2 = 0.0
    private var hpfA1 = 0.0
    private var hpfA2 = 0.0
    private var lpfB0 = 0.0
    private var lpfB1 = 0.0
    private var lpfB2 = 0.0
    private var lpfA1 = 0.0
    private var lpfA2 = 0.0

    private var cachedFftSize = 0
    private var fftRe = FloatArray(0)
    private var fftIm = FloatArray(0)
    private var bitRev = IntArray(0)
    private var cosTable = FloatArray(0)
    private var sinTable = FloatArray(0)

    override fun detect(samples: FloatArray, sampleRate: Int): PitchReading {
        if (samples.size < 16 || sampleRate <= 0) {
            return PitchReading(frequencyHz = null, confidence = 0f, rmsLevel = 0f, rms = 0f)
        }

        val decimate2x = sampleRate >= 40000 && samples.size >= 1024
        val count = if (decimate2x) samples.size / 2 else samples.size
        val effectiveSampleRate = if (decimate2x) sampleRate * 0.5 else sampleRate.toDouble()

        ensureCapacity(count)
        ensureFilterCoefficients(effectiveSampleRate)

        var mean = 0.0
        val sourceCount = if (decimate2x) count * 2 else count
        for (i in 0 until sourceCount) {
            mean += samples[i]
        }
        val meanF = (mean / sourceCount).toFloat()

        if (decimate2x) {
            for (i in 0 until count) {
                val s0 = samples[i shl 1]
                val s1 = samples[(i shl 1) + 1]
                centeredBuffer[i] = 0.5f * (s0 + s1) - meanF
            }
        } else {
            for (i in 0 until count) {
                centeredBuffer[i] = samples[i] - meanF
            }
        }

        applyBandPassFilter(count)

        val analysisOffset = minOf((effectiveSampleRate * 0.0174).toInt(), count / 5)
        val availableSamples = count - analysisOffset
        if (availableSamples < 64) {
            return PitchReading(frequencyHz = null, confidence = 0f, rmsLevel = 0f, rms = 0f)
        }

        var sumSquares = 0.0
        for (i in analysisOffset until count) {
            val sample = centeredBuffer[i].toDouble()
            sumSquares += sample * sample
        }
        val rms = sqrt(sumSquares / availableSamples).toFloat()
        val rmsLevel = rmsToNormalizedLevel(rms)

        if (rms < rmsThreshold) {
            return PitchReading(frequencyHz = null, confidence = 0f, rmsLevel = rmsLevel, rms = rms)
        }

        val minLag = maxOf(2, floor(effectiveSampleRate / maxFrequencyHz).toInt())
        val maxLag = minOf(availableSamples / 2 - 1, ceil(effectiveSampleRate / minFrequencyHz).toInt())
        if (maxLag <= minLag + 1) {
            return PitchReading(frequencyHz = null, confidence = 0f, rmsLevel = rmsLevel, rms = rms)
        }

        val targetWindow = if (effectiveSampleRate <= 24000.0) 1024 else 2048
        val windowSize = minOf(targetWindow, availableSamples - maxLag)
        if (windowSize < 64) {
            return PitchReading(frequencyHz = null, confidence = 0f, rmsLevel = rmsLevel, rms = rms)
        }

        computeDifferenceFunctionFft(
            startOffset = analysisOffset,
            windowSize = windowSize,
            maxLag = maxLag,
        )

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

        val initialTau = findBestLag(minLag = minLag, maxLag = maxLag)
            ?: return PitchReading(frequencyHz = null, confidence = 0f, rmsLevel = rmsLevel, rms = rms)

        val bestTau = refineSubharmonicLag(initialTau = initialTau, maxLag = maxLag)
        val betterTau = interpolateParabolic(bestTau, maxLag)
        if (betterTau <= 0.0) {
            return PitchReading(frequencyHz = null, confidence = 0f, rmsLevel = rmsLevel, rms = rms)
        }

        val frequencyHz = effectiveSampleRate / betterTau
        if (frequencyHz < minFrequencyHz || frequencyHz > maxFrequencyHz) {
            return PitchReading(frequencyHz = null, confidence = 0f, rmsLevel = rmsLevel, rms = rms)
        }

        val confidence = (1f - cmndfBuffer[bestTau]).coerceIn(0f, 1f)
        return PitchReading(
            frequencyHz = frequencyHz,
            confidence = confidence,
            rmsLevel = rmsLevel,
            rms = rms,
        )
    }

    private fun applyBandPassFilter(count: Int) {
        var hpZ1 = 0.0
        var hpZ2 = 0.0
        var lpZ1 = 0.0
        var lpZ2 = 0.0

        for (i in 0 until count) {
            val x = centeredBuffer[i].toDouble()
            val hpY = hpfB0 * x + hpZ1
            hpZ1 = hpfB1 * x - hpfA1 * hpY + hpZ2
            hpZ2 = hpfB2 * x - hpfA2 * hpY

            val lpY = lpfB0 * hpY + lpZ1
            lpZ1 = lpfB1 * hpY - lpfA1 * lpY + lpZ2
            lpZ2 = lpfB2 * hpY - lpfA2 * lpY

            centeredBuffer[i] = lpY.toFloat()
        }
    }

    private fun ensureFilterCoefficients(sampleRate: Double) {
        if (cachedEffectiveSampleRate == sampleRate) return
        cachedEffectiveSampleRate = sampleRate

        val qSqrt2 = sqrt(2.0)

        // 2nd-order Butterworth High-Pass @ 60 Hz
        val hpOmega = 2.0 * PI * HIGH_PASS_CUTOFF_HZ / sampleRate
        val hpCos = cos(hpOmega)
        val hpAlpha = sin(hpOmega) / qSqrt2
        val hpA0 = 1.0 + hpAlpha
        hpfB0 = ((1.0 + hpCos) * 0.5) / hpA0
        hpfB1 = -(1.0 + hpCos) / hpA0
        hpfB2 = hpfB0
        hpfA1 = (-2.0 * hpCos) / hpA0
        hpfA2 = (1.0 - hpAlpha) / hpA0

        // 2nd-order Butterworth Low-Pass @ 1100 Hz
        val lpOmega = 2.0 * PI * LOW_PASS_CUTOFF_HZ / sampleRate
        val lpCos = cos(lpOmega)
        val lpAlpha = sin(lpOmega) / qSqrt2
        val lpA0 = 1.0 + lpAlpha
        lpfB0 = ((1.0 - lpCos) * 0.5) / lpA0
        lpfB1 = (1.0 - lpCos) / lpA0
        lpfB2 = lpfB0
        lpfA1 = (-2.0 * lpCos) / lpA0
        lpfA2 = (1.0 - lpAlpha) / lpA0
    }

    /**
     * Exact O(N log N) YIN difference function using packed 32-bit Float Radix-2 FFTs.
     */
    private fun computeDifferenceFunctionFft(startOffset: Int, windowSize: Int, maxLag: Int) {
        val totalSamples = windowSize + maxLag
        var fftSize = 1
        while (fftSize < totalSamples) {
            fftSize = fftSize shl 1
        }
        ensureFftBuffers(fftSize)

        prefixSquares[0] = 0.0
        for (i in 0 until totalSamples) {
            val sample = centeredBuffer[startOffset + i].toDouble()
            prefixSquares[i + 1] = prefixSquares[i] + sample * sample
        }

        fftRe.fill(0f, 0, fftSize)
        fftIm.fill(0f, 0, fftSize)
        for (i in 0 until windowSize) {
            fftRe[i] = centeredBuffer[startOffset + i]
        }
        for (i in 0 until totalSamples) {
            fftIm[i] = centeredBuffer[startOffset + i]
        }

        fft(fftRe, fftIm, fftSize, inverse = false)

        val halfN = fftSize ushr 1
        val a0 = fftRe[0]
        val b0 = fftIm[0]
        fftRe[0] = a0 * b0
        fftIm[0] = 0f

        val aHalf = fftRe[halfN]
        val bHalf = fftIm[halfN]
        fftRe[halfN] = aHalf * bHalf
        fftIm[halfN] = 0f

        for (k in 1 until halfN) {
            val mirror = fftSize - k
            val zRe = fftRe[k]
            val zIm = fftIm[k]
            val mRe = fftRe[mirror]
            val mIm = fftIm[mirror]

            val aRe = 0.5f * (zRe + mRe)
            val aIm = 0.5f * (zIm - mIm)
            val bRe = 0.5f * (zIm + mIm)
            val bIm = 0.5f * (mRe - zRe)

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
            val crossCorrelation = fftRe[tau].toDouble() * invSize
            diffBuffer[tau] = max(0.0, energy0 + energyTau - 2.0 * crossCorrelation).toFloat()
        }
    }

    private fun fft(re: FloatArray, im: FloatArray, size: Int, inverse: Boolean) {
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

    /**
     * Prevents weak-fundamental low strings (E2/A2/D3) from locking onto their 2nd/3rd harmonic
     * when a deeper subharmonic period minimum exists at 2*tau, 3*tau, or 4*tau.
     */
    private fun refineSubharmonicLag(initialTau: Int, maxLag: Int): Int {
        var bestTau = initialTau
        var bestVal = cmndfBuffer[initialTau]

        for (multiplier in 2..4) {
            val target = initialTau * multiplier
            if (target >= maxLag) break

            val searchStart = maxOf(initialTau + 1, target - 3)
            val searchEnd = minOf(maxLag - 1, target + 3)
            var localMinTau = -1
            var localMinVal = Float.MAX_VALUE
            for (tau in searchStart..searchEnd) {
                val value = cmndfBuffer[tau]
                if (value < localMinVal) {
                    localMinVal = value
                    localMinTau = tau
                }
            }

            if (localMinTau != -1 &&
                localMinVal < bestVal * 0.65f &&
                (bestVal - localMinVal) > 0.025f
            ) {
                bestTau = localMinTau
                bestVal = localMinVal
            }
        }

        return bestTau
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
        fftRe = FloatArray(fftSize)
        fftIm = FloatArray(fftSize)
        bitRev = IntArray(fftSize)
        val half = fftSize ushr 1
        cosTable = FloatArray(half)
        sinTable = FloatArray(half)

        val logN = Integer.numberOfTrailingZeros(fftSize)
        for (i in 0 until fftSize) {
            bitRev[i] = Integer.reverse(i) ushr (32 - logN)
        }
        val angleStep = 2.0 * PI / fftSize
        for (k in 0 until half) {
            val angle = angleStep * k
            cosTable[k] = cos(angle).toFloat()
            sinTable[k] = sin(angle).toFloat()
        }
    }

    private fun rmsToNormalizedLevel(rms: Float): Float {
        val db = 20f * log10(maxOf(rms, 1e-6f))
        return ((db + 72f) / 66f).coerceIn(0f, 1f)
    }

    private companion object {
        const val HIGH_PASS_CUTOFF_HZ = 60.0
        const val LOW_PASS_CUTOFF_HZ = 1100.0
    }
}
