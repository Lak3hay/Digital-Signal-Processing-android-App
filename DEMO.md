# DEMO.md — DSP Lab walkthrough

A demonstration script for **DSP Lab** (EC1305). Roughly **8–10 minutes** at a steady pace, or 4 minutes if you take only the ★ items.

Every number quoted below has been measured and is reproducible — nothing here is illustrative.

---

## Before you start

```powershell
cd D:\DSP_Android_App_development_Project\DspLab
.\gradlew.bat installDebug
```

- **Unlock the phone and keep the screen on.** `adb` cannot wake or unlock this device.
- Optional but strong opener: run `.\gradlew.bat test` and leave the result on screen — **155 tests, 0 failures**.

---

## 0 · Opening (30 s) ★

Show the home screen: six modules, one per syllabus unit.

> "Each screen is one syllabus unit. They all run on the same DSP core — about 1,500 lines of pure Kotlin with no Android dependencies at all, which is what lets it be tested against MATLAB in 155 unit tests. Every kernel agrees with MATLAB to around 1e-15."

**The point to land:** this is not a plotting app with plausible-looking curves. Every algorithm was verified against MATLAB before it was drawn.

---

## 1 · Signal Generator — CO-1 (60 s)

1. Start on **sine**, 500 Hz. Point at the time plot: 32 cycles over 512 samples at 8 kHz.
2. Spectrum shows **one line**.
3. ★ Switch to **square**.

> "One waveform change, and the spectrum fills with a harmonic series — and only the *odd* harmonics. That's the Fourier series of a square wave, appearing without anyone coding it in."

4. Switch to **noise** — the spectrum goes flat. Switch to **chirp** — energy spread across a band.

---

## 2 · DFT / FFT Explorer — CO-2 (2–3 min) ★★

The richest screen. Three separate demonstrations.

### 2a · Spectral leakage ★

The tone defaults to **1000.5 Hz — deliberately between bins**, with a rectangular window.

> "The signal is a pure sine. But the spectrum has skirts running the whole width. That's leakage: the DFT assumes the block repeats forever, and 1000.5 Hz doesn't complete a whole number of cycles in the block, so the repetition has a discontinuity."

★ Tap **hann**. The skirts collapse dramatically.

> "The window tapers the block ends to zero, so the discontinuity disappears. Measured in the test suite: Hann cuts far-sidelobe energy by a factor of about **199,000**. The cost is the main lobe gets wider — that's the trade."

Tap **blackman** — lower still. Then set the tone to a round **1000 Hz** with the rectangular window: leakage nearly vanishes, because the tone now lands on a bin.

### 2b · Goertzel

> "Below the plot is Goertzel: a single DFT bin computed in O(N) without the rest of the transform. This is how DTMF decoding works — eight known tones, eight cheap evaluations. The tests decode digit '1' from 697 and 1209 Hz with a 19× margin over the nearest wrong answer."

### 2c · The race ★

Tap **Run the race (N = 2048)**.

> "Same input, same answer to machine precision — the unit tests assert that. Only the cost differs: O(N²) against O(N log N)."

Read the measured speed-up aloud.

> "And the FFT isn't just faster, it's *more accurate*. At N=1024 against MATLAB the FFT errs by 2.6e-16 and the naive DFT by 6.0e-16 — the FFT accumulates rounding over 10 butterfly stages instead of summing 1024 terms per bin."

---

## 3 · FIR Designer — CO-3 (90 s)

1. Point at the impulse response.

> "This plot *is* the filter — those are literally the coefficients it stores. It's a sinc function multiplied by a window."

2. ★ Note the symmetry.

> "It's symmetric about the centre, and that symmetry is exactly what gives linear phase — every frequency delayed by the same 20 samples. The tests verify that directly, not by assuming it follows from symmetry."

3. Drag **order** up. The transition band sharpens.
4. Switch the **window** to rectangular → visible stopband ripple. Blackman → deepest stopband.

> "The window sets the stopband depth, the length sets the transition sharpness. Two independent knobs."

5. ★ Tap **highpass** and point at the order note.

> "It snapped to an even order. An even-*length* symmetric FIR has a forced zero at Nyquist, so it physically cannot be a highpass. MATLAB silently bumps your order here; this app tells you why instead."

6. Mention the banner: **cutoffs are normalised to Nyquist**, so 1.0 means fs/2 — the classic factor-of-two trap.

---

## 4 · IIR Designer — CO-3 (2 min) ★★

1. ★ Point at the **prewarping arithmetic**, live on screen.

> "The bilinear transform squeezes the infinite analog frequency axis onto a finite digital one, so it warps frequency. Prewarping compensates by designing the analog filter at a deliberately wrong cutoff, so the warp lands it in the right place."

2. Drag the cutoff up and watch the ratio grow.

> "At 0.1 the ratio is 1.008 — skip prewarping and nobody notices. At 0.8 it's 2.449. That's why this bug survives casual testing. The test suite has a negative control: against the same MATLAB fixture, the prewarped design errs by 1e-16 and the un-prewarped by 0.9."

3. Scroll to the **pole-zero plot**.

> "Four poles in conjugate pairs, all inside the unit circle — that's what stability means. The nested rings at z = −1 are four coincident zeros, and they're what forces the response to zero at Nyquist."

4. Scroll to the impulse response.

> "Infinite in principle, but it decays — because the poles are inside the circle. Compare that with the FIR, which stopped after 41 samples."

