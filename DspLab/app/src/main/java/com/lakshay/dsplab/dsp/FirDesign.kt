package com.lakshay.dsplab.dsp

import kotlin.math.PI
import kotlin.math.sin

/**
 * FIR filter design: the windowed-sinc method and frequency sampling.
 *
 * CUTOFF CONVENTION -- the fir1 trap, stated rather than assumed.
 * Cutoffs are normalised to NYQUIST: 1.0 means fs/2, not fs. A 1 kHz cutoff at
 * fs = 8 kHz is 0.25. This matches MATLAB's `fir1`, verified against R2025a
 * (see CONCEPTS.md). Parameters are named `cutoffNormalized` so the convention
 * is visible at every call site; [lowpassHz] and friends take Hz plus a sample
 * rate for callers who would rather not convert.
 *
 * All designs are symmetric (Type I or II), hence exactly linear phase, with
 * group delay of order/2 samples. The window is always applied in its
 * SYMMETRIC form -- linear phase depends on exact coefficient symmetry, and
 * the periodic form would break it.
 *
 * SCALING. Like MATLAB's `fir1`, designs are normalised to unit gain at the
 * natural reference point for their type: DC for lowpass and bandstop, Nyquist
 * for highpass, band centre for bandpass. Pass `scaleToUnitGain = false` for
 * the raw windowed-sinc, matching `fir1(..., 'noscale')`.
 */
object FirDesign {

    /** Normalised sinc, sin(pi*x)/(pi*x), with sinc(0) = 1. Matches MATLAB's `sinc`. */
    private fun sinc(x: Double): Double {
        if (x == 0.0) return 1.0
        val px = PI * x
        return sin(px) / px
    }

    private fun requireCutoff(name: String, value: Double) {
        require(value > 0.0 && value < 1.0) {
            "$name must lie strictly between 0 and 1 (normalised to Nyquist, " +
                "so 1.0 means fs/2), got $value"
        }
    }

    private fun requireOrder(order: Int) {
        require(order >= 1) { "filter order must be at least 1, got $order" }
    }

    /**
     * Even-length symmetric FIR filters (odd order, "Type II") have a forced
     * zero at Nyquist: with b[n] == b[L-1-n], the alternating sum that gives
     * the Nyquist gain cancels in pairs. Such a filter therefore cannot pass
     * Nyquist, so highpass and bandstop need an even order.
     *
     * MATLAB silently increments the order in this situation. We refuse
     * instead -- quietly returning a filter of a different length than asked
     * for is worse than explaining why the request is impossible.
     */
    private fun requireEvenOrderForNyquistPass(order: Int, what: String) {
        require(order % 2 == 0) {
            "$what needs an even order (odd-length filter). Order $order gives " +
                "${order + 1} taps, an even-length symmetric filter, which has a " +
                "forced zero at Nyquist and so cannot pass it. Use ${order + 1}."
        }
    }

    // ------------------------------------------------------ windowed sinc

    /**
     * Ideal (un-windowed) impulse response of a lowpass with cutoff [wn],
     * centred at [m]: h[n] = wn * sinc(wn * (n - m)).
     */
    private fun idealLowpass(order: Int, wn: Double): DoubleArray {
        val m = order / 2.0
        return DoubleArray(order + 1) { n -> wn * sinc(wn * (n - m)) }
    }

    private fun applyWindow(h: DoubleArray, window: WindowType): DoubleArray {
        // SYMMETRIC always: linear phase depends on exact symmetry.
        val w = Windows.window(window, h.size, WindowSymmetry.SYMMETRIC)
        return Windows.apply(h, w)
    }

    /** Gain at DC, sum(b). */
    private fun dcGain(b: DoubleArray) = b.sum()

    /** Gain at Nyquist, sum(b[n]*(-1)^n), since e^{-j*pi*n} = (-1)^n. */
    private fun nyquistGain(b: DoubleArray) =
        b.mapIndexed { n, v -> if (n % 2 == 0) v else -v }.sum()

