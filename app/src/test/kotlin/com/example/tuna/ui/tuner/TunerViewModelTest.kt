package com.example.tuna.ui.tuner

import com.example.tuna.audio.AudioErrorReason
import com.example.tuna.audio.AudioPitchSource
import com.example.tuna.audio.AudioSourceEvent
import com.example.tuna.tuner.GuitarString
import com.example.tuna.tuner.PitchReading
import com.example.tuna.tuner.PitchStabilizer
import com.example.tuna.tuner.TuningMode
import com.example.tuna.tuner.TuningStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import kotlin.math.pow

@OptIn(ExperimentalCoroutinesApi::class)
class TunerViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun lifecycleAndPermission_controlsListeningState() = runTest {
        val fakeSource = FakeAudioPitchSource()
        val viewModel = TunerViewModel(fakeSource, PitchStabilizer())

        assertFalse(viewModel.uiState.value.hasMicPermission)
        assertFalse(viewModel.uiState.value.isListening)

        viewModel.onLifecycleStart()
        assertFalse(viewModel.uiState.value.isListening)

        viewModel.onPermissionResult(true)
        assertTrue(viewModel.uiState.value.hasMicPermission)
        assertTrue(viewModel.uiState.value.isListening)
        assertEquals(1, fakeSource.startCount)

        viewModel.toggleListening()
        assertFalse(viewModel.uiState.value.isListening)
        assertEquals(0, viewModel.uiState.value.displayUnits)

        viewModel.toggleListening()
        assertTrue(viewModel.uiState.value.isListening)
        assertEquals(2, fakeSource.startCount)

