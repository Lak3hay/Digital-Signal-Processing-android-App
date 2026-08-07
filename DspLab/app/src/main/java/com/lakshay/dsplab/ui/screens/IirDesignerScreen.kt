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
import com.lakshay.dsplab.dsp.Filter
import com.lakshay.dsplab.dsp.IirDesign
import com.lakshay.dsplab.ui.charts.ChartCaption
import com.lakshay.dsplab.ui.charts.PoleZeroPlot
import com.lakshay.dsplab.ui.charts.SpectrumPlot
import com.lakshay.dsplab.ui.charts.TimePlot
import com.lakshay.dsplab.ui.components.ChoiceRow
import com.lakshay.dsplab.ui.components.InfoCard
import com.lakshay.dsplab.ui.components.IntSlider
import com.lakshay.dsplab.ui.components.SectionTitle
import com.lakshay.dsplab.ui.components.ValueSlider
import kotlin.math.PI
import kotlin.math.tan

enum class IirMethod { BILINEAR, IMPULSE_INVARIANCE }
enum class IirKind { LOWPASS, HIGHPASS }

/**
 * CO-3 -- IIR Designer.
 *
 * Two design routes from the same analog Butterworth prototype, side by side
 * with the prewarping arithmetic that the bilinear transform needs.
 */
@Composable
fun IirDesignerScreen() {
    var method by remember { mutableStateOf(IirMethod.BILINEAR) }
    var kind by remember { mutableStateOf(IirKind.LOWPASS) }
    var order by remember { mutableStateOf(4) }
    var cutoff by remember { mutableStateOf(0.3) }
    val sampleRate = 8000.0

    // Impulse invariance samples an analog filter and cannot do highpass -- the
    // analog response never decays, so aliasing swamps it.
    val effectiveKind = if (method == IirMethod.IMPULSE_INVARIANCE) IirKind.LOWPASS else kind

    val zpk = when (effectiveKind) {
        IirKind.LOWPASS -> IirDesign.butterworthLowpassBilinearZpk(order, cutoff)
        IirKind.HIGHPASS -> IirDesign.butterworthHighpassBilinearZpk(order, cutoff)
    }
    val coeffs = when (method) {
        IirMethod.BILINEAR -> zpk.toCoefficients()
        IirMethod.IMPULSE_INVARIANCE ->
            IirDesign.butterworthLowpassImpulseInvariant(order, cutoff * PI * sampleRate, sampleRate)
    }

    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        InfoCard(
            "The bilinear transform maps the entire analog frequency axis onto a finite " +
                "digital one, so it WARPS frequency. Prewarping compensates. Impulse " +
                "invariance instead samples the analog impulse response, keeping frequency " +
                "linear but allowing aliasing."
        )

        ChoiceRow("Method", IirMethod.entries.toList(), method, { method = it },
            display = { it.name.lowercase().replace('_', ' ') })
        if (method == IirMethod.BILINEAR) {
            ChoiceRow("Type", IirKind.entries.toList(), kind, { kind = it },
                display = { it.name.lowercase() })
        } else {
            Text(
                "Impulse invariance is lowpass-only here: an analog highpass response never " +
                    "decays, so its sampled version aliases badly.",
                style = MaterialTheme.typography.labelSmall
            )
        }
        IntSlider("Order", order, 1, 8, { order = it })
        ValueSlider(
            "Cutoff (× Nyquist)", cutoff, 0.05f..0.9f, { cutoff = it },
            " = ${(cutoff * sampleRate / 2).toInt()} Hz", 2
        )

        SectionTitle("Prewarping arithmetic")
        val naive = cutoff * PI
        val prewarped = 2.0 * tan(cutoff * PI / 2.0)
        Text(
            "naive analog cutoff  = Wn·π      = %.4f rad/s\n".format(naive) +
                "prewarped            = 2·tan(Wn·π/2) = %.4f rad/s\n".format(prewarped) +
                "ratio                = %.3f×".format(prewarped / naive),
            style = MaterialTheme.typography.bodySmall
        )
        Text(
            "Push the cutoff toward Nyquist and the ratio grows fast. Skipping this step is " +
                "nearly harmless at low cutoffs and badly wrong near the top.",
            style = MaterialTheme.typography.labelSmall
        )

        SectionTitle("Magnitude response")
        val points = 512
        val response = DoubleArray(points) { i ->
            coeffs.responseAt(PI * i / (points - 1)).abs()
        }
        SpectrumPlot(
            magnitudes = response,
            title = "|H(e^jw)| in dB",
            subtitle = "Butterworth order $order, ${method.name.lowercase().replace('_', ' ')}",
            decibels = true
        )
        ChartCaption(
            "Butterworth is maximally flat: no ripple in either band, " +
                "-3 dB exactly at the cutoff"
        )

        SectionTitle("Pole-zero plot")
        PoleZeroPlot(
            poles = coeffs.poles().map { it.re to it.im },
            zeros = if (method == IirMethod.BILINEAR)
                zpk.zeros.map { it.re to it.im } else emptyList()
        )
        if (method == IirMethod.BILINEAR) {
            Text(
                "$order poles in conjugate pairs, and all $order zeros stacked at " +
                    "z = ${if (effectiveKind == IirKind.LOWPASS) "-1" else "+1"} " +
                    "(drawn as nested rings, since they are coincident). Those zeros are what " +
                    "force the response to vanish at " +
                    "${if (effectiveKind == IirKind.LOWPASS) "Nyquist" else "DC"}.",
                style = MaterialTheme.typography.labelSmall
            )
        }

        SectionTitle("Impulse response")
        TimePlot(
            samples = coeffs.impulseResponse(128),
            title = "h[n]",
            subtitle = "infinite in principle; it decays because every pole is inside the circle"
        )

        SectionTitle("Cascade form")
        if (method == IirMethod.BILINEAR) {
            val sections = Filter.toSecondOrderSections(zpk)
            Text(
                "${sections.size} second-order section(s). Cascading biquads is far better " +
                    "conditioned than one direct-form filter of order $order, whose " +
                    "coefficients span orders of magnitude at high order.",
                style = MaterialTheme.typography.bodySmall
            )
        } else {
            Text(
                "Sections are built from the factored (zero-pole) form, which the impulse-" +
                    "invariant path does not carry.",
                style = MaterialTheme.typography.labelSmall
            )
        }
    }
}
