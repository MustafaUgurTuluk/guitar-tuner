package com.example.tuna.tuner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PitchStabilizerTest {

    @Test
    fun update_rejectsSingleFrameOctaveGlitchViaMedianFilter() {
        val stabilizer = PitchStabilizer(medianWindowSize = 3, smoothingAlpha = 0.35)

        assertEquals(110.0, stabilizer.update(110.0)!!, 0.01)
        assertEquals(110.0, stabilizer.update(110.1)!!, 0.2)
        // Single octave spike to 220 Hz must not snap or corrupt the steady 110 Hz pitch
        val afterGlitch = stabilizer.update(220.0)!!
        assertEquals(110.0, afterGlitch, 0.5)
        // Next normal reading stays locked around 110 Hz
        val recovered = stabilizer.update(110.0)!!
        assertEquals(110.0, recovered, 0.5)
    }

    @Test
    fun update_snapsOnRealStringSwitchAfterConsistentFrames() {
        val stabilizer = PitchStabilizer(medianWindowSize = 3, smoothingAlpha = 0.35, snapThresholdCents = 120.0)

        stabilizer.update(110.0)
        stabilizer.update(110.0)
        stabilizer.update(110.0)

        // Switching to D3 (146.83 Hz)
        stabilizer.update(146.83)
        val afterSecondFrame = stabilizer.update(146.83)

        assertNotNull(afterSecondFrame)
        assertEquals(146.83, afterSecondFrame!!, 0.1)
    }

    @Test
    fun update_holdsDuringBriefSilenceAndResetsAfterHoldLimit() {
        val stabilizer = PitchStabilizer(holdFrames = 3)

        assertEquals(82.4, stabilizer.update(82.4)!!, 0.01)
        assertNotNull(stabilizer.update(null))
        assertNotNull(stabilizer.update(null))
        assertNotNull(stabilizer.update(null))
        // 4th silent frame exceeds holdFrames = 3
        assertNull(stabilizer.update(null))
    }
}
