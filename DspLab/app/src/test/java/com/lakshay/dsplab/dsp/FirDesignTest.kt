package com.lakshay.dsplab.dsp

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * FIR filter design by windowed sinc and by frequency sampling.
 *
 * THE CONVENTION, verified against MATLAB R2025a before these tests were
 * written (see CONCEPTS.md): cutoffs are normalised to NYQUIST, so 1.0 means
 * fs/2, not fs. A cutoff of 1 kHz at fs = 8 kHz is 0.25, not 0.125. The API
 * names the parameter accordingly so the convention cannot be assumed.
 */
class FirDesignTest {

    private val tol = 1e-12

    /** |H(e^{jw})| for a real FIR, evaluated directly from the definition. */
    private fun magnitudeAt(b: DoubleArray, omega: Double): Double {
        var re = 0.0
        var im = 0.0
        for (n in b.indices) {
            re += b[n] * cos(-omega * n)
            im += b[n] * sin(-omega * n)
        }
        return Complex(re, im).abs()
    }

    // ------------------------------------------------------------- structure

    @Test
    fun `order N produces N plus 1 taps`() {
        for (order in intArrayOf(2, 10, 21, 40)) {
            assertEquals(
                order + 1,
                FirDesign.lowpass(order, 0.3, WindowType.HAMMING).size
            )
        }
    }

    @Test
    fun `coefficients are symmetric, which is what gives linear phase`() {
        val cases = listOf(
            FirDesign.lowpass(20, 0.3, WindowType.HAMMING),
            FirDesign.highpass(20, 0.4, WindowType.HAMMING),
            FirDesign.bandpass(30, 0.3, 0.6, WindowType.HAMMING),
            FirDesign.bandstop(30, 0.3, 0.6, WindowType.HAMMING)
        )
        for (b in cases) {
            for (i in b.indices) {
                assertEquals("b[$i] vs b[${b.size - 1 - i}]", b[i], b[b.size - 1 - i], tol)
            }
        }
    }

    @Test
    fun `phase really is linear, with group delay of half the order`() {
        // Symmetry implies linear phase; this checks the consequence directly.
        // For a symmetric filter, H(w) = A(w)*e^{-j*w*M} with A(w) real, so the
        // phase advances by exactly -w*M. Checked where |H| is large enough for
        // the phase to be meaningful.
        val order = 20
        val m = order / 2.0
        val b = FirDesign.lowpass(order, 0.4, WindowType.HAMMING)

        for (i in 1..20) {
            val w = i * 0.05
            var re = 0.0
            var im = 0.0
            for (n in b.indices) {
                re += b[n] * cos(-w * n)
                im += b[n] * sin(-w * n)
            }
            val mag = Complex(re, im).abs()
            if (mag < 1e-3) continue // phase is meaningless in the stopband

            // Undo the expected linear phase; what remains must be real.
            val rotated = Complex(re, im) * Complex.expJ(w * m)
            assertTrue(
                "at w=$w the residual imaginary part ${rotated.im} is not ~0 " +
                    "-- phase is not linear with group delay $m",
                abs(rotated.im) < 1e-9 * (1.0 + mag)
            )
        }
    }

    // ------------------------------------------------------ the cutoff trap

    @Test
    fun `cutoff is normalised to Nyquist, not to the sample rate`() {
        // The fir1 trap, asserted rather than assumed. At the cutoff the
        // magnitude is about 0.5 (the -6 dB point). If the convention were
        // fs-normalised, the half-gain point would sit at twice the frequency.
        val wn = 0.3
        val b = FirDesign.lowpass(40, wn, WindowType.HAMMING)

        val atCutoff = magnitudeAt(b, wn * PI)      // Nyquist convention
        val atDouble = magnitudeAt(b, wn * 2 * PI)  // fs convention

        println("|H| at Wn*pi = %.4f   at Wn*2pi = %.4f".format(atCutoff, atDouble))
        assertEquals("half-gain should be at Wn*pi", 0.5, atCutoff, 0.05)
        assertTrue("Wn*2pi should be deep in the stopband, was $atDouble", atDouble < 0.05)
    }

    @Test
    fun `the Hz convenience form converts to the Nyquist convention correctly`() {
        // 1 kHz at fs = 8 kHz is 0.25 normalised to Nyquist (fs/2 = 4 kHz).
        val viaHz = FirDesign.lowpassHz(40, cutoffHz = 1000.0, sampleRateHz = 8000.0, window = WindowType.HAMMING)
        val viaNorm = FirDesign.lowpass(40, 0.25, WindowType.HAMMING)
        assertArrayEquals(viaNorm, viaHz, tol)
    }

    // -------------------------------------------------------------- scaling

    @Test
    fun `scaled lowpass has exactly unit DC gain`() {
        for (order in intArrayOf(10, 20, 41)) {
            val b = FirDesign.lowpass(order, 0.3, WindowType.HAMMING)
            assertEquals("order $order: sum of taps is the DC gain", 1.0, b.sum(), 1e-12)
        }
    }

    @Test
    fun `scaled highpass has exactly unit gain at Nyquist`() {
        // Gain at Nyquist is sum(b[n]*(-1)^n), since e^{-j*pi*n} = (-1)^n.
        for (order in intArrayOf(20, 40)) {
            val b = FirDesign.highpass(order, 0.4, WindowType.HAMMING)
            val nyquistGain = b.mapIndexed { n, v -> if (n % 2 == 0) v else -v }.sum()
            assertEquals("order $order", 1.0, nyquistGain, 1e-12)
        }
    }