        viewModel.onLifecycleStop()
        assertFalse(viewModel.uiState.value.isListening)
    }

    @Test
    fun singleGlitchOrBelowSnrNoise_staysIdle() = runTest {
        val fakeSource = FakeAudioPitchSource()
        val viewModel = TunerViewModel(fakeSource, PitchStabilizer())

        viewModel.onLifecycleStart()
        viewModel.onPermissionResult(true)

        // Sub-SNR ambient noise does not trigger pitch tracking
        fakeSource.emitSample(PitchReading(frequencyHz = 120.0, confidence = 0.8f, rmsLevel = 0.2f, rms = 0.002f))
        fakeSource.emitSample(PitchReading(frequencyHz = 120.0, confidence = 0.8f, rmsLevel = 0.2f, rms = 0.002f))
        assertEquals(TuningStatus.IDLE, viewModel.uiState.value.status)

        // Single random transient glitch also keeps tuner idle
        fakeSource.emitSample(PitchReading(frequencyHz = 196.0, confidence = 0.9f, rmsLevel = 0.7f, rms = 0.05f))
        assertEquals(TuningStatus.IDLE, viewModel.uiState.value.status)
    }

    @Test
    fun autoDetection_updatesDisplayUnitsAndManualToggleWorks() = runTest {
        val fakeSource = FakeAudioPitchSource()
        val viewModel = TunerViewModel(fakeSource, PitchStabilizer(smoothingAlpha = 1.0))

        viewModel.onLifecycleStart()
        viewModel.onPermissionResult(true)

        // -20 cents on G3 -> -2 display units (2 consistent frames for onset confirmation)
        val flatG3Hz = GuitarString.G.targetFrequencyHz * 2.0.pow(-20.0 / 1200.0)
        fakeSource.emitSample(PitchReading(frequencyHz = flatG3Hz, confidence = 0.95f, rmsLevel = 0.6f, rms = 0.05f))
        fakeSource.emitSample(PitchReading(frequencyHz = flatG3Hz, confidence = 0.95f, rmsLevel = 0.6f, rms = 0.05f))

        val autoState = viewModel.uiState.value
        assertEquals(GuitarString.G, autoState.activeString)
        assertEquals(-2, autoState.displayUnits)
        assertEquals(TuningStatus.FLAT, autoState.status)
        assertEquals(TuningMode.AUTO, autoState.mode)

        // Tap B string peg -> locks MANUAL mode to B
        viewModel.onStringTapped(GuitarString.B)
        val manualState = viewModel.uiState.value
        assertEquals(TuningMode.MANUAL, manualState.mode)
        assertEquals(GuitarString.B, manualState.selectedString)
        assertEquals(GuitarString.B, manualState.activeString)

        // Tap B again -> unlocks back to AUTO mode
        viewModel.onStringTapped(GuitarString.B)
        assertEquals(TuningMode.AUTO, viewModel.uiState.value.mode)
        assertEquals(GuitarString.G, viewModel.uiState.value.activeString)
        assertEquals(-2, viewModel.uiState.value.displayUnits)
    }

    @Test
    fun inTuneHoldDuration_marksStringTunedAndIncrementsCelebrationOncePerLock() = runTest {
        val fakeSource = FakeAudioPitchSource()
        var currentTimeMs = 1000L
        val viewModel = TunerViewModel(
            audioPitchSource = fakeSource,
            pitchStabilizer = PitchStabilizer(smoothingAlpha = 1.0),
            nowMs = { currentTimeMs },
        )

        viewModel.onLifecycleStart()
        viewModel.onPermissionResult(true)

        // Confirm onset with 2 frames at t=1000
        fakeSource.emitSample(PitchReading(GuitarString.A.targetFrequencyHz, 0.98f, 0.7f, rms = 0.05f))
        fakeSource.emitSample(PitchReading(GuitarString.A.targetFrequencyHz, 0.98f, 0.7f, rms = 0.05f))
        assertEquals(0, viewModel.uiState.value.displayUnits)
        assertTrue(viewModel.uiState.value.tunedStrings.isEmpty())
        assertEquals(0, viewModel.uiState.value.inTuneCelebrationCounter)

        // Still under 600ms hold at t=1500
        currentTimeMs = 1500L
        fakeSource.emitSample(PitchReading(GuitarString.A.targetFrequencyHz, 0.98f, 0.7f, rms = 0.05f))
        assertTrue(viewModel.uiState.value.tunedStrings.isEmpty())

        // Crosses 600ms hold at t=1650 -> marks A tuned and fires 1 celebration
        currentTimeMs = 1650L
        fakeSource.emitSample(PitchReading(GuitarString.A.targetFrequencyHz, 0.98f, 0.7f, rms = 0.05f))
        assertTrue(GuitarString.A in viewModel.uiState.value.tunedStrings)
        assertEquals(1, viewModel.uiState.value.inTuneCelebrationCounter)

        // Continuing to hold does not fire duplicate celebrations
        currentTimeMs = 2500L
        fakeSource.emitSample(PitchReading(GuitarString.A.targetFrequencyHz, 0.98f, 0.7f, rms = 0.05f))
        assertEquals(1, viewModel.uiState.value.inTuneCelebrationCounter)

        // Reset clears tunedStrings
        viewModel.resetTunedStrings()
        assertTrue(viewModel.uiState.value.tunedStrings.isEmpty())
    }

    @Test
    fun audioError_stopsListeningAndRetryRecovers() = runTest {
        val fakeSource = FakeAudioPitchSource()
        val viewModel = TunerViewModel(fakeSource, PitchStabilizer())

        viewModel.onLifecycleStart()
        viewModel.onPermissionResult(true)
        assertTrue(viewModel.uiState.value.isListening)

        fakeSource.emitError(AudioErrorReason.INIT_FAILED)
        assertFalse(viewModel.uiState.value.isListening)
        assertEquals(AudioErrorReason.INIT_FAILED, viewModel.uiState.value.audioError)
        assertEquals(0, viewModel.uiState.value.displayUnits)

        viewModel.retryAudio()
        assertTrue(viewModel.uiState.value.isListening)
        assertNull(viewModel.uiState.value.audioError)
        assertEquals(2, fakeSource.startCount)
    }
}

private class FakeAudioPitchSource : AudioPitchSource {
    private val events = MutableSharedFlow<AudioSourceEvent>(extraBufferCapacity = 16)
    var startCount: Int = 0
        private set

    override fun startListening(): Flow<AudioSourceEvent> {
        startCount++
        return events
    }

    suspend fun emitSample(reading: PitchReading) {
        events.emit(AudioSourceEvent.Sample(reading))
    }

    suspend fun emitError(reason: AudioErrorReason) {
        events.emit(AudioSourceEvent.Error(reason))
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class MainDispatcherRule(
    private val testDispatcher: TestDispatcher = UnconfinedTestDispatcher(),
) : TestWatcher() {
    override fun starting(description: Description) {
        Dispatchers.setMain(testDispatcher)
    }

    override fun finished(description: Description) {
        Dispatchers.resetMain()
    }
}
