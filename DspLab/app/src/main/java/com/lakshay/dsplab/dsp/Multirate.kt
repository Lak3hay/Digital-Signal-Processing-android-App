package com.lakshay.dsplab.dsp

/**
 * Multirate processing: decimation by D, interpolation by I, and sampling-rate
 * conversion by a rational factor I/D (CO-4).
 *
 * THE POINT OF THE FILTERS. [downsample] and [upsample] are pure index
 * operations and always available, but on their own they are wrong:
 *
 *  - Downsampling without a lowpass first FOLDS everything above the new
 *    Nyquist back into band. A 3 kHz tone at fs=8000 decimated by 2 reappears
 *    at 1 kHz, indistinguishable from a real 1 kHz tone.
 *  - Upsampling by inserting zeros leaves spectral IMAGES of the original at
 *    multiples of the old sample rate.
 *
 * [decimate] and [interpolate] add the filter that makes each correct. Both
 * failure modes are asserted as tests, because a decimator that quietly
 * skipped its filter would still emit output of exactly the right length.
 */
object Multirate {

    /** Default anti-alias / anti-image filter order. Long enough for a sharp transition. */
    const val DEFAULT_FILTER_ORDER = 100

    private fun requireFactor(name: String, factor: Int) {
        require(factor >= 1) { "$name must be at least 1, got $factor" }
    }

    /**
     * Keeps every [factor]-th sample, starting at [offset]. Matches MATLAB's
     * `downsample`. No filtering -- see the class note.
     */
    fun downsample(x: DoubleArray, factor: Int, offset: Int = 0): DoubleArray {
        requireFactor("decimation factor", factor)
        require(offset in 0 until factor) {
            "offset $offset must lie in 0..${factor - 1} for factor $factor"
        }
        if (factor == 1 && offset == 0) return x.copyOf()
        val count = if (x.size > offset) (x.size - offset + factor - 1) / factor else 0
        return DoubleArray(count) { x[offset + it * factor] }
    }

    /**
     * Inserts [factor]-1 zeros after each sample. Matches MATLAB's `upsample`.
     * No filtering -- see the class note.
     */
    fun upsample(x: DoubleArray, factor: Int, offset: Int = 0): DoubleArray {
        requireFactor("interpolation factor", factor)
        require(offset in 0 until factor) {
            "offset $offset must lie in 0..${factor - 1} for factor $factor"
        }
        if (factor == 1 && offset == 0) return x.copyOf()
        val out = DoubleArray(x.size * factor)
        for (i in x.indices) out[i * factor + offset] = x[i]
        return out
    }

    /**
     * Decimation by [factor]: lowpass to the new Nyquist, then keep every
     * [factor]-th sample.
     *
     * The anti-alias cutoff is 1/factor in Nyquist-normalised terms -- after
     * decimating, the new Nyquist sits at the old one divided by the factor,
     * and everything above it would fold.
     */
    fun decimate(
        x: DoubleArray,
        factor: Int,
        filterOrder: Int = DEFAULT_FILTER_ORDER,
        window: WindowType = WindowType.HAMMING
    ): DoubleArray {
        requireFactor("decimation factor", factor)
        if (factor == 1) return x.copyOf()

        val b = FirDesign.lowpass(filterOrder, 1.0 / factor, window)
        return downsample(Filter.fir(b, x), factor)
    }

    /**
     * Interpolation by [factor]: insert zeros, then lowpass to remove the
     * images.
     *
     * The filter carries a gain of [factor] because zero-stuffing divides the
     * average signal power by that amount -- without it the output would be
     * correct in shape but quieter by 1/factor.
     */
    fun interpolate(
        x: DoubleArray,
        factor: Int,
        filterOrder: Int = DEFAULT_FILTER_ORDER,
        window: WindowType = WindowType.HAMMING
    ): DoubleArray {
        requireFactor("interpolation factor", factor)
        if (factor == 1) return x.copyOf()

        val stuffed = upsample(x, factor)
        val base = FirDesign.lowpass(filterOrder, 1.0 / factor, window)
        val b = DoubleArray(base.size) { base[it] * factor }
        return Filter.fir(b, stuffed)
    }

    /**
     * Sampling-rate conversion by the rational factor I/D.
     *
     * Interpolation comes first, so no information is discarded before the
     * rate is raised. The two filters that interpolation and decimation would
     * each apply are combined into ONE, at the more restrictive of the two
     * cutoffs -- this is the cascade equivalence from the syllabus, and it
     * halves the work while giving a better result than filtering twice.
     */
    fun resample(
        x: DoubleArray,
        interpolationFactor: Int,
        decimationFactor: Int,
        filterOrder: Int = DEFAULT_FILTER_ORDER,
        window: WindowType = WindowType.HAMMING
    ): DoubleArray {
        requireFactor("interpolation factor", interpolationFactor)
        requireFactor("decimation factor", decimationFactor)
        if (interpolationFactor == 1 && decimationFactor == 1) return x.copyOf()

        val stuffed = upsample(x, interpolationFactor)

        // One filter at the tighter cutoff serves as both anti-image and
        // anti-alias; the gain of I compensates for zero stuffing as above.
        val cutoff = 1.0 / maxOf(interpolationFactor, decimationFactor)
        val base = FirDesign.lowpass(filterOrder, cutoff, window)
        val b = DoubleArray(base.size) { base[it] * interpolationFactor }

        return downsample(Filter.fir(b, stuffed), decimationFactor)
    }
}
