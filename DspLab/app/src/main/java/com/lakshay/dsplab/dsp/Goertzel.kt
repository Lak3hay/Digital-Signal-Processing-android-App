package com.lakshay.dsplab.dsp

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Goertzel algorithm -- a single DFT bin in O(N), using a second-order IIR
 * recurrence instead of a full transform.
 *
 * Not an approximation: for an integer bin k it returns exactly what
 * [Dft.forward] returns at index k. Same convention (MATLAB/Proakis),
 * X[k] = sum x[n] e^{-j2*pi*k*n/N}, unscaled.
 *
 * Worth having when only a few frequencies matter. DTMF decoding is the
 * classic case: eight known tones, so eight O(N) evaluations cost far less
 * than an N log N FFT whose other bins are discarded.
 *
 * THE RECURRENCE:
 *   s[n] = x[n] + 2cos(w)*s[n-1] - s[n-2],   s[-1] = s[-2] = 0,  w = 2*pi*k/N
 *   X[k] = s[N] - e^{-jw} * s[N-1]
 *
 * Note the evaluation point is n = N, not n = N-1. The recurrence therefore
 * runs for one step beyond the data, with a zero input. Stopping at N-1
 * instead leaves the answer short by a factor e^{+j2*pi*k/N} -- correct at
 * k=0, which is exactly why that error survives casual testing. Hand-checked
 * with x=[0,1,0,0], k=1, N=4: the true X[1] is -j, the truncated form gives -1.
 */
object Goertzel {

    /**
     * X[k] for integer bin [k], 0 <= k < N.
     *
     * @return the same complex value [Dft.forward] would produce at index k.
     */
    fun singleBin(x: DoubleArray, k: Int): Complex {
        require(x.isNotEmpty()) { "Goertzel of an empty signal is undefined" }
        require(k in x.indices) { "bin k=$k out of range for N=${x.size}" }
        // Here w*N = 2*pi*k exactly, so the resonator's e^{jwN} factor is
        // identically 1 and needs no removal. Skipping it keeps this path free
        // of the small rounding a cos/sin of a large angle would introduce.
        return resonator(x, 2.0 * PI * k / x.size)
    }

    /**
     * Response at an arbitrary frequency, which need not land on a DFT bin.
     *
     * This is something the bin grid cannot express, and it is what makes
     * Goertzel practical for DTMF: 697 Hz at fs=8000 with N=205 sits at
     * k = 17.86, between bins.
     */
    fun singleBinAtFrequency(x: DoubleArray, frequencyHz: Double, sampleRateHz: Double): Complex {
        require(x.isNotEmpty()) { "Goertzel of an empty signal is undefined" }
        require(sampleRateHz > 0) { "sample rate must be positive, got $sampleRateHz" }
        val w = 2.0 * PI * frequencyHz / sampleRateHz
        // The resonator yields e^{jwN} * X(w), and that factor is unity ONLY
        // when w*N is a multiple of 2*pi -- that is, only exactly on a bin.
        // Off-bin it is a genuine phase rotation and must be divided out.
        // Magnitude is unaffected either way, so a detector that only looks at
        // |X| would never notice this missing correction.
        return resonator(x, w) * Complex.expJ(-w * x.size)
    }

    /**
     * |X[k]|^2 without forming the complex result.
     *
     *   |X[k]|^2 = s[N-1]^2 + s[N-2]^2 - 2cos(w)*s[N-1]*s[N-2]
     *
     * Uses the state after N iterations rather than N+1: the missing factor
     * e^{+jw} has unit magnitude, so it cannot affect a magnitude. Cheaper than
     * [singleBin] when only energy matters, as in tone detection.
     */
    fun magnitudeSquared(x: DoubleArray, k: Int): Double {
        require(x.isNotEmpty()) { "Goertzel of an empty signal is undefined" }
        require(k in x.indices) { "bin k=$k out of range for N=${x.size}" }

        val w = 2.0 * PI * k / x.size
        val coeff = 2.0 * cos(w)

        var s1 = 0.0
        var s2 = 0.0
        for (sample in x) {
            val s = sample + coeff * s1 - s2
            s2 = s1
            s1 = s
        }
        return s1 * s1 + s2 * s2 - coeff * s1 * s2
    }

    /**
     * The resonator output y[N], for digital frequency w in rad/sample.
     *
     * Returns e^{jwN} * X(w), NOT X(w). The filter's impulse response is
     * h[n] = e^{jwn}, so convolution leaves a leading phase factor. Callers
     * must divide it out unless w*N is a multiple of 2*pi.
     */
    private fun resonator(x: DoubleArray, w: Double): Complex {
        val cw = cos(w)
        val sw = sin(w)
        val coeff = 2.0 * cw

        var s1 = 0.0 // s[n-1]
        var s2 = 0.0 // s[n-2]
        for (sample in x) {
            val s = sample + coeff * s1 - s2
            s2 = s1
            s1 = s
        }
        // One further step with zero input, advancing the evaluation to n = N.
        val sN = coeff * s1 - s2
        val sNm1 = s1

        // X = s[N] - e^{-jw} s[N-1] = (s[N] - cos(w) s[N-1]) + j sin(w) s[N-1]
        return Complex(sN - cw * sNm1, sw * sNm1)
    }
}
