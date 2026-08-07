package com.lakshay.dsplab.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lakshay.dsplab.ui.components.InfoCard
import com.lakshay.dsplab.ui.components.SectionTitle

/**
 * DSP Processors -- reference only.
 *
 * The syllabus unit is architectural rather than computational, so there is
 * nothing to manipulate here. It is included so the app covers the syllabus
 * completely rather than silently omitting a unit.
 */
@Composable
fun ProcessorsScreen() {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        InfoCard(
            "This unit is architecture, not signal processing, so this screen is reference " +
                "material rather than an interactive lab. Everything the other five screens " +
                "compute is exactly the workload these architectures exist to accelerate."
        )

        Section(
            "Harvard architecture",
            "Separate memories and buses for instructions and data, so an instruction fetch " +
                "and a data fetch happen in the same cycle. A von Neumann machine shares one " +
                "bus and must serialise them.\n\n" +
                "Why DSP cares: the inner loop of every FIR filter is  acc += b[k] * x[n-k]  " +
                "— two operand fetches plus an instruction fetch, every single tap. On a " +
                "shared bus that is three sequential accesses."
        )

        Section(
            "MAC — multiply-accumulate hardware",
            "A dedicated unit computing  acc = acc + (a × b)  in one cycle, with the " +
                "accumulator usually wider than the operands (say 40 bits for 16-bit inputs) " +
                "so long sums do not overflow.\n\n" +
                "The FIR filter on the FIR Designer screen is N multiply-accumulates per " +
                "output sample. A general-purpose CPU without a MAC needs a multiply, an add " +
                "and the loads around them."
        )

        Section(
            "Pipelining",
            "Instruction execution is split into stages — fetch, decode, operand read, " +
                "execute — with a different instruction in each stage at once. Throughput " +
                "approaches one instruction per cycle even though each takes several.\n\n" +
                "The cost is the pipeline hazard: a branch invalidates the instructions " +
                "already in flight, which is why DSP code favours tight, branch-free inner " +
                "loops and hardware loop counters."
        )

        Section(
            "Fixed vs floating point",
            "Fixed point stores a scaled integer: cheaper, lower power, and entirely " +
                "predictable in precision — but the programmer must manage scaling to avoid " +
                "overflow, which is where the syllabus topics of scaling and limit cycles " +
                "come from.\n\n" +
                "Floating point carries an exponent, giving enormous dynamic range for free. " +
                "This app is floating point throughout, which is why coefficient quantisation " +
                "never appears in its results — every kernel matches MATLAB to about 1e-15."
        )

        Section(
            "TMS320C6xxx family",
            "VLIW architecture: eight functional units issuing up to eight instructions per " +
                "cycle in a single very long instruction word, with scheduling decided by the " +
                "compiler rather than by hardware at run time.\n\n" +
                "Two register files (A and B) each feed four units. On-chip peripherals " +
                "typically include multichannel buffered serial ports for codecs, DMA to move " +
                "sample blocks without CPU involvement, and timers.\n\n" +
                "Memory is usually a two-level cache over on-chip SRAM. Keeping the filter " +
                "coefficients resident in fast memory matters more than raw clock speed."
        )

        Section(
            "Addressing modes that exist for DSP",
            "Circular addressing: a pointer that wraps automatically at a buffer boundary, " +
                "making a delay line free — no bounds test in the inner loop. This is exactly " +
                "the ring buffer that Phase 2 of this app will need for live audio.\n\n" +
                "Bit-reversed addressing: hardware that generates the permutation the FFT " +
                "needs. The Fft.kt in this project computes it in software " +
                "(reverseBits/bitReverseCopy); a DSP does it in the address generator for free."
        )
    }
}

@Composable
private fun Section(title: String, body: String) {
    SectionTitle(title)
    Text(body, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 8.dp))
}
