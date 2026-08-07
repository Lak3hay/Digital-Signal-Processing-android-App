package com.lakshay.dsplab.dsp

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Naive O(N^2) Discrete Fourier Transform.
 *
 * This is the *reference* implementation. It is deliberately a direct
 * transcription of the definition, with no cleverness, because its job is to
 * be obviously correct rather than fast. Fft.kt will be checked against it --
 * two independently written implementations agreeing is real evidence, whereas
 * one implementation agreeing with itself is not.
 *
 * CONVENTION (MATLAB / Proakis):
 *   forward:  X[k] = sum_{n=0}^{N-1} x[n] e^{-j2*pi*k*n/N}       (no scaling)
 *   inverse:  x[n] = (1/N) sum_{k=0}^{N-1} X[k] e^{+j2*pi*k*n/N} (1/N here)
 *
 * The asymmetric 1/N is MATLAB's choice and Proakis's. Some textbooks split it
 * as 1/sqrt(N) on both sides. A result that is off by a uniform factor of N is
 * this convention, not an arithmetic bug -- see CONCEPTS.md.
 */
object Dft {

    /** Forward DFT of a real-valued signal. */
    fun forward(x: DoubleArray): Array<Complex> = forward(Complex.fromReal(x))

    /** Forward DFT of a complex-valued signal. */
    fun forward(x: Array<Complex>): Array<Complex> = transform(x, inverse = false)

    /** Inverse DFT. Applies the 1/N scaling. */
    fun inverse(spectrum: Array<Complex>): Array<Complex> = transform(spectrum, inverse = true)

    private fun transform(input: Array<Complex>, inverse: Boolean): Array<Complex> {
        val n = input.size
        require(n > 0) { "DFT of an empty sequence is undefined" }

        // Forward uses e^{-j...}, inverse uses e^{+j...}.
        val sign = if (inverse) 1.0 else -1.0
        val scale = if (inverse) 1.0 / n else 1.0

        return Array(n) { outer ->
            var sumRe = 0.0
            var sumIm = 0.0
            for (i in 0 until n) {
                // Reduce the product modulo N before forming the angle. Without
                // this, k*i grows to N^2 and the angle loses precision to
                // rounding for large N; with it the angle always lies in
                // [0, 2*pi). Long avoids Int overflow past N = 46341.
                val m = (outer.toLong() * i.toLong()) % n
                val angle = sign * 2.0 * PI * m.toDouble() / n
                val c = cos(angle)
                val s = sin(angle)
                val xr = input[i].re
                val xi = input[i].im
                sumRe += xr * c - xi * s
                sumIm += xr * s + xi * c
            }
            Complex(sumRe * scale, sumIm * scale)
        }
    }
}
