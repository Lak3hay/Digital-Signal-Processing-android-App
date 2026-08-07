package com.lakshay.dsplab.dsp

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.tan

/**
 * Coefficients of a rational digital filter,
 *
 *   H(z) = (b0 + b1 z^-1 + ...) / (a0 + a1 z^-1 + ...),  with a0 normalised to 1.
 */
class IirCoefficients(val b: DoubleArray, val a: DoubleArray) {

    init {
        require(b.isNotEmpty()) { "numerator must not be empty" }
        require(a.isNotEmpty()) { "denominator must not be empty" }
        require(a[0] != 0.0) { "a[0] must be non-zero" }
    }

    val order: Int get() = maxOf(b.size, a.size) - 1

    /** H(e^{j*omega}) at digital frequency [omega] in rad/sample. */
    fun responseAt(omega: Double): Complex {
        var num = Complex.ZERO
        for (n in b.indices) num += Complex.expJ(-omega * n) * b[n]
        var den = Complex.ZERO
        for (n in a.indices) den += Complex.expJ(-omega * n) * a[n]
        val d = den.re * den.re + den.im * den.im
        require(d > 0.0) { "denominator vanishes at omega=$omega" }
        return num * den.conjugate() * (1.0 / d)
    }

    /** First [count] samples of the impulse response, by direct recursion. */
    fun impulseResponse(count: Int): DoubleArray {
        require(count > 0) { "count must be positive" }
        val h = DoubleArray(count)
        for (n in 0 until count) {
            var acc = if (n < b.size) b[n] else 0.0
            for (k in 1 until a.size) {
                if (n - k >= 0) acc -= a[k] * h[n - k]
            }
            h[n] = acc / a[0]
        }
        return h
    }

    /** Roots of the denominator, i.e. the poles. |p| < 1 for a stable filter. */
    fun poles(): Array<Complex> = Polynomials.roots(a)

    override fun toString() = "b=${b.toList()}, a=${a.toList()}"
}

/**
 * A filter in factored (zero-pole-gain) form.
 *
 * Worth carrying alongside the expanded coefficients because factoring is a
 * one-way street numerically. Expanding zeros and poles into b and a is exact;
 * recovering them afterwards by root-finding is not, and is catastrophically
 * bad when roots repeat -- a multiplicity-m root can only be located to about
 * eps^(1/m), so the 8-fold zero at z=-1 in a Butterworth lowpass numerator is
 * recoverable to roughly 1e-2. Second-order sections are therefore built from
 * this, never from the coefficients. See CONCEPTS.md.
 */
class Zpk(val zeros: Array<Complex>, val poles: Array<Complex>, val gain: Double) {

    /** Expands to (b, a) coefficients. Exact, up to rounding in the products. */
    fun toCoefficients(): IirCoefficients {
        var num = arrayOf(Complex.ONE)
        for (z in zeros) num = Polynomials.multiply(num, arrayOf(Complex.ONE, -z))
        var den = arrayOf(Complex.ONE)
        for (p in poles) den = Polynomials.multiply(den, arrayOf(Complex.ONE, -p))
        return IirCoefficients(
            b = DoubleArray(num.size) { num[it].re * gain },
            a = DoubleArray(den.size) { den[it].re }
        )
    }
}

/**
 * Butterworth IIR design, by bilinear transform and by impulse invariance.
 *
 * CONVENTIONS (measured against MATLAB R2025a, see CONCEPTS.md):
 *  - Cutoffs for the bilinear designs are NYQUIST-normalised (1.0 == fs/2) and
 *    denote the -3 dB point, matching `butter`.
 *  - `butter` prewarps before transforming: Wa = 2*fs*tan(pi*Wn/2). Without
 *    that step the realised cutoff is displaced, badly so near Nyquist.
 *  - Impulse invariance uses the T-SCALED convention h[n] = T*ha(nT), matching
 *    MATLAB's `impinvar`.
 */
object IirDesign {

