package com.lakshay.dsplab.dsp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * Cross-checks the Kotlin DFT against MATLAB's `fft`.
 *
 * Step 4 of the DEVELOPMENT.md verification loop. Steps 1-3 (hand-derived cases and
 * the mutation check) live in DftTest; this file adds an independent second
 * implementation -- MATLAB's -- as evidence.
 *
 * CONVENTION: asserted from each fixture's own embedded config, never assumed.
 * MATLAB's fft applies no 1/N scaling, which is the convention Dft.forward
 * implements. If a comparison here fails, suspect the convention before the
 * arithmetic.
 */
class DftMatlabFixtureTest {

    /** Relative tolerance. Magnitudes scale with N, so absolute error must too. */
    private val relTol = 1e-13

    @Test
    fun `fixtures are present`() {
        val names = MatlabFixture.namesStartingWith("dft_")
        assertTrue(
            "No dft_ fixtures found. Run matlab/gen_fixtures.m first.",
            names.isNotEmpty()
        )
        println("found ${names.size} DFT fixtures:")
        names.forEach { println("  $it") }
    }

    @Test
    fun `every fixture declares the unscaled-forward convention`() {
        // Guards against a future fixture regenerated under a different
        // convention silently invalidating the comparison below.
        for (name in MatlabFixture.namesStartingWith("dft_")) {
            val f = MatlabFixture.load(name)
            assertTrue(
                "$name does not declare the expected convention: ${f.config.convention}",
                f.config.convention.contains("NO scaling")
            )
        }
    }

    @Test
    fun `kotlin DFT matches MATLAB fft on every fixture`() {
        val names = MatlabFixture.namesStartingWith("dft_")
        assertTrue("no fixtures to check", names.isNotEmpty())

        for (name in names) {
            val f = MatlabFixture.load(name)
            val actual = Dft.forward(f.input())
            val expected = f.expected()

            assertEquals("$name: length", expected.size, actual.size)
            assertEquals("$name: N in config disagrees with data", f.config.N, actual.size)

            val scale = expected.maxOf { it.abs() }.coerceAtLeast(1.0)
            var maxErr = 0.0
            for (k in expected.indices) {
                val err = (actual[k] - expected[k]).abs()
                if (err > maxErr) maxErr = err
            }
            val relErr = maxErr / scale

            println(
                "%-52s N=%4d  maxAbsErr=%.3e  rel=%.3e".format(
                    name.take(52), f.config.N, maxErr, relErr
                )
            )
            assertTrue(
                "$name: relative error $relErr exceeds $relTol " +
                    "(MATLAB call was ${f.config.function_call})",
                relErr < relTol
            )
        }
    }

    @Test
    fun `complex exponential fixture peaks at its own bin, proving the sign convention`() {
        // x[n] = exp(+j2*pi*k0*n/N) transforms to N*delta[k-k0].
        // Under a flipped exponent sign the peak would land at N-k0 instead.
        // This check is independent of MATLAB's numbers -- it only uses k0,
        // which is encoded in the filename and the config description.
        val name = MatlabFixture.namesStartingWith("dft_complexexp_").firstOrNull()
            ?: error("complexexp fixture missing")
        val f = MatlabFixture.load(name)
        val n = f.config.N
        val k0 = Regex("k0-(\\d+)").find(name)!!.groupValues[1].toInt()

        val actual = Dft.forward(f.input())
        val peakBin = actual.indices.maxByOrNull { actual[it].abs() }!!

        println("$name -> peak at bin $peakBin (expected $k0), magnitude ${actual[peakBin].abs()}")

        assertEquals("peak landed at the mirrored bin -- exponent sign is flipped", k0, peakBin)
        assertEquals("peak magnitude should equal N under the unscaled convention",
            n.toDouble(), actual[peakBin].abs(), 1e-10)

        for (k in actual.indices) {
            if (k != k0) {
                assertTrue("bin $k should be ~0, was ${actual[k].abs()}", actual[k].abs() < 1e-10)
            }
        }
    }

    @Test
    fun `inverse DFT recovers the fixture input from MATLAB's spectrum`() {
        // Feeds MATLAB's output into our inverse. This checks the 1/N placement
        // against an independently produced spectrum rather than our own.
        for (name in MatlabFixture.namesStartingWith("dft_")) {
            val f = MatlabFixture.load(name)
            val recovered = Dft.inverse(f.expected())
            val input = f.input()

            var maxErr = 0.0
            for (i in input.indices) {
                val err = (recovered[i] - input[i]).abs()
                if (err > maxErr) maxErr = err
            }
            println("%-52s inverse round-trip maxErr=%.3e".format(name.take(52), maxErr))
            assertTrue("$name: inverse error $maxErr too large", maxErr < 1e-12)
        }
    }
}
