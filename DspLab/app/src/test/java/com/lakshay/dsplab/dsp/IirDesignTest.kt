package com.lakshay.dsplab.dsp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Butterworth IIR design by bilinear transform and by impulse invariance.
 *
 * CONVENTIONS, measured against MATLAB R2025a before these tests were written:
 *  - `butter(n, Wn)` normalises Wn to NYQUIST, and Wn is the -3 dB point.
 *  - `butter` prewarps then applies the bilinear transform, with analog
 *    cutoff Wa = 2*fs*tan(pi*Wn/2).
 *  - Prototype poles lie ON the unit circle at angles pi*(2k+n-1)/(2n).
 *  - `impinvar` uses the T-SCALED convention, h[n] = T*ha(nT).
 */
class IirDesignTest {

    private val tol = 1e-12

    // ------------------------------------------------------ analog prototype

    @Test
    fun `Butterworth prototype poles lie on the unit circle in the left half plane`() {
        for (order in intArrayOf(1, 2, 3, 4, 5, 8)) {
            val poles = IirDesign.butterworthAnalogPoles(order)
            assertEquals("order $order pole count", order, poles.size)
            for (p in poles) {
                assertEquals("order $order: |p| must be 1", 1.0, p.abs(), 1e-12)
                assertTrue(
                    "order $order: pole $p is not in the left half plane -- the filter " +
                        "would be unstable", p.re < 0.0
                )
            }
        }
    }

    @Test
    fun `prototype pole angles match the closed form`() {
        // theta_k = pi*(2k + n - 1)/(2n), k = 1..n
        for (order in intArrayOf(2, 3, 4, 5)) {
            val poles = IirDesign.butterworthAnalogPoles(order)
            for (k in 1..order) {
                val theta = PI * (2 * k + order - 1) / (2.0 * order)
                val expected = Complex(cos(theta), kotlin.math.sin(theta))
                val match = poles.any { (it - expected).abs() < 1e-12 }
                assertTrue("order $order: no pole at angle for k=$k ($expected)", match)
            }
        }
    }

    @Test
    fun `prototype poles come in conjugate pairs, so coefficients are real`() {
        for (order in intArrayOf(2, 4, 5, 8)) {
            val poles = IirDesign.butterworthAnalogPoles(order)
            for (p in poles) {
                if (abs(p.im) < 1e-12) continue // a real pole is its own conjugate
                assertTrue(
                    "order $order: pole $p has no conjugate partner",
                    poles.any { (it - p.conjugate()).abs() < 1e-12 }
                )
            }
        }
    }

    // ---------------------------------------------------- bilinear transform

    @Test
    fun `bilinear lowpass has unit DC gain and minus 3 dB at the cutoff`() {
        // The -3 dB point landing exactly at Wn*pi is what proves the
        // prewarping is present and correct. Without it the cutoff would be
        // displaced, increasingly so as Wn approaches Nyquist.
        for (order in intArrayOf(2, 4, 6)) {
            for (wn in doubleArrayOf(0.1, 0.3, 0.7)) {
                val f = IirDesign.butterworthLowpassBilinear(order, wn)
                assertEquals(
                    "order $order wn $wn: DC gain",
                    1.0, f.responseAt(0.0).abs(), 1e-12
                )
                assertEquals(
                    "order $order wn $wn: -3 dB point should sit exactly at the cutoff",
                    1.0 / sqrt(2.0), f.responseAt(wn * PI).abs(), 1e-9
                )
            }
        }
    }

    @Test
    fun `without prewarping the cutoff would be displaced`() {
        // Negative control on the prewarping. The naive analog cutoff is
        // Wn*pi/T; the prewarped one is 2/T*tan(Wn*pi/2). They diverge as the
        // cutoff rises, which is exactly the warping the bilinear transform
        // introduces.
        for (wn in doubleArrayOf(0.1, 0.5, 0.8)) {
            val naive = wn * PI
            val prewarped = 2.0 * tan(wn * PI / 2.0)
            val ratio = prewarped / naive
            println("wn=%.1f  naive=%.4f  prewarped=%.4f  ratio=%.4f".format(wn, naive, prewarped, ratio))
            if (wn >= 0.5) {
                assertTrue(
                    "at wn=$wn prewarping should matter substantially, ratio was $ratio",
                    ratio > 1.15
                )
            }
        }
    }

    @Test
    fun `bilinear lowpass magnitude decreases monotonically`() {
        // Butterworth is maximally flat with a monotonic magnitude response --
        // no ripple in either band. A design error that produced ripple would
        // still pass a DC-gain and cutoff check.
        val f = IirDesign.butterworthLowpassBilinear(6, 0.3)
        var previous = f.responseAt(0.0).abs()
        for (i in 1..400) {
            val w = PI * i / 400.0
            val m = f.responseAt(w).abs()
            assertTrue(
                "magnitude rose at w=%.4f (%.6f -> %.6f)".format(w, previous, m),
                m <= previous + 1e-9
            )
            previous = m
        }
    }

