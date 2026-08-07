package com.lakshay.dsplab.dsp

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.PI

/**
 * Window functions, and the symmetric-vs-periodic convention.
 *
 * The expected values below were derived on paper and then confirmed against
 * MATLAB R2025a before being written here (see CONCEPTS.md). They are the
 * hand-computable cases: for N=5 the cosine argument is a multiple of pi/2, so
 * every coefficient is exact and checkable without a calculator.
 *
 * The convention trap: symmetric divides by N-1, periodic divides by N. The
 * difference is small and easy to rationalise as rounding, which is exactly
 * what makes it dangerous. Windows.kt therefore takes the symmetry as a
 * REQUIRED argument with no default -- the caller must state the convention.
 */
class WindowsTest {

    private val tol = 1e-12

    // -------------------------------------------------- hand-computable cases

    @Test
    fun `rectangular window is all ones`() {
        for (n in intArrayOf(1, 2, 5, 64)) {
            val w = Windows.rectangular(n)
            assertEquals(n, w.size)
            w.forEachIndexed { i, v -> assertEquals("w[$i]", 1.0, v, 0.0) }
        }
    }

    @Test
    fun `symmetric Hann at N=5 is 0, half, 1, half, 0`() {
        // w[n] = 0.5 - 0.5*cos(2*pi*n/4) = 0.5 - 0.5*cos(pi*n/2)
        //   n=0: 0.5-0.5(1)  = 0
        //   n=1: 0.5-0.5(0)  = 0.5
        //   n=2: 0.5-0.5(-1) = 1
        val expected = doubleArrayOf(0.0, 0.5, 1.0, 0.5, 0.0)
        assertArrayEquals(expected, Windows.hann(5, WindowSymmetry.SYMMETRIC), tol)
    }

    @Test
    fun `symmetric Hamming at N=5 is 0_08, 0_54, 1, 0_54, 0_08`() {
        // w[n] = 0.54 - 0.46*cos(pi*n/2); endpoints 0.54-0.46 = 0.08, centre 1.0.
        // The non-zero endpoint is Hamming's defining difference from Hann.
        val expected = doubleArrayOf(0.08, 0.54, 1.0, 0.54, 0.08)
        assertArrayEquals(expected, Windows.hamming(5, WindowSymmetry.SYMMETRIC), tol)
    }

    @Test
    fun `symmetric Blackman at N=5 is 0, 0_34, 1, 0_34, 0`() {
        // w[n] = 0.42 - 0.5*cos(pi*n/2) + 0.08*cos(pi*n)
        //   n=0: 0.42-0.5+0.08 = 0
        //   n=1: 0.42-0-0.08   = 0.34
        //   n=2: 0.42+0.5+0.08 = 1
        val expected = doubleArrayOf(0.0, 0.34, 1.0, 0.34, 0.0)
        assertArrayEquals(expected, Windows.blackman(5, WindowSymmetry.SYMMETRIC), tol)
    }

    // ------------------------------------------------------------ edge cases

    @Test
    fun `N=1 gives unity for every window`() {
        // The symmetric formula divides by N-1, which is 0 here. MATLAB returns
        // 1; matching that avoids a NaN leaking into a spectrum.
        for (sym in WindowSymmetry.entries) {
            assertArrayEquals(doubleArrayOf(1.0), Windows.hann(1, sym), 0.0)
            assertArrayEquals(doubleArrayOf(1.0), Windows.hamming(1, sym), 0.0)
            assertArrayEquals(doubleArrayOf(1.0), Windows.blackman(1, sym), 0.0)
        }
    }

    @Test
    fun `N=2 symmetric matches MATLAB`() {
        assertArrayEquals(doubleArrayOf(0.0, 0.0), Windows.hann(2, WindowSymmetry.SYMMETRIC), tol)
        assertArrayEquals(doubleArrayOf(0.08, 0.08), Windows.hamming(2, WindowSymmetry.SYMMETRIC), tol)
        assertArrayEquals(doubleArrayOf(0.0, 0.0), Windows.blackman(2, WindowSymmetry.SYMMETRIC), tol)
    }

    @Test
    fun `non-positive length is rejected`() {
        for (n in intArrayOf(0, -1, -8)) {
            try {
                Windows.hann(n, WindowSymmetry.SYMMETRIC)
                fail("N=$n should have been rejected")
            } catch (e: IllegalArgumentException) {
                // expected
            }
        }
    }

    // ------------------------------------------------------ structural checks

    @Test
    fun `symmetric windows are actually symmetric`() {
        for (n in intArrayOf(2, 5, 8, 33, 64)) {
            for (type in WindowType.entries) {
                val w = Windows.window(type, n, WindowSymmetry.SYMMETRIC)
                for (i in 0 until n) {
                    assertEquals(
                        "$type N=$n: w[$i] vs w[${n - 1 - i}]",
                        w[i], w[n - 1 - i], tol
                    )
                }
            }
        }
    }