    /**
     * Poles of the normalised analog Butterworth prototype (cutoff 1 rad/s).
     *
     * They lie ON the unit circle at angles theta_k = pi*(2k + n - 1)/(2n),
     * k = 1..n -- equally spaced, always in the left half plane, never on the
     * imaginary axis. H(s) = 1 / prod(s - p_k).
     */
    fun butterworthAnalogPoles(order: Int): Array<Complex> {
        require(order >= 1) { "order must be at least 1, got $order" }
        return Array(order) { i ->
            val k = i + 1
            val theta = PI * (2 * k + order - 1) / (2.0 * order)
            Complex(cos(theta), sin(theta))
        }
    }

    /**
     * Residues of H(s) = 1 / prod(s - p_i) at each pole, for distinct poles:
     *
     *   r_i = 1 / prod_{j != i} (p_i - p_j)
     *
     * Butterworth poles are always distinct, so the simple form suffices.
     */
    fun residuesOfUnitNumerator(poles: Array<Complex>): Array<Complex> =
        Array(poles.size) { i ->
            var denom = Complex.ONE
            for (j in poles.indices) if (j != i) denom *= (poles[i] - poles[j])
            Complex.ONE / denom
        }

    /** Analog cutoff that the bilinear transform maps onto digital [cutoffNormalized]. */
    fun prewarpedAnalogCutoff(cutoffNormalized: Double, sampleRateHz: Double): Double {
        requireCutoff(cutoffNormalized)
        require(sampleRateHz > 0) { "sample rate must be positive" }
        return 2.0 * sampleRateHz * tan(PI * cutoffNormalized / 2.0)
    }

    private fun requireCutoff(wn: Double) {
        require(wn > 0.0 && wn < 1.0) {
            "cutoff must lie strictly between 0 and 1 (normalised to Nyquist, " +
                "so 1.0 means fs/2), got $wn"
        }
    }

    /**
     * Butterworth lowpass via prewarping plus the bilinear transform.
     * Equivalent to MATLAB's `butter(order, cutoffNormalized)`.
     */
    fun butterworthLowpassBilinear(order: Int, cutoffNormalized: Double): IirCoefficients =
        butterworthLowpassBilinearZpk(order, cutoffNormalized).toCoefficients()

    /** Lowpass in factored form. Prefer this when second-order sections are wanted. */
    fun butterworthLowpassBilinearZpk(order: Int, cutoffNormalized: Double): Zpk {
        require(order >= 1) { "order must be at least 1, got $order" }
        requireCutoff(cutoffNormalized)

        // fs = 1 is a free choice: prewarping and the bilinear transform use
        // the same fs, so it cancels. MATLAB makes the same choice.
        val fs = 1.0
        val wa = prewarpedAnalogCutoff(cutoffNormalized, fs)
        val analogPoles = butterworthAnalogPoles(order).map { it * wa }

        // s = 2*fs*(1 - z^-1)/(1 + z^-1)  =>  z = (2fs + s)/(2fs - s)
        val k = 2.0 * fs
        val digitalPoles = analogPoles
            .map { s -> (Complex(k, 0.0) + s) / (Complex(k, 0.0) - s) }
            .toTypedArray()

        // The prototype's n zeros at s = infinity map to z = -1.
        val zeros = Array(order) { Complex(-1.0, 0.0) }
        return normalisedZpk(zeros, digitalPoles, normaliseAt = 0.0)
    }

    /**
     * Butterworth highpass via the analog lowpass-to-highpass transformation
     * s -> Wa/s, then the bilinear transform. The prototype's zeros at infinity
     * move to s = 0, which maps to z = +1.
     */
    fun butterworthHighpassBilinear(order: Int, cutoffNormalized: Double): IirCoefficients =
        butterworthHighpassBilinearZpk(order, cutoffNormalized).toCoefficients()

    /** Highpass in factored form. */
    fun butterworthHighpassBilinearZpk(order: Int, cutoffNormalized: Double): Zpk {
        require(order >= 1) { "order must be at least 1, got $order" }
        requireCutoff(cutoffNormalized)

        val fs = 1.0
        val wa = prewarpedAnalogCutoff(cutoffNormalized, fs)
        // Lowpass pole p becomes Wa/p under s -> Wa/s.
        val analogPoles = butterworthAnalogPoles(order).map { Complex(wa, 0.0) / it }

        val k = 2.0 * fs
        val digitalPoles = analogPoles
            .map { s -> (Complex(k, 0.0) + s) / (Complex(k, 0.0) - s) }
            .toTypedArray()
        val zeros = Array(order) { Complex(1.0, 0.0) }
        return normalisedZpk(zeros, digitalPoles, normaliseAt = PI)
    }

