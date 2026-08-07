package com.lakshay.dsplab.dsp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Cross-checks the radix-2 FFT against MATLAB's `fft`.
 *
 * Runs every power-of-two fixture through both DIT and DIF. The `dft_` fixtures
 * are included too where their length permits, so the FFT is checked against the
 * same golden vectors the naive DFT was.
 */
class FftMatlabFixtureTest {

    private val relTol = 1e-13

    /** All fixtures whose length is a power of two -- fft_ ones plus eligible dft_ ones. */
    private fun powerOfTwoFixtures(): List<Pair<String, MatlabFixture>> =
        (MatlabFixture.namesStartingWith("fft_") + MatlabFixture.namesStartingWith("dft_"))
            .map { it to MatlabFixture.load(it) }
            .filter { (_, f) -> Fft.isPowerOfTwo(f.config.N) }
            .sortedBy { it.first }

    @Test
    fun `fft fixtures are present`() {
        val names = MatlabFixture.namesStartingWith("fft_")
        assertTrue("no fft_ fixtures; run matlab/gen_fixtures.m", names.isNotEmpty())
        names.forEach { println("  $it") }
    }

    @Test
    fun `DIT matches MATLAB fft on every power-of-two fixture`() {
        val cases = powerOfTwoFixtures()
        assertTrue("no power-of-two fixtures found", cases.isNotEmpty())

        for ((name, f) in cases) {
            val actual = Fft.forwardDit(f.input())
            val expected = f.expected()
            assertEquals("$name: length", expected.size, actual.size)

            val scale = expected.maxOf { it.abs() }.coerceAtLeast(1.0)
            val relErr = (expected.indices.maxOf { (actual[it] - expected[it]).abs() }) / scale

            println("DIT  %-56s N=%5d  rel=%.3e".format(name.take(56), f.config.N, relErr))
            assertTrue("$name: DIT rel error $relErr (call: ${f.config.function_call})", relErr < relTol)
        }
    }

    @Test
    fun `DIF matches MATLAB fft on every power-of-two fixture`() {
        for ((name, f) in powerOfTwoFixtures()) {
            val actual = Fft.forwardDif(f.input())
            val expected = f.expected()
            val scale = expected.maxOf { it.abs() }.coerceAtLeast(1.0)
            val relErr = (expected.indices.maxOf { (actual[it] - expected[it]).abs() }) / scale

            println("DIF  %-56s N=%5d  rel=%.3e".format(name.take(56), f.config.N, relErr))
            assertTrue("$name: DIF rel error $relErr", relErr < relTol)
        }
    }

    @Test
    fun `inverse FFT recovers each fixture input from MATLAB's spectrum`() {
        for ((name, f) in powerOfTwoFixtures()) {
            val recovered = Fft.inverse(f.expected())
            val input = f.input()
            val maxErr = input.indices.maxOf { (recovered[it] - input[it]).abs() }
            println("inv  %-56s maxErr=%.3e".format(name.take(56), maxErr))
            assertTrue("$name: inverse error $maxErr", maxErr < 1e-12)
        }
    }

    @Test
    fun `at N=1024 the FFT is at least as accurate as the naive DFT`() {
        // Against MATLAB as the shared reference. The FFT accumulates rounding
        // over log2(N)=10 stages; the naive DFT sums N=1024 terms per bin. The
        // FFT being the *more* accurate of the two is the expected result, and
        // a good sanity check that its error is genuinely structural rather
        // than a lucky cancellation.
        val name = MatlabFixture.namesStartingWith("fft_radix2_N-1024").firstOrNull()
            ?: error("N=1024 fixture missing")
        val f = MatlabFixture.load(name)
        val expected = f.expected()
        val scale = expected.maxOf { it.abs() }

        val fftErr = expected.indices
            .maxOf { (Fft.forwardDit(f.input())[it] - expected[it]).abs() } / scale
        val dftErr = expected.indices
            .maxOf { (Dft.forward(f.input())[it] - expected[it]).abs() } / scale

        println("N=1024 vs MATLAB:  FFT rel=%.3e   naive DFT rel=%.3e".format(fftErr, dftErr))
        assertTrue("FFT error $fftErr should not exceed naive DFT error $dftErr", fftErr <= dftErr)
    }
}
