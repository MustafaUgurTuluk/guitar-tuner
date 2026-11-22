package com.example.tuna.tuner

import kotlin.math.abs

class PitchStabilizer(
    private val medianWindowSize: Int = 3,
    private val smoothingAlpha: Double = 0.35,
    private val snapThresholdCents: Double = 120.0,
    private val holdFrames: Int = 12,
) {
    private val recentReadings = ArrayDeque<Double>()
    private var smoothedFrequency: Double? = null
    private var silentFrames = 0

    fun update(rawFrequencyHz: Double?): Double? {
        if (rawFrequencyHz == null || rawFrequencyHz <= 0.0) {
            silentFrames++
            if (silentFrames <= holdFrames && smoothedFrequency != null) {
                return smoothedFrequency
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
        val current = smoothedFrequency
        smoothedFrequency = if (current == null) {
            medianFrequency
        } else {
            val centsDiff = abs(GuitarString.centsBetween(medianFrequency, current))
            if (centsDiff > snapThresholdCents) {
                medianFrequency
            } else {
                current + smoothingAlpha * (medianFrequency - current)
            }
        }
        return smoothedFrequency
    }

    fun reset() {
        recentReadings.clear()
        smoothedFrequency = null
        silentFrames = 0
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
}
