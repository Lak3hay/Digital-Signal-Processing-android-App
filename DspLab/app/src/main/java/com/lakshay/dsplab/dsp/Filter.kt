package com.lakshay.dsplab.dsp

import kotlin.math.abs

/**
 * One second-order section, b0 + b1 z^-1 + b2 z^-2 over 1 + a1 z^-1 + a2 z^-2.
 * The denominator is normalised, so a0 is implicitly 1.
 */
class Biquad(
    val b0: Double, val b1: Double, val b2: Double,
    val a1: Double, val a2: Double
) {
    override fun toString() = "b=[$b0, $b1, $b2], a=[1.0, $a1, $a2]"
}

/**
 * Filter structures: direct form I, direct form II, and cascaded biquads.
 *
 * All three realise the same transfer function
 *   H(z) = (b0 + b1 z^-1 + ...) / (a0 + a1 z^-1 + ...)
 * and differ only in how the arithmetic is arranged -- which is exactly why
 * their mutual agreement is worth testing. The syllabus (CO-3, digital filter
 * structures) asks for all three.
 *
 * Direct form I keeps separate delay lines for input and output. Direct form
 * II shares one, halving the storage. Cascade splits the filter into
 * second-order sections, which is far better conditioned at high order --
 * a direct-form denominator of order 8 has coefficients spanning orders of
 * magnitude, and its roots become badly sensitive to rounding.
 */
object Filter {

    private fun requireCoefficients(b: DoubleArray, a: DoubleArray) {
        require(b.isNotEmpty()) { "numerator must not be empty" }
        require(a.isNotEmpty()) { "denominator must not be empty" }
        require(a[0] != 0.0) { "a[0] must be non-zero" }
    }

    /**
     * FIR convolution, y[n] = sum_k b[k] x[n-k].
     *
     * Output has the same length as the input, so the tail beyond the input is
     * not returned -- the usual streaming convention, and what MATLAB's
     * `filter` does.
     */
    fun fir(b: DoubleArray, x: DoubleArray): DoubleArray {
        require(b.isNotEmpty()) { "numerator must not be empty" }
        val y = DoubleArray(x.size)
        for (n in x.indices) {
            var acc = 0.0
            for (k in b.indices) {
                if (n - k >= 0) acc += b[k] * x[n - k]
            }
            y[n] = acc
        }
        return y
    }

    /**
     * Direct form I: separate delay lines for x and y.
     *
     *   y[n] = ( sum_k b[k] x[n-k] - sum_{k>=1} a[k] y[n-k] ) / a[0]
     */
    fun directFormI(b: DoubleArray, a: DoubleArray, x: DoubleArray): DoubleArray {
        requireCoefficients(b, a)
        val y = DoubleArray(x.size)
        for (n in x.indices) {
            var acc = 0.0
            for (k in b.indices) if (n - k >= 0) acc += b[k] * x[n - k]
            for (k in 1 until a.size) if (n - k >= 0) acc -= a[k] * y[n - k]
            y[n] = acc / a[0]
        }
        return y
    }

    /**
     * Direct form II: one shared delay line holding the intermediate w[n].
     *
     *   w[n] = ( x[n] - sum_{k>=1} a[k] w[n-k] ) / a[0]
     *   y[n] = sum_k b[k] w[n-k]
     */
    fun directFormII(b: DoubleArray, a: DoubleArray, x: DoubleArray): DoubleArray {
        requireCoefficients(b, a)
        val order = maxOf(b.size, a.size) - 1
        val w = DoubleArray(order + 1)
        val y = DoubleArray(x.size)

        for (n in x.indices) {
            // Shift the shared delay line.
            for (k in order downTo 1) w[k] = w[k - 1]
            var acc = x[n]
            for (k in 1 until a.size) acc -= a[k] * w[k]
            w[0] = acc / a[0]

            var out = 0.0
            for (k in b.indices) out += b[k] * w[k]
            y[n] = out
        }
        return y
    }

    /** Runs [sections] in series. */
    fun cascade(sections: List<Biquad>, x: DoubleArray): DoubleArray {
        require(sections.isNotEmpty()) { "cascade needs at least one section" }
        var signal = x
        for (s in sections) {
            signal = directFormII(
                doubleArrayOf(s.b0, s.b1, s.b2),
                doubleArrayOf(1.0, s.a1, s.a2),
                signal
            )
        }
        return signal
    }

