package com.lakshay.dsplab.dsp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Radix-2 FFT: decimation-in-time (DIT) and decimation-in-frequency (DIF).
 *
 * The load-bearing tests here are the cross-checks. Dft.kt is a direct
 * transcription of the definition and is already verified against MATLAB, so
 * "FFT == naive DFT" is a comparison against an independently-derived
 * implementation, not a self-consistency check. DIT and DIF are themselves two
 * different factorisations, so their agreement is a third independent line.
 *
 * Same convention as Dft (MATLAB/Proakis): forward unscaled, inverse carries 1/N.
 */
class FftTest {

    private fun assertComplexEquals(expected: Complex, actual: Complex, tol: Double, msg: String) {
        assertEquals("$msg (real)", expected.re, actual.re, tol)
        assertEquals("$msg (imag)", expected.im, actual.im, tol)
    }

    /** Deterministic pseudo-random signal -- fixed seed, so failures reproduce. */
    private fun testSignal(n: Int, seed: Int = 12345): Array<Complex> {
        val rnd = java.util.Random(seed.toLong())
        return Array(n) { Complex(rnd.nextDouble() * 2 - 1, rnd.nextDouble() * 2 - 1) }
    }

    private fun maxDiff(a: Array<Complex>, b: Array<Complex>): Double {
        require(a.size == b.size)
        var m = 0.0
        for (i in a.indices) {
            val d = (a[i] - b[i]).abs()
            if (d > m) m = d
        }
        return m
    }

    // ------------------------------------------------- hand-computable cases

    @Test
    fun `FFT of unit impulse at n=0 is all ones`() {
        val x = doubleArrayOf(1.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0)
        val actual = Fft.forward(x)
        assertEquals(8, actual.size)
        for (k in 0 until 8) {
            assertComplexEquals(Complex(1.0, 0.0), actual[k], 1e-12, "X[$k]")
        }
    }

    @Test
    fun `FFT of impulse at n=1 fixes the exponent sign`() {
        // Same discriminator as DftTest. This is the one case that separates the
        // forward transform from its inverse -- magnitudes cannot detect a sign
        // flip, so this must be asserted explicitly for the FFT too.
        // x = [0,1,0,0] -> X[k] = e^{-j2*pi*k/4} = [1, -j, -1, +j]
        val x = doubleArrayOf(0.0, 1.0, 0.0, 0.0)
        val actual = Fft.forward(x)
        assertComplexEquals(Complex(1.0, 0.0), actual[0], 1e-12, "X[0]")
        assertComplexEquals(Complex(0.0, -1.0), actual[1], 1e-12, "X[1]")
        assertComplexEquals(Complex(-1.0, 0.0), actual[2], 1e-12, "X[2]")
        assertComplexEquals(Complex(0.0, 1.0), actual[3], 1e-12, "X[3]")
    }

    @Test
    fun `FFT of a constant signal is an unscaled impulse at k=0`() {
        val x = DoubleArray(8) { 1.0 }
        val actual = Fft.forward(x)
        assertComplexEquals(Complex(8.0, 0.0), actual[0], 1e-12, "X[0]")
        for (k in 1 until 8) {
            assertComplexEquals(Complex(0.0, 0.0), actual[k], 1e-12, "X[$k]")
        }
    }

    @Test
    fun `2-point FFT is sum and difference`() {
        val actual = Fft.forward(doubleArrayOf(3.0, 5.0))
        assertComplexEquals(Complex(8.0, 0.0), actual[0], 1e-12, "X[0]")
        assertComplexEquals(Complex(-2.0, 0.0), actual[1], 1e-12, "X[1]")
    }

    @Test
    fun `single sample FFT is the identity`() {
        val actual = Fft.forward(doubleArrayOf(7.0))
        assertEquals(1, actual.size)
        assertComplexEquals(Complex(7.0, 0.0), actual[0], 1e-12, "X[0]")
    }

    // ------------------------------------------------------- cross-checks

    @Test
    fun `DIT agrees with the naive DFT`() {
        for (n in intArrayOf(1, 2, 4, 8, 16, 64, 256)) {
            val x = testSignal(n)
            val err = maxDiff(Fft.forwardDit(x), Dft.forward(x))
            println("N=%4d  DIT vs naive DFT maxErr = %.3e".format(n, err))
            assertTrue("N=$n: DIT vs DFT error $err", err < 1e-10)
        }
    }

