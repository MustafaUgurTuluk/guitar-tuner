package com.example.tuna.ui.tuner

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.tuna.audio.AudioErrorReason
import com.example.tuna.audio.AudioPitchSource
import com.example.tuna.audio.AudioSourceEvent
import com.example.tuna.tuner.GuitarString
import com.example.tuna.tuner.PitchReading
import com.example.tuna.tuner.PitchStabilizer
import com.example.tuna.tuner.TuningEvaluator
import com.example.tuna.tuner.TuningMode
import com.example.tuna.tuner.TuningStatus
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.abs

class TunerViewModel(
    private val audioPitchSource: AudioPitchSource,
    private val pitchStabilizer: PitchStabilizer = PitchStabilizer(),
    private val nowMs: () -> Long = { System.currentTimeMillis() },
) : ViewModel() {

    private val _uiState = MutableStateFlow(TunerUiState())
    val uiState: StateFlow<TunerUiState> = _uiState.asStateFlow()

    private var listeningJob: Job? = null
    private var isForeground: Boolean = false
    private var userPaused: Boolean = false
    private var lastStabilizedFrequency: Double? = null

    private var inTuneSinceMs: Long? = null
    private var inTuneCandidateString: GuitarString? = null
    private var celebratedCurrentLock: Boolean = false

    fun onPermissionResult(granted: Boolean) {
        _uiState.update { state ->
            state.copy(
                hasMicPermission = granted,
                audioError = if (granted && state.audioError == AudioErrorReason.PERMISSION_DENIED) {
                    null
                } else {
                    state.audioError
                },
            )
        }
        if (granted) {
            if (isForeground && !userPaused) {
                startListening()
            }
        } else {
            stopListening()
        }
    }

    fun onLifecycleStart() {
        isForeground = true
        if (_uiState.value.hasMicPermission && !userPaused) {
            startListening()
        }
    }

    fun onLifecycleStop() {
        isForeground = false
        stopListening()
    }

    fun toggleListening() {
        val current = _uiState.value
        if (!current.hasMicPermission) return
        if (current.isListening) {
            userPaused = true
            stopListening()
        } else {
            userPaused = false
            _uiState.update { it.copy(audioError = null) }
            if (isForeground) {
                startListening()
            }
        }
    }

    fun setMode(mode: TuningMode) {
        val current = _uiState.value
        if (current.mode == mode) return
        resetInTuneHold()
        val evaluation = TuningEvaluator.evaluate(
            frequencyHz = lastStabilizedFrequency,
            mode = mode,
            manualString = current.selectedString,
            previousActiveString = if (mode == TuningMode.MANUAL) {
                current.selectedString
            } else {
                current.activeString
            },
        )
        _uiState.update { state ->
            state.copy(
                mode = mode,
                activeString = evaluation.targetString,
                detectedFrequencyHz = evaluation.detectedFrequencyHz,
                centsOffset = evaluation.centsOffset,
                tuningUnits = evaluation.tuningUnits,
                displayUnits = evaluation.displayUnits,
                status = evaluation.status,
            )
        }
    }

    fun onStringTapped(string: GuitarString) {
        val current = _uiState.value
        val nextMode = if (current.mode == TuningMode.MANUAL && current.selectedString == string) {
            TuningMode.AUTO
        } else {
            TuningMode.MANUAL
        }
        val nextSelected = if (nextMode == TuningMode.MANUAL) string else current.selectedString
        resetInTuneHold()
        val evaluation = TuningEvaluator.evaluate(
            frequencyHz = lastStabilizedFrequency,
            mode = nextMode,
            manualString = nextSelected,
            previousActiveString = string,
        )
        _uiState.update { state ->
            state.copy(
                mode = nextMode,
                selectedString = nextSelected,
                activeString = evaluation.targetString,
                detectedFrequencyHz = evaluation.detectedFrequencyHz,
                centsOffset = evaluation.centsOffset,
                tuningUnits = evaluation.tuningUnits,
                displayUnits = evaluation.displayUnits,
                status = evaluation.status,
            )
        }
    }

    fun resetTunedStrings() {
        resetInTuneHold()
        _uiState.update { it.copy(tunedStrings = emptySet()) }
    }

    fun retryAudio() {
        if (!_uiState.value.hasMicPermission) return
        userPaused = false
        _uiState.update { it.copy(audioError = null) }
        if (isForeground) {
            startListening()
        }
    }

    private fun startListening() {
        if (listeningJob?.isActive == true || !_uiState.value.hasMicPermission) return

        pitchStabilizer.reset()
        lastStabilizedFrequency = null
        resetInTuneHold()

        _uiState.update { it.copy(isListening = true, audioError = null) }

        listeningJob = viewModelScope.launch {
            audioPitchSource.startListening().collect { event ->
                when (event) {
                    is AudioSourceEvent.Sample -> handlePitchReading(event.reading)
                    is AudioSourceEvent.Error -> handleAudioError(event.reason)
                }
            }
        }
    }

    private fun stopListening() {
        listeningJob?.cancel()
        listeningJob = null
        pitchStabilizer.reset()
        lastStabilizedFrequency = null
        resetInTuneHold()

        _uiState.update { state ->
            state.copy(
                isListening = false,
                detectedFrequencyHz = null,
                centsOffset = 0.0,
                tuningUnits = 0.0,
                displayUnits = 0,
                status = TuningStatus.IDLE,
                signalLevel = 0f,
            )
        }
    }

    private fun handlePitchReading(reading: PitchReading) {
        val stabilizedFrequency = pitchStabilizer.update(reading.frequencyHz)
        lastStabilizedFrequency = stabilizedFrequency

        val current = _uiState.value
        val evaluation = TuningEvaluator.evaluate(
            frequencyHz = stabilizedFrequency,
            mode = current.mode,
            manualString = current.selectedString,
            previousActiveString = current.activeString,
        )

        var updatedTunedStrings = current.tunedStrings
        var celebrationCounter = current.inTuneCelebrationCounter

        if (evaluation.status == TuningStatus.IN_TUNE) {
            val timestamp = nowMs()
            if (inTuneCandidateString != evaluation.targetString || inTuneSinceMs == null) {
                inTuneCandidateString = evaluation.targetString
                inTuneSinceMs = timestamp
                celebratedCurrentLock = false
            } else if (!celebratedCurrentLock &&
                timestamp - (inTuneSinceMs ?: timestamp) >= IN_TUNE_HOLD_DURATION_MS
            ) {
                celebratedCurrentLock = true
                updatedTunedStrings = current.tunedStrings + evaluation.targetString
                celebrationCounter += 1
            }
        } else {
            resetInTuneHold()
        }

        val isUnchangedIdle = current.status == TuningStatus.IDLE &&
            evaluation.status == TuningStatus.IDLE &&
            evaluation.targetString == current.activeString &&
            updatedTunedStrings == current.tunedStrings &&
            celebrationCounter == current.inTuneCelebrationCounter
        if (isUnchangedIdle && abs(reading.rmsLevel - current.signalLevel) < 0.03f) {
            return
        }

        _uiState.update { state ->
            state.copy(
                activeString = evaluation.targetString,
                detectedFrequencyHz = evaluation.detectedFrequencyHz,
                centsOffset = evaluation.centsOffset,
                tuningUnits = evaluation.tuningUnits,
                displayUnits = evaluation.displayUnits,
                status = evaluation.status,
                signalLevel = reading.rmsLevel,
                tunedStrings = updatedTunedStrings,
                inTuneCelebrationCounter = celebrationCounter,
            )
        }
    }

    private fun handleAudioError(reason: AudioErrorReason) {
        listeningJob?.cancel()
        listeningJob = null
        pitchStabilizer.reset()
        lastStabilizedFrequency = null
        resetInTuneHold()

        _uiState.update { state ->
            state.copy(
                hasMicPermission = if (reason == AudioErrorReason.PERMISSION_DENIED) {
                    false
                } else {
                    state.hasMicPermission
                },
                isListening = false,
                detectedFrequencyHz = null,
                centsOffset = 0.0,
                tuningUnits = 0.0,
                displayUnits = 0,
                status = TuningStatus.IDLE,
                signalLevel = 0f,
                audioError = reason,
            )
        }
    }

    private fun resetInTuneHold() {
        inTuneSinceMs = null
        inTuneCandidateString = null
        celebratedCurrentLock = false
    }

    override fun onCleared() {
        stopListening()
        super.onCleared()
    }

    companion object {
        const val IN_TUNE_HOLD_DURATION_MS = 600L
    }
}
