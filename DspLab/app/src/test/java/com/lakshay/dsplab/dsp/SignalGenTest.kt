package com.lakshay.dsplab.dsp

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sqrt

/**
 * Test-signal generation.
 *
 * Conventions match MATLAB, verified against R2025a before these expectations
 * were written: `square` starts at +1, `sawtooth` at -1, and `chirp` uses
 * cos(2*pi*(f0*t + (f1-f0)/(2T)*t^2)) with zero initial phase.
 */
class SignalGenTest {

    private val tol = 1e-12
    private val fs = 8.0

    // -------------------------------------------------- hand-computable cases

    @Test
    fun `sine at 1 Hz with fs 8 gives one full period over 8 samples`() {
        // sin(2*pi*n/8): 0, sqrt2/2, 1, sqrt2/2, 0, -sqrt2/2, -1, -sqrt2/2
        val r = sqrt(2.0) / 2.0
        val expected = doubleArrayOf(0.0, r, 1.0, r, 0.0, -r, -1.0, -r)
        assertArrayEquals(expected, SignalGen.sine(8, 1.0, fs), tol)
    }

    @Test
    fun `cosine is sine advanced by a quarter period`() {
        val expected = DoubleArray(8) { cos(2 * PI * it / 8.0) }
        assertArrayEquals(expected, SignalGen.cosine(8, 1.0, fs), tol)
        assertEquals("cosine starts at 1", 1.0, SignalGen.cosine(8, 1.0, fs)[0], tol)
    }

    @Test
    fun `square starts high and matches MATLAB over one period`() {
        assertArrayEquals(
            doubleArrayOf(1.0, 1.0, 1.0, 1.0, -1.0, -1.0, -1.0, -1.0),
            SignalGen.square(8, 1.0, fs), tol
        )
    }

    @Test
    fun `square duty cycle shortens the high portion`() {
        // 25% duty at 8 samples per period -> 2 high, 6 low.
        assertArrayEquals(
            doubleArrayOf(1.0, 1.0, -1.0, -1.0, -1.0, -1.0, -1.0, -1.0),
            SignalGen.square(8, 1.0, fs, dutyPercent = 25.0), tol
        )
    }

    @Test
    fun `sawtooth ramps from minus one and matches MATLAB`() {
        assertArrayEquals(
            doubleArrayOf(-1.0, -0.75, -0.5, -0.25, 0.0, 0.25, 0.5, 0.75),
            SignalGen.sawtooth(8, 1.0, fs), tol
        )
    }

    @Test
    fun `impulse and step are exact`() {
        assertArrayEquals(doubleArrayOf(1.0, 0.0, 0.0, 0.0), SignalGen.impulse(4), 0.0)
        assertArrayEquals(doubleArrayOf(0.0, 0.0, 1.0, 0.0), SignalGen.impulse(4, position = 2), 0.0)
        assertArrayEquals(doubleArrayOf(1.0, 1.0, 1.0, 1.0), SignalGen.step(4), 0.0)
        assertArrayEquals(doubleArrayOf(0.0, 0.0, 1.0, 1.0), SignalGen.step(4, position = 2), 0.0)
    }

    // ---------------------------------------------------------------- chirp

    @Test
    fun `chirp sweeps frequency linearly at the specified rate`() {
        // Checks the physics rather than the samples, but against the right
        // prediction: the spectral peak of a windowed BLOCK sits at that
        // block's MEAN frequency, not at its starting frequency. Asserting the
        // predicted mean for every block tests the whole sweep rate, which is
        // strictly stronger than checking the two endpoints.
        val n = 8192
        val rate = 8000.0
        val f0 = 200.0
        val f1 = 3000.0
        val blockLen = 1024
        val x = SignalGen.chirp(n, f0, f1, rate)
        val duration = (n - 1) / rate

        fun peakHz(start: Int): Double {
            val seg = x.copyOfRange(start, start + blockLen)
            val mag = Fft.forward(
                Windows.apply(seg, Windows.hann(blockLen, WindowSymmetry.PERIODIC))
            ).magnitudes()
            val k = (1 until blockLen / 2).maxByOrNull { mag[it] }!!
            return k * rate / blockLen
        }

        val binWidth = rate / blockLen
        for (start in 0..(n - blockLen) step blockLen) {
            // Mean time of this block, hence its mean instantaneous frequency.
            val meanT = (start + (blockLen - 1) / 2.0) / rate
            val predicted = f0 + (f1 - f0) * meanT / duration
            val measured = peakHz(start)
            println("block at %5d: measured %.0f Hz, predicted %.0f Hz".format(start, measured, predicted))
            assertTrue(
                "block at $start: measured $measured vs predicted $predicted",
                abs(measured - predicted) < 3 * binWidth
            )
        }
    }

