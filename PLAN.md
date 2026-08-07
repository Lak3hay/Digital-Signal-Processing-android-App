# PLAN.md — DSP Lab Execution Checklist

**Purpose:** the anti-drift contract. Work comes off this list; new ideas get added here *before* being built, not after. Every item states its **done-when** condition so "finished" is a fact, not a feeling.

**Status legend:** `[ ]` not started · `[~]` in progress · `[x]` done & verified · `[!]` blocked · `[-]` cut (with reason)

**Started:** 2026-08-06 · **Target:** graded course deliverable, weeks away

---

## Phase 0 — Environment

Blocked on you for the GUI/hardware steps; I handle the rest.

### Your steps

- [x] **0.1** Download Android Studio, install to `D:\Android\AndroidStudio` *(build AI-261.26222.65.2613.15948027)*
- [x] **0.2** SDK at `D:\Android\Sdk` — platform android-37.0, build-tools 36.0.0, platform-tools installed.
      *Note:* no system images (the ~8 GB item) — good. But a 1.01 GB `emulator` package came along with Studio's default wizard; `cmdline-tools` was not installed. Neither blocks anything.
- [x] **0.3** USB debugging enabled, RSA prompt accepted. Device: **Xiaomi 2406ERN9CI, Android 15, API 35, arm64-v8a**.
- [x] **0.3b** **"Install via USB"** enabled in Developer options *(Xiaomi-specific; not in the original plan)*
      Was failing with `INSTALL_FAILED_USER_RESTRICTED` until toggled.

### My steps

- [x] **0.4** Phone reads as `device`. API 35 ≥ `minSdk` 26 — confirmed compatible.
- [x] **0.5** `git init` + Android/Gradle `.gitignore`, initial commit *(`03c762e`)*
- [x] **0.6** **Disk gate** — D: was 20.52 GB free before install, **15.5 GB after** the full toolchain plus a build. No relocation needed.
      `GRADLE_USER_HOME` left at its C: default (`~/.gradle`, 0.86 GB), which keeps the growing cache off D: entirely. Re-check if D: ever drops below 4 GB. **E: is not a fallback — 6.3 GB.**
- [x] **0.7** `JAVA_HOME` → `D:\Android\AndroidStudio\jbr` (JDK 25.0.2), set at user scope via `setx`
- [x] **0.8** Gradle project scaffolded at `DspLab/` by hand — AGP 9.3.1, Kotlin 2.4.10, Compose BOM 2026.06.01, Gradle 9.7.0
      *Done:* `.\gradlew.bat test` **BUILD SUCCESSFUL**, `assembleDebug` produces an 11.1 MB APK.
- [x] **0.9** **PHASE GATE — smoke test. PASSED 2026-08-06.**
      `.\gradlew.bat test` green · `assembleDebug` → 11.1 MB APK · `installDebug` succeeded · app launched and confirmed as `topResumedActivity`, Compose rendering correctly on the phone.
      Evidence: `docs/screenshots/phase0-smoke_device-2406ERN9CI_android-15_api-35_2026-08-06.png`

**PHASE 0 COMPLETE.** The toolchain is proven end to end: Kotlin compiles, JVM tests run, the APK builds, installs, and runs on real hardware. Phase 1A can begin.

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

- [x] **1A.1** `SignalGen.kt` — sine, cosine, square, sawtooth, chirp, noise, impulse, step, sums *(2026-08-07)*
      *Done:* 13 tests green. MATLAB conventions matched (square starts +1, sawtooth −1, chirp phase = 2π(f₀t + kt²/2)).
      Chirp verified by **sweep rate**, not endpoints: every 1024-sample block's spectral peak matches its predicted mean frequency within 3 Hz across the full sweep.
      Noise spectrum flat to 0.7% over 64 averaged blocks; seeded so runs reproduce.