    @Test
    fun `bilinear highpass blocks DC and passes Nyquist`() {
        for (order in intArrayOf(2, 4)) {
            val f = IirDesign.butterworthHighpassBilinear(order, 0.3)
            assertTrue("DC gain should vanish, was ${f.responseAt(0.0).abs()}",
                f.responseAt(0.0).abs() < 1e-12)
            assertEquals("Nyquist gain", 1.0, f.responseAt(PI).abs(), 1e-12)
            assertEquals("-3 dB at cutoff", 1.0 / sqrt(2.0), f.responseAt(0.3 * PI).abs(), 1e-9)
        }
    }

    @Test
    fun `designed filters are stable, with every pole inside the unit circle`() {
        for (order in intArrayOf(2, 4, 6, 8)) {
            for (wn in doubleArrayOf(0.1, 0.5, 0.9)) {
                val f = IirDesign.butterworthLowpassBilinear(order, wn)
                for (p in f.poles()) {
                    assertTrue(
                        "order $order wn $wn: pole $p has |p|=${p.abs()} >= 1, filter is unstable",
                        p.abs() < 1.0 - 1e-12
                    )
                }
            }
        }
    }

    // -------------------------------------------------- impulse invariance

    @Test
    fun `first order impulse invariance matches the closed form exactly`() {
        // H(s) = 1/(s+1) has ha(t) = e^{-t}. Under the T-scaled convention
        // (MATLAB's impinvar) the digital filter is
        //     H(z) = T / (1 - e^{-T} z^{-1})
        // so b = [T], a = [1, -e^{-T}] -- fully checkable by hand.
        val fs = 10.0
        val t = 1.0 / fs
        val f = IirDesign.butterworthLowpassImpulseInvariant(1, 1.0, fs)

        assertEquals("b0 should be T", t, f.b[0], 1e-12)
        assertEquals("a1 should be -e^{-T}", -exp(-t), f.a[1], 1e-12)

        // And the impulse response must be T*ha(nT) sample for sample.
        val h = f.impulseResponse(8)
        for (n in 0 until 8) {
            assertEquals("h[$n]", t * exp(-n * t), h[n], 1e-12)
        }
    }

    @Test
    fun `impulse invariance reproduces the scaled analog impulse response`() {
        // General case: h[n] must equal T * sum_i r_i e^{p_i n T}, evaluated
        // from the residues of the analog prototype.
        val fs = 8.0
        val t = 1.0 / fs
        for (order in intArrayOf(1, 2, 3, 4)) {
            val f = IirDesign.butterworthLowpassImpulseInvariant(order, 1.0, fs)
            val h = f.impulseResponse(12)

            val poles = IirDesign.butterworthAnalogPoles(order)
            val residues = IirDesign.residuesOfUnitNumerator(poles)

            for (n in 0 until 12) {
                var acc = Complex.ZERO
                for (i in poles.indices) {
                    acc += residues[i] * Complex.expJ(poles[i].im * n * t) *
                        exp(poles[i].re * n * t)
                }
                assertEquals(
                    "order $order h[$n]",
                    t * acc.re, h[n], 1e-10
                )
                assertTrue(
                    "order $order: analytic h[$n] should be real, imag=${acc.im}",
                    abs(acc.im) < 1e-9
                )
            }
        }
    }

    @Test
    fun `impulse invariance and bilinear give genuinely different filters`() {
        // Guards against the two paths accidentally sharing an implementation.
        // They are different methods and must not agree.
        val fs = 2.0
        val bilinear = IirDesign.butterworthLowpassBilinear(4, 0.3)
        val impinv = IirDesign.butterworthLowpassImpulseInvariant(4, 0.3 * PI * fs, fs)
        val diff = (0..20).maxOf {
            val w = PI * it / 20.0
            abs(bilinear.responseAt(w).abs() - impinv.responseAt(w).abs())
        }
        println("max |H| difference between bilinear and impulse invariance = %.4f".format(diff))
        assertTrue("the two methods produced the same response", diff > 1e-3)
    }

    // ----------------------------------------------------------- validation

    @Test
    fun `invalid parameters are rejected`() {
        try {
            IirDesign.butterworthLowpassBilinear(0, 0.3); fail("order 0")
        } catch (e: IllegalArgumentException) { }
        for (bad in doubleArrayOf(0.0, 1.0, -0.2, 1.5)) {
            try {
                IirDesign.butterworthLowpassBilinear(4, bad); fail("cutoff $bad")
            } catch (e: IllegalArgumentException) { }
        }
        try {
            IirDesign.butterworthLowpassImpulseInvariant(4, 1.0, 0.0); fail("fs 0")
        } catch (e: IllegalArgumentException) { }
    }
}
