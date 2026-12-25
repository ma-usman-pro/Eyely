package com.eyely.app.wake

import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder

// Exclusive microphone capture for guided enrolment. Callers must stop the
// wake service and speech recognition first; this recorder owns the
// microphone only for one fixed-length take and always releases it.
// Audio is processed in memory only and never stored.
class WakeEnrolmentRecorder {
    @Volatile private var cancelled = false
    @Volatile private var activeRecorder: AudioRecord? = null

    fun cancel() {
        cancelled = true
        try { activeRecorder?.stop() } catch (e: Exception) { }
    }

    // Blocking. Call from a background thread.
    fun record(durationMs: Long = DEFAULT_DURATION_MS): Result<FloatArray> {
        cancelled = false
        val sampleRate = LogMelFrontend.SAMPLE_RATE
        val totalSamples = (sampleRate * durationMs / 1000L).toInt()
        val minBuffer = AudioRecord.getMinBufferSize(
            sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
        )
        val recorder = try {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION, sampleRate,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
                maxOf(minBuffer, totalSamples * 2)
            )
        } catch (e: SecurityException) {
            return Result.failure(IllegalStateException("Microphone permission is needed for enrolment."))
        } catch (e: Exception) {
            return Result.failure(IllegalStateException("I could not start the microphone for enrolment."))
        }
        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            return Result.failure(IllegalStateException("I could not start the microphone for enrolment."))
        }
        activeRecorder = recorder
        val pcm = ShortArray(totalSamples)
        var filled = 0
        return try {
            recorder.startRecording()
            while (!cancelled && filled < totalSamples) {
                val read = recorder.read(pcm, filled, totalSamples - filled)
                if (read <= 0) break
                filled += read
            }
            if (cancelled) {
                Result.failure(IllegalStateException("Enrolment cancelled."))
            } else if (filled < sampleRate) {
                Result.failure(IllegalStateException("I did not hear a full sample. Please try again."))
            } else {
                Result.success(FloatArray(filled) { pcm[it] / 32768f })
            }
        } catch (e: Exception) {
            Result.failure(IllegalStateException("Enrolment recording failed. Please try again."))
        } finally {
            try { recorder.stop() } catch (e: Exception) { }
            recorder.release()
            activeRecorder = null
        }
    }

    companion object {
        const val DEFAULT_DURATION_MS = 3000L
    }
}