    // ----------------------------------------------------------- composites

    @Test
    fun `sum of sines superposes its components`() {
        val n = 64
        val rate = 8000.0
        val freqs = doubleArrayOf(500.0, 1500.0)
        val amps = doubleArrayOf(1.0, 0.5)
        val sum = SignalGen.sumOfSines(n, freqs, amps, rate)

        val a = SignalGen.sine(n, 500.0, rate, amplitude = 1.0)
        val b = SignalGen.sine(n, 1500.0, rate, amplitude = 0.5)
        for (i in 0 until n) {
            assertEquals("sample $i", a[i] + b[i], sum[i], tol)
        }
    }

    @Test
    fun `amplitude scales linearly`() {
        val one = SignalGen.sine(32, 1000.0, 8000.0, amplitude = 1.0)
        val three = SignalGen.sine(32, 1000.0, 8000.0, amplitude = 3.0)
        for (i in one.indices) assertEquals(3.0 * one[i], three[i], tol)
    }

    @Test
    fun `phase offset shifts the waveform`() {
        // A quarter-turn of phase turns sine into cosine.
        val shifted = SignalGen.sine(32, 1000.0, 8000.0, phaseRad = PI / 2)
        val cosine = SignalGen.cosine(32, 1000.0, 8000.0)
        assertArrayEquals(cosine, shifted, tol)
    }

    // ---------------------------------------------------------------- noise

    @Test
    fun `white noise is reproducible from its seed`() {
        val a = SignalGen.whiteNoise(1000, seed = 42)
        val b = SignalGen.whiteNoise(1000, seed = 42)
        val c = SignalGen.whiteNoise(1000, seed = 43)
        assertArrayEquals("same seed must give the same signal", a, b, 0.0)
        assertTrue("different seeds should differ", a.indices.any { abs(a[it] - c[it]) > 1e-9 })
    }

    @Test
    fun `white noise has a roughly flat spectrum`() {
        // The defining property. Averaged over blocks so the estimate settles;
        // a single periodogram of noise is far too variable to assert on.
        val blocks = 64
        val n = 256
        val accum = DoubleArray(n / 2)
        for (block in 0 until blocks) {
            val x = SignalGen.whiteNoise(n, seed = block)
            val mag = Fft.forward(x).magnitudes()
            for (k in 0 until n / 2) accum[k] += mag[k] * mag[k]
        }
        val mean = accum.drop(1).average()
        val lowBand = accum.slice(1 until n / 4).average()
        val highBand = accum.slice(n / 4 until n / 2).average()
        println("white noise: low-band=%.3e  high-band=%.3e  ratio=%.3f"
            .format(lowBand, highBand, lowBand / highBand))
        assertTrue(
            "spectrum is not flat: low=$lowBand high=$highBand",
            abs(lowBand / highBand - 1.0) < 0.25
        )
        assertTrue(mean > 0)
    }

    // ------------------------------------------------------------ validation

    @Test
    fun `invalid parameters are rejected`() {
        try { SignalGen.sine(0, 100.0, 8000.0); fail("n=0") } catch (e: IllegalArgumentException) {}
        try { SignalGen.sine(8, 100.0, 0.0); fail("fs=0") } catch (e: IllegalArgumentException) {}
        try { SignalGen.square(8, 1.0, 8.0, dutyPercent = 0.0); fail("duty 0") } catch (e: IllegalArgumentException) {}
        try { SignalGen.sumOfSines(8, doubleArrayOf(1.0), doubleArrayOf(1.0, 2.0), 8.0); fail("length mismatch") }
        catch (e: IllegalArgumentException) {}
    }
}
