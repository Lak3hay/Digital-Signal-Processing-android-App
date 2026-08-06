# PLAN.md — DSP Lab Execution Checklist

**Purpose:** the anti-drift contract. Work comes off this list; new ideas get added here *before* being built, not after. Every item states its **done-when** condition so "finished" is a fact, not a feeling.

**Status legend:** `[ ]` not started · `[~]` in progress · `[x]` done & verified · `[!]` blocked · `[-]` cut (with reason)

**Started:** 2026-08-06 · **Target:** graded course deliverable, weeks away

---

## Phase 0 — Environment

Blocked on you for the GUI/hardware steps; I handle the rest.

### Your steps

- [ ] **0.1** Download Android Studio, install to `D:\Android\AndroidStudio`
      *Done when:* Studio launches.
- [ ] **0.2** In SDK Manager set SDK path to `D:\Android\Sdk`. Install **only** SDK Platform (matching phone), Platform-Tools, Build-Tools, Command-line Tools.
      **Uncheck every system image / emulator component.**
      *Done when:* `D:\Android\Sdk\platform-tools\adb.exe` exists.
- [ ] **0.3** Phone: Settings → About → tap Build Number 7× → Developer Options → enable USB Debugging. Plug in, accept the RSA prompt.
      *Done when:* phone shows the "USB debugging connected" notification.

### My steps

- [ ] **0.4** Confirm `adb devices` lists the phone; read its API level → fix `minSdk`
      *Done when:* device shows as `device` (not `unauthorized`), API level recorded in `README.md`.
- [ ] **0.5** `git init` + Android/Gradle `.gitignore`, initial commit
      *Done when:* `git status` clean, `git log` has one commit.
- [x] **0.6** **Disk gate** — measure free space on D: *(baseline done 2026-08-06: D: 20.52 GB free)*
      *Re-check after 0.2.* If < 4 GB → relocate `GRADLE_USER_HOME` to `C:\gradle-home` (30.9 GB free), note the deviation in `README.md`. **E: is no longer a fallback — 6.3 GB.**
- [ ] **0.7** Point `JAVA_HOME` at Studio's bundled JBR so `gradlew.bat` works from this terminal
      *Done when:* `java -version` succeeds in a fresh shell.
- [ ] **0.8** Create the Gradle project at `DspLab/` (Kotlin + Compose, Empty Activity)
      *Done when:* `.\gradlew.bat tasks` succeeds.
- [ ] **0.9** **PHASE GATE — smoke test.** Stock "Hello DSP" Compose app builds and launches on the physical phone
      *Done when:* `.\gradlew.bat installDebug` succeeds **and** the app is visibly running on the phone, **and** `.\gradlew.bat test` runs green on an empty test.

---

## Phase 1 — Deterministic visualizer

The bulk of the work, and a complete deliverable on its own.

### 1A — DSP core (pure Kotlin, zero `android.*` imports)

Each kernel follows the same five-step loop. **Step 1 is not optional and must be observed failing.**

> 1. Hand-computable known/negative case, written **before** the implementation → run it, **confirm it fails**
> 2. Implement → confirm it passes
> 3. Cross-check against the independent naive implementation
> 4. MATLAB golden-vector comparison
> 5. Sweep N, confirm error falls toward machine precision (flat error = structural failure)

- [ ] **1A.1** `Complex.kt` + `SignalGen.kt` (sine, square, chirp, noise, sums)
      *Done when:* generator output matches MATLAB sample-for-sample.
- [ ] **1A.2** `Dft.kt` — naive DFT/IDFT, the reference implementation
      *Done when:* 4-pt DFT of `[1,0,0,0]` → all ones; round-trip DFT→IDFT recovers input.
- [ ] **1A.3** `Fft.kt` — radix-2 DIT **and** DIF, bit-reversal
      *Done when:* both agree with naive DFT at N = 8, 16, 64, 256 **and** error-vs-N sweep confirms machine precision.
- [ ] **1A.4** `Windows.kt` — rectangular, Hamming, Hann, Blackman
      *Done when:* coefficients match MATLAB; **symmetric-vs-periodic convention resolved and documented**.