    /**
     * Factors a filter into second-order sections, from its ZEROS AND POLES.
     *
     * Deliberately takes [Zpk] rather than coefficients. Recovering roots from
     * an expanded polynomial is ill-conditioned when roots repeat: a
     * multiplicity-m root is only locatable to about eps^(1/m), and a
     * Butterworth lowpass numerator is exactly (1 + z^-1)^n. Root-finding it at
     * order 8 gave a scattered cluster near z=-1 instead of an 8-fold root,
     * which broke conjugate pairing and drifted the DC gain to 1.0002.
     *
     * The designer already knows the zeros and poles exactly, so they are
     * carried forward rather than re-derived. See CONCEPTS.md.
     *
     * Conjugate pairs are combined first, which is what keeps every section's
     * coefficients real -- a complex root taken alone would not.
     */
    fun toSecondOrderSections(zpk: Zpk): List<Biquad> {
        val zeroQuads = groupIntoQuadratics(zpk.zeros.toMutableList())
        val poleQuads = groupIntoQuadratics(zpk.poles.toMutableList())
        val gain = zpk.gain

        val count = maxOf(zeroQuads.size, poleQuads.size)
        require(count > 0) { "nothing to factor" }

        val sections = ArrayList<Biquad>(count)
        for (i in 0 until count) {
            // A missing quadratic means that side had fewer roots; 1 is the
            // identity polynomial, giving a section that passes through.
            val z = zeroQuads.getOrElse(i) { doubleArrayOf(1.0, 0.0, 0.0) }
            val p = poleQuads.getOrElse(i) { doubleArrayOf(1.0, 0.0, 0.0) }
            val g = if (i == 0) gain else 1.0
            sections.add(Biquad(z[0] * g, z[1] * g, z[2] * g, p[1], p[2]))
        }
        return sections
    }

    /**
     * Turns a root list into monic quadratic factors [1, c1, c2], consuming
     * conjugate pairs first so every factor has real coefficients.
     */
    private fun groupIntoQuadratics(roots: MutableList<Complex>): List<DoubleArray> {
        val out = ArrayList<DoubleArray>()
        val remaining = roots.toMutableList()

        while (remaining.isNotEmpty()) {
            val r = remaining.removeAt(0)
            if (abs(r.im) > 1e-10) {
                // Complex: pull out its conjugate partner.
                val partnerIndex = remaining.indices.minByOrNull {
                    (remaining[it] - r.conjugate()).abs()
                }
                require(partnerIndex != null) {
                    "complex root $r has no conjugate partner -- the root set is not " +
                        "closed under conjugation, so no real-coefficient factorisation exists"
                }
                remaining.removeAt(partnerIndex)
                // (z - r)(z - conj(r)) = z^2 - 2Re(r) z + |r|^2
                out.add(doubleArrayOf(1.0, -2.0 * r.re, r.re * r.re + r.im * r.im))
            } else {
                // Real: pair with another real root if one is available.
                val otherIndex = remaining.indexOfFirst { abs(it.im) <= 1e-10 }
                if (otherIndex >= 0) {
                    val s = remaining.removeAt(otherIndex)
                    out.add(doubleArrayOf(1.0, -(r.re + s.re), r.re * s.re))
                } else {
                    // Odd one out: a first-order factor, padded to a quadratic.
                    out.add(doubleArrayOf(1.0, -r.re, 0.0))
                }
            }
        }
        return out
    }

    /**
     * Direct form II with persistent state, for processing a signal in blocks.
     *
     * Phase 2 feeds audio in buffers, so the delay line has to survive between
     * calls; processing block-by-block must give exactly the same result as
     * one call over the whole signal.
     */
    class Streaming(b: DoubleArray, a: DoubleArray) {
        private val b: DoubleArray
        private val a: DoubleArray
        private val w: DoubleArray

        init {
            requireCoefficients(b, a)
            this.b = b.copyOf()
            this.a = a.copyOf()
            w = DoubleArray(maxOf(b.size, a.size))
        }

        fun process(x: DoubleArray): DoubleArray {
            val order = w.size - 1
            val y = DoubleArray(x.size)
            for (n in x.indices) {
                for (k in order downTo 1) w[k] = w[k - 1]
                var acc = x[n]
                for (k in 1 until a.size) acc -= a[k] * w[k]
                w[0] = acc / a[0]

                var out = 0.0
                for (k in b.indices) out += b[k] * w[k]
                y[n] = out
            }
            return y
        }

        /** Clears the delay line, returning the filter to its initial state. */
        fun reset() = w.fill(0.0)
    }
}
