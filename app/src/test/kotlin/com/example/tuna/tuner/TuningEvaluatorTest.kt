package com.example.tuna.tuner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.math.pow

class TuningEvaluatorTest {

    @Test
    fun centsToDisplayUnits_mapsSemitoneToTenUnitsAroundZero() {
        assertEquals(0, TuningEvaluator.centsToDisplayUnits(0.0))
        assertEquals(0, TuningEvaluator.centsToDisplayUnits(4.9))
        assertEquals(0, TuningEvaluator.centsToDisplayUnits(-4.9))
        assertEquals(1, TuningEvaluator.centsToDisplayUnits(5.0))
        assertEquals(-1, TuningEvaluator.centsToDisplayUnits(-5.0))
        assertEquals(-2, TuningEvaluator.centsToDisplayUnits(-20.0))
        assertEquals(-3, TuningEvaluator.centsToDisplayUnits(-30.0))
        assertEquals(-10, TuningEvaluator.centsToDisplayUnits(-100.0))
        assertEquals(10, TuningEvaluator.centsToDisplayUnits(100.0))
        assertEquals(-20, TuningEvaluator.centsToDisplayUnits(-200.0))
    }

    @Test
    fun evaluate_nullFrequency_returnsIdleZeroUnitsAndPreservesTarget() {
        val autoEval = TuningEvaluator.evaluate(
            frequencyHz = null,
            mode = TuningMode.AUTO,
            manualString = GuitarString.G,
            previousActiveString = GuitarString.A,
        )
        assertEquals(TuningStatus.IDLE, autoEval.status)
        assertEquals(GuitarString.A, autoEval.targetString)
        assertEquals(0, autoEval.displayUnits)
        assertNull(autoEval.detectedFrequencyHz)

        val manualEval = TuningEvaluator.evaluate(
            frequencyHz = null,
            mode = TuningMode.MANUAL,
            manualString = GuitarString.G,
            previousActiveString = GuitarString.A,
        )
        assertEquals(TuningStatus.IDLE, manualEval.status)
        assertEquals(GuitarString.G, manualEval.targetString)
        assertEquals(0, manualEval.displayUnits)
    }

    @Test
    fun evaluate_autoMode_detectsClosestStringAndGuitarTunaScaleThresholds() {
        val gTarget = GuitarString.G.targetFrequencyHz

        val inTune = TuningEvaluator.evaluate(
            frequencyHz = gTarget * 2.0.pow(4.0 / 1200.0),
            mode = TuningMode.AUTO,
            manualString = GuitarString.LOW_E,
            previousActiveString = GuitarString.LOW_E,
        )
        assertEquals(GuitarString.G, inTune.targetString)
        assertEquals(0, inTune.displayUnits)
        assertEquals(TuningStatus.IN_TUNE, inTune.status)

        val flat = TuningEvaluator.evaluate(
            frequencyHz = gTarget * 2.0.pow(-20.0 / 1200.0),
            mode = TuningMode.AUTO,
            manualString = GuitarString.LOW_E,
            previousActiveString = GuitarString.LOW_E,
        )
        assertEquals(-2, flat.displayUnits)
        assertEquals(TuningStatus.FLAT, flat.status)

        val veryFlat = TuningEvaluator.evaluate(
            frequencyHz = gTarget * 2.0.pow(-60.0 / 1200.0),
            mode = TuningMode.AUTO,
            manualString = GuitarString.LOW_E,
            previousActiveString = GuitarString.LOW_E,
        )
        assertEquals(-6, veryFlat.displayUnits)
        assertEquals(TuningStatus.VERY_FLAT, veryFlat.status)

        val sharp = TuningEvaluator.evaluate(
            frequencyHz = gTarget * 2.0.pow(30.0 / 1200.0),
            mode = TuningMode.AUTO,
            manualString = GuitarString.LOW_E,
            previousActiveString = GuitarString.LOW_E,
        )
        assertEquals(3, sharp.displayUnits)
        assertEquals(TuningStatus.SHARP, sharp.status)

        val verySharp = TuningEvaluator.evaluate(
            frequencyHz = gTarget * 2.0.pow(100.0 / 1200.0),
            mode = TuningMode.AUTO,
            manualString = GuitarString.LOW_E,
            previousActiveString = GuitarString.LOW_E,
        )
        assertEquals(10, verySharp.displayUnits)
        assertEquals(TuningStatus.VERY_SHARP, verySharp.status)
    }

    @Test
    fun evaluate_manualMode_comparesAgainstLockedManualStringOnly() {
        // Playing A2 (110 Hz) while locked on D3 (146.83 Hz) is -500 cents = -50 units
        val eval = TuningEvaluator.evaluate(
            frequencyHz = GuitarString.A.targetFrequencyHz,
            mode = TuningMode.MANUAL,
            manualString = GuitarString.D,
            previousActiveString = GuitarString.LOW_E,
        )
        assertEquals(GuitarString.D, eval.targetString)
        assertEquals(-50, eval.displayUnits)
        assertEquals(TuningStatus.VERY_FLAT, eval.status)
    }
}