- [ ] **1A.5** `Goertzel.kt` — single-bin detection
      *Done when:* matches the corresponding DFT bin; DTMF tone detection demo works.
- [ ] **1A.6** `FirDesign.kt` — windowed-sinc + frequency sampling
      *Done when:* matches MATLAB `fir1`; **`fir1` Nyquist-normalization trap resolved**; linear phase verified.
- [ ] **1A.7** `IirDesign.kt` — Butterworth prototype → impulse invariance + bilinear transform
      *Done when:* matches MATLAB `butter`; pole locations verified; frequency warping accounted for.
- [ ] **1A.8** `Filter.kt` — direct form I/II, cascade biquads
      *Done when:* impulse response reproduces the designed coefficients; forms agree with each other.
- [ ] **1A.9** `Multirate.kt` — decimate D, interpolate I, rational I/D
      *Done when:* matches MATLAB `resample`; aliasing appears when the anti-alias filter is disabled (**negative case**).

### 1B — MATLAB fixture pipeline

- [ ] **1B.1** `matlab/gen_fixtures.m` writing JSON to `DspLab/app/src/test/resources/fixtures/`
      *Done when:* fixtures generate reproducibly; filenames encode full scope; each embeds its config block.
- [ ] **1B.2** Kotlin fixture loader + tolerance-based assertion helper
      *Done when:* one fixture round-trips through a passing test.
- [ ] **1B.3** Document every MATLAB/Kotlin convention difference in `CONCEPTS.md`
      *Done when:* scaling, normalization, and window conventions are written down **and asserted in tests**.

### 1C — UI

- [ ] **1C.1** Compose Canvas chart primitives: `TimePlot`, `SpectrumPlot`, `PoleZeroPlot`
- [ ] **1C.2** App shell — navigation across six screens
- [ ] **1C.3** Signal Generator screen (CO-1)
- [ ] **1C.4** DFT/FFT Explorer (CO-2) — spectrum, windowing/leakage, zero-padding, **naive-vs-FFT timing race**
- [ ] **1C.5** FIR Designer (CO-3) — window choice, order, cutoff; magnitude/phase; zeros
- [ ] **1C.6** IIR Designer (CO-3) — impulse invariance vs bilinear side by side; pole-zero
- [ ] **1C.7** Multirate (CO-4) — decimation/interpolation with before/after spectra
- [ ] **1C.8** Processors reference screen — TMS C6xxx, Harvard, MAC, pipelining (text/diagrams)

**PHASE GATE:** every kernel passes its MATLAB fixture test · all six screens render and respond on the phone · `README.md` records the verification results.

---

## Phase 2 — Live microphone

**Pre-agreed cut line.** If the deadline tightens, this is what gets dropped. Phase 1 alone is a complete, syllabus-covering deliverable.

- [ ] **2.1** `RECORD_AUDIO` runtime permission flow
- [ ] **2.2** `AudioRecord` capture → ring buffer → `Dispatchers.Default` processing, UI on main
- [ ] **2.3** Live spectrum analyzer
- [ ] **2.4** Scrolling spectrogram
- [ ] **2.5** Real-time filtering reusing the Phase 1 kernels **unchanged**
      *Done when:* no new math was added — if Phase 1 was built right, this phase adds none.

---

## Phase 3 — Submission polish

- [ ] **3.1** `README.md` final pass — complete project record
- [ ] **3.2** Syllabus coverage table: every unit → screen → verification evidence
- [ ] **3.3** Demo script / screenshots
- [ ] **3.4** Release APK

---

## Open items

- [ ] Phone's Android version → final `minSdk` *(resolves at 0.4)*
- [ ] Confirm `MISTAKES.md` is wanted as a fifth doc file *(created; say if you'd rather drop it)*

## Deferred / out of scope

Recorded so they don't creep in unannounced. Nothing here gets built without moving it up first.

- Radix-4 and split-radix FFT *(syllabus mentions them; radix-2 covers the CO)*
- Chirp z-transform
- Quantization effects — coefficient quantization, limit cycles, overflow scaling
- Lattice / lattice-ladder filter structures
- Filter banks, QMF, subband coding, transmultiplexers
