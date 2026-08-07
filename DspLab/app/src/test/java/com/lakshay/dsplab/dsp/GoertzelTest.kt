package com.lakshay.dsplab.dsp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Goertzel single-bin detection.
 *
 * The defining property: for an integer bin k, Goertzel must return exactly
 * what the full DFT returns at that bin -- it is the same number computed a
 * cheaper way, not an approximation. Dft is already MATLAB-verified, so it
 * serves as the reference here.
 *
 * Derivation note (the trap): running the recursion for only N samples leaves
 * the result short by a factor e^{+j2*pi*k/N}. Hand-checked with x=[0,1,0,0],
 * k=1, N=4, where the true answer is -j but the N-iteration form yields -1.
 * The fix is one extra update with zero input, evaluating at n=N.
 */
class GoertzelTest {

    private val tol = 1e-10

    private fun assertComplexEquals(expected: Complex, actual: Complex, t: Double, msg: String) {
        assertEquals("$msg (real)", expected.re, actual.re, t)
        assertEquals("$msg (imag)", expected.im, actual.im, t)
    }

    // ------------------------------------------------- hand-computable cases

    @Test
    fun `impulse at n=0 gives one at every bin`() {
        val x = doubleArrayOf(1.0, 0.0, 0.0, 0.0)
        for (k in 0 until 4) {
            assertComplexEquals(Complex(1.0, 0.0), Goertzel.singleBin(x, k), tol, "X[$k]")
        }
    }

    @Test
    fun `impulse at n=1 fixes the exponent sign`() {
        // The case that exposed the missing extra iteration during derivation.
        // x=[0,1,0,0] -> X[k] = e^{-j2*pi*k/4} = [1, -j, -1, +j].
        val x = doubleArrayOf(0.0, 1.0, 0.0, 0.0)
        assertComplexEquals(Complex(1.0, 0.0), Goertzel.singleBin(x, 0), tol, "X[0]")
        assertComplexEquals(Complex(0.0, -1.0), Goertzel.singleBin(x, 1), tol, "X[1]")
        assertComplexEquals(Complex(-1.0, 0.0), Goertzel.singleBin(x, 2), tol, "X[2]")
        assertComplexEquals(Complex(0.0, 1.0), Goertzel.singleBin(x, 3), tol, "X[3]")
    }

    @Test
    fun `constant signal gives N at bin zero and nothing elsewhere`() {
        val x = DoubleArray(8) { 1.0 }
        assertComplexEquals(Complex(8.0, 0.0), Goertzel.singleBin(x, 0), tol, "X[0]")
        for (k in 1 until 8) {
            assertTrue("X[$k] should vanish", Goertzel.singleBin(x, k).abs() < tol)
        }
    }

    // ------------------------------------------------------- the cross-check

    @Test
    fun `Goertzel equals the DFT at every bin`() {
        // The load-bearing test. Goertzel is not an approximation of the DFT --
        // it is the same value, so this must hold at every k, for every N.
        val rnd = java.util.Random(2024)
        for (n in intArrayOf(1, 2, 5, 8, 16, 37, 64)) {
            val x = DoubleArray(n) { rnd.nextDouble() * 2 - 1 }
            val reference = Dft.forward(x)
            var worst = 0.0
            for (k in 0 until n) {
                val d = (Goertzel.singleBin(x, k) - reference[k]).abs()
                if (d > worst) worst = d
            }
            println("N=%3d  worst Goertzel-vs-DFT error over all bins = %.3e".format(n, worst))
            assertTrue("N=$n: worst error $worst", worst < 1e-10)
        }
    }

    @Test
    fun `Goertzel matches the DFT on a realistic tone`() {
        val n = 128
        val fs = 8000.0
        val x = DoubleArray(n) { cos(2 * PI * 1000.0 * it / fs) + 0.4 * sin(2 * PI * 2500.0 * it / fs) }
        val reference = Dft.forward(x)
        for (k in 0 until n) {
            assertTrue(
                "bin $k",
                (Goertzel.singleBin(x, k) - reference[k]).abs() < 1e-10
            )
        }
    }

    // -------------------------------------------------------------- power form

