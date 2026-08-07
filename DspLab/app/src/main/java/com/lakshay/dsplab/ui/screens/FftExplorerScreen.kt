package com.lakshay.dsplab.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lakshay.dsplab.dsp.Dft
import com.lakshay.dsplab.dsp.Fft
import com.lakshay.dsplab.dsp.Goertzel
import com.lakshay.dsplab.dsp.SignalGen
import com.lakshay.dsplab.dsp.WindowSymmetry
import com.lakshay.dsplab.dsp.WindowType
import com.lakshay.dsplab.dsp.Windows
import com.lakshay.dsplab.dsp.magnitudes
import com.lakshay.dsplab.ui.charts.ChartCaption
import com.lakshay.dsplab.ui.charts.SpectrumPlot
import com.lakshay.dsplab.ui.charts.TimePlot
import com.lakshay.dsplab.ui.components.ChoiceRow
import com.lakshay.dsplab.ui.components.InfoCard
import com.lakshay.dsplab.ui.components.SectionTitle
import com.lakshay.dsplab.ui.components.ValueSlider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * CO-2 -- DFT / FFT Explorer.
 *
 * Three things worth demonstrating live: spectral leakage and what a window
 * does about it, the O(N^2) versus O(N log N) cost difference, and Goertzel
 * picking out a single bin.
 */
@Composable
fun FftExplorerScreen() {
    var toneHz by remember { mutableStateOf(1000.5) } // deliberately off-bin
    var window by remember { mutableStateOf(WindowType.RECTANGULAR) }
    var fftSize by remember { mutableStateOf(512) }
    var raceResult by remember { mutableStateOf<String?>(null) }
    var racing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val sampleRate = 8000.0

    val raw = SignalGen.cosine(fftSize, toneHz, sampleRate)
    val windowed = Windows.apply(
        raw,
        Windows.window(window, fftSize, WindowSymmetry.PERIODIC)
    )
    val spectrum = Fft.forward(windowed).magnitudes().copyOfRange(0, fftSize / 2)

    // Goertzel at the tone frequency versus the whole-spectrum peak.
    val goertzelMag = Goertzel.singleBinAtFrequency(raw, toneHz, sampleRate).abs()

    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        InfoCard(
            "The tone starts at 1000.5 Hz, deliberately BETWEEN bins. With a rectangular " +
                "window its energy smears across the whole spectrum -- that is leakage. " +
                "Switch windows and watch the skirts collapse; the cost is a wider main lobe."
        )

        ValueSlider("Tone frequency", toneHz, 100f..3500f, { toneHz = it }, " Hz", 1)
        ChoiceRow(
            label = "Window (spectral analysis uses the PERIODIC form)",
            options = WindowType.entries.toList(),
            selected = window,
            onSelect = { window = it },
            display = { it.name.lowercase() }
        )
        ChoiceRow(
            label = "FFT size N",
            options = listOf(128, 256, 512, 1024, 2048),
            selected = fftSize,
            onSelect = { fftSize = it }
        )

        SectionTitle("Windowed signal")
        TimePlot(
            samples = windowed.copyOfRange(0, minOf(windowed.size, 512)),
            title = "x[n] · w[n]",
            subtitle = "the taper at each end is what suppresses leakage"
        )

        SectionTitle("Magnitude spectrum")
        SpectrumPlot(
            magnitudes = spectrum,
            title = "|X(k)| in dB",
            subtitle = "${window.name.lowercase()} window, N = $fftSize",
            decibels = true
        )
        ChartCaption("0 Hz to ${(sampleRate / 2).toInt()} Hz · floor at -80 dB")

        SectionTitle("Goertzel: one bin, without computing the rest")
        Text(
            "Response at %.1f Hz = %.2f  (an O(N) evaluation; the full FFT above is O(N log N))"
                .format(toneHz, goertzelMag),
            style = MaterialTheme.typography.bodySmall
        )

        SectionTitle("Naive DFT vs radix-2 FFT")
        Button(
            onClick = {
                racing = true
                raceResult = null
                scope.launch {
                    // O(N^2) at N=2048 is far too slow for the main thread.
                    val text = withContext(Dispatchers.Default) {
                        val n = 2048
                        val x = SignalGen.chirp(n, 100.0, 3000.0, sampleRate)
                        val t0 = System.nanoTime()
                        Dft.forward(x)
                        val dftMs = (System.nanoTime() - t0) / 1e6
                        val t1 = System.nanoTime()
                        Fft.forward(x)
                        val fftMs = (System.nanoTime() - t1) / 1e6
                        "N = %d\nnaive DFT: %.1f ms\nradix-2 FFT: %.2f ms\nspeed-up: %.0fx"
                            .format(n, dftMs, fftMs, dftMs / fftMs.coerceAtLeast(1e-6))
                    }
                    raceResult = text
                    racing = false
                }
            },
            enabled = !racing,
            modifier = Modifier.padding(vertical = 6.dp)
        ) {
            Text(if (racing) "Running..." else "Run the race (N = 2048)")
        }
        raceResult?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium)
            Text(
                "Both were verified to agree to machine precision in the unit tests; " +
                    "only the cost differs.",
                style = MaterialTheme.typography.labelSmall
            )
        }
    }
}