    @Test
    fun `periodic of N equals the first N of symmetric of N plus 1`() {
        // MATLAB's documented relationship, verified to be exact (difference
        // 0.00e+00) before this test was written. It is an independent check on
        // the divisor: the periodic form uses N where the symmetric uses N-1,
        // so symmetric(N+1) divides by N too and the two must coincide.
        for (n in intArrayOf(2, 4, 5, 8, 16, 33)) {
            for (type in WindowType.entries) {
                val periodic = Windows.window(type, n, WindowSymmetry.PERIODIC)
                val symmetricLonger = Windows.window(type, n + 1, WindowSymmetry.SYMMETRIC)
                for (i in 0 until n) {
                    assertEquals(
                        "$type N=$n index $i: periodic vs symmetric(N+1)",
                        symmetricLonger[i], periodic[i], tol
                    )
                }
            }
        }
    }

    @Test
    fun `periodic and symmetric genuinely differ`() {
        // Guards against both branches accidentally computing the same thing --
        // which would make every convention test above vacuous.
        for (n in intArrayOf(5, 8, 16, 64)) {
            for (type in WindowType.entries) {
                if (type == WindowType.RECTANGULAR) continue // legitimately identical
                val s = Windows.window(type, n, WindowSymmetry.SYMMETRIC)
                val p = Windows.window(type, n, WindowSymmetry.PERIODIC)
                val maxDiff = (0 until n).maxOf { abs(s[it] - p[it]) }
                assertTrue(
                    "$type N=$n: symmetric and periodic are identical (maxDiff=$maxDiff) " +
                        "-- the convention branch is not doing anything",
                    maxDiff > 1e-6
                )
            }
        }
    }

    @Test
    fun `Blackman uses the 0_42 0_5 0_08 coefficients, not the exact form`() {
        // MATLAB's blackman() uses the rounded coefficients. The "exact"
        // Blackman (7938/18608, 9240/18608, 1430/18608) differs by ~9.7e-3 --
        // far too large to pass as rounding, so this pins the choice down.
        val n = 9
        val w = Windows.blackman(n, WindowSymmetry.SYMMETRIC)

        val approx = DoubleArray(n) {
            0.42 - 0.5 * cos(2 * PI * it / (n - 1)) + 0.08 * cos(4 * PI * it / (n - 1))
        }
        val exact = DoubleArray(n) {
            7938.0 / 18608 - 9240.0 / 18608 * cos(2 * PI * it / (n - 1)) +
                1430.0 / 18608 * cos(4 * PI * it / (n - 1))
        }

        assertArrayEquals("should match the 0.42/0.5/0.08 form", approx, w, tol)
        val diffFromExact = (0 until n).maxOf { abs(w[it] - exact[it]) }
        assertTrue(
            "the two Blackman definitions should differ measurably, got $diffFromExact",
            diffFromExact > 1e-3
        )
    }

    // ------------------------------------------------------------- behaviour

    @Test
    fun `applying a window multiplies element by element`() {
        val x = doubleArrayOf(2.0, 4.0, 6.0, 8.0, 10.0)
        val w = Windows.hann(5, WindowSymmetry.SYMMETRIC) // [0, .5, 1, .5, 0]
        assertArrayEquals(
            doubleArrayOf(0.0, 2.0, 6.0, 4.0, 0.0),
            Windows.apply(x, w),
            tol
        )
    }

    @Test
    fun `applying a mismatched window length is rejected`() {
        try {
            Windows.apply(DoubleArray(8), Windows.hann(16, WindowSymmetry.SYMMETRIC))
            fail("length mismatch should have been rejected")
        } catch (e: IllegalArgumentException) {
            // expected
        }
    }

    @Test
    fun `windowing reduces spectral leakage for an off-bin tone`() {
        // The reason windows exist, stated as a test. A tone at a non-integer
        // bin leaks across the whole spectrum under a rectangular window;
        // Hann's far sidelobes are dramatically lower. Measured far from the
        // peak so this is about sidelobe decay, not main-lobe width.
        val n = 256
        val k = 40.5 // deliberately between bins
        val x = DoubleArray(n) { cos(2 * PI * k * it / n) }

        val rect = Fft.forward(Windows.apply(x, Windows.rectangular(n))).magnitudes()
        val hann = Fft.forward(Windows.apply(x, Windows.hann(n, WindowSymmetry.SYMMETRIC))).magnitudes()

        // Compare energy in bins well away from the tone (and its mirror).
        fun farEnergy(m: DoubleArray) = (0 until n / 2)
            .filter { abs(it - k) > 10 }
            .sumOf { m[it] * m[it] }

        val rectFar = farEnergy(rect)
        val hannFar = farEnergy(hann)
        println("far-sidelobe energy: rectangular=%.4e  hann=%.4e  ratio=%.1fx".format(
            rectFar, hannFar, rectFar / hannFar))

        assertTrue(
            "Hann should suppress far sidelobes well below rectangular " +
                "(rect=$rectFar, hann=$hannFar)",
            hannFar < rectFar / 100.0
        )
    }
}
