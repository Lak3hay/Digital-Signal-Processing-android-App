package com.lakshay.dsplab.ui.charts

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.PI

/**
 * Compose Canvas plotting primitives.
 *
 * Two things matter throughout:
 *  - Canvas y grows DOWNWARD, so every value must be flipped when mapped.
 *  - A signal with more points than pixels is decimated before drawing.
 *    Pushing 4096 line segments into a 1080-pixel canvas costs time and looks
 *    identical; the min/max pair per column preserves the visual envelope,
 *    which naive subsampling would not.
 */

private val gridColour = Color(0xFFD8D8E0)
private val axisColour = Color(0xFF8A8A96)

/** Maps a value in [lo, hi] to a y pixel, flipping for screen coordinates. */
private fun yPixel(value: Double, lo: Double, hi: Double, height: Float): Float {
    if (hi <= lo) return height / 2f
    val t = ((value - lo) / (hi - lo)).coerceIn(0.0, 1.0)
    return (height * (1.0 - t)).toFloat()
}

private fun DrawScope.drawGrid(rows: Int = 4, cols: Int = 8) {
    for (i in 1 until rows) {
        val y = size.height * i / rows
        drawLine(gridColour, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
    }
    for (i in 1 until cols) {
        val x = size.width * i / cols
        drawLine(gridColour, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
    }
}

/**
 * Reduces [y] to at most [columns] min/max pairs, preserving the envelope.
 * Returns a flat list of (xFraction, value) pairs ready for plotting.
 */
private fun envelope(y: DoubleArray, columns: Int): List<Pair<Float, Double>> {
    if (y.isEmpty()) return emptyList()
    if (y.size <= columns) {
        return y.mapIndexed { i, v ->
            (if (y.size == 1) 0f else i.toFloat() / (y.size - 1)) to v
        }
    }
    val out = ArrayList<Pair<Float, Double>>(columns * 2)
    val per = y.size.toDouble() / columns
    for (c in 0 until columns) {
        val from = (c * per).toInt()
        val to = min(y.size, ((c + 1) * per).toInt().coerceAtLeast(from + 1))
        var lo = y[from]
        var hi = y[from]
        for (i in from until to) {
            if (y[i] < lo) lo = y[i]
            if (y[i] > hi) hi = y[i]
        }
        val x = c.toFloat() / (columns - 1)
        out.add(x to hi)
        out.add(x to lo)
    }
    return out
}

@Composable
private fun ChartFrame(
    title: String,
    subtitle: String? = null,
    height: Int = 180,
    content: DrawScope.() -> Unit
) {
    androidx.compose.foundation.layout.Column(modifier = Modifier.fillMaxWidth()) {
        Text(title, style = MaterialTheme.typography.labelLarge)
        if (subtitle != null) {
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = axisColour)
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(height.dp)
                .padding(top = 4.dp, bottom = 4.dp)
        ) {
            drawRect(Color.White, Offset.Zero, Size(size.width, size.height))
            content()
            drawRect(axisColour, Offset.Zero, Size(size.width, size.height), style = Stroke(1f))
        }
    }
}

/** Time-domain waveform. Auto-scales symmetrically about zero. */
@Composable
fun TimePlot(
    samples: DoubleArray,
    title: String,
    subtitle: String? = null,
    colour: Color = Color(0xFF1F6FEB),
    height: Int = 180
) {
    ChartFrame(title, subtitle, height) {
        if (samples.isEmpty()) return@ChartFrame
        drawGrid()

        var peak = 0.0
        for (v in samples) peak = max(peak, abs(v))
        if (peak == 0.0) peak = 1.0
        val lo = -peak * 1.1
        val hi = peak * 1.1

        // Zero line.
        val zeroY = yPixel(0.0, lo, hi, size.height)
        drawLine(axisColour, Offset(0f, zeroY), Offset(size.width, zeroY), strokeWidth = 1.5f)

        val pts = envelope(samples, size.width.toInt().coerceAtLeast(2))
        val path = Path()
        pts.forEachIndexed { i, (xf, v) ->
            val x = xf * size.width
            val y = yPixel(v, lo, hi, size.height)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, colour, style = Stroke(width = 2f))
    }
}

/**
 * Magnitude spectrum. [magnitudes] should already be the half-spectrum
 * (bins 0..N/2). Plotted in dB when [decibels], which is how filter responses
 * are conventionally read.
 */
@Composable
fun SpectrumPlot(
    magnitudes: DoubleArray,
    title: String,
    subtitle: String? = null,
    decibels: Boolean = false,
    floorDb: Double = -80.0,
    colour: Color = Color(0xFFB4331F),
    height: Int = 180
) {
    ChartFrame(title, subtitle, height) {
        if (magnitudes.isEmpty()) return@ChartFrame
        drawGrid()

        val values: DoubleArray
        val lo: Double
        val hi: Double
        if (decibels) {
            var peak = 0.0
            for (v in magnitudes) peak = max(peak, v)
            if (peak <= 0.0) peak = 1.0
            values = DoubleArray(magnitudes.size) {
                val db = 20.0 * log10(max(magnitudes[it] / peak, 1e-12))
                max(db, floorDb)
            }
            lo = floorDb
            hi = 3.0
        } else {
            var peak = 0.0
            for (v in magnitudes) peak = max(peak, v)
            if (peak <= 0.0) peak = 1.0
            values = magnitudes
            lo = 0.0
            hi = peak * 1.1
        }

        val pts = envelope(values, size.width.toInt().coerceAtLeast(2))
        val path = Path()
        pts.forEachIndexed { i, (xf, v) ->
            val x = xf * size.width
            val y = yPixel(v, lo, hi, size.height)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, colour, style = Stroke(width = 2f))
    }
}

/**
 * Collapses points at the same location into (point, multiplicity), so a
 * repeated root can be drawn as nested markers instead of one hidden beneath
 * another.
 */
private fun groupCoincident(
    points: List<Pair<Double, Double>>,
    epsilon: Double = 1e-6
): List<Pair<Pair<Double, Double>, Int>> {
    val out = ArrayList<Pair<Pair<Double, Double>, Int>>()
    for (p in points) {
        val hit = out.indexOfFirst { (q, _) ->
            abs(q.first - p.first) < epsilon && abs(q.second - p.second) < epsilon
        }
        if (hit >= 0) out[hit] = out[hit].first to (out[hit].second + 1)
        else out.add(p to 1)
    }
    return out
}

/**
 * Pole-zero plot on the z-plane, with the unit circle for reference.
 *
 * Reading it: poles inside the circle mean a stable filter, and how close they
 * sit to the circle sets how resonant it is. Repeated roots appear as nested
 * markers -- a Butterworth lowpass puts all n of its zeros at z = -1.
 */
@Composable
fun PoleZeroPlot(
    poles: List<Pair<Double, Double>>,
    zeros: List<Pair<Double, Double>>,
    title: String = "Pole-zero plot (z-plane)",
    subtitle: String? = "x = pole, o = zero; stable when every pole is inside the circle",
    height: Int = 260
) {
    ChartFrame(title, subtitle, height) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val radius = min(size.width, size.height) * 0.38f

        // Axes.
        drawLine(gridColour, Offset(0f, cy), Offset(size.width, cy), strokeWidth = 1f)
        drawLine(gridColour, Offset(cx, 0f), Offset(cx, size.height), strokeWidth = 1f)

        // Unit circle, drawn as a polyline so no extra API is needed.
        val circle = Path()
        for (i in 0..180) {
            val a = 2.0 * PI * i / 180.0
            val x = cx + radius * cos(a).toFloat()
            val y = cy - radius * sin(a).toFloat()
            if (i == 0) circle.moveTo(x, y) else circle.lineTo(x, y)
        }
        drawPath(circle, axisColour, style = Stroke(width = 2f))

        val markerSize = 7f

        // Coincident roots must not collapse into a single mark. A Butterworth
        // lowpass of order n has ALL n zeros at z = -1; drawing them on top of
        // one another would show a single 'o' and hide the multiplicity
        // entirely. Repeats are drawn as nested rings / nested crosses instead,
        // so a 4-fold zero visibly reads as four.
        for ((point, count) in groupCoincident(zeros)) {
            val x = cx + (radius * point.first).toFloat()
            val y = cy - (radius * point.second).toFloat()
            for (m in 0 until count) {
                val r = markerSize + m * 4f
                val ring = Path()
                for (i in 0..24) {
                    val a = 2.0 * PI * i / 24.0
                    val px = x + r * cos(a).toFloat()
                    val py = y + r * sin(a).toFloat()
                    if (i == 0) ring.moveTo(px, py) else ring.lineTo(px, py)
                }
                drawPath(ring, Color(0xFF1F6FEB), style = Stroke(width = 2f))
            }
        }
        for ((point, count) in groupCoincident(poles)) {
            val x = cx + (radius * point.first).toFloat()
            val y = cy - (radius * point.second).toFloat()
            for (m in 0 until count) {
                val s = markerSize + m * 4f
                drawLine(Color(0xFFB4331F), Offset(x - s, y - s),
                    Offset(x + s, y + s), strokeWidth = 2f)
                drawLine(Color(0xFFB4331F), Offset(x - s, y + s),
                    Offset(x + s, y - s), strokeWidth = 2f)
            }
        }
    }
}

