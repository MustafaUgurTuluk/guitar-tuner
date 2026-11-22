package com.example.tuna.ui.tuner

import com.example.tuna.audio.AudioErrorReason
import com.example.tuna.tuner.GuitarString
import com.example.tuna.tuner.TuningMode
import com.example.tuna.tuner.TuningStatus

data class TunerUiState(
    val hasMicPermission: Boolean = false,
    val isListening: Boolean = false,
    val mode: TuningMode = TuningMode.AUTO,
    val selectedString: GuitarString = GuitarString.LOW_E,
    val activeString: GuitarString = GuitarString.LOW_E,
    val detectedFrequencyHz: Double? = null,
    val centsOffset: Double = 0.0,
    val tuningUnits: Double = 0.0,
    val displayUnits: Int = 0,
    val status: TuningStatus = TuningStatus.IDLE,
    val signalLevel: Float = 0f,
    val tunedStrings: Set<GuitarString> = emptySet(),
    val inTuneCelebrationCounter: Int = 0,
    val audioError: AudioErrorReason? = null,
)
