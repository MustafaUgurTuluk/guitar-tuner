package com.example.tuna.tuner

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

class YinPitchDetectorTest {

    private val sampleRate = 44100
    private val frameSize = 4096
    private val detector = YinPitchDetector()

    @Test
    fun detect_pureSineWavesForAllStandardStrings_withinOnePointFiveCents() {
        GuitarString.standardOrder.forEach { string ->
            val samples = generateSine(frequencyHz = string.targetFrequencyHz)
            val reading = detector.detect(samples, sampleRate)

            assertNotNull("Expected pitch for ${string.noteName}", reading.frequencyHz)
            val centsError = abs(GuitarString.centsBetween(reading.frequencyHz!!, string.targetFrequencyHz))
            assertTrue(
                "Error for ${string.noteName} was $centsError cents (detected ${reading.frequencyHz} Hz)",
                centsError <= 1.5,
            )
            assertTrue("Confidence should be high for pure sine", reading.confidence > 0.9f)
        }
    }

    @Test
    fun detect_harmonicHeavyGuitarWaveforms_locksOnFundamentalNotSecondHarmonic() {
        listOf(GuitarString.LOW_E, GuitarString.A).forEach { string ->
            val f = string.targetFrequencyHz
            val samples = FloatArray(frameSize) { i ->
                val t = i.toDouble() / sampleRate
                (0.35 * sin(2.0 * PI * f * t) +
                    1.00 * sin(2.0 * PI * (2.0 * f) * t) +
                    0.70 * sin(2.0 * PI * (3.0 * f) * t)).toFloat() * 0.35f
            }

            val reading = detector.detect(samples, sampleRate)
            assertNotNull("Expected fundamental pitch for ${string.noteName}", reading.frequencyHz)
            val centsError = abs(GuitarString.centsBetween(reading.frequencyHz!!, f))
            assertTrue(
                "Expected fundamental ${f} Hz for ${string.noteName}, got ${reading.frequencyHz} Hz ($centsError cents off)",
                centsError <= 2.0,
            )
        }
    }

    @Test
    fun detect_weakFundamentalLowStringsAndOvertoneHighStrings_avoidOctaveErrors() {
        listOf(GuitarString.LOW_E, GuitarString.A, GuitarString.D).forEach { string ->
            val f = string.targetFrequencyHz
            val samples = FloatArray(frameSize) { i ->
                val t = i.toDouble() / sampleRate
                (0.15 * sin(2.0 * PI * f * t) +
                    1.00 * sin(2.0 * PI * (2.0 * f) * t) +
                    0.25 * sin(2.0 * PI * (3.0 * f) * t)).toFloat() * 0.35f
            }

            val reading = detector.detect(samples, sampleRate)
            assertNotNull("Expected fundamental pitch for ${string.noteName}", reading.frequencyHz)
            val centsError = abs(GuitarString.centsBetween(reading.frequencyHz!!, f))
            assertTrue(
                "Weak fundamental ${string.noteName}: expected $f Hz, got ${reading.frequencyHz} Hz ($centsError cents)",
                centsError <= 2.0,
            )
        }

        listOf(GuitarString.B, GuitarString.HIGH_E).forEach { string ->
            val f = string.targetFrequencyHz
            val samples = FloatArray(frameSize) { i ->
                val t = i.toDouble() / sampleRate
                (1.00 * sin(2.0 * PI * f * t) +
                    0.60 * sin(2.0 * PI * (2.0 * f) * t) +
                    0.30 * sin(2.0 * PI * (3.0 * f) * t)).toFloat() * 0.35f
            }

            val reading = detector.detect(samples, sampleRate)
            assertNotNull("Expected pitch for ${string.noteName}", reading.frequencyHz)
            val centsError = abs(GuitarString.centsBetween(reading.frequencyHz!!, f))
            assertTrue(
                "High string ${string.noteName}: expected $f Hz, got ${reading.frequencyHz} Hz ($centsError cents)",
                centsError <= 2.0,
            )
        }
    }

