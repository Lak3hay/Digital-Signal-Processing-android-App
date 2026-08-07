package com.lakshay.dsplab.dsp

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Multirate processing: decimation by D, interpolation by I, and rational I/D.
 *
 * The headline test here is a NEGATIVE one. Decimation without an anti-alias
 * filter must fold a 3 kHz tone down to 1 kHz; with the filter it must
 * disappear instead. A decimator that silently omitted the filter would still
 * produce plausible-looking output at the right length and sample rate, so
 * length and rate checks cannot catch it -- only looking for the alias can.
 */
class MultirateTest {

    private val fs = 8000.0

    /** Magnitude spectrum peak frequency, in Hz, for a real signal. */
    private fun peakHz(x: DoubleArray, sampleRate: Double): Double {
        var n = 1
        while (n < x.size) n = n shl 1
        val padded = DoubleArray(n)
        System.arraycopy(x, 0, padded, 0, x.size)
        val mag = Fft.forward(padded).magnitudes()
        val k = (1 until n / 2).maxByOrNull { mag[it] }!!
        return k * sampleRate / n
    }

    /** Energy near [targetHz], as a fraction of total energy. */
    private fun energyNear(x: DoubleArray, sampleRate: Double, targetHz: Double, tolHz: Double): Double {
        var n = 1
        while (n < x.size) n = n shl 1
        val padded = DoubleArray(n)
        System.arraycopy(x, 0, padded, 0, x.size)
        val mag = Fft.forward(padded).magnitudes()
        var near = 0.0
        var total = 0.0
        for (k in 1 until n / 2) {
            val f = k * sampleRate / n
            val e = mag[k] * mag[k]
            total += e
            if (abs(f - targetHz) < tolHz) near += e
        }
        return if (total > 0) near / total else 0.0
    }

    // --------------------------------------------- exact index operations

    @Test
    fun `downsample keeps every Dth sample, matching MATLAB`() {
        val x = doubleArrayOf(1.0, 2.0, 3.0, 4.0, 5.0, 6.0)
        assertArrayEquals(doubleArrayOf(1.0, 3.0, 5.0), Multirate.downsample(x, 2), 0.0)
        assertArrayEquals(doubleArrayOf(2.0, 4.0, 6.0), Multirate.downsample(x, 2, offset = 1), 0.0)
        assertArrayEquals(doubleArrayOf(1.0, 4.0), Multirate.downsample(x, 3), 0.0)
    }

    @Test
    fun `upsample inserts zeros after each sample, matching MATLAB`() {
        val x = doubleArrayOf(1.0, 2.0, 3.0)
        assertArrayEquals(
            doubleArrayOf(1.0, 0.0, 0.0, 2.0, 0.0, 0.0, 3.0, 0.0, 0.0),
            Multirate.upsample(x, 3), 0.0
        )
        assertArrayEquals(
            doubleArrayOf(1.0, 0.0, 2.0, 0.0, 3.0, 0.0),
            Multirate.upsample(x, 2), 0.0
        )
    }

    @Test
    fun `downsampling an upsampled signal recovers it exactly`() {
        val x = SignalGen.whiteNoise(50, seed = 3)
        for (factor in intArrayOf(2, 3, 5)) {
            assertArrayEquals(
                "factor $factor",
                x, Multirate.downsample(Multirate.upsample(x, factor), factor), 0.0
            )
        }
    }

    @Test
    fun `factor of one is the identity`() {
        val x = SignalGen.whiteNoise(20, seed = 1)
        assertArrayEquals(x, Multirate.downsample(x, 1), 0.0)
        assertArrayEquals(x, Multirate.upsample(x, 1), 0.0)
    }

    // ------------------------------------------------ THE ALIASING CONTROL

