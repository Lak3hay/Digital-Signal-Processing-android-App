package com.lakshay.dsplab.ui.charts

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Scrolling spectrogram: time across, frequency up, magnitude as colour.
 *
 * Rendered by filling an IntArray of ARGB pixels and blitting it as a single
 * scaled bitmap. Drawing one rectangle per cell would mean thousands of draw
 * calls every frame; this is one. The bitmap is deliberately small (one pixel
 * per column and per bin) and stretched to fit, since a spectrogram carries no
 * detail finer than a cell anyway.
 */

/**
 * Maps normalised magnitude 0..1 to an ARGB colour.
 *
 * A perceptually ordered ramp -- dark blue, magenta, orange, yellow -- rather
 * than a rainbow. Rainbow maps invert perceived lightness partway along, which
 * invents visual edges the data does not contain.
 */
private fun heat(t: Double): Int {
    val v = t.coerceIn(0.0, 1.0)
    val r: Double
    val g: Double
    val b: Double
    when {
        v < 0.33 -> { val u = v / 0.33; r = 20 + 120 * u; g = 10 + 10 * u; b = 60 + 110 * u }
        v < 0.66 -> { val u = (v - 0.33) / 0.33; r = 140 + 100 * u; g = 20 + 80 * u; b = 170 - 130 * u }
        else -> { val u = (v - 0.66) / 0.34; r = 240 + 15 * u; g = 100 + 155 * u; b = 40 + 60 * u }
    }
    return (0xFF shl 24) or
        (r.roundToInt().coerceIn(0, 255) shl 16) or
        (g.roundToInt().coerceIn(0, 255) shl 8) or
        b.roundToInt().coerceIn(0, 255)
}

/**
 * Holds the rolling history of spectra.
 *
 * A plain class rather than Compose state: it is mutated from a background
 * coroutine, and the screen triggers recomposition with a separate frame
 * counter. Making the columns themselves observable would mean allocating a
 * new list every frame.
 */
class SpectrogramHistory(val columns: Int, val bins: Int) {
    private val data = FloatArray(columns * bins)
    private var head = 0

    /** Appends one spectrum column, in dB normalised to 0..1. */
    @Synchronized
    fun push(magnitudes: DoubleArray, floorDb: Double = -70.0) {
        var peak = 1e-12
        for (m in magnitudes) peak = max(peak, m)
        for (bin in 0 until bins) {
            // Map the available bins onto our fixed row count.
            val src = (bin.toDouble() / bins * magnitudes.size).toInt()
                .coerceIn(0, magnitudes.size - 1)
            val db = 20.0 * log10(max(magnitudes[src] / peak, 1e-12))
            data[head * bins + bin] = ((db - floorDb) / -floorDb).coerceIn(0.0, 1.0).toFloat()
        }
        head = (head + 1) % columns
    }

    /** Fills [out] with ARGB pixels, oldest column at the left. */
    @Synchronized
    fun renderInto(out: IntArray) {
        for (c in 0 until columns) {
            val src = (head + c) % columns // oldest first
            for (b in 0 until bins) {
                // Row 0 of the bitmap is the TOP, and high frequencies belong
                // at the top, so the bin index is flipped.
                out[(bins - 1 - b) * columns + c] = heat(data[src * bins + b].toDouble())
            }
        }
    }

    @Synchronized
    fun clear() {
        data.fill(0f)
        head = 0
    }
}

@Composable
fun SpectrogramPlot(
    history: SpectrogramHistory,
    frameKey: Int,
    title: String = "Spectrogram",
    subtitle: String = "time ->, frequency up, magnitude as colour",
    height: Int = 220
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(title, style = MaterialTheme.typography.labelLarge)
        Text(subtitle, style = MaterialTheme.typography.labelSmall)
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(height.dp)
                .padding(vertical = 4.dp)
        ) {
            // frameKey is read so the Canvas re-executes when new audio has
            // arrived; the history itself is not observable.
            @Suppress("UNUSED_EXPRESSION") frameKey

            val pixels = IntArray(history.columns * history.bins)
            history.renderInto(pixels)
            val bmp = Bitmap.createBitmap(
                pixels, history.columns, history.bins, Bitmap.Config.ARGB_8888
            )
            drawImage(
                image = bmp.asImageBitmap(),
                srcSize = IntSize(history.columns, history.bins),
                dstSize = IntSize(size.width.toInt(), size.height.toInt())
            )
        }
    }
}

/** Level meter, drawn as a horizontal bar. [level] is 0..1. */
@Composable
fun LevelMeter(level: Double, label: String) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(
            "$label: ${"%.3f".format(level)}",
            style = MaterialTheme.typography.labelMedium
        )
        Canvas(modifier = Modifier.fillMaxWidth().height(14.dp)) {
            drawRect(
                androidx.compose.ui.graphics.Color(0xFFE8E8EE),
                size = Size(size.width, size.height)
            )
            val w = (size.width * min(1.0, level)).toFloat()
            drawRect(
                androidx.compose.ui.graphics.Color(if (level > 0.9) 0xFFB4331F else 0xFF1F6FEB),
                size = Size(w, size.height)
            )
        }
    }
}