/** Two spectra drawn together, for before/after comparisons. */
@Composable
fun OverlaySpectrumPlot(
    first: DoubleArray,
    second: DoubleArray,
    firstLabel: String,
    secondLabel: String,
    title: String,
    subtitle: String? = null,
    height: Int = 200
) {
    ChartFrame(title, subtitle ?: "$firstLabel (blue) vs $secondLabel (red)", height) {
        if (first.isEmpty() && second.isEmpty()) return@ChartFrame
        drawGrid()

        var peak = 0.0
        for (v in first) peak = max(peak, v)
        for (v in second) peak = max(peak, v)
        if (peak <= 0.0) peak = 1.0

        fun stroke(values: DoubleArray, colour: Color) {
            if (values.isEmpty()) return
            val pts = envelope(values, size.width.toInt().coerceAtLeast(2))
            val path = Path()
            pts.forEachIndexed { i, (xf, v) ->
                val x = xf * size.width
                val y = yPixel(v, 0.0, peak * 1.1, size.height)
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, colour, style = Stroke(width = 2f))
        }
        stroke(first, Color(0xFF1F6FEB))
        stroke(second, Color(0xFFB4331F))
    }
}

/** Small caption used under charts to state units and scale. */
@Composable
fun ChartCaption(text: String) {
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Text(
            text,
            style = MaterialTheme.typography.labelSmall,
            color = axisColour,
            textAlign = TextAlign.Center
        )
    }
}