- [x] **1A.2** `Dft.kt` — naive DFT/IDFT, the reference implementation *(2026-08-06)*
      *Done:* 12 hand-derived tests green. 4-pt DFT of `[1,0,0,0]` → all ones ✓ · round-trip ✓ · Parseval ✓ · conjugate symmetry ✓ · linearity ✓.
      Error sweep N=4→256: `5.6e-17` → `2.0e-15`, rising mildly with N as accumulated rounding predicts — **not flat**.
      **Mutation-checked:** flipping the exponent sign was caught by only 1 of 12 tests (the hand-derived `[0,1,0,0]` → `[1,-j,-1,+j]` case). Recorded in `CONCEPTS.md`.
      **MATLAB cross-check passed** (1B.2): rel. error ≤ 1.05e-15 across 4 fixtures. **All five verification steps complete.**
- [ ] **1A.2b** `Complex.kt` — created alongside 1A.2 (data class, arithmetic, `abs`, `phase`, `expJ`).
- [x] **1A.3** `Fft.kt` — radix-2 DIT **and** DIF, bit-reversal *(2026-08-07)*
      *Done:* 16 unit tests + 5 MATLAB fixture tests green. DIT and DIF each agree with the naive DFT at N = 1…256, and with each other to N = 1024.
      Error-vs-N sweep (FFT vs DFT, relative): `1.0e-16` at N=8 → `1.7e-15` at N=1024 — machine precision throughout.
      MATLAB cross-check: rel. error ≤ `5.4e-16` across all six power-of-two fixtures, both variants.
      **At N=1024 the FFT beats the naive DFT for accuracy** (2.64e-16 vs 6.02e-16) — log₂N stages vs N summed terms. Empirically confirmed, not just asserted.
      **Mutation-checked:** removing bit-reversal was caught by 6 of 16 tests — every cross-implementation comparison caught it, while Parseval and the impulse/DC cases did not. Recorded in `CONCEPTS.md`.
      Non-power-of-two and empty inputs rejected with named errors.
- [x] **1A.4** `Windows.kt` — rectangular, Hamming, Hann, Blackman *(2026-08-07)*
      *Done:* 14 unit tests + 4 MATLAB fixture tests green. All 16 fixtures (4 windows × N∈{33,64} × both conventions) match MATLAB to **≤ 6.7e-16**.
      **Convention resolved and documented:** symmetric divides by N−1, periodic by N; `periodic(N)` == first N of `symmetric(N+1)` exactly. Symmetry is a **required** argument — no default, so the choice cannot be made silently.
      Also pinned: `hann(1)=hamming(1)=blackman(1)=1` (N−1 divisor is zero); MATLAB's Blackman uses 0.42/0.5/0.08, not the exact 7938/18608 form (differ by 9.7e-3).
      **Negative control:** each fixture is also checked against the *opposite* convention and must fail — 12 of 16 discriminate, confirming the comparison is not vacuous.
      *Deferred:* Kaiser window (needs modified Bessel I₀) — add when FIR design calls for adjustable sidelobes.
- [x] **1A.5** `Goertzel.kt` — single-bin detection *(2026-08-07)*
      *Done:* 11 tests green. Matches the DFT at **every** bin for N ∈ {1,2,5,8,16,37,64}; worst error 1.55e-13 at N=64.
      DTMF works: digit '1' gives 697 Hz → 103.2 (next 5.3) and 1209 Hz → 103.3 (next 9.3).
      Also: arbitrary (off-bin) frequencies, and an O(N) `magnitudeSquared` power form.
      **Bug found by test:** the resonator returns `e^{jwN}·X(w)`; that factor is unity only on-bin, so 7 integer-bin tests plus the magnitude-only DTMF test all passed while off-bin was wrong. Fixed and written up in `CONCEPTS.md` + `MISTAKES.md`.
      **Known limit, verified against MATLAB's own `goertzel`:** poles sit on the unit circle, so error grows with N (rel. 2.7e-15 at N=8 → 1.9e-9 at N=32768). Goertzel is for short blocks; the FFT is for everything else.