    @Test
    fun `scaled bandstop has unit DC gain and scaled bandpass peaks at band centre`() {
        val bs = FirDesign.bandstop(30, 0.3, 0.6, WindowType.HAMMING)
        assertEquals("bandstop DC gain", 1.0, bs.sum(), 1e-12)

        val bp = FirDesign.bandpass(30, 0.3, 0.6, WindowType.HAMMING)
        val centre = (0.3 + 0.6) / 2.0
        assertEquals("bandpass gain at band centre", 1.0, magnitudeAt(bp, centre * PI), 1e-9)
    }

    @Test
    fun `unscaled design is not normalised`() {
        // Guards against the scale flag being ignored -- if both branches were
        // identical, every scaling test above would be vacuous.
        val scaled = FirDesign.lowpass(20, 0.3, WindowType.HAMMING, scaleToUnitGain = true)
        val raw = FirDesign.lowpass(20, 0.3, WindowType.HAMMING, scaleToUnitGain = false)
        assertEquals(1.0, scaled.sum(), 1e-12)
        assertTrue("unscaled sum ${raw.sum()} should differ from 1", abs(raw.sum() - 1.0) > 1e-6)
    }

    // ------------------------------------------------ Type II impossibility

    @Test
    fun `even-length symmetric filters are forced to zero at Nyquist`() {
        // The structural reason odd-order highpass cannot exist. For even
        // length with b[n] == b[L-1-n], the Nyquist gain sum b[n]*(-1)^n
        // cancels in pairs and is identically zero.
        val b = FirDesign.lowpass(21, 0.5, WindowType.HAMMING) // order 21 -> 22 taps
        assertEquals(22, b.size)
        val nyquistGain = b.mapIndexed { n, v -> if (n % 2 == 0) v else -v }.sum()
        assertEquals(
            "an even-length symmetric FIR must have zero gain at Nyquist",
            0.0, nyquistGain, 1e-12
        )
    }

    @Test
    fun `odd order highpass is rejected with an explanatory error`() {
        // MATLAB silently increments the order here. We refuse instead: quietly
        // changing the requested filter length is worse than saying why it is
        // impossible. Documented in CONCEPTS.md as a deliberate divergence.
        try {
            FirDesign.highpass(21, 0.4, WindowType.HAMMING)
            fail("odd-order highpass should have been rejected")
        } catch (e: IllegalArgumentException) {
            assertTrue(
                "the message should explain the Nyquist zero, was: ${e.message}",
                e.message!!.contains("Nyquist")
            )
        }
        // Bandstop has the same constraint -- it also passes Nyquist.
        try {
            FirDesign.bandstop(21, 0.3, 0.6, WindowType.HAMMING)
            fail("odd-order bandstop should have been rejected")
        } catch (e: IllegalArgumentException) {
            // expected
        }
    }

    // ----------------------------------------------------------- validation

    @Test
    fun `invalid cutoffs are rejected`() {
        for (bad in doubleArrayOf(0.0, -0.1, 1.0, 1.5)) {
            try {
                FirDesign.lowpass(20, bad, WindowType.HAMMING)
                fail("cutoff $bad should have been rejected")
            } catch (e: IllegalArgumentException) {
                // expected
            }
        }
        try {
            FirDesign.bandpass(20, 0.6, 0.3, WindowType.HAMMING) // reversed
            fail("reversed band edges should have been rejected")
        } catch (e: IllegalArgumentException) {
            // expected
        }
    }

    @Test
    fun `negative order is rejected`() {
        try {
            FirDesign.lowpass(0, 0.3, WindowType.HAMMING)
            fail("order 0 should have been rejected")
        } catch (e: IllegalArgumentException) {
            // expected
        }
    }

    // -------------------------------------------------- frequency sampling

    @Test
    fun `frequency sampling interpolates the specification exactly at the sample points`() {
        // The defining property of the method: whatever the response does
        // between samples, at the N sample frequencies it must equal the
        // specification exactly. That makes it a genuine falsification target
        // rather than an eyeball comparison.
        val n = 32
        val desired = DoubleArray(n) { k ->
            val freq = if (k <= n / 2) k.toDouble() / n else (n - k).toDouble() / n
            if (freq <= 0.15) 1.0 else 0.0
        }
        val b = FirDesign.frequencySampling(desired)
        assertEquals(n, b.size)

        for (k in 0 until n) {
            val w = 2.0 * PI * k / n
            assertEquals(
                "at sample point k=$k the response must equal the specification",
                desired[k], magnitudeAt(b, w), 1e-9
            )
        }
    }

    @Test
    fun `frequency sampling yields real symmetric coefficients`() {
        val n = 32
        val desired = DoubleArray(n) { k ->
            val freq = if (k <= n / 2) k.toDouble() / n else (n - k).toDouble() / n
            if (freq <= 0.25) 1.0 else 0.0
        }
        val b = FirDesign.frequencySampling(desired)
        for (i in b.indices) {
            assertEquals("b[$i] vs b[${b.size - 1 - i}]", b[i], b[b.size - 1 - i], 1e-9)
        }
    }

    @Test
    fun `frequency sampling rejects a non-symmetric magnitude specification`() {
        // A real filter needs |H[k]| == |H[N-k]|. Without that the inverse
        // transform is complex and the result is not a real filter.
        val desired = DoubleArray(16) { it.toDouble() } // deliberately asymmetric
        try {
            FirDesign.frequencySampling(desired)
            fail("asymmetric specification should have been rejected")
        } catch (e: IllegalArgumentException) {
            assertTrue(
                "message should mention symmetry, was: ${e.message}",
                e.message!!.contains("symmetric", ignoreCase = true)
            )
        }
    }
}
