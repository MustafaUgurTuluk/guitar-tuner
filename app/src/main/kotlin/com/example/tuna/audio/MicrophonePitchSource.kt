package com.example.tuna.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import com.example.tuna.tuner.PitchDetector
import com.example.tuna.tuner.YinPitchDetector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive

class MicrophonePitchSource(
    private val pitchDetector: PitchDetector = YinPitchDetector(),
    private val sampleRate: Int = DEFAULT_SAMPLE_RATE,
    private val frameSize: Int = DEFAULT_FRAME_SIZE,
    private val hopSize: Int = DEFAULT_HOP_SIZE,
) : AudioPitchSource {

    @SuppressLint("MissingPermission")
    override fun startListening(): Flow<AudioSourceEvent> = flow {
        val minBufferBytes = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minBufferBytes <= 0) {
            emit(AudioSourceEvent.Error(AudioErrorReason.INIT_FAILED))
            return@flow
        }

        val bufferSizeBytes = maxOf(minBufferBytes, frameSize * 4)
        var audioRecord: AudioRecord? = null

        try {
            audioRecord = createAudioRecord(bufferSizeBytes)

            if (audioRecord == null || audioRecord.state != AudioRecord.STATE_INITIALIZED) {
                emit(AudioSourceEvent.Error(AudioErrorReason.INIT_FAILED))
                return@flow
            }

            audioRecord.startRecording()
            if (audioRecord.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                emit(AudioSourceEvent.Error(AudioErrorReason.INIT_FAILED))
                return@flow
            }

            val pcmHop = ShortArray(hopSize)
            val analysisBuffer = FloatArray(frameSize)
            val shiftLength = frameSize - hopSize
            var samplesAccumulated = 0

            while (currentCoroutineContext().isActive) {
                var hopFilled = 0
                var readFailed = false

                while (hopFilled < hopSize && currentCoroutineContext().isActive) {
                    val readCount = audioRecord.read(pcmHop, hopFilled, hopSize - hopFilled)
                    if (readCount < 0) {
                        readFailed = true
                        break
                    }
                    hopFilled += readCount
                }

                if (readFailed) {
                    emit(AudioSourceEvent.Error(AudioErrorReason.READ_FAILED))
                    break
                }

                if (!currentCoroutineContext().isActive || hopFilled < hopSize) {
                    break
                }

                System.arraycopy(analysisBuffer, hopSize, analysisBuffer, 0, shiftLength)
                for (i in 0 until hopSize) {
                    analysisBuffer[shiftLength + i] = pcmHop[i] / PCM_16_DIVISOR
                }

                samplesAccumulated = minOf(frameSize, samplesAccumulated + hopSize)
                if (samplesAccumulated >= frameSize) {
                    val reading = pitchDetector.detect(analysisBuffer, sampleRate)
                    emit(AudioSourceEvent.Sample(reading))
                }
            }
        } catch (_: SecurityException) {
            emit(AudioSourceEvent.Error(AudioErrorReason.PERMISSION_DENIED))
        } catch (_: IllegalStateException) {
            emit(AudioSourceEvent.Error(AudioErrorReason.INIT_FAILED))
        } finally {
            audioRecord?.let { record ->
                try {
                    if (record.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                        record.stop()
                    }
                } catch (_: IllegalStateException) {
                    // Ignore stop failures during teardown
                }
                try {
                    record.release()
                } catch (_: IllegalStateException) {
                    // Ignore release failures during teardown
                }
            }
        }
    }.flowOn(Dispatchers.IO)

    @SuppressLint("MissingPermission")
    private fun createAudioRecord(bufferSizeBytes: Int): AudioRecord? {
        val sources = intArrayOf(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            MediaRecorder.AudioSource.MIC,
        )
        for (source in sources) {
            val candidate = try {
                AudioRecord(
                    source,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferSizeBytes,
                )
            } catch (_: IllegalArgumentException) {
                null
            }
            if (candidate != null) {
                if (candidate.state == AudioRecord.STATE_INITIALIZED) {
                    return candidate
                }
                candidate.release()
            }
        }
        return null
    }

    companion object {
        const val DEFAULT_SAMPLE_RATE = 44100
        const val DEFAULT_FRAME_SIZE = 4096
        const val DEFAULT_HOP_SIZE = 2940
        private const val PCM_16_DIVISOR = 32768f
    }
}