    /** Gain magnitude at digital frequency [omega] rad/sample. */
    private fun gainAt(b: DoubleArray, omega: Double): Double {
        var re = 0.0
        var im = 0.0
        for (n in b.indices) {
            re += b[n] * kotlin.math.cos(-omega * n)
            im += b[n] * sin(-omega * n)
        }
        return Complex(re, im).abs()
    }

    private fun scaled(b: DoubleArray, gain: Double, scale: Boolean): DoubleArray {
        if (!scale) return b
        require(kotlin.math.abs(gain) > 1e-12) {
            "cannot normalise: reference gain is $gain, essentially zero"
        }
        return DoubleArray(b.size) { b[it] / gain }
    }

    /** Lowpass. [cutoffNormalized] is relative to Nyquist (1.0 == fs/2). */
    fun lowpass(
        order: Int,
        cutoffNormalized: Double,
        window: WindowType,
        scaleToUnitGain: Boolean = true
    ): DoubleArray {
        requireOrder(order)
        requireCutoff("cutoff", cutoffNormalized)
        val b = applyWindow(idealLowpass(order, cutoffNormalized), window)
        return scaled(b, dcGain(b), scaleToUnitGain)
    }

    /**
     * Highpass, formed as delta[n - m] minus the lowpass (spectral inversion).
     * Requires an even order; see [requireEvenOrderForNyquistPass].
     */
    fun highpass(
        order: Int,
        cutoffNormalized: Double,
        window: WindowType,
        scaleToUnitGain: Boolean = true
    ): DoubleArray {
        requireOrder(order)
        requireCutoff("cutoff", cutoffNormalized)
        requireEvenOrderForNyquistPass(order, "a highpass filter")

        val m = order / 2
        val lp = idealLowpass(order, cutoffNormalized)
        val ideal = DoubleArray(order + 1) { n -> -lp[n] }
        ideal[m] += 1.0 // add the unit impulse at the centre tap

        val b = applyWindow(ideal, window)
        return scaled(b, nyquistGain(b), scaleToUnitGain)
    }

    /** Bandpass between [lowCutoffNormalized] and [highCutoffNormalized]. */
    fun bandpass(
        order: Int,
        lowCutoffNormalized: Double,
        highCutoffNormalized: Double,
        window: WindowType,
        scaleToUnitGain: Boolean = true
    ): DoubleArray {
        requireOrder(order)
        requireCutoff("low cutoff", lowCutoffNormalized)
        requireCutoff("high cutoff", highCutoffNormalized)
        require(lowCutoffNormalized < highCutoffNormalized) {
            "low cutoff $lowCutoffNormalized must be below high cutoff $highCutoffNormalized"
        }

        val hi = idealLowpass(order, highCutoffNormalized)
        val lo = idealLowpass(order, lowCutoffNormalized)
        val ideal = DoubleArray(order + 1) { hi[it] - lo[it] }

        val b = applyWindow(ideal, window)
        val centre = (lowCutoffNormalized + highCutoffNormalized) / 2.0
        return scaled(b, gainAt(b, centre * PI), scaleToUnitGain)
    }

    /** Bandstop -- delta minus the bandpass. Requires an even order (it passes Nyquist). */
    fun bandstop(
        order: Int,
        lowCutoffNormalized: Double,
        highCutoffNormalized: Double,
        window: WindowType,
        scaleToUnitGain: Boolean = true
    ): DoubleArray {
        requireOrder(order)
        requireCutoff("low cutoff", lowCutoffNormalized)
        requireCutoff("high cutoff", highCutoffNormalized)
        require(lowCutoffNormalized < highCutoffNormalized) {
            "low cutoff $lowCutoffNormalized must be below high cutoff $highCutoffNormalized"
        }
        requireEvenOrderForNyquistPass(order, "a bandstop filter")

        val m = order / 2
        val hi = idealLowpass(order, highCutoffNormalized)
        val lo = idealLowpass(order, lowCutoffNormalized)
        val ideal = DoubleArray(order + 1) { -(hi[it] - lo[it]) }
        ideal[m] += 1.0

        val b = applyWindow(ideal, window)
        return scaled(b, dcGain(b), scaleToUnitGain)
    }

