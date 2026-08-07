package com.lakshay.dsplab.dsp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * Cross-checks every window against MATLAB, in BOTH conventions.
 *
 * Fixtures are emitted for symmetric and periodic at each length precisely so
 * the two branches are pinned separately. Checking only one convention would
 * leave the other free to be wrong in a way that looks like rounding.
 */
class WindowsMatlabFixtureTest {

    private val tol = 1e-13

    private fun typeFrom(name: String): WindowType = when {
        name.contains("_rectangular_") -> WindowType.RECTANGULAR
        name.contains("_hann_") -> WindowType.HANN
        name.contains("_hamming_") -> WindowType.HAMMING
        name.contains("_blackman_") -> WindowType.BLACKMAN
        else -> error("cannot infer window type from $name")
    }

    private fun symmetryFrom(name: String): WindowSymmetry = when {
        name.contains("sym-symmetric") -> WindowSymmetry.SYMMETRIC
        name.contains("sym-periodic") -> WindowSymmetry.PERIODIC
        else -> error("cannot infer symmetry from $name")
    }

    @Test
    fun `window fixtures are present for both conventions`() {
        val names = VectorFixture.namesStartingWith("win_")
        assertTrue("no win_ fixtures; run matlab/gen_fixtures.m", names.isNotEmpty())

        val sym = names.count { it.contains("sym-symmetric") }
        val per = names.count { it.contains("sym-periodic") }
        println("window fixtures: $sym symmetric, $per periodic")
        assertTrue("expected both conventions present", sym > 0 && per > 0)
        assertEquals("conventions should be emitted in matched pairs", sym, per)
    }

    @Test
    fun `every window matches MATLAB in its declared convention`() {
        val names = VectorFixture.namesStartingWith("win_")
        assertTrue(names.isNotEmpty())

        for (name in names) {
            val f = VectorFixture.load(name)
            val type = typeFrom(name)
            val symmetry = symmetryFrom(name)

            // The fixture states its own convention; assert the filename and
            // the embedded config agree before trusting either.
            assertEquals(
                "$name: filename and config disagree on symmetry",
                symmetry.name.lowercase(), f.config.symmetry.lowercase()
            )
            assertEquals("$name: N", f.config.N, f.values.size)

            val actual = Windows.window(type, f.config.N, symmetry)
            assertEquals("$name: length", f.values.size, actual.size)

            val maxErr = f.values.indices.maxOf { abs(actual[it] - f.values[it]) }
            println("%-52s maxErr=%.3e".format(name.take(52), maxErr))
            assertTrue(
                "$name: max error $maxErr (MATLAB call: ${f.config.function_call})",
                maxErr < tol
            )
        }
    }

    @Test
    fun `the wrong convention is measurably wrong against MATLAB`() {
        // The check that gives the test above its teeth. If symmetric and
        // periodic were within tolerance of each other, matching MATLAB would
        // prove nothing about which one we implemented. This asserts that
        // using the OPPOSITE convention fails against the same fixture -- so a
        // pass really does pin the convention down.
        var checked = 0
        for (name in VectorFixture.namesStartingWith("win_")) {
            val type = typeFrom(name)
            if (type == WindowType.RECTANGULAR) continue // identical by definition

            val f = VectorFixture.load(name)
            val declared = symmetryFrom(name)
            val opposite = if (declared == WindowSymmetry.SYMMETRIC)
                WindowSymmetry.PERIODIC else WindowSymmetry.SYMMETRIC

            val wrong = Windows.window(type, f.config.N, opposite)
            val errWrong = f.values.indices.maxOf { abs(wrong[it] - f.values[it]) }

            assertTrue(
                "$name: the opposite convention also matched (err=$errWrong) -- " +
                    "this fixture cannot discriminate the conventions",
                errWrong > tol * 1000
            )
            checked++
        }
        println("verified $checked fixtures genuinely discriminate the two conventions")
        assertTrue(checked > 0)
    }

    @Test
    fun `odd-length symmetric windows peak at exactly one in the centre`() {
        // N=33 symmetric has a true centre sample at index 16. Hann, Hamming
        // and Blackman all reach exactly 1.0 there. Even lengths never do.
        for (name in VectorFixture.namesStartingWith("win_")) {
            if (!name.contains("N-33_sym-symmetric")) continue
            val f = VectorFixture.load(name)
            val centre = f.config.N / 2
            assertEquals(
                "$name: centre sample should be exactly 1.0",
                1.0, f.values[centre], 1e-12
            )
            val actual = Windows.window(typeFrom(name), f.config.N, WindowSymmetry.SYMMETRIC)
            assertEquals("$name: our centre sample", 1.0, actual[centre], 1e-12)
        }
    }
}