    @Test
    fun `magnitudeSquared agrees with the complex result`() {
        // The power form skips the final complex combination, so it is a
        // genuinely different arithmetic path to the same quantity.
        val rnd = java.util.Random(77)
        for (n in intArrayOf(4, 16, 64)) {
            val x = DoubleArray(n) { rnd.nextDouble() * 2 - 1 }
            for (k in 0 until n) {
                val viaComplex = Goertzel.singleBin(x, k).let { it.abs() * it.abs() }
                val direct = Goertzel.magnitudeSquared(x, k)
                assertEquals("N=$n k=$k", viaComplex, direct, 1e-9 * (1.0 + viaComplex))
            }
        }
    }

    // ------------------------------------------------- arbitrary frequencies

    @Test
    fun `frequency form agrees with the bin form when the frequency lands on a bin`() {
        val n = 64
        val fs = 8000.0
        for (k in intArrayOf(0, 1, 7, 16, 31)) {
            val f = k * fs / n // exactly on bin k
            val x = DoubleArray(n) { cos(2 * PI * 300.0 * it / fs) + 0.5 * cos(2 * PI * f * it / fs) }
            val viaBin = Goertzel.singleBin(x, k)
            val viaFreq = Goertzel.singleBinAtFrequency(x, f, fs)
            assertComplexEquals(viaBin, viaFreq, 1e-9, "k=$k")
        }
    }

    @Test
    fun `off-bin frequency is supported`() {
        // Goertzel generalises to non-integer k, which the DFT bin grid cannot
        // express. Checked against the direct sum at that exact frequency.
        val n = 64
        val fs = 8000.0
        val f = 1234.5
        val x = DoubleArray(n) { cos(2 * PI * f * it / fs) }

        var re = 0.0
        var im = 0.0
        for (i in 0 until n) {
            val ang = -2.0 * PI * f * i / fs
            re += x[i] * cos(ang)
            im += x[i] * sin(ang)
        }
        assertComplexEquals(Complex(re, im), Goertzel.singleBinAtFrequency(x, f, fs), 1e-9, "off-bin")
    }

    // ------------------------------------------------------------------ DTMF

    @Test
    fun `DTMF digit 1 is detected at 697 and 1209 Hz and nowhere else`() {
        // The reason Goertzel exists in practice: eight known frequencies, so
        // eight O(N) evaluations beat a full FFT.
        val fs = 8000.0
        val n = 205 // the classic DTMF block length at 8 kHz
        val rowFreqs = doubleArrayOf(697.0, 770.0, 852.0, 941.0)
        val colFreqs = doubleArrayOf(1209.0, 1336.0, 1477.0, 1633.0)

        // digit '1' = row 697 + column 1209
        val x = DoubleArray(n) { cos(2 * PI * 697.0 * it / fs) + cos(2 * PI * 1209.0 * it / fs) }

        val rowPower = rowFreqs.map { Goertzel.singleBinAtFrequency(x, it, fs).abs() }
        val colPower = colFreqs.map { Goertzel.singleBinAtFrequency(x, it, fs).abs() }

        println("DTMF row responses: " + rowPower.joinToString { "%.1f".format(it) })
        println("DTMF col responses: " + colPower.joinToString { "%.1f".format(it) })

        val bestRow = rowPower.indices.maxByOrNull { rowPower[it] }!!
        val bestCol = colPower.indices.maxByOrNull { colPower[it] }!!
        assertEquals("row should be 697 Hz", 0, bestRow)
        assertEquals("column should be 1209 Hz", 0, bestCol)

        // The detected tone must dominate, not merely lead.
        val runnerUpRow = rowPower.filterIndexed { i, _ -> i != bestRow }.max()
        val runnerUpCol = colPower.filterIndexed { i, _ -> i != bestCol }.max()
        assertTrue("697 Hz should dominate (got ${rowPower[0]} vs $runnerUpRow)",
            rowPower[bestRow] > 10 * runnerUpRow)
        assertTrue("1209 Hz should dominate (got ${colPower[0]} vs $runnerUpCol)",
            colPower[bestCol] > 10 * runnerUpCol)
    }

    // ------------------------------------------------------------ validation

    @Test
    fun `out of range bin is rejected`() {
        val x = DoubleArray(8)
        for (k in intArrayOf(-1, 8, 99)) {
            try {
                Goertzel.singleBin(x, k)
                fail("k=$k should have been rejected for N=8")
            } catch (e: IllegalArgumentException) {
                // expected
            }
        }
    }

    @Test
    fun `empty signal is rejected`() {
        try {
            Goertzel.singleBin(DoubleArray(0), 0)
            fail("empty signal should have been rejected")
        } catch (e: IllegalArgumentException) {
            // expected
        }
    }
}
