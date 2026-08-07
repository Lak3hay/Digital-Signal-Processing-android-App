package com.lakshay.dsplab.audio

/**
 * Fixed-capacity circular buffer of audio samples.
 *
 * PURE KOTLIN -- no android.* imports, so it runs under JVM unit tests like
 * everything in dsp/. That matters here: the failure mode worth guarding
 * against is wraparound scrambling sample ORDER, and a shuffled block still
 * produces a plausible-looking spectrum. It cannot be caught by looking at the
 * app, only by exact comparison in a test.
 *
 * One producer (the AudioRecord thread) and one consumer (the processing
 * coroutine). Both [write] and [latest] are synchronised on this object.
 * A lock-free ring would avoid the contention, but the critical sections here
 * are a pair of array copies over at most a few thousand doubles, and the
 * audio thread's budget is milliseconds -- correctness is worth far more than
 * the microseconds a lock-free version would save.
 */
class RingBuffer(val capacity: Int) {

    init {
        require(capacity > 0) { "capacity must be positive, got $capacity" }
    }

    private val buffer = DoubleArray(capacity)

    /** Index where the next sample will be written. */
    private var writeIndex = 0

    /** Total samples ever written, saturating at [capacity] for reporting. */
    private var filled = 0

    /** Samples currently held, up to [capacity]. */
    @Synchronized
    fun available(): Int = filled

    /**
     * Appends the first [count] entries of [samples].
     *
     * [count] is honoured rather than [samples].size because AudioRecord hands
     * back a full array plus the number of frames actually read; copying the
     * whole array would re-inject stale audio from the previous read.
     */
    @Synchronized
    fun write(samples: FloatArray, count: Int) {
        require(count >= 0 && count <= samples.size) {
            "count $count outside 0..${samples.size}"
        }
        if (count == 0) return

        // A write longer than the buffer can only leave its final `capacity`
        // samples, so skip straight to those rather than looping pointlessly.
        val start = if (count > capacity) count - capacity else 0
        for (i in start until count) {
            buffer[writeIndex] = samples[i].toDouble()
            writeIndex = (writeIndex + 1) % capacity
        }
        filled = minOf(capacity, filled + (count - start))
    }

    /**
     * The most recent [n] samples, oldest first.
     *
     * If fewer than [n] samples have arrived, the result is zero-padded at the
     * FRONT -- the missing history is silence, not stale data.
     */
    @Synchronized
    fun latest(n: Int): DoubleArray {
        require(n in 0..capacity) { "requested $n samples, capacity is $capacity" }
        val out = DoubleArray(n)
        val toCopy = minOf(n, filled)
        // Walk backwards from the write cursor so the wrap is handled once.
        var src = (writeIndex - toCopy + capacity * 2) % capacity
        for (i in (n - toCopy) until n) {
            out[i] = buffer[src]
            src = (src + 1) % capacity
        }
        return out
    }

    /** Drops all held audio and returns to silence. */
    @Synchronized
    fun clear() {
        buffer.fill(0.0)
        writeIndex = 0
        filled = 0
    }
}
