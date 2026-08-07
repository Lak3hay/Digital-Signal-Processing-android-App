package com.lakshay.dsplab.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * Small stateless control widgets.
 *
 * Every one takes its value plus a callback and owns no state -- state is
 * hoisted to the screen. That keeps them reusable and means a screen's whole
 * configuration lives in one place, which is what makes recomputation easy to
 * reason about.
 */

/** A labelled row of mutually exclusive choices. Scrolls when it overflows. */
@Composable
fun <T> ChoiceRow(
    label: String,
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    display: (T) -> String = { it.toString() }
) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            options.forEach { option ->
                FilterChip(
                    selected = option == selected,
                    onClick = { onSelect(option) },
                    label = { Text(display(option), style = MaterialTheme.typography.labelMedium) }
                )
            }
        }
    }
}

/** Continuous slider showing its current value. */
@Composable
fun ValueSlider(
    label: String,
    value: Double,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Double) -> Unit,
    unit: String = "",
    decimals: Int = 0,
    steps: Int = 0
) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(
            "$label: ${"%.${decimals}f".format(value)}$unit",
            style = MaterialTheme.typography.labelMedium
        )
        Slider(
            value = value.toFloat(),
            onValueChange = { onChange(it.toDouble()) },
            valueRange = range,
            steps = steps
        )
    }
}

/** Integer slider, snapping to whole values. */
@Composable
fun IntSlider(
    label: String,
    value: Int,
    min: Int,
    max: Int,
    onChange: (Int) -> Unit,
    step: Int = 1
) {
    val steps = if (step > 0 && max > min) ((max - min) / step) - 1 else 0
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text("$label: $value", style = MaterialTheme.typography.labelMedium)
        Slider(
            value = value.toFloat(),
            onValueChange = {
                val snapped = min + (((it - min) / step).roundToInt() * step)
                onChange(snapped.coerceIn(min, max))
            },
            valueRange = min.toFloat()..max.toFloat(),
            steps = steps.coerceAtLeast(0)
        )
    }
}

/** Explanatory block, so each screen says what it is demonstrating. */
@Composable
fun InfoCard(text: String) {
    Card(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(
            text,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(12.dp)
        )
    }
}

/** Section heading inside a screen. */
@Composable
fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.padding(top = 12.dp, bottom = 2.dp)
    )
}
