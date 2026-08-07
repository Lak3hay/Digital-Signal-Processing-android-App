package com.lakshay.dsplab

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lakshay.dsplab.ui.screens.FftExplorerScreen
import com.lakshay.dsplab.ui.screens.FirDesignerScreen
import com.lakshay.dsplab.ui.screens.IirDesignerScreen
import com.lakshay.dsplab.ui.screens.LiveAudioScreen
import com.lakshay.dsplab.ui.screens.MultirateScreen
import com.lakshay.dsplab.ui.screens.ProcessorsScreen
import com.lakshay.dsplab.ui.screens.SignalGeneratorScreen

/**
 * One entry per syllabus unit.
 *
 * Navigation is a single saveable index rather than the navigation library:
 * the app is a flat list of six screens with no arguments to pass, so a
 * dependency and a nav graph would buy nothing. `rememberSaveable` is what
 * makes the selection survive a rotation.
 */
enum class Module(
    val title: String,
    val outcome: String,
    val blurb: String
) {
    SIGNAL_GENERATOR(
        "Signal Generator", "CO-1",
        "Waveforms in time and frequency. The source for every other screen."
    ),
    FFT_EXPLORER(
        "DFT / FFT Explorer", "CO-2",
        "Leakage, windowing, Goertzel, and the O(N²) vs O(N log N) race."
    ),
    FIR_DESIGNER(
        "FIR Designer", "CO-3",
        "Windowed sinc. Impulse response, magnitude response, linear phase."
    ),
    IIR_DESIGNER(
        "IIR Designer", "CO-3",
        "Butterworth by bilinear transform or impulse invariance. Poles and zeros."
    ),
    MULTIRATE(
        "Multirate", "CO-4",
        "Decimation, interpolation, and what happens without the filter."
    ),
    LIVE_AUDIO(
        "Live Audio", "CO-1..4",
        "Microphone in real time: spectrum, spectrogram, live FIR filtering."
    ),
    PROCESSORS(
        "DSP Processors", "reference",
        "Harvard architecture, MAC, pipelining, TMS320C6xxx."
    )
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    DspLabApp()
                }
            }
        }
    }
}

@Composable
fun DspLabApp() {
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    val module = selected?.let { runCatching { Module.valueOf(it) }.getOrNull() }

    // Hardware back returns to the module list rather than leaving the app.
    BackHandler(enabled = module != null) { selected = null }

    Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
        Header(module, onBack = { selected = null })
        Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            if (module == null) {
                ModuleList(onSelect = { selected = it.name })
            } else {
                when (module) {
                    Module.SIGNAL_GENERATOR -> SignalGeneratorScreen()
                    Module.FFT_EXPLORER -> FftExplorerScreen()
                    Module.FIR_DESIGNER -> FirDesignerScreen()
                    Module.IIR_DESIGNER -> IirDesignerScreen()
                    Module.MULTIRATE -> MultirateScreen()
                    Module.LIVE_AUDIO -> LiveAudioScreen()
                    Module.PROCESSORS -> ProcessorsScreen()
                }
                Column(modifier = Modifier.padding(24.dp)) { }
            }
        }
    }
}

@Composable
private fun Header(module: Module?, onBack: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.primaryContainer)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (module != null) {
            TextButton(onClick = onBack) { Text("< Back") }
        }
        Column {
            Text(
                module?.title ?: "DSP Lab",
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                module?.outcome ?: "EC1305 Digital Signal Processing",
                style = MaterialTheme.typography.labelSmall
            )
        }
    }
}

@Composable
private fun ModuleList(onSelect: (Module) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
        Text(
            "Each screen is one syllabus unit, driven by the same verified DSP core — " +
                "155 unit tests, checked against MATLAB to about 1e-15.",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(bottom = 12.dp)
        )
        Module.entries.forEach { m ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 5.dp)
                    .clickable { onSelect(m) }
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(m.title, style = MaterialTheme.typography.titleSmall)
                        Text(m.outcome, style = MaterialTheme.typography.labelMedium)
                    }
                    Text(
                        m.blurb,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
        }
    }
}