- [x] **1A.6** `FirDesign.kt` — windowed-sinc + frequency sampling *(2026-08-07)*
      *Done:* 16 unit tests + 4 fixture tests green. All **18 MATLAB fixtures** (4 types × 4 windows × scaled/noscale) match to **≤ 4.4e-16**.
      **Nyquist trap resolved:** cutoffs normalised to Nyquist (1.0 = fs/2), measured via the −6 dB point (0.51 at Wn·π vs 0.014 at Wn·2π). Parameter named `cutoffNormalized`; `lowpassHz(...)` provided for Hz callers.
      **Second trap found:** `fir1` scales by default, and the reference point differs per type — DC (lowpass/bandstop), Nyquist (highpass), band centre (bandpass). Both variants fixtured.
      Linear phase verified directly: residual imaginary part after removing `e^{-jwM}` is < 1e-9.
      **Type II constraint:** odd-order highpass/bandstop rejected with an explanatory error (MATLAB silently bumps the order — a documented, deliberate divergence).
      **Bug found by test:** frequency sampling with even N — half-integer group delay makes the spectrum anti-conjugate-symmetric, so `.re` returned ~1e-16. Fixed by explicit conjugate mirroring.
      Negative controls: wrong window → 2.7e-3 error vs 5.6e-17; all 9 scaled/noscale pairs differ.
- [x] **1A.7** `IirDesign.kt` — Butterworth prototype → impulse invariance + bilinear transform *(2026-08-07)*
      *Done:* 12 unit tests + 6 fixture tests + 8 `Polynomials` tests green. All **10 MATLAB fixtures** match: bilinear LP/HP ≤ 2.7e-15, impulse invariance ≤ 1.5e-16.
      **Pole locations verified:** on the unit circle at θₖ = π(2k+n−1)/(2n), all in the left half-plane, conjugate-paired.
      **Frequency warping accounted for:** prewarp Wa = 2·fs·tan(πWn/2). Negative control — the un-prewarped design errs by **9.0e-01** against the same fixture where the correct one errs by 1.1e-16.
      Impulse invariance uses the T-scaled convention (h[n] = T·hₐ(nT)), hand-verified at order 1 where hₐ(t)=e^{−t}.
      Stability asserted (all poles inside the unit circle) and monotonic magnitude confirmed over 400 points.
- [x] **1A.7b** `Polynomials.kt` — complex polynomial multiply/evaluate + Durand-Kerner root finding, with its own tests (a root finder returning small garbage would satisfy a stability check, so it is tested directly).
- [x] **1A.8** `Filter.kt` — direct form I/II, cascade biquads, streaming *(2026-08-07)*
      *Done:* 13 tests green. Impulse through an FIR returns its coefficients **exactly** (tolerance 0.0). DF-I ≡ DF-II ≡ cascade: agreement to 1.5e-14 at order 8.
      Hand-checked IIR recursion against MATLAB `filter`: [1, 0.8, 0.24, 0.072, 0.0216].
      Linearity and time-invariance asserted. Lowpass measured: 1.0006 gain at 300 Hz, 0.00039 at 3000 Hz.
      `Streaming` carries state across blocks — chunked processing (sizes 1/7/64/128/300/500) matches one-shot exactly, ready for Phase 2 audio.
      **Approach changed mid-task:** `toSecondOrderSections` now takes `Zpk` rather than coefficients. Root-finding the (1+z⁻¹)ⁿ numerator is ill-conditioned; see `MISTAKES.md`.
- [x] **1A.9** `Multirate.kt` — decimate D, interpolate I, rational I/D *(2026-08-07)*
      *Done:* 14 tests green. `upsample`/`downsample` match MATLAB exactly (tolerance 0.0).
      **Negative case confirmed both ways:** without the anti-alias filter a 3 kHz tone at fs=8000 folds to 1 kHz; with it, rms drops 0.7071 → 0.00323. Zero-stuffing puts **exactly 0.5000** of the energy in the image at 7 kHz; the anti-image filter cuts that to 7e-6.
      Rational 3/2 resampling holds an 800 Hz tone at 800 Hz. Group delay measured 50 = predicted 50; aligned round-trip error 0.0003.

