package com.lakshay.dsplab.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.lakshay.dsplab.audio.AudioCapture
import com.lakshay.dsplab.dsp.Fft
import com.lakshay.dsplab.dsp.Filter
import com.lakshay.dsplab.dsp.FirDesign
import com.lakshay.dsplab.dsp.WindowSymmetry
import com.lakshay.dsplab.dsp.WindowType
import com.lakshay.dsplab.dsp.Windows
import com.lakshay.dsplab.dsp.magnitudes
import com.lakshay.dsplab.ui.charts.ChartCaption
import com.lakshay.dsplab.ui.charts.LevelMeter
import com.lakshay.dsplab.ui.charts.SpectrogramHistory
import com.lakshay.dsplab.ui.charts.SpectrogramPlot
import com.lakshay.dsplab.ui.charts.SpectrumPlot
import com.lakshay.dsplab.ui.charts.TimePlot
import com.lakshay.dsplab.ui.components.ChoiceRow
import com.lakshay.dsplab.ui.components.InfoCard
import com.lakshay.dsplab.ui.components.SectionTitle
import com.lakshay.dsplab.ui.components.ValueSlider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.math.sqrt

enum class LiveFilter { NONE, LOWPASS, HIGHPASS, BANDPASS }

private const val FFT_SIZE = 2048
private const val SPECTROGRAM_COLUMNS = 160
private const val SPECTROGRAM_BINS = 128

/**
 * Phase 2 -- Live microphone.
 *
 * Everything computed here uses the Phase 1 kernels unchanged: Windows, Fft,
 * FirDesign and Filter.Streaming. No new signal processing was written for
 * this screen, which was the point -- if the core was built right, live audio
 * is a new data source rather than new mathematics.
 */
@Composable
fun LiveAudioScreen() {
    val context = LocalContext.current
    var hasPermission by remember { mutableStateOf(hasAudioPermission(context)) }
    var denied by remember { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
        denied = !granted
    }

    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        InfoCard(
            "Live microphone input through the same kernels the other screens use. " +
                "Nothing here computes anything new -- the FFT, the windows and the FIR " +
                "filters are the Phase 1 code, fed from the mic instead of a generator."
        )

        if (!hasPermission) {
            Text(
                if (denied)
                    "Microphone permission was denied. Grant it in Settings > Apps > DSP Lab > " +
                        "Permissions, or tap below to ask again."
                else
                    "This screen needs microphone access to analyse live audio. Nothing is " +
                        "recorded or stored -- samples go straight into a ring buffer in memory.",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(vertical = 12.dp)
            )
            Button(onClick = { launcher.launch(Manifest.permission.RECORD_AUDIO) }) {
                Text("Allow microphone")
            }
            return@Column
        }

        LiveAudioContent()
    }
}