    @Test
    fun detect_detunedFlatAndSharpSignals_accurateWithinOnePointFiveCents() {
        val flatG3Hz = GuitarString.G.targetFrequencyHz * 2.0.pow(-18.0 / 1200.0)
        val sharpB3Hz = GuitarString.B.targetFrequencyHz * 2.0.pow(22.0 / 1200.0)

        val flatReading = detector.detect(generateSine(flatG3Hz), sampleRate)
        val sharpReading = detector.detect(generateSine(sharpB3Hz), sampleRate)

        assertNotNull(flatReading.frequencyHz)
        assertNotNull(sharpReading.frequencyHz)

        assertTrue(abs(GuitarString.centsBetween(flatReading.frequencyHz!!, flatG3Hz)) <= 1.5)
        assertTrue(abs(GuitarString.centsBetween(sharpReading.frequencyHz!!, sharpB3Hz)) <= 1.5)
    }

    @Test
    fun detect_silenceWhiteNoiseAndAcHum_returnsNullFrequency() {
        val silent = FloatArray(frameSize)
        val lowNoise = FloatArray(frameSize) { i -> if (i % 2 == 0) 0.0001f else -0.0001f }
        val random = Random(42)
        val whiteNoise = FloatArray(frameSize) { (random.nextFloat() * 2f - 1f) * 0.05f }
        val acHum50Hz = generateSine(frequencyHz = 50.0, amplitude = 0.25f)

        assertNull(detector.detect(silent, sampleRate).frequencyHz)
        assertNull(detector.detect(lowNoise, sampleRate).frequencyHz)
        assertNull(detector.detect(whiteNoise, sampleRate).frequencyHz)
        assertNull(detector.detect(acHum50Hz, sampleRate).frequencyHz)
    }

    @Test
    fun detect_quietLowDecibelSignal_isDetectedAccurately() {
        listOf(GuitarString.LOW_E, GuitarString.A).forEach { string ->
            val quietSamples = generateSine(frequencyHz = string.targetFrequencyHz, amplitude = 0.001f)
            val reading = detector.detect(quietSamples, sampleRate)

            assertNotNull("Expected quiet pitch for ${string.noteName}", reading.frequencyHz)
            val centsError = abs(GuitarString.centsBetween(reading.frequencyHz!!, string.targetFrequencyHz))
            assertTrue("Quiet signal error for ${string.noteName} was $centsError cents", centsError <= 1.5)
            assertTrue("Signal level should be visible for quiet note", reading.rmsLevel > 0.1f)
            assertTrue("RMS should be positive", reading.rms > 0.0003f)
        }
    }

    @Test
    fun detect_dcOffsetBias_doesNotAffectPitchDetection() {
        val targetHz = GuitarString.D.targetFrequencyHz
        val biased = generateSine(targetHz, amplitude = 0.3f, dcOffset = 0.4f)

        val reading = detector.detect(biased, sampleRate)
        assertNotNull(reading.frequencyHz)
        val centsError = abs(GuitarString.centsBetween(reading.frequencyHz!!, targetHz))
        assertTrue("DC bias error was $centsError cents", centsError <= 1.5)
    }

    @Test
    fun detect_fftBatchProcessing_handlesFiftyFramesRapidly() {
        val samples = generateSine(GuitarString.LOW_E.targetFrequencyHz, amplitude = 0.25f)
        repeat(50) {
            val reading = detector.detect(samples, sampleRate)
            assertNotNull(reading.frequencyHz)
        }
    }

    private fun generateSine(
        frequencyHz: Double,
        amplitude: Float = 0.5f,
        dcOffset: Float = 0f,
    ): FloatArray = FloatArray(frameSize) { i ->
        val t = i.toDouble() / sampleRate
        dcOffset + amplitude * sin(2.0 * PI * frequencyHz * t).toFloat()
    }
}
