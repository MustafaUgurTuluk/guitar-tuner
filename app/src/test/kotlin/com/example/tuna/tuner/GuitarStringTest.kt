package com.example.tuna.tuner

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.pow

class GuitarStringTest {

    @Test
    fun standardOrder_matchesEADGBeOrderAndFrequencies() {
        val expected = listOf(
            GuitarString.LOW_E to 82.406889,
            GuitarString.A to 110.0,
            GuitarString.D to 146.832384,
            GuitarString.G to 195.997718,
            GuitarString.B to 246.941651,
            GuitarString.HIGH_E to 329.627557,
        )

        assertEquals(6, GuitarString.standardOrder.size)
        expected.forEachIndexed { index, (string, expectedHz) ->
            val actual = GuitarString.standardOrder[index]
            assertEquals(string, actual)
            assertEquals(expectedHz, actual.targetFrequencyHz, 0.001)
        }
        assertEquals(listOf("E", "A", "D", "G", "B", "e"), GuitarString.standardOrder.map { it.displayLabel })
    }

    @Test
    fun centsBetween_calculatesExactSemitoneAndOctaveOffsets() {
        assertEquals(0.0, GuitarString.centsBetween(110.0, 110.0), 1e-6)
        assertEquals(1200.0, GuitarString.centsBetween(220.0, 110.0), 1e-6)
        assertEquals(100.0, GuitarString.centsBetween(110.0 * 2.0.pow(1.0 / 12.0), 110.0), 1e-6)
        assertEquals(-100.0, GuitarString.centsBetween(110.0 * 2.0.pow(-1.0 / 12.0), 110.0), 1e-6)
    }

    @Test
    fun findClosest_identifiesEachStringAndLogarithmicMidpoint() {
        assertEquals(GuitarString.LOW_E, GuitarString.findClosest(82.4))
        assertEquals(GuitarString.A, GuitarString.findClosest(110.0))
        assertEquals(GuitarString.D, GuitarString.findClosest(146.8))
        assertEquals(GuitarString.G, GuitarString.findClosest(196.0))
        assertEquals(GuitarString.B, GuitarString.findClosest(246.9))
        assertEquals(GuitarString.HIGH_E, GuitarString.findClosest(329.6))

        // Geometric midpoint between E2 (82.41) and A2 (110.0) is ~95.21 Hz (-250 / +250 cents)
        val geometricMid = kotlin.math.sqrt(GuitarString.LOW_E.targetFrequencyHz * GuitarString.A.targetFrequencyHz)
        assertEquals(GuitarString.LOW_E, GuitarString.findClosest(geometricMid * 0.99))
        assertEquals(GuitarString.A, GuitarString.findClosest(geometricMid * 1.01))
    }
}
