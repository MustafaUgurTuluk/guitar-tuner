package com.example.tuna.tuner

import kotlin.math.abs
import kotlin.math.floor

enum class TuningMode {
    AUTO,
    MANUAL,
}

enum class TuningStatus {
    IDLE,
    VERY_FLAT,
    FLAT,
    IN_TUNE,
    SHARP,
    VERY_SHARP,
}

data class TuningEvaluation(
    val targetString: GuitarString,
    val detectedFrequencyHz: Double?,
    val centsOffset: Double,
    val tuningUnits: Double,
    val displayUnits: Int,
    val status: TuningStatus,
)

object TuningEvaluator {
    const val CENTS_PER_UNIT = 10.0
    const val IN_TUNE_TOLERANCE_CENTS = 5.0
    const val SEVERE_TOLERANCE_CENTS = 50.0

    fun centsToDisplayUnits(centsOffset: Double): Int {
        val units = centsOffset / CENTS_PER_UNIT
        return when {
            abs(units) < 0.5 -> 0
            units > 0.0 -> floor(units + 0.5).toInt()
            else -> -floor(-units + 0.5).toInt()
        }
    }

    fun evaluate(
        frequencyHz: Double?,
        mode: TuningMode,
        manualString: GuitarString,
        previousActiveString: GuitarString,
    ): TuningEvaluation {
        if (frequencyHz == null || frequencyHz <= 0.0) {
            val idleTarget = if (mode == TuningMode.MANUAL) manualString else previousActiveString
            return TuningEvaluation(
                targetString = idleTarget,
                detectedFrequencyHz = null,
                centsOffset = 0.0,
                tuningUnits = 0.0,
                displayUnits = 0,
                status = TuningStatus.IDLE,
            )
        }

        val targetString = if (mode == TuningMode.MANUAL) {
            manualString
        } else {
            GuitarString.findClosest(frequencyHz)
        }
        val centsOffset = GuitarString.centsBetween(frequencyHz, targetString.targetFrequencyHz)
        val tuningUnits = centsOffset / CENTS_PER_UNIT
        val displayUnits = centsToDisplayUnits(centsOffset)
        val status = when {
            displayUnits == 0 -> TuningStatus.IN_TUNE
            centsOffset <= -SEVERE_TOLERANCE_CENTS -> TuningStatus.VERY_FLAT
            centsOffset < 0.0 -> TuningStatus.FLAT
            centsOffset >= SEVERE_TOLERANCE_CENTS -> TuningStatus.VERY_SHARP
            else -> TuningStatus.SHARP
        }

        return TuningEvaluation(
            targetString = targetString,
            detectedFrequencyHz = frequencyHz,
            centsOffset = centsOffset,
            tuningUnits = tuningUnits,
            displayUnits = displayUnits,
            status = status,
        )
    }
}
