package com.lakshay.dsplab.dsp

import kotlin.math.PI
import kotlin.math.cos

/**
 * Which of the two standard definitions a window uses.
 *
 * The only difference is the divisor in the cosine argument, but it changes
 * every coefficient slightly -- small enough to look like rounding, which is
 * what makes it a trap worth naming explicitly.
 *
 *  - [SYMMETRIC] divides by N-1. Satisfies w[n] == w[N-1-n]. Use for FIR
 *    filter design, where linear phase depends on exact symmetry.
 *  - [PERIODIC] divides by N. Equals the first N samples of the symmetric
 *    window of length N+1. Use for spectral analysis, where the window is
 *    conceptually one period of an infinite periodic sequence.
 *
 * MATLAB spells these `hamming(N)` and `hamming(N,'periodic')`.
 */
enum class WindowSymmetry { SYMMETRIC, PERIODIC }

enum class WindowType { RECTANGULAR, HANN, HAMMING, BLACKMAN }

/**
 * Standard window functions.
 *
 * Every generating function takes [WindowSymmetry] as a REQUIRED argument --
 * deliberately no default. DEVELOPMENT.md requires the convention to be stated
 * explicitly rather than assumed, and a default is exactly how an assumption
 * gets made silently. The compiler now forces the choice at every call site.
 *
 * All coefficients match MATLAB R2025a; see WindowsTest and CONCEPTS.md.
 */
object Windows {

    /**
     * Generalised cosine window:
     *   w[n] = a0 - a1*cos(2*pi*n/D) + a2*cos(4*pi*n/D)
     * with D = N-1 for symmetric, N for periodic.
     */
    private fun cosineWindow(
        n: Int,
        symmetry: WindowSymmetry,
        a0: Double,
        a1: Double,
        a2: Double
    ): DoubleArray {
        require(n > 0) { "window length must be positive, got $n" }
        // N=1 would divide by zero in the symmetric form. MATLAB returns 1;
        // matching it keeps a NaN out of any spectrum computed downstream.
        if (n == 1) return doubleArrayOf(1.0)

        val d = when (symmetry) {
            WindowSymmetry.SYMMETRIC -> (n - 1).toDouble()
            WindowSymmetry.PERIODIC -> n.toDouble()
        }
        return DoubleArray(n) { i ->
            a0 - a1 * cos(2.0 * PI * i / d) + a2 * cos(4.0 * PI * i / d)
        }
    }

    /** All ones. No tapering -- the implicit window when none is applied. */
    fun rectangular(n: Int): DoubleArray {
        require(n > 0) { "window length must be positive, got $n" }
        return DoubleArray(n) { 1.0 }
    }

    /** Hann (raised cosine). Endpoints are zero. */
    fun hann(n: Int, symmetry: WindowSymmetry) =
        cosineWindow(n, symmetry, 0.5, 0.5, 0.0)

    /** Hamming. Endpoints are 0.08, not zero -- that is what distinguishes it from Hann. */
    fun hamming(n: Int, symmetry: WindowSymmetry) =
        cosineWindow(n, symmetry, 0.54, 0.46, 0.0)

    /**
     * Blackman, using the rounded 0.42 / 0.5 / 0.08 coefficients that MATLAB
     * uses. The "exact" Blackman (7938/18608, 9240/18608, 1430/18608) differs
     * by roughly 1e-2, which is far too large to be mistaken for rounding.
     */
    fun blackman(n: Int, symmetry: WindowSymmetry) =
        cosineWindow(n, symmetry, 0.42, 0.5, 0.08)

    /** Dispatch by [WindowType], for UI code driven by a dropdown. */
    fun window(type: WindowType, n: Int, symmetry: WindowSymmetry): DoubleArray = when (type) {
        WindowType.RECTANGULAR -> rectangular(n)
        WindowType.HANN -> hann(n, symmetry)
        WindowType.HAMMING -> hamming(n, symmetry)
        WindowType.BLACKMAN -> blackman(n, symmetry)
    }

    /** Element-wise x[n]*w[n]. Lengths must match. */
    fun apply(x: DoubleArray, w: DoubleArray): DoubleArray {
        require(x.size == w.size) {
            "signal length ${x.size} does not match window length ${w.size}"
        }
        return DoubleArray(x.size) { x[it] * w[it] }
    }
}
