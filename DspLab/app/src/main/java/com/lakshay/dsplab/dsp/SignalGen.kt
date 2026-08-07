package com.lakshay.dsplab.dsp

import java.util.Random
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/**
 * Test-signal generation.
 *
 * Conventions match MATLAB (verified against R2025a):
 *  - `square` begins at +1 and is high for the first `duty` fraction.
 *  - `sawtooth` begins at -1 and ramps to +1 across each period.
 *  - `chirp` is cos(2*pi*(f0*t + (f1-f0)/(2T)*t^2)), zero initial phase.
 */
object SignalGen {

    private fun requireLength(n: Int) =
        require(n > 0) { "signal length must be positive, got $n" }

    private fun requireRate(fs: Double) =
        require(fs > 0.0) { "sample rate must be positive, got $fs" }

    /** amplitude * sin(2*pi*f*n/fs + phase). */
    fun sine(
        length: Int,
        frequencyHz: Double,
        sampleRateHz: Double,
        amplitude: Double = 1.0,
        phaseRad: Double = 0.0
    ): DoubleArray {
        requireLength(length); requireRate(sampleRateHz)
        return DoubleArray(length) {
            amplitude * sin(2.0 * PI * frequencyHz * it / sampleRateHz + phaseRad)
        }
    }

    /** amplitude * cos(2*pi*f*n/fs + phase). */
    fun cosine(
        length: Int,
        frequencyHz: Double,
        sampleRateHz: Double,
        amplitude: Double = 1.0,
        phaseRad: Double = 0.0
    ): DoubleArray {
        requireLength(length); requireRate(sampleRateHz)
        return DoubleArray(length) {
            amplitude * cos(2.0 * PI * frequencyHz * it / sampleRateHz + phaseRad)
        }
    }

    /**
     * Square wave, +1 for the first [dutyPercent] of each period then -1.
     * Starts high, matching MATLAB's `square`.
     */
    fun square(
        length: Int,
        frequencyHz: Double,
        sampleRateHz: Double,
        dutyPercent: Double = 50.0,
        amplitude: Double = 1.0
    ): DoubleArray {
        requireLength(length); requireRate(sampleRateHz)
        require(dutyPercent > 0.0 && dutyPercent < 100.0) {
            "duty cycle must lie strictly between 0 and 100, got $dutyPercent"
        }
        val duty = dutyPercent / 100.0
        return DoubleArray(length) {
            val phase = frequencyHz * it / sampleRateHz
            val frac = phase - floor(phase)
            if (frac < duty) amplitude else -amplitude
        }
    }

    /** Sawtooth ramping from -1 to +1 across each period, matching MATLAB. */
    fun sawtooth(
        length: Int,
        frequencyHz: Double,
        sampleRateHz: Double,
        amplitude: Double = 1.0
    ): DoubleArray {
        requireLength(length); requireRate(sampleRateHz)
        return DoubleArray(length) {
            val phase = frequencyHz * it / sampleRateHz
            val frac = phase - floor(phase)
            amplitude * (2.0 * frac - 1.0)
        }
    }

    /**
     * Linear chirp sweeping [startHz] to [endHz] across the whole signal.
     *
     * Instantaneous frequency is f(t) = f0 + (f1-f0)*t/T, so the phase is its
     * integral, 2*pi*(f0*t + (f1-f0)/(2T)*t^2). Differentiating the phase --
     * not multiplying the instantaneous frequency by t -- is the step that is
     * easy to get wrong, and it produces a sweep at half the intended rate.
     */
    fun chirp(
        length: Int,
        startHz: Double,
        endHz: Double,
        sampleRateHz: Double,
        amplitude: Double = 1.0
    ): DoubleArray {
        requireLength(length); requireRate(sampleRateHz)
        val duration = (length - 1) / sampleRateHz
        require(duration > 0.0) { "chirp needs at least two samples" }
        val k = (endHz - startHz) / (2.0 * duration)
        return DoubleArray(length) {
            val t = it / sampleRateHz
            amplitude * cos(2.0 * PI * (startHz * t + k * t * t))
        }
    }

    /** Uniform white noise on [-amplitude, amplitude]. Seeded, so runs reproduce. */
    fun whiteNoise(length: Int, seed: Int = 0, amplitude: Double = 1.0): DoubleArray {
        requireLength(length)
        val rnd = Random(seed.toLong())
        return DoubleArray(length) { amplitude * (rnd.nextDouble() * 2.0 - 1.0) }
    }

    /** Unit impulse at [position], zero elsewhere. */
    fun impulse(length: Int, position: Int = 0, amplitude: Double = 1.0): DoubleArray {
        requireLength(length)
        require(position in 0 until length) { "position $position outside 0..${length - 1}" }
        return DoubleArray(length) { if (it == position) amplitude else 0.0 }
    }

    /** Unit step turning on at [position]. */
    fun step(length: Int, position: Int = 0, amplitude: Double = 1.0): DoubleArray {
        requireLength(length)
        require(position in 0 until length) { "position $position outside 0..${length - 1}" }
        return DoubleArray(length) { if (it >= position) amplitude else 0.0 }
    }

    /** Superposition of sinusoids, one amplitude per frequency. */
    fun sumOfSines(
        length: Int,
        frequenciesHz: DoubleArray,
        amplitudes: DoubleArray,
        sampleRateHz: Double
    ): DoubleArray {
        requireLength(length); requireRate(sampleRateHz)
        require(frequenciesHz.size == amplitudes.size) {
            "got ${frequenciesHz.size} frequencies but ${amplitudes.size} amplitudes"
        }
        require(frequenciesHz.isNotEmpty()) { "need at least one component" }

        val out = DoubleArray(length)
        for (c in frequenciesHz.indices) {
            for (n in 0 until length) {
                out[n] += amplitudes[c] * sin(2.0 * PI * frequenciesHz[c] * n / sampleRateHz)
            }
        }
        return out
    }
}
