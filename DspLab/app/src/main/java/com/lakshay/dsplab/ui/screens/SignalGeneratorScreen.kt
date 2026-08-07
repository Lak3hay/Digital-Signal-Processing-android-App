package com.lakshay.dsplab.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lakshay.dsplab.dsp.Fft
import com.lakshay.dsplab.dsp.SignalGen
import com.lakshay.dsplab.dsp.magnitudes
import com.lakshay.dsplab.ui.charts.ChartCaption
import com.lakshay.dsplab.ui.charts.SpectrumPlot
import com.lakshay.dsplab.ui.charts.TimePlot
import com.lakshay.dsplab.ui.components.ChoiceRow
import com.lakshay.dsplab.ui.components.InfoCard
import com.lakshay.dsplab.ui.components.IntSlider
import com.lakshay.dsplab.ui.components.SectionTitle
import com.lakshay.dsplab.ui.components.ValueSlider

enum class Waveform { SINE, SQUARE, SAWTOOTH, CHIRP, NOISE, TWO_TONE }

/**
 * CO-1 -- Signal Generator.
 *
 * The entry point for everything else: choose a waveform, see it in time and
 * in frequency. The square and sawtooth cases are the useful ones to dwell on,
 * since their harmonic series is visible in the spectrum immediately.
 */
@Composable
fun SignalGeneratorScreen() {
    var waveform by remember { mutableStateOf(Waveform.SINE) }
    var frequency by remember { mutableStateOf(500.0) }
    var amplitude by remember { mutableStateOf(1.0) }
    var length by remember { mutableStateOf(1024) }
    val sampleRate = 8000.0

    val signal = when (waveform) {
        Waveform.SINE -> SignalGen.sine(length, frequency, sampleRate, amplitude)
        Waveform.SQUARE -> SignalGen.square(length, frequency, sampleRate, amplitude = amplitude)
        Waveform.SAWTOOTH -> SignalGen.sawtooth(length, frequency, sampleRate, amplitude)
        Waveform.CHIRP -> SignalGen.chirp(length, frequency, frequency * 6, sampleRate, amplitude)
        Waveform.NOISE -> SignalGen.whiteNoise(length, seed = 7, amplitude = amplitude)
        Waveform.TWO_TONE -> SignalGen.sumOfSines(
            length,
            doubleArrayOf(frequency, frequency * 3),
            doubleArrayOf(amplitude, amplitude * 0.4),
            sampleRate
        )
    }

    // Power-of-two block for the FFT, taken from the head of the signal.
    val fftSize = 1024
    val block = DoubleArray(fftSize) { if (it < signal.size) signal[it] else 0.0 }
    val spectrum = Fft.forward(block).magnitudes().copyOfRange(0, fftSize / 2)

    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        InfoCard(
            "Every other screen starts from a signal made here. Watch the spectrum as you " +
                "change waveform: a sine gives one line, while square and sawtooth show a " +
                "harmonic series -- the odd harmonics only for a square wave."
        )

        ChoiceRow(
            label = "Waveform",
            options = Waveform.entries.toList(),
            selected = waveform,
            onSelect = { waveform = it },
            display = { it.name.lowercase().replace('_', ' ') }
        )
        ValueSlider("Frequency", frequency, 50f..3500f, { frequency = it }, " Hz", 0)
        ValueSlider("Amplitude", amplitude, 0.1f..2f, { amplitude = it }, "", 2)
        IntSlider("Samples shown", length, 128, 4096, { length = it }, step = 128)

        SectionTitle("Time domain")
        TimePlot(
            samples = signal.copyOfRange(0, minOf(signal.size, 512)),
            title = "x[n]",
            subtitle = "first ${minOf(signal.size, 512)} samples at fs = ${sampleRate.toInt()} Hz"
        )

        SectionTitle("Frequency domain")
        SpectrumPlot(
            magnitudes = spectrum,
            title = "|X(k)|",
            subtitle = "1024-point FFT, magnitude in dB",
            decibels = true
        )
        ChartCaption("0 Hz at the left, ${(sampleRate / 2).toInt()} Hz (Nyquist) at the right")
    }
}