    @Test
    fun `decimating without the anti-alias filter folds 3 kHz down to 1 kHz`() {
        // The negative case, run first. At fs=8000 decimated by 2 the new
        // Nyquist is 2000 Hz, so a 3000 Hz tone must fold to |3000-4000| = 1000.
        val x = SignalGen.sine(4096, 3000.0, fs)
        val naive = Multirate.downsample(x, 2)
        val newFs = fs / 2

        val peak = peakHz(naive, newFs)
        println("no anti-alias filter: 3000 Hz decimated by 2 appears at %.0f Hz".format(peak))
        assertEquals(
            "the alias should land at 1000 Hz -- if this fails the premise is wrong",
            1000.0, peak, 30.0
        )
    }

    @Test
    fun `decimating WITH the anti-alias filter removes the tone instead of aliasing it`() {
        // Same signal through the real decimator: the 3 kHz tone is above the
        // new Nyquist, so it should be filtered away, not folded down.
        val x = SignalGen.sine(4096, 3000.0, fs)
        val decimated = Multirate.decimate(x, 2)
        val newFs = fs / 2

        val aliasEnergy = energyNear(decimated, newFs, 1000.0, 100.0)
        val rmsIn = sqrt(x.sumOf { it * it } / x.size)
        val rmsOut = sqrt(decimated.sumOf { it * it } / decimated.size)

        println("with anti-alias filter: alias-band energy fraction = %.5f, rms %.4f -> %.6f"
            .format(aliasEnergy, rmsIn, rmsOut))

        assertTrue("a 3 kHz tone should be attenuated, rms out was $rmsOut", rmsOut < 0.02 * rmsIn)
        assertTrue("almost no energy should appear at the alias frequency, was $aliasEnergy",
            aliasEnergy < 0.5)
    }

    @Test
    fun `decimation preserves a tone that lies below the new Nyquist`() {
        // The positive counterpart: the filter must not destroy legitimate signal.
        val x = SignalGen.sine(4096, 500.0, fs)
        val decimated = Multirate.decimate(x, 2)
        val peak = peakHz(decimated, fs / 2)
        assertEquals("500 Hz should survive decimation", 500.0, peak, 30.0)

        // Amplitude preserved, ignoring the filter's transient.
        val settled = decimated.drop(200)
        val rms = sqrt(settled.sumOf { it * it } / settled.size)
        assertEquals("amplitude should be preserved", 1.0 / sqrt(2.0), rms, 0.05)
    }

    @Test
    fun `decimation reduces the length by the factor`() {
        for (d in intArrayOf(2, 3, 4)) {
            val out = Multirate.decimate(DoubleArray(600) { 0.0 }, d)
            assertEquals("factor $d", (600 + d - 1) / d, out.size)
        }
    }

    // ------------------------------------------------------- interpolation

    @Test
    fun `interpolation preserves frequency and amplitude and suppresses the image`() {
        // Upsampling by 2 creates a spectral image at fs-f. The anti-image
        // filter must remove it while leaving the original tone and its
        // amplitude intact.
        val f0 = 1000.0
        val x = SignalGen.sine(2048, f0, fs)
        val interpolated = Multirate.interpolate(x, 2)
        val newFs = fs * 2

        assertEquals("length", x.size * 2, interpolated.size)
        val peak = peakHz(interpolated, newFs)
        assertEquals("tone frequency must not move", f0, peak, 30.0)

        // Zero-stuffing replicates the spectrum at multiples of the OLD rate,
        // so the image sits at fs - f0 = 7000 Hz -- comfortably inside the new
        // Nyquist of 8000 Hz. (Looking at newFs - f0 = 15000 Hz would be above
        // the scanned range and report zero energy no matter what, which is
        // how this test first passed while proving nothing.)
        val imageHz = fs - f0
        val imageEnergy = energyNear(interpolated, newFs, imageHz, 300.0)
        println("interpolation: peak=%.0f Hz, image at %.0f Hz energy fraction=%.6f"
            .format(peak, imageHz, imageEnergy))
        assertTrue("the image at $imageHz Hz should be suppressed, was $imageEnergy",
            imageEnergy < 0.01)

        val settled = interpolated.drop(400)
        val rms = sqrt(settled.sumOf { it * it } / settled.size)
        assertEquals("amplitude should be preserved", 1.0 / sqrt(2.0), rms, 0.06)
    }

