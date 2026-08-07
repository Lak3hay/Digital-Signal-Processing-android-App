package com.lakshay.dsplab.dsp

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Radix-2 Cooley-Tukey FFT -- both decimation-in-time and decimation-in-frequency.
 *
 * Same convention as [Dft] (MATLAB/Proakis):
 *   forward:  X[k] = sum x[n] e^{-j2*pi*k*n/N}        (no scaling)
 *   inverse:  x[n] = (1/N) sum X[k] e^{+j2*pi*k*n/N}  (1/N here)
 *
 * Both variants are kept rather than one, for two reasons. The syllabus (CO-2)
 * asks for both, and they are independent factorisations -- so their agreement
 * is real evidence, in a way that one implementation agreeing with itself
 * would not be.
 *
 * Structure, for the record (the two are mirror images):
 *   DIT -- bit-reverse the input, then butterflies from short to long spans.
 *          Twiddles multiply the *second* operand before the add/subtract.
 *   DIF -- butterflies from long to short spans on natural-order input,
 *          twiddles applied *after* the add/subtract, then bit-reverse output.
 *
 * Both are O(N log N) against the naive O(N^2), and both are in fact *more*
 * accurate than the naive DFT at large N: error accumulates over log2(N)
 * stages rather than N summed terms.
 */
object Fft {

    // ---------------------------------------------------------------- public

    /** Forward FFT of a real signal. Uses DIT. */
    fun forward(x: DoubleArray): Array<Complex> = forwardDit(Complex.fromReal(x))

    /** Forward FFT of a complex signal. Uses DIT. */
    fun forward(x: Array<Complex>): Array<Complex> = forwardDit(x)

    /** Decimation-in-time radix-2 FFT. Output in natural order. */
    fun forwardDit(x: Array<Complex>): Array<Complex> {
        requirePowerOfTwo(x.size)
        return ditInPlace(bitReverseCopy(x), inverse = false)
    }

    /** Decimation-in-frequency radix-2 FFT. Output in natural order. */
    fun forwardDif(x: Array<Complex>): Array<Complex> {
        requirePowerOfTwo(x.size)
        return bitReverseInPlace(difInPlace(x.copyOf(), inverse = false))
    }

    /**
     * Inverse FFT, with the 1/N scaling.
     *
     * Uses the conjugate identity: ifft(X) = conj(fft(conj(X))) / N. This reuses
     * the forward butterflies rather than duplicating them with flipped signs,
     * so there is only one place a twiddle can be wrong.
     */
    fun inverse(spectrum: Array<Complex>): Array<Complex> {
        requirePowerOfTwo(spectrum.size)
        val n = spectrum.size
        val conjugated = Array(n) { spectrum[it].conjugate() }
        val transformed = ditInPlace(bitReverseCopy(conjugated), inverse = false)
        val scale = 1.0 / n
        return Array(n) { transformed[it].conjugate() * scale }
    }

    /** True for 1, 2, 4, 8, ... A power of two has exactly one bit set. */
    fun isPowerOfTwo(n: Int): Boolean = n > 0 && (n and (n - 1)) == 0

    // --------------------------------------------------------------- private

    private fun requirePowerOfTwo(n: Int) {
        require(n > 0) { "FFT of an empty sequence is undefined" }
        require(isPowerOfTwo(n)) {
            "radix-2 FFT requires a length that is a power of two, got $n"
        }
    }

    /** Reverses the low log2(n) bits of [i]. */
    private fun reverseBits(i: Int, bits: Int): Int {
        var v = i
        var r = 0
        repeat(bits) {
            r = (r shl 1) or (v and 1)
            v = v shr 1
        }
        return r
    }

    private fun log2Exact(n: Int): Int = Integer.numberOfTrailingZeros(n)

    private fun bitReverseCopy(x: Array<Complex>): Array<Complex> {
        val n = x.size
        val bits = log2Exact(n)
        return Array(n) { x[reverseBits(it, bits)] }
    }

    private fun bitReverseInPlace(x: Array<Complex>): Array<Complex> {
        val n = x.size
        val bits = log2Exact(n)
        for (i in 0 until n) {
            val j = reverseBits(i, bits)
            if (j > i) {
                val t = x[i]; x[i] = x[j]; x[j] = t
            }
        }
        return x
    }

    /** Twiddle e^{-j2*pi*k/n}, or e^{+j...} when [inverse]. */
    private fun twiddle(k: Int, n: Int, inverse: Boolean): Complex {
        val sign = if (inverse) 1.0 else -1.0
        val angle = sign * 2.0 * PI * k / n
        return Complex(cos(angle), sin(angle))
    }

    /**
     * Decimation in time. Expects bit-reversed input, produces natural order.
     * Butterfly spans grow 2, 4, 8, ... N.
     */
    private fun ditInPlace(a: Array<Complex>, inverse: Boolean): Array<Complex> {
        val n = a.size
        var span = 2
        while (span <= n) {
            val half = span / 2
            for (start in 0 until n step span) {
                for (k in 0 until half) {
                    val w = twiddle(k, span, inverse)
                    val even = a[start + k]
                    // Twiddle multiplies the odd half BEFORE the add/subtract.
                    val odd = a[start + k + half] * w
                    a[start + k] = even + odd
                    a[start + k + half] = even - odd
                }
            }
            span = span shl 1
        }
        return a
    }

    /**
     * Decimation in frequency. Expects natural-order input, produces
     * bit-reversed output. Butterfly spans shrink N, N/2, ... 2.
     */
    private fun difInPlace(a: Array<Complex>, inverse: Boolean): Array<Complex> {
        val n = a.size
        var span = n
        while (span >= 2) {
            val half = span / 2
            for (start in 0 until n step span) {
                for (k in 0 until half) {
                    val w = twiddle(k, span, inverse)
                    val top = a[start + k]
                    val bottom = a[start + k + half]
                    a[start + k] = top + bottom
                    // Twiddle applied AFTER the subtraction -- this is the
                    // structural difference from DIT.
                    a[start + k + half] = (top - bottom) * w
                }
            }
            span = span shr 1
        }
        return a
    }
}