5. ★ Switch to **impulse invariance**.

> "Same analog prototype, different route to digital. Bilinear preserves the magnitude shape but warps frequency; impulse invariance keeps frequency linear by sampling the analog impulse response, but then aliasing is possible. That's why it's lowpass-only here — an analog highpass never decays."

---

## 5 · Multirate — CO-4 (2 min) ★★★

**The strongest single demonstration in the app.** Default: 3000 Hz tone, decimate by 2, filter **ON**.

1. Read the live line: output rate 4000 Hz, new Nyquist 2000 Hz.

> "The tone is at 3000 Hz, above the new Nyquist. With the filter on, it's removed — the output is nearly silent, which is correct."

2. ★★★ **Turn the filter OFF.**

> "Now watch. A tone appears at 1000 Hz. There was never a 1000 Hz component in the input — that's the 3000 Hz tone folded down, and nothing downstream can tell it from a real 1000 Hz signal. The information is destroyed, permanently."

3. Sweep the input tone slowly upward past 2000 Hz and watch the alias run *downward* — the mirror effect.

> "Above the new Nyquist, raising the input frequency *lowers* the output frequency. That's aliasing in one picture."

4. Switch to **interpolate**, filter off.

> "Upsampling has the mirror-image problem. Inserting zeros creates spectral images — measured in the tests at exactly half the total energy. Turn the filter back on and that drops to 7e-6."

---

## 6 · Live Audio — CO-1..4 (2 min) ★★★

**The closer.** Everything before this ran on a generated signal; this runs on the room.

1. Tap in. If permission has not been granted, the rationale screen appears — grant it.
2. Point at the spectrum and spectrogram while talking or tapping the desk.

> "Live microphone at 44.1 kHz, a 2048-point Hann-windowed FFT about 25 times a second. The spectrogram is time across, frequency up, magnitude as colour."

3. ★ **Whistle a rising note.** The trace climbs the spectrogram.
4. ★★★ Set the filter to **lowpass**, cutoff 1000 Hz, and keep talking.

> "Watch the spectrogram at the moment I switch. Everything above 1000 Hz vanishes and only the low band survives — you can see the exact frame where the filter came on."

5. Sweep the cutoff slider and watch the cliff move.

> "Every tap of that filter is redesigned live by the same `FirDesign` code the FIR Designer screen uses. That's the point worth making: **no new signal processing was written for this screen at all.** The FFT, the windows, the filter design and the filtering are the Phase 1 kernels, just fed from the microphone instead of the generator. If the core is factored right, live audio is a new data source, not new mathematics."

6. Mention the ring buffer if asked about architecture:

> "The audio thread writes into a ring buffer; a coroutine on a background dispatcher reads the latest 2048 samples and does the FFT. The ring buffer is pure Kotlin with no Android imports, so it has its own unit tests — including a concurrency test, because if wraparound scrambled sample order the spectrum would still look completely plausible."

---

## 7 · Processors — reference (30 s)

Scroll through briefly.

> "This unit is architecture rather than computation, so there's nothing to manipulate. But it ties back: the FIR inner loop is one multiply-accumulate per tap, which is the MAC unit. The circular addressing mode is exactly the ring buffer real-time audio needs. And bit-reversed addressing is the permutation this app's FFT does in software — a DSP does it free in the address generator."

---

## Closing (30 s) ★

> "Every algorithm is checked against MATLAB — 50 golden-reference fixtures, agreement to about 1e-15. The tests also carry negative controls: cases that must *fail* if the code is wrong, because a test that passes for the wrong reason is worse than no test."

Worth mentioning if asked how it was validated:

> "Three real bugs were caught this way. In one, the FFT was mutated to drop bit-reversal — 10 of 16 tests still passed, including Parseval, because a permutation conserves energy. Only comparing against an independently written implementation caught it."

---

## Questions you should expect

**"Did you write the FFT yourself?"**
Yes — both decimation-in-time and decimation-in-frequency, cross-checked against a naive O(N²) DFT and against MATLAB. Both variants are in `Fft.kt`.

**"How do you know it's correct?"**
155 unit tests, 50 MATLAB fixtures. Each kernel starts from a case computable by hand — a 4-point DFT of [1,0,0,0] is all ones — written and observed *failing* before the implementation existed.

**"Why is the DSP code separate from the UI?"**
`dsp/` has zero Android imports, so it runs under plain JVM tests in milliseconds with no device. That's what made 155 tests practical rather than aspirational.

**"What would you add next?"**
Live microphone input. `Filter.Streaming` is already built and tested for block-wise processing, so the foundation is there.

**"What's the app's weakest point?"**
Everything is double-precision floating point, so the syllabus topics on coefficient quantisation, limit cycles and overflow scaling can't be *demonstrated* — the errors are around 1e-15. Showing those would need a deliberate fixed-point mode.

---

## If a demo goes wrong

| Symptom | Cause | Fix |
|---|---|---|
| Screenshots come out black | Phone asleep/locked | Unlock by hand; `adb` cannot wake this device |
| `installDebug` fails, `INSTALL_FAILED_USER_RESTRICTED` | Xiaomi | Developer options → **Install via USB** |
| Sliders feel unresponsive | Recomputing on every frame at large N | Drop FFT size to 512 |
| Gradle can't fetch its distribution | GitHub unreachable from the JVM here | Already handled — wrapper points at a local, SHA-256-verified copy |
