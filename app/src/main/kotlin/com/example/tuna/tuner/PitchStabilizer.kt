package com.example.tuna.tuner

import kotlin.math.abs

class PitchStabilizer(
    private val medianWindowSize: Int = 3,
    private val smoothingAlpha: Double = 0.35,
    private val snapThresholdCents: Double = 120.0,
    private val holdFrames: Int = 6,
    private val minOnsetRms: Float = 0.0006f,
    private val minSustainRms: Float = 0.0003f,
    private val onsetSnrMultiplier: Float = 2.2f,
    private val sustainSnrMultiplier: Float = 1.35f,
    private val minConsecutiveOnsetFrames: Int = 2,
    private val onsetConsistencyCents: Double = 60.0,
) {
    private val recentReadings = ArrayDeque<Double>()
    private var smoothedFrequency: Double? = null
    private var silentFrames = 0

    private var noiseFloorRms: Float = -1f
    private var pendingOnsetFrequency: Double? = null
    private var pendingOnsetCount: Int = 0

    fun update(rawFrequencyHz: Double?, rms: Float = 1f): Double? {
        if (rms > 0f && noiseFloorRms < 0f) {
            noiseFloorRms = rms.coerceIn(minSustainRms, MAX_INITIAL_NOISE_FLOOR_RMS)
        }

        val effectiveFloor = if (noiseFloorRms > 0f) noiseFloorRms else minSustainRms
        val current = smoothedFrequency

        if (current == null) {
            val onsetThreshold = maxOf(minOnsetRms, effectiveFloor * onsetSnrMultiplier)
            if (rms > 0f) {
                if (rms < effectiveFloor) {
                    noiseFloorRms = (effectiveFloor * 0.80f + rms * 0.20f)
                        .coerceIn(minSustainRms, MAX_NOISE_FLOOR_RMS)
                } else if (rms < onsetThreshold) {
                    noiseFloorRms = (effectiveFloor * 0.97f + rms * 0.03f)
                        .coerceIn(minSustainRms, MAX_NOISE_FLOOR_RMS)
                }
            }

            if (rawFrequencyHz == null || rawFrequencyHz <= 0.0 || rms < onsetThreshold) {
                clearPendingOnset()
                return null
            }

            val pending = pendingOnsetFrequency
            if (pending != null &&
                abs(GuitarString.centsBetween(rawFrequencyHz, pending)) <= onsetConsistencyCents
            ) {
                pendingOnsetCount += 1
            } else {
                pendingOnsetFrequency = rawFrequencyHz
                pendingOnsetCount = 1
            }

            if (pendingOnsetCount < minConsecutiveOnsetFrames) {
                return null
            }

            clearPendingOnset()
            silentFrames = 0
            recentReadings.clear()
            if (pending != null && minConsecutiveOnsetFrames > 1) {
                recentReadings.addLast(pending)
            }
            recentReadings.addLast(rawFrequencyHz)
            val confirmed = computeMedian()
            smoothedFrequency = confirmed
            return confirmed
        }

        if (rms > 0f && rms < effectiveFloor) {
            noiseFloorRms = (effectiveFloor * 0.85f + rms * 0.15f)
                .coerceIn(minSustainRms, MAX_NOISE_FLOOR_RMS)
        }

        val sustainThreshold = maxOf(minSustainRms, effectiveFloor * sustainSnrMultiplier)
        if (rawFrequencyHz == null || rawFrequencyHz <= 0.0 || rms < sustainThreshold) {
            silentFrames++
            if (silentFrames <= holdFrames) {
                return current
            }
            reset()
            return null
        }

        silentFrames = 0
        if (recentReadings.size >= medianWindowSize) {
            recentReadings.removeFirst()
        }
        recentReadings.addLast(rawFrequencyHz)

        val medianFrequency = computeMedian()
        val centsDiff = abs(GuitarString.centsBetween(medianFrequency, current))
        smoothedFrequency = if (centsDiff > snapThresholdCents) {
            medianFrequency
        } else {
            current + smoothingAlpha * (medianFrequency - current)
        }
        return smoothedFrequency
    }

    fun reset(resetNoiseFloor: Boolean = false) {
        recentReadings.clear()
        smoothedFrequency = null
        silentFrames = 0
        clearPendingOnset()
        if (resetNoiseFloor) {
            noiseFloorRms = -1f
        }
    }

    private fun clearPendingOnset() {
        pendingOnsetFrequency = null
        pendingOnsetCount = 0
    }

    private fun computeMedian(): Double {
        val sorted = recentReadings.sorted()
        if (sorted.size % 2 == 1) {
            return sorted[sorted.size / 2]
        }
        val midHigh = sorted[sorted.size / 2]
        val midLow = sorted[sorted.size / 2 - 1]
        val current = smoothedFrequency
        return if (current != null) {
            if (abs(midLow - current) <= abs(midHigh - current)) midLow else midHigh
        } else {
            (midLow + midHigh) / 2.0
        }
    }

    private companion object {
        const val MAX_INITIAL_NOISE_FLOOR_RMS = 0.005f
        const val MAX_NOISE_FLOOR_RMS = 0.05f
    }
}