@Composable
private fun LiveAudioContent() {
    val capture = remember { AudioCapture() }
    val history = remember { SpectrogramHistory(SPECTROGRAM_COLUMNS, SPECTROGRAM_BINS) }

    var frame by remember { mutableStateOf(0) }
    var waveform by remember { mutableStateOf(DoubleArray(512)) }
    var spectrum by remember { mutableStateOf(DoubleArray(FFT_SIZE / 2)) }
    var filteredSpectrum by remember { mutableStateOf(DoubleArray(FFT_SIZE / 2)) }
    var level by remember { mutableStateOf(0.0) }
    var peakHz by remember { mutableStateOf(0.0) }
    var error by remember { mutableStateOf<String?>(null) }

    var filterKind by remember { mutableStateOf(LiveFilter.NONE) }
    var cutoffHz by remember { mutableStateOf(1000.0) }

    val lifecycleOwner = LocalLifecycleOwner.current

    // The microphone must be released when the screen leaves the foreground --
    // holding it in the background would block every other app.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> capture.stop()
                Lifecycle.Event.ON_START -> if (!capture.start()) error = capture.lastError
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (!capture.start()) error = capture.lastError
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            capture.stop()
        }
    }

    val sampleRate = capture.sampleRateHz.toDouble()

    // Analysis loop. Every FFT, window and filter call below runs on
    // Dispatchers.Default -- a 2048-point FFT plus a 101-tap filter every 40 ms
    // would visibly stutter the UI thread.
    LaunchedEffect(filterKind, cutoffHz) {
        val window = Windows.window(WindowType.HANN, FFT_SIZE, WindowSymmetry.PERIODIC)
        val taps: DoubleArray? = when (filterKind) {
            LiveFilter.NONE -> null
            LiveFilter.LOWPASS -> FirDesign.lowpassHz(100, cutoffHz, sampleRate, WindowType.HAMMING)
            LiveFilter.HIGHPASS -> FirDesign.highpassHz(100, cutoffHz, sampleRate, WindowType.HAMMING)
            LiveFilter.BANDPASS -> FirDesign.bandpass(
                100,
                FirDesign.toNyquistNormalized(cutoffHz * 0.7, sampleRate),
                FirDesign.toNyquistNormalized(cutoffHz * 1.4, sampleRate),
                WindowType.HAMMING
            )
        }

        while (isActive) {
            val result = withContext(Dispatchers.Default) {
                val block = capture.ring.latest(FFT_SIZE)

                val rms = sqrt(block.sumOf { it * it } / block.size)
                val mag = Fft.forward(Windows.apply(block, window))
                    .magnitudes().copyOfRange(0, FFT_SIZE / 2)

                val filteredMag = if (taps != null) {
                    Fft.forward(Windows.apply(Filter.fir(taps, block), window))
                        .magnitudes().copyOfRange(0, FFT_SIZE / 2)
                } else mag

                val k = (1 until mag.size).maxByOrNull { mag[it] } ?: 0
                history.push(filteredMag)

                AnalysisFrame(
                    waveform = block.copyOfRange(block.size - 512, block.size),
                    spectrum = mag,
                    filtered = filteredMag,
                    rms = rms,
                    peakHz = k * sampleRate / FFT_SIZE
                )
            }
            waveform = result.waveform
            spectrum = result.spectrum
            filteredSpectrum = result.filtered
            level = result.rms
            peakHz = result.peakHz
            frame++
            delay(40) // ~25 fps; comfortably faster than the eye, cheap on battery
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        error?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 8.dp))
        }

        Text(
            "Capturing at ${capture.sampleRateHz} Hz, ${FFT_SIZE}-point Hann-windowed FFT",
            style = MaterialTheme.typography.labelSmall
        )
        LevelMeter(level = level * 4, label = "Input level (RMS)")
        Text(
            "Strongest component: ${"%.0f".format(peakHz)} Hz",
            style = MaterialTheme.typography.bodyMedium
        )

        SectionTitle("Waveform")
        TimePlot(waveform, "x[n]", "most recent 512 samples", height = 140)

        SectionTitle("Live spectrum")
        SpectrumPlot(
            magnitudes = if (filterKind == LiveFilter.NONE) spectrum else filteredSpectrum,
            title = "|X(k)| in dB",
            subtitle = if (filterKind == LiveFilter.NONE) "unfiltered"
            else "after the ${filterKind.name.lowercase()} filter",
            decibels = true,
            height = 160
        )
        ChartCaption("0 Hz to ${(sampleRate / 2).toInt()} Hz")

        SectionTitle("Spectrogram")
        SpectrogramPlot(history = history, frameKey = frame)
        ChartCaption("Whistle a rising note and watch the trace climb")

        SectionTitle("Real-time filtering")
        Text(
            "These are the Phase 1 FIR designs applied to live audio via " +
                "Filter -- no new signal processing was written for this screen.",
            style = MaterialTheme.typography.labelSmall
        )
        ChoiceRow(
            "Filter", LiveFilter.entries.toList(), filterKind, { filterKind = it },
            display = { it.name.lowercase() }
        )
        if (filterKind != LiveFilter.NONE) {
            ValueSlider(
                "Cutoff", cutoffHz, 100f..8000f, { cutoffHz = it }, " Hz", 0
            )
            Text(
                "101-tap Hamming-windowed FIR, redesigned whenever you move the slider.",
                style = MaterialTheme.typography.labelSmall
            )
        }
    }
}

/** One analysis result, so the background block returns a single value. */
private class AnalysisFrame(
    val waveform: DoubleArray,
    val spectrum: DoubleArray,
    val filtered: DoubleArray,
    val rms: Double,
    val peakHz: Double
)

private fun hasAudioPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(
        context, Manifest.permission.RECORD_AUDIO
    ) == PackageManager.PERMISSION_GRANTED
