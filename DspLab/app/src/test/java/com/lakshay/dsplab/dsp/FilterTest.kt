package com.lakshay.dsplab.dsp

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import kotlin.math.abs

/**
 * Filter structures: direct form I, direct form II, and cascaded biquads.
 *
 * The structures are mathematically identical and numerically different. That
 * makes their mutual agreement the strongest available check -- three
 * independently coded recurrences producing the same output is real evidence,
 * where any one of them agreeing with itself would be none.
 *
 * The other anchor is exact: pushing a unit impulse through an FIR filter must
 * return its coefficients, sample for sample, with no tolerance at all.
 */
class FilterTest {

    private val tol = 1e-12

    private fun randomSignal(n: Int, seed: Long = 7): DoubleArray {
        val rnd = java.util.Random(seed)
        return DoubleArray(n) { rnd.nextDouble() * 2 - 1 }
    }

    // ------------------------------------------------- the exact anchor case

    @Test
    fun `impulse through an FIR filter returns its coefficients exactly`() {
        val b = doubleArrayOf(0.5, -0.25, 0.125, 1.0, 0.0, -0.75)
        val x = SignalGen.impulse(20)
        val y = Filter.fir(b, x)

        for (i in b.indices) {
            assertEquals("y[$i] must equal b[$i] exactly", b[i], y[i], 0.0)
        }
        for (i in b.size until 20) {
            assertEquals("y[$i] must be exactly zero", 0.0, y[i], 0.0)
        }
    }

    @Test
    fun `impulse through a designed FIR filter returns the design`() {
        // Ties the filter to the designer: whatever FirDesign produced must
        // come back out unchanged.
        val b = FirDesign.lowpass(20, 0.3, WindowType.HAMMING)
        val y = Filter.fir(b, SignalGen.impulse(40))
        for (i in b.indices) assertEquals("tap $i", b[i], y[i], 0.0)
    }

    @Test
    fun `impulse through an IIR filter matches the recursion by hand`() {
        // b=[1,0.5], a=[1,-0.3]:  y[n] = x[n] + 0.5x[n-1] + 0.3y[n-1]
        //   y0 = 1
        //   y1 = 0.5 + 0.3*1   = 0.8
        //   y2 = 0.3*0.8       = 0.24
        //   y3 = 0.3*0.24      = 0.072
        //   y4 = 0.3*0.072     = 0.0216
        // These are also exactly what MATLAB's filter() returns.
        val y = Filter.directFormI(
            doubleArrayOf(1.0, 0.5), doubleArrayOf(1.0, -0.3), SignalGen.impulse(5)
        )
        assertArrayEquals(doubleArrayOf(1.0, 0.8, 0.24, 0.072, 0.0216), y, 1e-15)
    }

    // ------------------------------------------------------- cross-structure

    @Test
    fun `direct form I and II agree on FIR and IIR filters`() {
        val cases = listOf(
            doubleArrayOf(1.0, 0.5) to doubleArrayOf(1.0, -0.3),
            FirDesign.lowpass(20, 0.3, WindowType.HAMMING) to doubleArrayOf(1.0),
            IirDesign.butterworthLowpassBilinear(4, 0.3).let { it.b to it.a },
            IirDesign.butterworthHighpassBilinear(6, 0.4).let { it.b to it.a },
            IirDesign.butterworthLowpassBilinear(8, 0.7).let { it.b to it.a }
        )
        val x = randomSignal(500)
        for ((b, a) in cases) {
            val i = Filter.directFormI(b, a, x)
            val ii = Filter.directFormII(b, a, x)
            val worst = x.indices.maxOf { abs(i[it] - ii[it]) }
            assertTrue("DF-I vs DF-II differ by $worst", worst < 1e-10)
        }
    }

    @Test
    fun `cascaded biquads agree with the direct forms`() {
        // The real test of tf2sos: factoring into second-order sections and
        // running them in series must reproduce the monolithic filter.
        val x = randomSignal(400, seed = 99)
        for (order in intArrayOf(2, 3, 4, 6, 8)) {
            val zpk = IirDesign.butterworthLowpassBilinearZpk(order, 0.3)
            val coeffs = zpk.toCoefficients()
            val sections = Filter.toSecondOrderSections(zpk)

            val direct = Filter.directFormII(coeffs.b, coeffs.a, x)
            val cascaded = Filter.cascade(sections, x)
            val worst = x.indices.maxOf { abs(direct[it] - cascaded[it]) }
            println("order %d: %d sections, cascade vs direct maxErr = %.3e"
                .format(order, sections.size, worst))
            assertTrue("order $order: cascade differs by $worst", worst < 1e-9)
        }
    }

    @Test
    fun `section count is the ceiling of half the order`() {
        for (order in intArrayOf(1, 2, 3, 4, 5, 6, 8)) {
            val sections = Filter.toSecondOrderSections(
                IirDesign.butterworthLowpassBilinearZpk(order, 0.3)
            )
            assertEquals("order $order", (order + 1) / 2, sections.size)
        }
    }