    @Test
    fun `upsampling without the anti-image filter leaves a strong image`() {
        // Negative control for interpolation, mirroring the aliasing one.
        val f0 = 1000.0
        val x = SignalGen.sine(2048, f0, fs)
        val naive = Multirate.upsample(x, 2)
        val newFs = fs * 2

        // Image at fs - f0 = 7000 Hz, as above. Zero-stuffing splits the energy
        // evenly between the tone and its image, so this should be near half.
        val imageHz = fs - f0
        val imageEnergy = energyNear(naive, newFs, imageHz, 300.0)
        println("no anti-image filter: image at %.0f Hz carries fraction %.4f of the energy"
            .format(imageHz, imageEnergy))
        assertTrue("a raw zero-stuffed signal should carry a strong image, was $imageEnergy",
            imageEnergy > 0.2)
    }

    // -------------------------------------------------------- rational I/D

    @Test
    fun `rational resampling changes the rate by I over D`() {
        val f0 = 800.0
        val x = SignalGen.sine(4096, f0, fs)
        // 3/2 resampling: 8000 -> 12000 Hz
        val y = Multirate.resample(x, interpolationFactor = 3, decimationFactor = 2)
        val newFs = fs * 3 / 2

        assertEquals("length", x.size * 3 / 2, y.size)
        val peak = peakHz(y, newFs)
        println("resample 3/2: %.0f Hz at fs=%.0f -> peak %.0f Hz at fs=%.0f"
            .format(f0, fs, peak, newFs))
        assertEquals("the tone frequency must not move", f0, peak, 30.0)
    }

    @Test
    fun `resampling by I over I returns to the original rate`() {
        val x = SignalGen.sine(2048, 700.0, fs)
        val y = Multirate.resample(x, 3, 3)
        assertEquals("length unchanged", x.size, y.size)
        assertEquals("frequency unchanged", 700.0, peakHz(y, fs), 30.0)
    }

    @Test
    fun `interpolating then decimating by the same factor round-trips, after its known delay`() {
        // Cascade equivalence, with the group delay accounted for rather than
        // ignored. Each linear-phase FIR of order M delays by exactly M/2.
        // Interpolation and decimation each apply one at the UPSAMPLED rate, so
        // the total is M samples there, or M/2 at the output rate.
        val order = Multirate.DEFAULT_FILTER_ORDER
        val factor = 2
        val expectedDelay = order / 2 // (M/2 + M/2) / factor, with factor == 2

        val x = SignalGen.sine(2048, 600.0, fs)
        val round = Multirate.decimate(
            Multirate.interpolate(x, factor, order), factor, order
        )
        assertEquals(x.size, round.size)

        // Confirm the delay is what linear phase predicts, by finding the shift
        // that best aligns the two -- rather than assuming it.
        val settled = 400
        val best = (0..80).minByOrNull { shift ->
            (settled until x.size - 200 - shift).sumOf { abs(round[it + shift] - x[it]) }
        }!!
        println("interpolate/decimate round trip: measured delay $best samples, predicted $expectedDelay")
        assertEquals("group delay should match the linear-phase prediction",
            expectedDelay, best)

        val worst = (settled until x.size - 200 - best).maxOf { abs(round[it + best] - x[it]) }
        println("  worst aligned error = %.4f".format(worst))
        assertTrue("aligned round trip differs by $worst", worst < 0.05)
    }

    // ----------------------------------------------------------- validation

    @Test
    fun `invalid factors are rejected`() {
        val x = DoubleArray(16)
        for (bad in intArrayOf(0, -1, -3)) {
            try { Multirate.downsample(x, bad); fail("downsample $bad") }
            catch (e: IllegalArgumentException) {}
            try { Multirate.upsample(x, bad); fail("upsample $bad") }
            catch (e: IllegalArgumentException) {}
            try { Multirate.decimate(x, bad); fail("decimate $bad") }
            catch (e: IllegalArgumentException) {}
        }
        try { Multirate.downsample(x, 2, offset = 2); fail("offset >= factor") }
        catch (e: IllegalArgumentException) {}
    }
}
