package com.lakshay.dsplab.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import kotlin.concurrent.thread

/**
 * Microphone capture into a [RingBuffer].
 *
 * The only Android-dependent piece of the audio path. Everything downstream --
 * the ring buffer and every DSP kernel -- is pure Kotlin and unit tested, so
 * the untestable surface here is deliberately as thin as possible: open the
 * device, copy blocks into the ring, close it.
 *
 * Reads on a dedicated thread at [android.os.Process.THREAD_PRIORITY_URGENT_AUDIO].
 * `AudioRecord.read` blocks until its buffer is full, so it must never run on
 * the main thread or on a shared dispatcher.
 */
class AudioCapture(
    val sampleRateHz: Int = 44100,
    val ringCapacity: Int = 16384
) {
    val ring = RingBuffer(ringCapacity)

    @Volatile
    private var running = false
    private var recorder: AudioRecord? = null
    private var worker: Thread? = null

    /** Last error, for surfacing in the UI rather than swallowing. */
    @Volatile
    var lastError: String? = null
        private set

    /** True once [start] has successfully opened the microphone. */
    val isRunning: Boolean get() = running

    /**
     * Opens the microphone and begins filling the ring buffer.
     *
     * Requires RECORD_AUDIO to have been granted already; the caller does the
     * permission flow. Returns false and sets [lastError] on failure rather
     * than throwing, since a denied or busy microphone is an ordinary state
     * the UI has to display.
     */
    @SuppressLint("MissingPermission")
    fun start(): Boolean {
        if (running) return true
        lastError = null

        val minBytes = AudioRecord.getMinBufferSize(
            sampleRateHz,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_FLOAT
        )
        if (minBytes <= 0) {
            lastError = "This device does not support ${sampleRateHz} Hz mono float capture."
            return false
        }
        // A generous buffer: an overrun drops audio, and the extra memory is
        // trivial next to the cost of a glitch.
        val bufferBytes = minBytes * 4

        val record = try {
            AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRateHz,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_FLOAT,
                bufferBytes
            )
        } catch (e: SecurityException) {
            lastError = "Microphone permission was not granted."
            return false
        } catch (e: IllegalArgumentException) {
            lastError = "Could not open the microphone: ${e.message}"
            return false
        }

        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            lastError = "Microphone failed to initialise -- another app may be using it."
            return false
        }

        recorder = record
        running = true
        ring.clear()

        try {
            record.startRecording()
        } catch (e: IllegalStateException) {
            lastError = "Could not start recording: ${e.message}"
            stop()
            return false
        }

        val chunk = FloatArray(minBytes / 4)
        worker = thread(name = "dsplab-audio", priority = Thread.MAX_PRIORITY) {
            android.os.Process.setThreadPriority(
                android.os.Process.THREAD_PRIORITY_URGENT_AUDIO
            )
            while (running) {
                val read = record.read(chunk, 0, chunk.size, AudioRecord.READ_BLOCKING)
                if (read > 0) {
                    ring.write(chunk, read)
                } else if (read < 0) {
                    lastError = "Microphone read failed with code $read."
                    Log.w(TAG, "AudioRecord.read returned $read")
                    break
                }
            }
        }
        return true
    }

    /** Stops capture and releases the microphone. Safe to call repeatedly. */
    fun stop() {
        running = false
        worker?.join(500)
        worker = null
        recorder?.let {
            try {
                if (it.recordingState == AudioRecord.RECORDSTATE_RECORDING) it.stop()
            } catch (e: IllegalStateException) {
                Log.w(TAG, "stop() while not recording", e)
            }
            it.release()
        }
        recorder = null
    }

    companion object {
        private const val TAG = "DspLab"
    }
}
