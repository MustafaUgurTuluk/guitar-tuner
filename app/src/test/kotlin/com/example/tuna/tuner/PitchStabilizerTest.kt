package com.example.tuna.tuner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PitchStabilizerTest {

    @Test
    fun update_requiresTwoConsistentOnsetFramesBeforeWaking() {
        val stabilizer = PitchStabilizer()

        // Single random blip must not wake the tuner
        assertNull(stabilizer.update(196.0, rms = 0.05f))
        // Different inconsistent note resets pending onset
        assertNull(stabilizer.update(110.0, rms = 0.05f))
        // Second consistent frame confirms onset
        val confirmed = stabilizer.update(110.2, rms = 0.05f)
        assertNotNull(confirmed)
        assertEquals(110.1, confirmed!!, 0.2)
    }

    @Test
    fun update_adaptiveNoiseFloorAndHysteresis_absorbsSteadyHumAndTracksPluck() {
        val stabilizer = PitchStabilizer()

        // Steady ambient hum at rms = 0.002f is absorbed into noise floor and rejected
        repeat(5) {
            assertNull(stabilizer.update(120.0, rms = 0.002f))
        }

        // Guitar pluck well above SNR wakes up in 2 frames
        assertNull(stabilizer.update(146.83, rms = 0.006f))
        val locked = stabilizer.update(146.83, rms = 0.006f)
        assertNotNull(locked)
        assertEquals(146.83, locked!!, 0.1)

        // Note decays down to rms = 0.003f (below onset threshold 0.0044f, above sustain 0.0027f)
        val sustained = stabilizer.update(146.9, rms = 0.003f)
        assertNotNull(sustained)
        assertEquals(146.85, sustained!!, 0.2)
    }

    @Test
    fun update_rejectsSingleFrameOctaveGlitchViaMedianFilter() {
        val stabilizer = PitchStabilizer(medianWindowSize = 3, smoothingAlpha = 0.35)

        assertNull(stabilizer.update(110.0, rms = 0.05f))
        assertEquals(110.0, stabilizer.update(110.0, rms = 0.05f)!!, 0.01)
        assertEquals(110.0, stabilizer.update(110.1, rms = 0.05f)!!, 0.2)
        // Single octave spike to 220 Hz must not snap or corrupt the steady 110 Hz pitch
        val afterGlitch = stabilizer.update(220.0, rms = 0.05f)!!
        assertEquals(110.0, afterGlitch, 0.5)
        // Next normal reading stays locked around 110 Hz
        val recovered = stabilizer.update(110.0, rms = 0.05f)!!
        assertEquals(110.0, recovered, 0.5)
    }

    @Test
    fun update_snapsOnRealStringSwitchAfterConsistentFrames() {
        val stabilizer = PitchStabilizer(medianWindowSize = 3, smoothingAlpha = 0.35, snapThresholdCents = 120.0)

        stabilizer.update(110.0, rms = 0.05f)
        stabilizer.update(110.0, rms = 0.05f)
        stabilizer.update(110.0, rms = 0.05f)

        // Switching to D3 (146.83 Hz)
        stabilizer.update(146.83, rms = 0.05f)
        val afterSecondFrame = stabilizer.update(146.83, rms = 0.05f)

        assertNotNull(afterSecondFrame)
        assertEquals(146.83, afterSecondFrame!!, 0.1)
    }

    @Test
    fun update_holdsDuringBriefSilenceAndResetsAfterHoldLimit() {
        val stabilizer = PitchStabilizer(holdFrames = 3)

        stabilizer.update(82.4, rms = 0.05f)
        assertEquals(82.4, stabilizer.update(82.4, rms = 0.05f)!!, 0.01)
        assertNotNull(stabilizer.update(null, rms = 0.0001f))
        assertNotNull(stabilizer.update(null, rms = 0.0001f))
        assertNotNull(stabilizer.update(null, rms = 0.0001f))
        // 4th silent frame exceeds holdFrames = 3
        assertNull(stabilizer.update(null, rms = 0.0001f))
    }
}