    // ------------------------------------------------- Hz convenience forms

    fun lowpassHz(
        order: Int,
        cutoffHz: Double,
        sampleRateHz: Double,
        window: WindowType,
        scaleToUnitGain: Boolean = true
    ) = lowpass(order, toNyquistNormalized(cutoffHz, sampleRateHz), window, scaleToUnitGain)

    fun highpassHz(
        order: Int,
        cutoffHz: Double,
        sampleRateHz: Double,
        window: WindowType,
        scaleToUnitGain: Boolean = true
    ) = highpass(order, toNyquistNormalized(cutoffHz, sampleRateHz), window, scaleToUnitGain)

    /** Hz -> Nyquist-normalised. Dividing by fs/2, NOT by fs. */
    fun toNyquistNormalized(frequencyHz: Double, sampleRateHz: Double): Double {
        require(sampleRateHz > 0) { "sample rate must be positive, got $sampleRateHz" }
        return frequencyHz / (sampleRateHz / 2.0)
    }

    // --------------------------------------------------- frequency sampling

    /**
     * Frequency-sampling design.
     *
     * [desiredMagnitude] gives the wanted |H| at the N equally spaced
     * frequencies 2*pi*k/N. A linear-phase ramp is imposed, then the inverse
     * DFT gives the taps.
     *
     * The method's defining property is exact interpolation: between the
     * sample points the response does whatever it does, but AT them it equals
     * the specification exactly. That is what the test asserts.
     *
     * The specification must satisfy |H[k]| == |H[N-k]|, otherwise the inverse
     * transform is not real and the result is not a real filter.
     */
    fun frequencySampling(desiredMagnitude: DoubleArray): DoubleArray {
        val n = desiredMagnitude.size
        require(n > 0) { "specification must not be empty" }
        require(desiredMagnitude.all { it >= 0.0 }) {
            "desired magnitudes must be non-negative"
        }
        for (k in 1 until n) {
            require(kotlin.math.abs(desiredMagnitude[k] - desiredMagnitude[n - k]) < 1e-9) {
                "specification must be symmetric: |H[$k]|=${desiredMagnitude[k]} but " +
                    "|H[${n - k}]|=${desiredMagnitude[n - k]}. A real filter requires " +
                    "|H[k]| == |H[N-k]|."
            }
        }

        // Linear phase with group delay (N-1)/2 samples.
        val m = (n - 1) / 2.0
        val half = n / 2

        // For even N the group delay is a half-integer, and applying the ramp
        // blindly to all k gives H[N-k] = -conj(H[k]) rather than +conj: the
        // spectrum is not conjugate-symmetric, the inverse transform is not
        // real, and taking the real part silently discards the filter. So the
        // ramp is applied only up to Nyquist and the upper half is mirrored by
        // conjugation, which forces a real result by construction.
        if (n % 2 == 0) {
            require(desiredMagnitude[half] < 1e-9) {
                "for an even-length design (N=$n) the Nyquist sample |H[$half]| must " +
                    "be zero, but is ${desiredMagnitude[half]}. An even-length symmetric " +
                    "FIR filter has a forced zero at Nyquist (Type II) and cannot realise " +
                    "a non-zero response there. Use an odd length instead."
            }
        }

        val spectrum = arrayOfNulls<Complex>(n)
        for (k in 0..half) {
            spectrum[k] = Complex.expJ(-2.0 * PI * k * m / n) * desiredMagnitude[k]
        }
        for (k in half + 1 until n) {
            spectrum[k] = spectrum[n - k]!!.conjugate()
        }

        val h = Dft.inverse(Array(n) { spectrum[it]!! })
        return DoubleArray(n) { h[it].re }
    }
}
