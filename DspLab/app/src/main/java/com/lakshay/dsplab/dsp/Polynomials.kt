package com.lakshay.dsplab.dsp

import kotlin.math.pow

/**
 * Minimal complex polynomial arithmetic, enough for filter design.
 *
 * Coefficients are in DESCENDING powers throughout: `[c0, c1, ..., cn]` means
 * c0*x^n + c1*x^(n-1) + ... + cn. That matches the digital-filter convention
 * where `a = [a0, a1, ..., an]` denotes a0 + a1*z^-1 + ... + an*z^-n, since
 * multiplying through by z^n gives exactly this polynomial in z.
 */
object Polynomials {

    /** Convolution of coefficient sequences, i.e. polynomial multiplication. */
    fun multiply(p: Array<Complex>, q: Array<Complex>): Array<Complex> {
        val out = Array(p.size + q.size - 1) { Complex.ZERO }
        for (i in p.indices) {
            for (j in q.indices) {
                out[i + j] += p[i] * q[j]
            }
        }
        return out
    }

    /** Horner evaluation. */
    fun evaluate(coeffs: Array<Complex>, x: Complex): Complex {
        var acc = Complex.ZERO
        for (c in coeffs) acc = acc * x + c
        return acc
    }

    /**
     * Roots of a real polynomial, by Durand-Kerner (Weierstrass) iteration.
     *
     * All roots are refined simultaneously:
     *   z_i <- z_i - p(z_i) / prod_{j != i} (z_i - z_j)
     *
     * Chosen over a companion-matrix eigensolver because it is a few dozen
     * lines with no matrix machinery, and filter denominators here are of low
     * degree. Starting points are spread around a spiral so no two iterates
     * begin equal, which would make the update singular.
     */
    fun roots(coeffs: DoubleArray, maxIterations: Int = 500, tolerance: Double = 1e-14): Array<Complex> {
        // Drop any leading zeros -- they do not contribute roots.
        val trimmed = coeffs.dropWhile { it == 0.0 }
        require(trimmed.isNotEmpty()) { "polynomial is identically zero" }
        val degree = trimmed.size - 1
        if (degree == 0) return emptyArray()

        // Monic form, which is what the iteration assumes.
        val lead = trimmed[0]
        val monic = Array(trimmed.size) { Complex(trimmed[it] / lead, 0.0) }

        val seed = Complex(0.4, 0.9)
        var z = Array(degree) { i ->
            Complex(seed.re, seed.im).let { s ->
                var acc = Complex.ONE
                repeat(i) { acc *= s }
                acc
            }
        }

        repeat(maxIterations) {
            var maxShift = 0.0
            val next = Array(degree) { i ->
                var denom = Complex.ONE
                for (j in 0 until degree) if (j != i) denom *= (z[i] - z[j])
                if (denom.abs() < 1e-300) {
                    z[i]
                } else {
                    val delta = evaluate(monic, z[i]) / denom
                    if (delta.abs() > maxShift) maxShift = delta.abs()
                    z[i] - delta
                }
            }
            z = next
            if (maxShift < tolerance) return z
        }
        return z
    }

    /** Largest |root|. For a denominator this is the stability margin: < 1 is stable. */
    fun spectralRadius(coeffs: DoubleArray): Double =
        roots(coeffs).maxOfOrNull { it.abs() } ?: 0.0
}