**PHASE 1A COMPLETE — 155 tests, 0 failures, 50 MATLAB fixtures.**

### 1B — MATLAB fixture pipeline

- [x] **1B.1** `matlab/gen_fixtures.m` writing JSON to `DspLab/app/src/test/resources/fixtures/` *(2026-08-07)*
      4 DFT fixtures: two-tone (on-bin), chirp (broadband), complex exponential (sign discriminator), off-bin (leakage). Filenames encode N/fs/version/date; each embeds MATLAB version, exact call, and convention.
- [x] **1B.2** Kotlin fixture loader (`MatlabFixture.kt`, Gson 2.14.0 test-only) + `DftMatlabFixtureTest`
      *Done:* all 4 fixtures match to **rel. error ≤ 1.05e-15**; inverse round-trip from MATLAB's own spectrum ≤ 1.12e-15.
- [~] **1B.3** Document every MATLAB/Kotlin convention difference in `CONCEPTS.md`
      *Done:* DFT scaling + exponent sign written down **and asserted in tests** (each fixture's declared convention is checked before its data is used).
      *Remaining:* `fir1` Nyquist normalization and window symmetry — pending 1A.4/1A.6.

### 1C — UI

- [x] **1C.1** Compose Canvas chart primitives *(2026-08-07)* — `TimePlot`, `SpectrumPlot`, `PoleZeroPlot`, `OverlaySpectrumPlot`. Min/max envelope decimation so a 4096-point signal draws correctly into ~1000 pixels; dB option with a −80 dB floor.
- [x] **1C.2** App shell — six-module list, header, hardware-back handling, `rememberSaveable` so the selection survives rotation. No navigation library: six flat screens with no arguments do not justify one.
- [x] **1C.3** Signal Generator (CO-1) — 6 waveforms, frequency/amplitude/length, time + spectrum.
- [x] **1C.4** DFT/FFT Explorer (CO-2) — off-bin tone, window choice, N, Goertzel single-bin readout, **naive-vs-FFT race on `Dispatchers.Default`**.
- [x] **1C.5** FIR Designer (CO-3) — 4 types × 4 windows, order/cutoff, impulse response, magnitude in dB, group delay. Snaps to even order for highpass/bandstop and explains why.
- [x] **1C.6** IIR Designer (CO-3) — bilinear vs impulse invariance, **live prewarping arithmetic**, magnitude, pole-zero, impulse response, cascade section count.
- [x] **1C.7** Multirate (CO-4) — decimate/interpolate/resample with an **anti-alias filter switch** and a live readout of where the tone folds to.
- [x] **1C.8** Processors reference — Harvard, MAC, pipelining, fixed vs floating point, TMS320C6xxx, DSP addressing modes (circular and bit-reversed, tied back to this codebase).

**PHASE GATE — MET 2026-08-07.**
- [x] Every kernel passes its MATLAB fixture test (155 tests, 0 failures)
- [x] Builds clean; installs; runs as `topResumedActivity` with no exceptions
- [x] `README.md` records the verification results
- [x] **All six screens confirmed rendering on the Xiaomi 2406ERN9CI.** Screenshots in `docs/screenshots/phase1c-*`. Each was navigated to by `adb input tap` and captured.

**Observed correct on device:** 500 Hz sine showing 32 cycles over 512 samples at fs=8000 · a single spectral line for a pure tone · textbook leakage skirts from a rectangular window on a 1000.5 Hz off-bin tone · windowed-sinc impulse response with visible side lobes, 41 taps at order 40 · live prewarping arithmetic (0.9425 → 1.0191, ratio 1.081×) · monotonic Butterworth roll-off · 4 poles in conjugate pairs inside the unit circle with 4 coincident zeros at z=−1 · decaying IIR impulse response · "2 second-order sections" for order 4 · multirate's live fold-frequency readout ("would fold to 1000 Hz").

**One fix made after seeing it on device:** coincident zeros collapsed into a single marker, hiding multiplicity. Repeated roots now draw as nested rings, so a 4-fold zero reads as four. Nothing a unit test would have caught — it needed eyes on the screen.

**PHASE 1 COMPLETE.**

---

## Phase 2 — Live microphone

**Pre-agreed cut line.** If the deadline tightens, this is what gets dropped. Phase 1 alone is a complete, syllabus-covering deliverable.

**Built after all — the cut line was not needed.**

- [x] **2.1** `RECORD_AUDIO` runtime permission flow *(2026-08-07)* — rationale text before the system prompt, graceful denied state pointing at Settings. `uses-feature microphone required="false"` so the app still installs without a mic (five screens don't need one). Verified: `granted=false` → prompt → `granted=true`.
- [x] **2.2** `AudioCapture` → `RingBuffer` → `Dispatchers.Default`, UI on main
      `RingBuffer` is **pure Kotlin, 10 unit tests** — wraparound ordering, partial writes, zero-padding, and a concurrent writer/reader test asserting order is never scrambled.
      Verified on device: `AudioRecord` at 44100 Hz PCM_FLOAT, 20 s continuous with no dropouts logged.
- [x] **2.3** Live spectrum — 2048-point Hann-windowed FFT at ~25 fps, peak-frequency readout, RMS level meter.
- [x] **2.4** Scrolling spectrogram — 160×128 cells blitted as one bitmap rather than thousands of draw calls; perceptually ordered colour ramp, not a rainbow.
- [x] **2.5** Real-time filtering reusing Phase 1 kernels **unchanged**
      *Done:* **no new math was written.** `Windows`, `Fft`, `FirDesign` and `Filter` are used exactly as Phase 1 left them.
      **Verified visually:** a 1000 Hz lowpass produces a sharp spectral cliff at 1000 Hz, and the spectrogram captures the before/after transition in a single frame.

**Lifecycle verified incidentally:** leaving the screen released the microphone (the OS mic indicator went out), confirming the `DisposableEffect` teardown.

**PHASE 2 COMPLETE — 165 tests, 0 failures.** Verified end to end on the **debug** build.

- [!] **2.6 Outstanding:** the **v1.1 release (minified) build has not been run on device.** It compiles and signs (0.97 MB), but `adb install` is being refused with `INSTALL_FAILED_USER_RESTRICTED` — the Xiaomi **Install via USB** permission has reverted since the v1.0 test.
      *Risk:* low. The Phase 2 code uses no reflection, and v1.0 release was verified on device with the same R8 configuration. But it is unverified, and R8 problems only ever surface at runtime.
      *To close:* re-enable Settings → Additional settings → Developer options → **Install via USB**, then
      `adb install -r dist\DspLab_v1.1_EC1305_minSdk26_2026-08-07.apk` and open the Live Audio screen.

---

## Phase 3 — Submission polish

- [x] **3.1** `README.md` final pass *(2026-08-07)* — stale "Not started" statuses corrected (they claimed nothing was built while everything was); submission-artifacts section added.
- [x] **3.2** Syllabus coverage table — **17 topics**, each mapped to its implementation file, its screen, and the specific measured evidence that proves it. Deferred topics listed explicitly rather than omitted.
- [x] **3.3** `DEMO.md` — 8–10 minute walkthrough with ★ priorities, the exact numbers to quote, anticipated questions (including "what's the weakest point"), and a troubleshooting table. 8 screenshots in `docs/screenshots/`.
- [x] **3.4** Release APK — **signed, minified, 0.95 MB** (vs 11.2 MB debug, an 11× reduction via R8). Keystore lives outside the repo; `keystore.properties` is gitignored.
      **Verified by running it, not just building it:** installed on the phone, all six screens walked, no exceptions. A shrunk build that was never executed is not evidence.
      Artifact: `dist/DspLab_v1.0_EC1305_minSdk26_2026-08-07.apk`

**PHASE 3 COMPLETE.**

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
