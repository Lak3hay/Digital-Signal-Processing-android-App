package com.lakshay.dsplab.dsp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs

/**
 * Cross-checks the Butterworth designs against MATLAB's `butter` and `impinvar`.
 *
 * Both b and a are compared. Checking only the denominator would leave the
 * gain normalisation free, and checking only the numerator would miss a wrong
 * pole placement.
 */
class IirDesignMatlabFixtureTest {

    private val tol = 1e-11

    private fun orderFrom(name: String) =
        Regex("ord-(\\d+)").find(name)!!.groupValues[1].toInt()

    private fun wnFrom(name: String) =
        Regex("wn-([0-9.]+)_").find(name)!!.groupValues[1].toDouble()

    private fun wcFrom(name: String) =
        Regex("wc-([0-9.]+)_").find(name)!!.groupValues[1].toDouble()

    private fun fsFrom(name: String) =
        Regex("fs-([0-9.]+)_").find(name)!!.groupValues[1].toDouble()

    private fun compare(name: String, actual: IirCoefficients) {
        val f = FilterFixture.load(name)
        assertEquals("$name: b length", f.b.size, actual.b.size)
        assertEquals("$name: a length", f.a.size, actual.a.size)

        val errB = f.b.indices.maxOf { abs(actual.b[it] - f.b[it]) }
        val errA = f.a.indices.maxOf { abs(actual.a[it] - f.a[it]) }
        println("%-52s  maxErr b=%.3e  a=%.3e".format(name.take(52), errB, errA))
        assertTrue("$name: numerator error $errB (${f.config.function_call})", errB < tol)
        assertTrue("$name: denominator error $errA (${f.config.function_call})", errA < tol)
    }

    @Test
    fun `iir fixtures are present`() {
        val names = FilterFixture.namesStartingWith("iir_")
        assertTrue("no iir_ fixtures; run matlab/gen_fixtures.m", names.isNotEmpty())
        println("${names.size} IIR fixtures")
    }

    @Test
    fun `bilinear lowpass matches MATLAB butter`() {
        val names = FilterFixture.namesStartingWith("iir_butter_lp_")
        assertTrue(names.isNotEmpty())
        for (name in names) {
            compare(name, IirDesign.butterworthLowpassBilinear(orderFrom(name), wnFrom(name)))
        }
    }

    @Test
    fun `bilinear highpass matches MATLAB butter`() {
        val names = FilterFixture.namesStartingWith("iir_butter_hp_")
        assertTrue(names.isNotEmpty())
        for (name in names) {
            compare(name, IirDesign.butterworthHighpassBilinear(orderFrom(name), wnFrom(name)))
        }
    }

    @Test
    fun `impulse invariance matches MATLAB impinvar`() {
        val names = FilterFixture.namesStartingWith("iir_impinvar_lp_")
        assertTrue(names.isNotEmpty())
        for (name in names) {
            compare(
                name,
                IirDesign.butterworthLowpassImpulseInvariant(
                    orderFrom(name), wcFrom(name), fsFrom(name)
                )
            )
        }
    }

    @Test
    fun `omitting the prewarp would fail against MATLAB`() {
        // Negative control on the prewarping, the headline trap of this kernel.
        // Rebuilds a design using the naive analog cutoff Wn*pi instead of
        // 2*tan(Wn*pi/2) and confirms it does NOT match MATLAB -- so the
        // passing test above genuinely establishes that prewarping is present.
        val name = FilterFixture.namesStartingWith("iir_butter_lp_ord-6_wn-0.5").firstOrNull()
            ?: error("expected the order-6 wn=0.5 fixture")
        val f = FilterFixture.load(name)

        val correct = IirDesign.butterworthLowpassBilinear(6, 0.5)
        val errCorrect = f.a.indices.maxOf { abs(correct.a[it] - f.a[it]) }

        // The un-prewarped equivalent: at Wn=0.5 the prewarped cutoff is
        // 2*tan(pi/4) = 2.0 while the naive one is pi/2 = 1.5708. Designing to
        // the naive value means asking for a different cutoff entirely.
        val naiveWn = 2.0 / PI * kotlin.math.atan(0.5 * PI / 2.0) // inverse-warp of the naive value
        val wrong = IirDesign.butterworthLowpassBilinear(6, naiveWn)
        val errWrong = f.a.indices.maxOf { abs(wrong.a[it] - f.a[it]) }

        println("prewarped err=%.3e   un-prewarped err=%.3e".format(errCorrect, errWrong))
        assertTrue(errCorrect < tol)
        assertTrue("without prewarping the design should NOT match MATLAB", errWrong > 1e-3)
    }

    @Test
    fun `impulse invariance and bilinear fixtures are genuinely different designs`() {
        // Both MATLAB-sourced, so this compares MATLAB against itself -- it
        // confirms the two fixture families really do encode different methods
        // rather than duplicating one.
        val bl = FilterFixture.load(
            FilterFixture.namesStartingWith("iir_butter_lp_ord-4_").first()
        )
        val ii = FilterFixture.load(
            FilterFixture.namesStartingWith("iir_impinvar_lp_ord-4_").first()
        )
        val diff = bl.a.indices.maxOf { abs(bl.a[it] - ii.a[it]) }
        assertTrue("the two fixture families are identical", diff > 1e-3)
    }
}
