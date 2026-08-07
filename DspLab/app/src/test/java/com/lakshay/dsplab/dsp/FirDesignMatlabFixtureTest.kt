package com.lakshay.dsplab.dsp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * Cross-checks FIR designs against MATLAB's `fir1`.
 *
 * Both the scaled and 'noscale' variants are checked. Matching only the
 * unscaled form would leave the design free to be wrong by a constant factor,
 * and matching only the scaled form would hide an error in the raw
 * windowed-sinc that normalisation happens to divide out.
 */
class FirDesignMatlabFixtureTest {

    private val tol = 1e-12

    private fun windowFrom(name: String): WindowType = when {
        name.contains("win-hamming") -> WindowType.HAMMING
        name.contains("win-hann") -> WindowType.HANN
        name.contains("win-blackman") -> WindowType.BLACKMAN
        name.contains("win-rectangular") -> WindowType.RECTANGULAR
        else -> error("cannot infer window from $name")
    }

    private fun orderFrom(name: String) =
        Regex("ord-(\\d+)").find(name)!!.groupValues[1].toInt()

    private fun cutoffsFrom(name: String): DoubleArray {
        val two = Regex("wn-([0-9.]+)-([0-9.]+)_").find(name)
        if (two != null) {
            return doubleArrayOf(two.groupValues[1].toDouble(), two.groupValues[2].toDouble())
        }
        val one = Regex("wn-([0-9.]+)_").find(name)!!
        return doubleArrayOf(one.groupValues[1].toDouble())
    }

    private fun design(name: String): DoubleArray {
        val order = orderFrom(name)
        val wn = cutoffsFrom(name)
        val win = windowFrom(name)
        val scale = name.contains("_scaled_")
        return when {
            name.contains("fir_lowpass_") -> FirDesign.lowpass(order, wn[0], win, scale)
            name.contains("fir_highpass_") -> FirDesign.highpass(order, wn[0], win, scale)
            name.contains("fir_bandpass_") -> FirDesign.bandpass(order, wn[0], wn[1], win, scale)
            name.contains("fir_bandstop_") -> FirDesign.bandstop(order, wn[0], wn[1], win, scale)
            else -> error("cannot infer filter type from $name")
        }
    }

    @Test
    fun `fir fixtures cover both scaled and unscaled variants`() {
        val names = VectorFixture.namesStartingWith("fir_")
        assertTrue("no fir_ fixtures; run matlab/gen_fixtures.m", names.isNotEmpty())
        val scaled = names.count { it.contains("_scaled_") }
        val noscale = names.count { it.contains("_noscale_") }
        println("fir fixtures: $scaled scaled, $noscale noscale")
        assertTrue(scaled > 0 && noscale > 0)
        assertEquals("variants should be emitted in matched pairs", scaled, noscale)
    }

    @Test
    fun `every FIR design matches MATLAB fir1`() {
        val names = VectorFixture.namesStartingWith("fir_")
        assertTrue(names.isNotEmpty())

        for (name in names) {
            val f = VectorFixture.load(name)
            val actual = design(name)

            assertEquals("$name: tap count", f.values.size, actual.size)
            val maxErr = f.values.indices.maxOf { abs(actual[it] - f.values[it]) }
            println("%-62s taps=%3d  maxErr=%.3e".format(name.take(62), f.values.size, maxErr))
            assertTrue(
                "$name: max error $maxErr (MATLAB call: ${f.config.function_call})",
                maxErr < tol
            )
        }
    }

    @Test
    fun `scaling actually changes the coefficients`() {
        // Pairs each scaled fixture with its noscale twin and requires them to
        // differ. Without this, matching both would be possible while ignoring
        // the scale flag entirely.
        var pairs = 0
        for (name in VectorFixture.namesStartingWith("fir_")) {
            if (!name.contains("_scaled_")) continue
            val twin = name.replace("_scaled_", "_noscale_")
            val a = VectorFixture.load(name).values
            val b = VectorFixture.load(twin).values
            val diff = a.indices.maxOf { abs(a[it] - b[it]) }
            assertTrue("$name and its noscale twin are identical", diff > 1e-9)
            pairs++
        }
        println("verified $pairs scaled/noscale pairs genuinely differ")
        assertTrue(pairs > 0)
    }

    @Test
    fun `the wrong window is measurably wrong, so window choice is pinned`() {
        // Negative control on the window argument.
        val name = VectorFixture.namesStartingWith("fir_lowpass_ord-20_wn-0.3_win-hamming_noscale")
            .firstOrNull() ?: error("expected hamming lowpass fixture")
        val f = VectorFixture.load(name)

        val right = FirDesign.lowpass(20, 0.3, WindowType.HAMMING, scaleToUnitGain = false)
        val wrong = FirDesign.lowpass(20, 0.3, WindowType.HANN, scaleToUnitGain = false)

        val errRight = f.values.indices.maxOf { abs(right[it] - f.values[it]) }
        val errWrong = f.values.indices.maxOf { abs(wrong[it] - f.values[it]) }
        println("hamming err=%.3e   hann err=%.3e".format(errRight, errWrong))

        assertTrue(errRight < tol)
        assertTrue("the wrong window also matched -- fixture cannot discriminate", errWrong > 1e-3)
    }
}
