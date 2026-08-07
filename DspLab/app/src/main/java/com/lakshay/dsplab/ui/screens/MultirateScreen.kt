package com.lakshay.dsplab.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lakshay.dsplab.dsp.Fft
import com.lakshay.dsplab.dsp.Multirate
import com.lakshay.dsplab.dsp.SignalGen
import com.lakshay.dsplab.dsp.magnitudes
import com.lakshay.dsplab.ui.charts.ChartCaption
import com.lakshay.dsplab.ui.charts.SpectrumPlot
import com.lakshay.dsplab.ui.charts.TimePlot
import com.lakshay.dsplab.ui.components.ChoiceRow
import com.lakshay.dsplab.ui.components.InfoCard
import com.lakshay.dsplab.ui.components.SectionTitle
import com.lakshay.dsplab.ui.components.ValueSlider

enum class RateOp { DECIMATE, INTERPOLATE, RESAMPLE }

/**
 * CO-4 -- Multirate.
 *
 * Built around one switch: the anti-alias filter. Turn it off and a tone above
 * the new Nyquist folds down into the band, landing somewhere it never was and
 * looking completely legitimate. That is the whole lesson of the unit.
 */
@Composable
fun MultirateScreen() {
    var operation by remember { mutableStateOf(RateOp.DECIMATE) }
    var factor by remember { mutableStateOf(2) }
    var toneHz by remember { mutableStateOf(3000.0) }
    var useFilter by remember { mutableStateOf(true) }
    val sampleRate = 8000.0
    val n = 2048

    val input = SignalGen.sine(n, toneHz, sampleRate)

    val output: DoubleArray
    val outputRate: Double
    when (operation) {
        RateOp.DECIMATE -> {
            output = if (useFilter) Multirate.decimate(input, factor)
            else Multirate.downsample(input, factor)
            outputRate = sampleRate / factor
        }
        RateOp.INTERPOLATE -> {
            output = if (useFilter) Multirate.interpolate(input, factor)
            else Multirate.upsample(input, factor)
            outputRate = sampleRate * factor
        }
        RateOp.RESAMPLE -> {
            output = Multirate.resample(input, factor, 2)
            outputRate = sampleRate * factor / 2
        }
    }

    fun halfSpectrum(x: DoubleArray): DoubleArray {
        var size = 1
        while (size < x.size) size = size shl 1
        val padded = DoubleArray(size) { if (it < x.size) x[it] else 0.0 }
        return Fft.forward(padded).magnitudes().copyOfRange(0, size / 2)
    }

    val newNyquist = outputRate / 2
    val aliasHz = if (toneHz > newNyquist) {
        var f = toneHz % outputRate
        if (f > newNyquist) f = outputRate - f
        f
    } else null

    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        InfoCard(
            "Downsampling throws samples away and upsampling inserts zeros. Neither is " +
                "correct on its own. Turn the filter off below and watch what happens to a " +
                "tone that sits above the new Nyquist frequency."
        )

        ChoiceRow("Operation", RateOp.entries.toList(), operation, { operation = it },
            display = { it.name.lowercase() })
        ChoiceRow("Factor", listOf(2, 3, 4), factor, { factor = it })
        ValueSlider("Input tone", toneHz, 100f..3900f, { toneHz = it }, " Hz", 0)

        if (operation != RateOp.RESAMPLE) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Switch(checked = useFilter, onCheckedChange = { useFilter = it })
                Text(
                    if (useFilter) "Anti-alias / anti-image filter ON"
                    else "Filter OFF — raw index operation",
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }

        Text(
            "Input: ${sampleRate.toInt()} Hz  →  Output: ${outputRate.toInt()} Hz " +
                "(new Nyquist ${newNyquist.toInt()} Hz)",
            style = MaterialTheme.typography.bodySmall
        )

        if (operation == RateOp.DECIMATE && aliasHz != null) {
            Text(
                if (useFilter)
                    "The ${toneHz.toInt()} Hz tone is above the new Nyquist, so the filter " +
                        "removes it. Without the filter it would fold to ${aliasHz.toInt()} Hz."
                else
                    "ALIASING: ${toneHz.toInt()} Hz has folded to ${aliasHz.toInt()} Hz. Nothing " +
                        "downstream can tell it from a genuine ${aliasHz.toInt()} Hz tone.",
                style = MaterialTheme.typography.bodyMedium
            )
        }

        SectionTitle("Input")
        TimePlot(
            input.copyOfRange(0, 256), "x[n]",
            "${toneHz.toInt()} Hz at ${sampleRate.toInt()} Hz"
        )
        SpectrumPlot(halfSpectrum(input), "|X(k)|", "input spectrum", decibels = true)
        ChartCaption("0 to ${(sampleRate / 2).toInt()} Hz")

        SectionTitle("Output")
        TimePlot(
            output.copyOfRange(0, minOf(256, output.size)), "y[m]",
            "${output.size} samples at ${outputRate.toInt()} Hz"
        )
        SpectrumPlot(halfSpectrum(output), "|Y(k)|", "output spectrum", decibels = true)
        ChartCaption("0 to ${newNyquist.toInt()} Hz — note the axis has changed with the rate")
    }
}
