package com.lakshay.dsplab.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lakshay.dsplab.dsp.Complex
import com.lakshay.dsplab.dsp.FirDesign
import com.lakshay.dsplab.dsp.WindowType
import com.lakshay.dsplab.ui.charts.ChartCaption
import com.lakshay.dsplab.ui.charts.SpectrumPlot
import com.lakshay.dsplab.ui.charts.TimePlot
import com.lakshay.dsplab.ui.components.ChoiceRow
import com.lakshay.dsplab.ui.components.InfoCard
import com.lakshay.dsplab.ui.components.IntSlider
import com.lakshay.dsplab.ui.components.SectionTitle
import com.lakshay.dsplab.ui.components.ValueSlider
import kotlin.math.PI

enum class FirKind { LOWPASS, HIGHPASS, BANDPASS, BANDSTOP }

/**
 * CO-3 -- FIR Designer (windowed sinc).
 *
 * The impulse response IS the coefficient list, so the top plot is literally
 * what the filter stores. Its symmetry is what gives exactly linear phase.
 */
@Composable
fun FirDesignerScreen() {
    var kind by remember { mutableStateOf(FirKind.LOWPASS) }
    var order by remember { mutableStateOf(40) }
    var cutoff by remember { mutableStateOf(0.3) }
    var cutoffHigh by remember { mutableStateOf(0.6) }
    var window by remember { mutableStateOf(WindowType.HAMMING) }
    val sampleRate = 8000.0

    // Highpass and bandstop must pass Nyquist, which an even-length symmetric
    // filter cannot do -- so they need an even order. Snap rather than crash.
    val effectiveOrder =
        if (kind == FirKind.HIGHPASS || kind == FirKind.BANDSTOP) (order / 2) * 2 else order

    val taps: DoubleArray? = try {
        when (kind) {
            FirKind.LOWPASS -> FirDesign.lowpass(effectiveOrder, cutoff, window)
            FirKind.HIGHPASS -> FirDesign.highpass(effectiveOrder, cutoff, window)
            FirKind.BANDPASS -> FirDesign.bandpass(
                effectiveOrder, minOf(cutoff, cutoffHigh), maxOf(cutoff, cutoffHigh), window
            )
            FirKind.BANDSTOP -> FirDesign.bandstop(
                effectiveOrder, minOf(cutoff, cutoffHigh), maxOf(cutoff, cutoffHigh), window
            )
        }
    } catch (e: IllegalArgumentException) {
        null
    }

    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        InfoCard(
            "Cutoffs are normalised to NYQUIST: 1.0 means fs/2 = ${(sampleRate / 2).toInt()} Hz, " +
                "not fs. This is MATLAB's fir1 convention and the single easiest thing to get " +
                "wrong by a factor of two."
        )

        ChoiceRow("Filter type", FirKind.entries.toList(), kind, { kind = it },
            display = { it.name.lowercase() })
        ChoiceRow("Window", WindowType.entries.toList(), window, { window = it },
            display = { it.name.lowercase() })
        IntSlider("Order", order, 8, 120, { order = it }, step = 2)
        ValueSlider(
            "Cutoff (× Nyquist)", cutoff, 0.05f..0.95f, { cutoff = it },
            " = ${(cutoff * sampleRate / 2).toInt()} Hz", 2
        )
        if (kind == FirKind.BANDPASS || kind == FirKind.BANDSTOP) {
            ValueSlider(
                "Upper cutoff (× Nyquist)", cutoffHigh, 0.05f..0.95f, { cutoffHigh = it },
                " = ${(cutoffHigh * sampleRate / 2).toInt()} Hz", 2
            )
        }

        if (taps == null) {
            Text(
                "That combination is not realisable -- check the band edges.",
                style = MaterialTheme.typography.bodyMedium
            )
            return@Column
        }

        if (effectiveOrder != order) {
            Text(
                "Order snapped to $effectiveOrder: a ${kind.name.lowercase()} must pass Nyquist, " +
                    "and an even-length symmetric FIR has a forced zero there.",
                style = MaterialTheme.typography.labelSmall
            )
        }

        SectionTitle("Impulse response = the filter coefficients")
        TimePlot(
            samples = taps,
            title = "h[n], ${taps.size} taps",
            subtitle = "symmetric about the centre, which is exactly what makes the phase linear"
        )

        SectionTitle("Magnitude response")
        val points = 512
        val response = DoubleArray(points) { i ->
            val w = PI * i / (points - 1)
            var re = 0.0
            var im = 0.0
            for (n in taps.indices) {
                val c = Complex.expJ(-w * n)
                re += taps[n] * c.re
                im += taps[n] * c.im
            }
            Complex(re, im).abs()
        }
        SpectrumPlot(
            magnitudes = response,
            title = "|H(e^jw)| in dB",
            subtitle = "${window.name.lowercase()} window, order $effectiveOrder",
            decibels = true
        )
        ChartCaption(
            "0 Hz to ${(sampleRate / 2).toInt()} Hz · a longer filter buys a sharper " +
                "transition; the window sets the stopband depth"
        )

        SectionTitle("Group delay")
        Text(
            "Exactly ${taps.size - 1} / 2 = ${"%.1f".format((taps.size - 1) / 2.0)} samples " +
                "(${"%.2f".format((taps.size - 1) / 2.0 / sampleRate * 1000)} ms at " +
                "${sampleRate.toInt()} Hz) at every frequency -- the defining property of a " +
                "linear-phase FIR.",
            style = MaterialTheme.typography.bodySmall
        )
    }
}
