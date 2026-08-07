package com.lakshay.dsplab.dsp

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * A complex number.
 *
 * PURE KOTLIN -- no android.* imports. See DEVELOPMENT.md: this invariant is what
 * lets every DSP kernel run under plain JVM unit tests in milliseconds.
 */
data class Complex(val re: Double, val im: Double) {

    operator fun plus(other: Complex) = Complex(re + other.re, im + other.im)

    operator fun minus(other: Complex) = Complex(re - other.re, im - other.im)

    operator fun times(other: Complex) = Complex(
        re * other.re - im * other.im,
        re * other.im + im * other.re
    )

    operator fun times(scalar: Double) = Complex(re * scalar, im * scalar)

    operator fun div(other: Complex): Complex {
        val d = other.re * other.re + other.im * other.im
        require(d != 0.0) { "division by zero complex number" }
        return Complex(
            (re * other.re + im * other.im) / d,
            (im * other.re - re * other.im) / d
        )
    }

    operator fun unaryMinus() = Complex(-re, -im)

    fun conjugate() = Complex(re, -im)

    /** Magnitude |z|. Uses hypot, which avoids overflow when re or im is large. */
    fun abs() = hypot(re, im)

    /** Argument arg(z) in radians, in (-pi, pi]. */
    fun phase() = atan2(im, re)

    override fun toString() =
        if (im >= 0) "%.6f+%.6fj".format(re, im) else "%.6f-%.6fj".format(re, -im)

    companion object {
        val ZERO = Complex(0.0, 0.0)
        val ONE = Complex(1.0, 0.0)

        /** e^{j*theta} = cos(theta) + j*sin(theta). */
        fun expJ(theta: Double) = Complex(cos(theta), sin(theta))

        /** Wraps a real-valued signal as complex, with zero imaginary part. */
        fun fromReal(x: DoubleArray) = Array(x.size) { Complex(x[it], 0.0) }
    }
}

/** Real parts of a complex array, as a primitive DoubleArray. */
fun Array<Complex>.realParts() = DoubleArray(size) { this[it].re }

/** Magnitudes |X[k]|, as a primitive DoubleArray. */
fun Array<Complex>.magnitudes() = DoubleArray(size) { this[it].abs() }
