package com.example.tuna.tuner

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow

enum class GuitarString(
    val stringNumber: Int,
    val displayLabel: String,
    val noteName: String,
    val turkishName: String,
    val targetFrequencyHz: Double,
) {
    LOW_E(
        stringNumber = 6,
        displayLabel = "E",
        noteName = "E2",
        turkishName = "Mi",
        targetFrequencyHz = frequencyForSemitonesFromA4(-29),
    ),
    A(
        stringNumber = 5,
        displayLabel = "A",
        noteName = "A2",
        turkishName = "La",
        targetFrequencyHz = frequencyForSemitonesFromA4(-24),
    ),
    D(
        stringNumber = 4,
        displayLabel = "D",
        noteName = "D3",
        turkishName = "Re",
        targetFrequencyHz = frequencyForSemitonesFromA4(-19),
    ),
    G(
        stringNumber = 3,
        displayLabel = "G",
        noteName = "G3",
        turkishName = "Sol",
        targetFrequencyHz = frequencyForSemitonesFromA4(-14),
    ),
    B(
        stringNumber = 2,
        displayLabel = "B",
        noteName = "B3",
        turkishName = "Si",
        targetFrequencyHz = frequencyForSemitonesFromA4(-10),
    ),
    HIGH_E(
        stringNumber = 1,
        displayLabel = "e",
        noteName = "E4",
        turkishName = "Mi",
        targetFrequencyHz = frequencyForSemitonesFromA4(-5),
    );

    companion object {
        private val LN2 = ln(2.0)

        val standardOrder: List<GuitarString> = entries

        // 3+3 headstock layout ordered top-to-bottom on each side
        val leftHeadstockOrder: List<GuitarString> = listOf(D, A, LOW_E)
        val rightHeadstockOrder: List<GuitarString> = listOf(G, B, HIGH_E)

        fun centsBetween(frequencyHz: Double, targetFrequencyHz: Double): Double {
            if (frequencyHz <= 0.0 || targetFrequencyHz <= 0.0) return 0.0
            return 1200.0 * ln(frequencyHz / targetFrequencyHz) / LN2
        }

        fun findClosest(frequencyHz: Double): GuitarString {
            if (frequencyHz <= 0.0) return LOW_E
            return entries.minBy { abs(centsBetween(frequencyHz, it.targetFrequencyHz)) }
        }
    }
}

private fun frequencyForSemitonesFromA4(semitones: Int): Double =
    440.0 * 2.0.pow(semitones / 12.0)
