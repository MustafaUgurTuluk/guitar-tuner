package com.example.tuna.audio

import com.example.tuna.tuner.PitchReading
import kotlinx.coroutines.flow.Flow

enum class AudioErrorReason {
    PERMISSION_DENIED,
    INIT_FAILED,
    READ_FAILED,
}

sealed interface AudioSourceEvent {
    data class Sample(val reading: PitchReading) : AudioSourceEvent
    data class Error(val reason: AudioErrorReason) : AudioSourceEvent
}

interface AudioPitchSource {
    fun startListening(): Flow<AudioSourceEvent>
}