    @Test
    fun `DIF agrees with the naive DFT`() {
        for (n in intArrayOf(1, 2, 4, 8, 16, 64, 256)) {
            val x = testSignal(n)
            val err = maxDiff(Fft.forwardDif(x), Dft.forward(x))
            println("N=%4d  DIF vs naive DFT maxErr = %.3e".format(n, err))
            assertTrue("N=$n: DIF vs DFT error $err", err < 1e-10)
        }
    }

    @Test
    fun `DIT and DIF agree with each other`() {
        // Two different factorisations of the same transform. Agreement here is
        // independent evidence from the DFT comparison above.
        for (n in intArrayOf(1, 2, 4, 8, 16, 32, 64, 128, 256, 512, 1024)) {
            val x = testSignal(n, seed = n)
            val err = maxDiff(Fft.forwardDit(x), Fft.forwardDif(x))
            assertTrue("N=$n: DIT vs DIF error $err", err < 1e-10)
        }
    }

    @Test
    fun `FFT matches naive DFT on real-valued input`() {
        val n = 64
        val x = DoubleArray(n) { cos(2.0 * PI * 5.0 * it / n) + 0.3 * sin(2.0 * PI * 11.0 * it / n) }
        val err = maxDiff(Fft.forward(x), Dft.forward(x))
        assertTrue("real-input FFT vs DFT error $err", err < 1e-12)
    }

    // ------------------------------------------------------------- inverse

    @Test
    fun `inverse FFT round-trips`() {
        for (n in intArrayOf(1, 2, 8, 64, 256)) {
            val x = testSignal(n, seed = n + 7)
            val err = maxDiff(Fft.inverse(Fft.forward(x)), x)
            assertTrue("N=$n: round-trip error $err", err < 1e-12)
        }
    }

    @Test
    fun `inverse FFT matches the naive inverse DFT`() {
        val n = 128
        val spectrum = testSignal(n, seed = 99)
        val err = maxDiff(Fft.inverse(spectrum), Dft.inverse(spectrum))
        assertTrue("inverse FFT vs inverse DFT error $err", err < 1e-12)
    }

    @Test
    fun `inverse FFT of all ones recovers the unit impulse`() {
        val spectrum = Array(8) { Complex(1.0, 0.0) }
        val actual = Fft.inverse(spectrum)
        assertComplexEquals(Complex(1.0, 0.0), actual[0], 1e-12, "x[0]")
        for (i in 1 until 8) {
            assertComplexEquals(Complex(0.0, 0.0), actual[i], 1e-12, "x[$i]")
        }
    }

    // ------------------------------------------------------- preconditions

    @Test
    fun `non power of two length is rejected`() {
        // Radix-2 has no meaningful answer for these. Failing loudly beats
        // silently returning a wrong-length or wrong-valued result.
        for (n in intArrayOf(3, 5, 6, 7, 9, 12, 100)) {
            try {
                Fft.forward(DoubleArray(n))
                fail("N=$n should have been rejected as not a power of two")
            } catch (e: IllegalArgumentException) {
                assertTrue(
                    "error message should name the problem, was: ${e.message}",
                    e.message!!.contains("power of two")
                )
            }
        }
    }

    @Test
    fun `empty input is rejected`() {
        try {
            Fft.forward(DoubleArray(0))
            fail("empty input should have been rejected")
        } catch (e: IllegalArgumentException) {
            // expected
        }
    }

    // ---------------------------------------------------- error vs N sweep

    @Test
    fun `FFT-vs-DFT error stays at machine precision as N grows`() {
        // The structural check from DEVELOPMENT.md. Error is normalised by the
        // spectrum magnitude, since |X| grows with N. It must sit near machine
        // epsilon at every N -- a flat macroscopic value would mean the two
        // implementations disagree systematically rather than by rounding.
        val sizes = intArrayOf(8, 16, 32, 64, 128, 256, 512, 1024)
        for (n in sizes) {
            val x = testSignal(n, seed = n * 3)
            val fast = Fft.forward(x)
            val slow = Dft.forward(x)
            val scale = slow.maxOf { it.abs() }.coerceAtLeast(1.0)
            val relErr = maxDiff(fast, slow) / scale
            println("N=%5d  relative FFT-vs-DFT error = %.3e".format(n, relErr))
            assertTrue("N=$n relative error $relErr is not machine precision", relErr < 1e-13)
        }
    }

    @Test
    fun `Parseval holds for the FFT`() {
        val n = 256
        val x = testSignal(n, seed = 4242)
        val bigX = Fft.forward(x)
        val timeEnergy = x.sumOf { it.abs() * it.abs() }
        val freqEnergy = bigX.sumOf { it.abs() * it.abs() } / n
        assertEquals(timeEnergy, freqEnergy, timeEnergy * 1e-12)
    }
}
