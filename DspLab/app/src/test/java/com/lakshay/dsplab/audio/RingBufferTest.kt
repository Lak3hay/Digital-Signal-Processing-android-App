package com.lakshay.dsplab.audio

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Ring buffer for live audio.
 *
 * Pure Kotlin with no android.* imports, so it runs under plain JVM tests like
 * everything in dsp/ -- which matters, because the interesting failure here
 * (wraparound scrambling sample ORDER) is invisible on a spectrum display. A
 * shuffled block still produces a plausible-looking spectrum, so this has to be
 * caught by exact comparison rather than by looking at the app.
 */
class RingBufferTest {

    private fun floats(vararg v: Double) = FloatArray(v.size) { v[it].toFloat() }

    @Test
    fun `latest returns the most recent samples in order`() {
        val rb = RingBuffer(16)
        rb.write(floats(1.0, 2.0, 3.0, 4.0, 5.0), 5)
        assertArrayEquals(doubleArrayOf(3.0, 4.0, 5.0), rb.latest(3), 1e-9)
        assertArrayEquals(doubleArrayOf(1.0, 2.0, 3.0, 4.0, 5.0), rb.latest(5), 1e-9)
    }

    @Test
    fun `wraparound preserves order`() {
        // THE case worth writing. Capacity 8, write 12 samples so the buffer
        // wraps, then the last 8 must come back in the order they were written
        // -- not rotated, not reversed. A rotation here would leave the app
        // showing a perfectly plausible but wrong spectrum.
        val rb = RingBuffer(8)
        rb.write(FloatArray(12) { (it + 1).toFloat() }, 12)
        assertArrayEquals(
            doubleArrayOf(5.0, 6.0, 7.0, 8.0, 9.0, 10.0, 11.0, 12.0),
            rb.latest(8), 1e-9
        )
    }

    @Test
    fun `many small writes behave like one large write`() {
        // Real audio arrives in chunks whose size we do not control.
        val rb = RingBuffer(64)
        for (i in 1..100) rb.write(floats(i.toDouble()), 1)
        val expected = DoubleArray(64) { (100 - 63 + it).toDouble() }
        assertArrayEquals(expected, rb.latest(64), 1e-9)
    }

    @Test
    fun `writes larger than the capacity keep only the newest samples`() {
        val rb = RingBuffer(8)
        rb.write(FloatArray(100) { (it + 1).toFloat() }, 100)
        assertArrayEquals(
            doubleArrayOf(93.0, 94.0, 95.0, 96.0, 97.0, 98.0, 99.0, 100.0),
            rb.latest(8), 1e-9
        )
    }

    @Test
    fun `an underfilled buffer is zero padded at the front`() {
        // Asking for more than has arrived must not return stale or garbage
        // samples -- the missing history is silence.
        val rb = RingBuffer(16)
        rb.write(floats(7.0, 8.0), 2)
        assertArrayEquals(doubleArrayOf(0.0, 0.0, 7.0, 8.0), rb.latest(4), 1e-9)
    }

    @Test
    fun `count reports how many samples have been written, saturating at capacity`() {
        val rb = RingBuffer(8)
        assertEquals(0, rb.available())
        rb.write(FloatArray(3), 3)
        assertEquals(3, rb.available())
        rb.write(FloatArray(20), 20)
        assertEquals(8, rb.available())
    }

    @Test
    fun `clear resets the buffer to silence`() {
        val rb = RingBuffer(8)
        rb.write(FloatArray(8) { 5f }, 8)
        rb.clear()
        assertEquals(0, rb.available())
        assertArrayEquals(DoubleArray(4), rb.latest(4), 0.0)
    }

    @Test
    fun `partial writes honour the count argument`() {
        // AudioRecord hands back a full array plus the number of valid frames;
        // reading past that would inject stale audio from the previous read.
        val rb = RingBuffer(16)
        val chunk = floats(1.0, 2.0, 3.0, 99.0, 99.0)
        rb.write(chunk, 3)
        assertArrayEquals(doubleArrayOf(1.0, 2.0, 3.0), rb.latest(3), 1e-9)
    }

    @Test
    fun `invalid arguments are rejected`() {
        try { RingBuffer(0); fail("capacity 0") } catch (e: IllegalArgumentException) {}
        val rb = RingBuffer(8)
        try { rb.latest(9); fail("more than capacity") } catch (e: IllegalArgumentException) {}
        try { rb.write(FloatArray(4), 5); fail("count beyond array") } catch (e: IllegalArgumentException) {}
    }

    @Test
    fun `concurrent writes and reads never scramble sample order`() {
        // The audio thread writes while the processing coroutine reads.
        //
        // Each write is a constant-valued block with a strictly increasing
        // value, and latest() returns oldest-first, so a correct snapshot must
        // be monotonically NON-DECREASING. Any tear, rotation or interleaving
        // shows up immediately as a value going backwards.
        //
        // (Counting distinct values would be the wrong check: a 1024-sample
        // snapshot spans four 256-sample blocks by construction, so four
        // distinct values is correct, not a defect.)
        val blockSize = 256
        val rb = RingBuffer(4096)
        val writer = Thread {
            for (block in 1..3000) {
                rb.write(FloatArray(blockSize) { block.toFloat() }, blockSize)
            }
        }
        val done = CountDownLatch(1)
        val violation = java.util.concurrent.atomic.AtomicReference<String?>(null)
        val reader = Thread {
            repeat(3000) {
                val snap = rb.latest(1024)
                for (i in 1 until snap.size) {
                    if (snap[i] < snap[i - 1]) {
                        violation.compareAndSet(
                            null,
                            "sample $i went backwards: ${snap[i - 1]} -> ${snap[i]}"
                        )
                        break
                    }
                }
            }
            done.countDown()
        }
        writer.start(); reader.start()
        writer.join(); done.await(20, TimeUnit.SECONDS)
        assertTrue(violation.get() ?: "ok", violation.get() == null)
    }
}