    /**
     * Butterworth lowpass by impulse invariance.
     *
     * [cutoffRadPerSec] is the ANALOG cutoff in rad/s -- deliberately not a
     * normalised digital frequency, because impulse invariance performs no
     * prewarping and the analog filter is the thing being sampled. The digital
     * response is therefore an aliased copy of the analog one, which is exactly
     * why the method is unsuitable for filters with significant energy above
     * fs/2 (and unusable for highpass).
     *
     * Uses the T-scaled convention h[n] = T*ha(nT), matching MATLAB `impinvar`:
     *
     *   H(z) = sum_i  T*r_i / (1 - e^{p_i T} z^-1)
     */
    fun butterworthLowpassImpulseInvariant(
        order: Int,
        cutoffRadPerSec: Double,
        sampleRateHz: Double
    ): IirCoefficients {
        require(order >= 1) { "order must be at least 1, got $order" }
        require(cutoffRadPerSec > 0) { "analog cutoff must be positive, got $cutoffRadPerSec" }
        require(sampleRateHz > 0) { "sample rate must be positive, got $sampleRateHz" }

        val t = 1.0 / sampleRateHz
        val poles = butterworthAnalogPoles(order).map { it * cutoffRadPerSec }.toTypedArray()

        // Residues of 1/prod(s-p) scale by Wc^(n-1) when the poles are scaled
        // by Wc, and the numerator gains Wc^n, so overall r_i picks up Wc.
        val protoResidues = residuesOfUnitNumerator(butterworthAnalogPoles(order))
        val residues = Array(order) { protoResidues[it] * cutoffRadPerSec }

        // Digital poles e^{p T}, and the partial-fraction sum recombined into
        // a single rational function:
        //   B(z) = sum_i T*r_i * prod_{j != i} (1 - d_j z^-1)
        //   A(z) = prod_i (1 - d_i z^-1)
        val d = Array(order) { Complex.expJ(poles[it].im * t) * exp(poles[it].re * t) }

        var denom = arrayOf(Complex.ONE)
        for (di in d) denom = Polynomials.multiply(denom, arrayOf(Complex.ONE, -di))

        var numer = Array(order) { Complex.ZERO }
        for (i in 0 until order) {
            var term = arrayOf(Complex.ONE)
            for (j in 0 until order) {
                if (j != i) term = Polynomials.multiply(term, arrayOf(Complex.ONE, -d[j]))
            }
            val weight = residues[i] * t
            for (m in term.indices) numer[m] += term[m] * weight
        }

        // Conjugate pole pairs make both polynomials real; discard the residual
        // imaginary parts, which are rounding only.
        //
        // The partial-fraction sum has numerator degree order-1, so b is one
        // shorter than a. MATLAB's impinvar pads with a TRAILING zero to make
        // both length order+1; matching that keeps fixture comparisons literal
        // and is the usual convention for (b, a) pairs.
        return IirCoefficients(
            b = DoubleArray(denom.size) { if (it < numer.size) numer[it].re else 0.0 },
            a = DoubleArray(denom.size) { denom[it].re }
        )
    }

    /**
     * Zeros and poles with the gain chosen so |H| = 1 at digital frequency
     * [normaliseAt] -- DC for a lowpass, Nyquist for a highpass.
     */
    private fun normalisedZpk(
        zeros: Array<Complex>,
        poles: Array<Complex>,
        normaliseAt: Double
    ): Zpk {
        val raw = Zpk(zeros, poles, 1.0).toCoefficients().responseAt(normaliseAt).abs()
        require(raw > 1e-15) { "cannot normalise: gain at omega=$normaliseAt is $raw" }
        return Zpk(zeros, poles, 1.0 / raw)
    }
}