    @Test
    fun `cascade preserves the overall gain`() {
        for (order in intArrayOf(2, 4, 6)) {
            val sections = Filter.toSecondOrderSections(
                IirDesign.butterworthLowpassBilinearZpk(order, 0.3)
            )
            // DC gain of the cascade is the product of the section DC gains.
            val dc = sections.fold(1.0) { acc, s ->
                acc * (s.b0 + s.b1 + s.b2) / (1.0 + s.a1 + s.a2)
            }
            assertEquals("order $order DC gain", 1.0, dc, 1e-9)
        }
    }

    // ------------------------------------------------------------ properties

    @Test
    fun `filtering is linear`() {
        val b = FirDesign.lowpass(10, 0.4, WindowType.HAMMING)
        val a = doubleArrayOf(1.0)
        val x1 = randomSignal(200, seed = 1)
        val x2 = randomSignal(200, seed = 2)
        val alpha = 2.5
        val beta = -1.5

        val combined = DoubleArray(200) { alpha * x1[it] + beta * x2[it] }
        val lhs = Filter.directFormI(b, a, combined)
        val y1 = Filter.directFormI(b, a, x1)
        val y2 = Filter.directFormI(b, a, x2)
        for (i in 0 until 200) {
            assertEquals("sample $i", alpha * y1[i] + beta * y2[i], lhs[i], 1e-10)
        }
    }

    @Test
    fun `filtering is time invariant`() {
        val b = FirDesign.lowpass(10, 0.4, WindowType.HAMMING)
        val a = doubleArrayOf(1.0)
        val x = randomSignal(200, seed = 5)
        val shift = 17

        val shifted = DoubleArray(200) { if (it < shift) 0.0 else x[it - shift] }
        val yShifted = Filter.directFormI(b, a, shifted)
        val y = Filter.directFormI(b, a, x)
        for (i in shift until 200) {
            assertEquals("sample $i", y[i - shift], yShifted[i], 1e-10)
        }
    }

    @Test
    fun `an FIR lowpass actually attenuates a high-frequency tone`() {
        // The point of the whole exercise, asserted rather than assumed.
        val fs = 8000.0
        val n = 1024
        val b = FirDesign.lowpassHz(64, cutoffHz = 1000.0, sampleRateHz = fs, window = WindowType.HAMMING)

        val low = SignalGen.sine(n, 300.0, fs)
        val high = SignalGen.sine(n, 3000.0, fs)

        fun rms(v: DoubleArray) = kotlin.math.sqrt(v.drop(128).sumOf { it * it } / (v.size - 128))
        val lowGain = rms(Filter.fir(b, low)) / rms(low)
        val highGain = rms(Filter.fir(b, high)) / rms(high)

        println("FIR lowpass gain: 300 Hz = %.4f, 3000 Hz = %.6f".format(lowGain, highGain))
        assertTrue("passband should be near unity, was $lowGain", abs(lowGain - 1.0) < 0.05)
        assertTrue("stopband should be heavily attenuated, was $highGain", highGain < 0.01)
    }

    // ----------------------------------------------------------- streaming

    @Test
    fun `streaming in chunks matches filtering the whole signal at once`() {
        // Phase 2 will feed audio in blocks, so state must carry across calls.
        val coeffs = IirDesign.butterworthLowpassBilinear(4, 0.25)
        val x = randomSignal(1000, seed = 31)

        val oneShot = Filter.directFormII(coeffs.b, coeffs.a, x)

        val stream = Filter.Streaming(coeffs.b, coeffs.a)
        val chunked = DoubleArray(1000)
        var pos = 0
        for (size in listOf(1, 7, 64, 128, 300, 500)) {
            if (pos >= 1000) break
            val take = minOf(size, 1000 - pos)
            val out = stream.process(x.copyOfRange(pos, pos + take))
            System.arraycopy(out, 0, chunked, pos, take)
            pos += take
        }
        for (i in 0 until pos) {
            assertEquals("sample $i", oneShot[i], chunked[i], 1e-12)
        }
    }

    @Test
    fun `resetting streaming state restores the initial condition`() {
        val coeffs = IirDesign.butterworthLowpassBilinear(4, 0.25)
        val x = randomSignal(100, seed = 8)
        val stream = Filter.Streaming(coeffs.b, coeffs.a)
        val first = stream.process(x)
        stream.reset()
        val second = stream.process(x)
        assertArrayEquals("after reset the output must repeat", first, second, 0.0)
    }

    // ----------------------------------------------------------- validation

    @Test
    fun `invalid filter arguments are rejected`() {
        try { Filter.directFormI(doubleArrayOf(), doubleArrayOf(1.0), DoubleArray(4)); fail("empty b") }
        catch (e: IllegalArgumentException) {}
        try { Filter.directFormI(doubleArrayOf(1.0), doubleArrayOf(0.0), DoubleArray(4)); fail("a0=0") }
        catch (e: IllegalArgumentException) {}
        try { Filter.directFormII(doubleArrayOf(1.0), doubleArrayOf(), DoubleArray(4)); fail("empty a") }
        catch (e: IllegalArgumentException) {}
    }
}
