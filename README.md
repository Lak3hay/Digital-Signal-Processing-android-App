# DSP Lab

**An Android app that turns a Digital Signal Processing course into an interactive laboratory — with every algorithm verified against MATLAB rather than assumed correct.**

Seven screens, one per syllabus unit. Generate a signal, transform it, filter it, resample it, or point the microphone at the room and watch it happen live. The DSP is implemented from scratch in Kotlin: DFT, radix-2 FFT (both decimation-in-time and decimation-in-frequency), Goertzel, windowing, FIR and IIR design, filter structures, and multirate conversion.

| | |
|---|---|
| **Tests** | 165 unit tests, 0 failures |
| **Verification** | 50 MATLAB golden-reference fixtures, agreement to **≤ 4.4e-16** |
| **Stack** | Kotlin · Jetpack Compose · min SDK 26 |
| **Third-party DSP libraries** | none — every kernel is implemented and tested here |

```powershell
cd DspLab
.\gradlew.bat test          # 165 tests, no device needed
.\gradlew.bat installDebug  # build and install on a connected phone
```

---

### Screens

| | |
|---|---|
| <img src="docs/screenshots/phase1c-01-signal-generator_CO-1_device-2406ERN9CI_2026-08-07.png" width="230"> | <img src="docs/screenshots/phase1c-02-fft-explorer_CO-2_device-2406ERN9CI_2026-08-07.png" width="230"> |
| **Signal Generator** — waveforms in time and frequency | **DFT/FFT Explorer** — spectral leakage, windowing, and an O(N²) vs O(N log N) race |
| <img src="docs/screenshots/phase1c-03-fir-designer_CO-3_device-2406ERN9CI_2026-08-07.png" width="230"> | <img src="docs/screenshots/phase1c-05-iir-pole-zero_CO-3_device-2406ERN9CI_2026-08-07.png" width="230"> |
| **FIR Designer** — windowed sinc, linear phase | **IIR Designer** — Butterworth, poles and zeros, live prewarping arithmetic |
| <img src="docs/screenshots/phase1c-06-multirate_CO-4_device-2406ERN9CI_2026-08-07.png" width="230"> | <img src="docs/screenshots/phase2-03-live-lowpass-1000Hz_device-2406ERN9CI_2026-08-07.png" width="230"> |
| **Multirate** — decimation and interpolation, with the anti-alias filter as a switch | **Live Audio** — microphone spectrum, spectrogram, real-time FIR filtering |

---

### What makes this different from a plotting app

Every DSP kernel was built the same way: a hand-computable case written and **observed failing** before the implementation existed, then cross-checked against an independently written implementation, then against MATLAB, then swept across N to confirm the error falls toward machine precision rather than sitting at a fixed value.

That discipline caught things a plot never would:

- Flipping the DFT's exponent sign — computing the inverse transform and calling it the forward one — was caught by **1 test out of 12**. Parseval, conjugate symmetry, linearity and every magnitude check all passed the broken code, because magnitude cannot see phase.
- Deleting the FFT's bit-reversal was caught by **6 of 16**. A permutation conserves energy, so Parseval passed there too.
- The Goertzel algorithm returned `e^{jωN}·X(ω)` — correct at every integer bin and wrong everywhere else. Seven bin tests and a DTMF detection test all passed before an off-bin case caught it.

The full reasoning for each is in [`CONCEPTS.md`](CONCEPTS.md), and every error class is logged in [`MISTAKES.md`](MISTAKES.md).

### Documentation

| File | Contents |
|---|---|
| [`CONCEPTS.md`](CONCEPTS.md) | Every DSP and Android concept, including a walkthrough of this repo's own Android code |
| [`DEMO.md`](DEMO.md) | An 8–10 minute demonstration script with the measured numbers |
| [`PLAN.md`](PLAN.md) | The phase checklist, with a *done-when* condition per item |
| [`MISTAKES.md`](MISTAKES.md) | Append-only log of every error class hit, and the rule derived from it |
| This file | The complete project record, section 9 onward |

---

> **The rest of this file is a living record** of the project from start to finish — what was decided and why, what was built, what was verified, and what broke. Appended to at the end of every working session; nothing is removed.

**Status:** All phases complete (0, 1, 2, 3). Verified on a Xiaomi 2406ERN9CI, Android 15.
**Last updated:** 2026-08-08

---

## 1. Overview

DSP Lab is an Android app that turns the EC1305 Digital Signal Processing syllabus into an interactive laboratory. Each syllabus unit becomes a screen where you generate a signal, apply a transform or filter, and see the result immediately.

It exists to serve two goals at once:

1. **A graded course deliverable** — demoable, covering all four course outcomes.
2. **A learning vehicle** — the fastest way to find out whether you actually understand the DFT is to implement it and have MATLAB disagree with you.

The distinguishing commitment: **every DSP kernel is proven correct against MATLAB, not asserted correct.** No algorithm ships on the strength of "the plot looks right."

---

## 2. Course context

**EC1305 Digital Signal Processing** · 3-0-0 (3 credits) · Prerequisite: EC1203

### Course outcomes

| CO | Description |
|---|---|
| CO-1 | Identify, formulate, and solve engineering problems in signal processing |
| CO-2 | Implement FFT algorithms for computing the DFT |
| CO-3 | Design and implement FIR and IIR filters |
| CO-4 | Apply down- and up-sampling in advanced DSP systems |

### Syllabus → app mapping

### Syllabus coverage, with evidence

Every syllabus topic, where it is implemented, where it is demonstrated, and what proves it correct. Nothing in this table is claimed without a test or a screenshot behind it.

| Syllabus topic | CO | Implementation | Screen | Verification evidence |
|---|---|---|---|---|
| Review of signals and systems | CO-1 | `SignalGen.kt` | Signal Generator | 13 tests. Hand-derived values for sine/square/sawtooth; chirp verified by **sweep rate** across 8 blocks; noise spectrum flat to 0.7% |
| The DFT and its properties | CO-2 | `Dft.kt` | DFT/FFT Explorer | 12 tests + 5 fixtures. Linearity, conjugate symmetry, Parseval; MATLAB ≤ 1.05e-15 |
| Inverse DFT | CO-2 | `Dft.inverse` | DFT/FFT Explorer | Round-trip ≤ 2.0e-15; inverse verified against MATLAB's *own* spectrum |
| Radix-2 FFT, DIT **and** DIF | CO-2 | `Fft.kt` | DFT/FFT Explorer | 16 tests + 5 fixtures. DIT ≡ DIF ≡ naive DFT to N=1024; **FFT is more accurate than the naive DFT** (2.6e-16 vs 6.0e-16 at N=1024) |
| Goertzel algorithm | CO-2 | `Goertzel.kt` | DFT/FFT Explorer | 11 tests. Matches the DFT at **every** bin; DTMF digit '1' detected at 697/1209 Hz |
| Windowing and spectral leakage | CO-2/3 | `Windows.kt` | DFT/FFT Explorer | 14 tests + 4 fixtures, **both** symmetric and periodic conventions, ≤ 6.7e-16. Hann suppresses far sidelobes ~199,000× |
| Linear-phase FIR, zero locations | CO-3 | `FirDesign.kt` | FIR Designer | Linear phase verified directly: residual imaginary part < 1e-9 after removing e^{−jωM} |
| FIR design by windowing | CO-3 | `FirDesign.kt` | FIR Designer | 16 tests + 18 fixtures (4 types × 4 windows × scaled/noscale) vs `fir1`, ≤ 4.4e-16 |
| FIR design by frequency sampling | CO-3 | `FirDesign.frequencySampling` | FIR Designer | Exact interpolation at all N sample points asserted |
| IIR from analog — bilinear transform | CO-3 | `IirDesign.kt` | IIR Designer | 6 fixtures vs `butter`, ≤ 2.7e-15. **Prewarping negative control:** 1.1e-16 with, 9.0e-01 without |
| IIR from analog — impulse invariance | CO-3 | `IirDesign.kt` | IIR Designer | 4 fixtures vs `impinvar`, ≤ 1.5e-16; hand-verified at order 1 |
| FIR structures — direct, cascade | CO-3 | `Filter.kt` | IIR Designer | Impulse returns coefficients **exactly** (tol 0.0) |
| IIR structures — direct I/II, cascade | CO-3 | `Filter.kt` | IIR Designer | 13 tests. DF-I ≡ DF-II ≡ cascade biquads to 1.5e-14 at order 8 |
| Decimation by D | CO-4 | `Multirate.kt` | Multirate | **Aliasing control both ways:** 3 kHz folds to 1 kHz unfiltered; rms 0.7071 → 0.00323 filtered |
| Interpolation by I | CO-4 | `Multirate.kt` | Multirate | Zero-stuffing puts **exactly 0.5000** of energy in the image; filter cuts it to 7e-6 |
| Rational I/D, cascade equivalence | CO-4 | `Multirate.resample` | Multirate | 3/2 conversion holds an 800 Hz tone; one combined filter, not two |
| DSP processors, architectures | — | — | Processors | Reference screen: Harvard, MAC, pipelining, fixed vs floating point, TMS320C6xxx, circular + bit-reversed addressing |

**Syllabus topics deliberately deferred**, recorded rather than silently dropped: radix-4 and split-radix FFT, chirp z-transform, quantisation effects and limit cycles, lattice/lattice-ladder structures, filter banks / QMF / subband coding / transmultiplexers, oversampling A-D and D-A. Radix-2 fully satisfies CO-2; the rest are additive. See `PLAN.md`.

### Original syllabus-to-screen mapping

| Syllabus unit | App screen | CO |
|---|---|---|
| Review of signals and systems | Signal Generator | CO-1 |
| DFT & properties, IDFT, radix-2 DIT/DIF, Goertzel | DFT/FFT Explorer | CO-2 |
| Linear phase FIR, windowing, frequency sampling, zero locations | FIR Designer | CO-3 |
| IIR from analog: impulse invariance, bilinear transform | IIR Designer | CO-3 |
| Decimation by D, interpolation by I, rational I/D conversion | Multirate | CO-4 |
| DSP processors: TMS C6xxx, Harvard, pipelining, MAC | Processors (reference) | — |

**Syllabus topics consciously deferred** (tracked in `PLAN.md`, not silently dropped): radix-4 and split-radix FFT, chirp z-transform, quantization effects and limit cycles, lattice structures, filter banks / QMF / subband coding. Radix-2 fully satisfies CO-2; the rest are additive if time allows.

### Texts

1. Proakis & Manolakis, *Digital Signal Processing — Principles, Algorithms & Applications*, PHI 2000
2. Oppenheim & Schafer, *Discrete Time Signal Processing*, PHI 2000, 2nd ed.
3. S.K. Mitra, *Digital Signal Processing — A Computer Based Approach*, MGH 2010, 4th ed.
4. Vaidyanathan, *Multirate Systems and Filter Banks*, Pearson
5. Schilling & Harris, *Fundamentals of DSP using MATLAB*, Thomson 2010, 2nd ed.

---

## 3. Tech stack, and why

| Choice | Reason |
|---|---|
| **Kotlin** | Android's modern default. Concise numeric code, no JNI overhead for these array sizes. |
| **Jetpack Compose** | `Canvas` is a genuinely good fit for waveform and spectrum drawing — far less boilerplate than the older View system. |
| **Pure-Kotlin DSP core** | See §5. The single most consequential architectural decision here. |
| **MATLAB R2025a + Signal Processing Toolbox** | Already installed and course-aligned. Serves as the golden reference oracle. Reachable via MCP. |
| **Physical phone over USB** | This machine has 7.7 GB RAM and hardware virtualization off — the emulator would be slow *and* cost ~8 GB of scarce disk. A real phone is faster, and it's the only honest way to test Phase 2 microphone audio. |

**Rejected:** C++/NDK for the DSP core. Realistic for production audio, but the JNI build complexity would cost more than it returns on a course project, and it would break the pure-JVM unit testing that makes this project's verification loop fast.

---

## 4. Environment setup

> Filled in with the steps that *actually worked* as Phase 0 proceeds — not the steps that were planned. Where reality differed from the plan, both are recorded.

### Machine

| | |
|---|---|
| OS | Windows 11 Home Single Language, build 26200 |
| CPU | Intel i5-1135G7, 4 cores / 8 threads |
| RAM | 7.7 GB |
| Disk (measured 2026-08-06, end of session) | C: 30.9 GB free · **D: 20.5 GB free** · E: 6.3 GB free |
| Hardware virtualization | **Off** (`HypervisorPresent: False`) |
| Pre-installed | Git, Python, MATLAB R2025a (Signal Processing, Wavelet, Curve Fitting, Statistics & ML toolboxes) |
| Not installed at start | JDK, Android Studio, Android SDK, Gradle, Node |

### The disk constraint

Expected toolchain footprint is 12–15 GB: Studio ~5 GB, SDK ~3 GB, Gradle caches 3–5 GB and growing, build outputs 1–2 GB.

**This was the project's top logistical risk at the start of the session and has since eased.** D: measured 13.7 GB free when planning began — knife-edge against that footprint. By the end of the session it measured **20.5 GB free** (confirmed by two independent methods), with E: correspondingly down from 13.2 GB to 6.3 GB. Roughly 7 GB was relocated from D: to E: mid-session.

Net effect: **D: is now comfortable, but the originally planned E: fallback is gone.**

Decisions made to fit:

- Physical phone instead of emulator — removes the ~8 GB system image. This remains the single largest saving and is not revisited.
- Exactly one SDK platform and one build-tools version.
- **Measured escape hatch:** if free space on D: falls below 4 GB, `GRADLE_USER_HOME` moves to `C:\gradle-home` (30.9 GB free). Triggered by measurement, not preemptively — and recorded here if it fires.
- **E: is no longer a fallback target** at 6.3 GB free.

### Installation record

| Item | Value |
|---|---|
| Android Studio | `AI-261.26222.65.2613.15948027`, at `D:\Android\AndroidStudio` |
| Bundled JDK (JBR) | 25.0.2 — `JAVA_HOME` set to `D:\Android\AndroidStudio\jbr` (user scope) |
| SDK | `D:\Android\Sdk` — platform `android-37.0`, build-tools `36.0.0`, platform-tools |
| Gradle | 9.7.0 (wrapper) |
| AGP | 9.3.1 |
| Kotlin | 2.4.10 |
| Compose BOM | 2026.06.01 |
| `compileSdk` / `targetSdk` | 37 |
| `minSdk` | 26 — confirmed compatible (phone is API 35) |
| Test phone | **Xiaomi 2406ERN9CI**, Android 15, API 35, arm64-v8a |
| Free on D: after install | 15.5 GB |
| `GRADLE_USER_HOME` | **Not relocated.** Left at the default `C:\Users\lakshay\.gradle` (0.86 GB so far), which keeps the growing cache off D: entirely. |

**No system images installed** — the ~8 GB item was successfully avoided. A 1.01 GB `emulator` package was pulled in by Studio's default wizard and is unused; `cmdline-tools` was not installed (not needed, Studio's SDK Manager covers it).

Dependency versions were **resolved from Google Maven and Maven Central at setup time**, not guessed, which sidestepped the AGP↔Kotlin↔Compose↔Gradle compatibility matrix entirely.

### Environment quirk: GitHub is unreachable from the JVM

`.\gradlew.bat` initially could not fetch its own Gradle distribution. Diagnosis, in order:

1. PowerShell downloaded the distribution zip fine — so "the network works" was true but **misleading**.
2. The JVM stack trace failed inside `followRedirect`. `services.gradle.org` issues a 307 to `https://github.com/gradle/gradle-distributions/releases/...`.
3. A direct per-host probe **run on the JVM itself** settled it:

| Host | JVM reachability |
|---|---|
| `dl.google.com` | OK (200) |
| `repo1.maven.org` | OK (200) |
| `plugins.gradle.org` | OK (200) |
| `services.gradle.org` | OK (200) |
| `github.com` | **Connect timed out** |

Only GitHub fails, and no system proxy is configured. **Dependency resolution is therefore unaffected** — every repository Gradle needs at build time is reachable. Only the one-time distribution download was broken.

**Resolution:** the distribution was downloaded via PowerShell, **SHA-256 verified against Gradle's published checksum** (`84fbba45…73ae`), and staged at `D:\Android\gradle-dists\`. `gradle-wrapper.properties` points there via a `file://` URL and records `distributionSha256Sum`, so integrity is still enforced. The canonical HTTPS URL is kept in a comment for any machine with working GitHub access.

**Consequence to remember:** anything that resolves through GitHub — some Gradle plugins, JitPack dependencies — will fail on this machine. Prefer Maven Central and Google Maven.

### Environment quirk: Xiaomi blocks USB installs by default

`installDebug` fails with `INSTALL_FAILED_USER_RESTRICTED: Install canceled by user`. Plain `adb install` fails identically, which rules out Gradle and AGP — it is a HyperOS/MIUI device policy.

**Fix:** Settings → Additional settings → Developer options → enable **Install via USB** (and **USB debugging (Security settings)** where present). Xiaomi often gates these behind a signed-in Mi account and an active internet connection.

Worth knowing that `install_non_market_apps` reads `1` and `adb_install_needs_confirmation` reads `null` — neither reflects this restriction, so those settings are not a useful diagnostic here.

---

## 5. Architecture

```
D:\DSP_Android_App_development_Project\
├── DEVELOPMENT.md          build commands, invariants, working rules
├── README.md          this file
├── PLAN.md            phase checklist
├── CONCEPTS.md        all Android/Kotlin/DSP explanations
├── MISTAKES.md        append-only error log
├── matlab/
│   └── gen_fixtures.m golden-reference vector generator
└── DspLab/            Gradle project root
    └── app/src/
        ├── main/java/com/lakshay/dsplab/
        │   ├── dsp/       PURE KOTLIN — zero android.* imports
        │   ├── ui/charts/   Compose Canvas plots
        │   ├── ui/screens/  one per syllabus unit
        │   └── audio/       Phase 2 only
        └── test/
            ├── java/...            JVM unit tests
            └── resources/fixtures/ MATLAB golden vectors
```

### The load-bearing decision

**The `dsp/` package has zero Android dependencies.**

Consequence: every DSP kernel runs under plain JVM unit tests — milliseconds, no device, no emulator, no deployment cycle. Testing the FFT never requires plugging in a phone.

This is what makes the verification discipline affordable. If checking a filter took a two-minute build-and-deploy, corners would get cut. At sub-second feedback, they don't. If a file in `dsp/` ever needs an `android.*` import, that is a design error, not a reason to add the import.

---

## 5b. Submission artifacts

| Artifact | Location |
|---|---|
| **Release APK** | `dist/DspLab_v1.1_EC1305_minSdk26_2026-08-07.apk` — 0.97 MB, signed, minified |
| Demo walkthrough | `DEMO.md` |
| Screenshots | `docs/screenshots/` — 8 images, named by CO and device |
| Syllabus coverage | §2 of this file |
| Test evidence | `.\gradlew.bat test` → 155 tests, 0 failures |

**Release signing.** The keystore lives at `D:\Android\keystores\dsplab-release.jks`, deliberately **outside** the repository, and its credentials are in `DspLab/keystore.properties`, which is gitignored. A fresh clone therefore still builds — it just cannot produce a signed release until those are recreated. Regenerate with:

```powershell
keytool -genkeypair -v -keystore D:\Android\keystores\dsplab-release.jks `
  -alias dsplab -keyalg RSA -keysize 2048 -validity 10000
```

**The APK is a build output and is gitignored**, like any other. Rebuild it with `.\gradlew.bat assembleRelease`.

R8 shrinking is **on** for release (0.95 MB against 11.2 MB debug, an 11× reduction). Minification can break things that only appear at runtime, so the release build was installed on the phone and every screen walked before being called done.

## 6. Building and running

```powershell
cd D:\DSP_Android_App_development_Project\DspLab
.\gradlew.bat test                       # JVM unit tests — main development loop
.\gradlew.bat testDebugUnitTest --tests "*FftTest*"   # single test class
# `test` is an aggregate lifecycle task and rejects --tests; use testDebugUnitTest to filter.
.\gradlew.bat assembleDebug              # build APK
.\gradlew.bat installDebug               # build + install on connected phone
.\gradlew.bat clean                      # reclaim disk

adb devices                              # confirm phone attached
adb logcat -s DspLab                     # app logs only
```

Regenerate MATLAB fixtures by running `matlab/gen_fixtures.m`.

---

## 7. Verification methodology

Correctness claims in this project rest on evidence, not on plots looking plausible. Every DSP kernel goes through the same five steps, **in this order**:

1. **Hand-computable known case, written before the implementation exists.** The 4-point DFT of `[1,0,0,0]` is all ones; an impulse through a filter returns its impulse response. These are verifiable by hand, so they cannot quietly agree with a bug. **The test is run first and observed failing** — a test that passes the moment it's written proves nothing about the code.
2. **Implement, confirm the test passes.**
3. **Cross-check against an independent implementation.** The radix-2 FFT is checked against the naive O(N²) DFT. Two implementations written differently that agree is real evidence; one implementation agreeing with itself is not.
4. **MATLAB golden vector comparison** within a stated tolerance.
5. **Sweep N and inspect the error.** It must fall toward machine precision. **Error that stays flat as N varies indicates a structural failure, not a tolerance problem.** This check catches bugs the other four miss.

### Fixture conventions

- Filenames encode full scope: `fft_radix2_N-1024_fs-8000_sig-chirp_v1_2026-08-06.json`. A debug run can then never silently overwrite a real result set.
- Every fixture embeds its own config block — MATLAB version, exact function call, parameters, date. A result without its configuration is not reproducible and is not cited here.

### Known convention traps

Documented in `CONCEPTS.md` and **asserted in tests rather than assumed**. When a fixture comparison fails, the convention is the first suspect, not the arithmetic.

- MATLAB's `fft` applies no `1/N` scaling; `ifft` applies `1/N`. Textbook conventions vary.
- `fir1` normalizes frequency so `1.0` means Nyquist (fs/2), not fs.
- Window functions differ between symmetric and periodic definitions.

### Verification results

*(Filled in as kernels are completed — kernel, fixture, tolerance, max observed error, error-vs-N behavior.)*

| Kernel | Fixture | Rel. tolerance | Max rel. error | Sweep OK? |
|---|---|---|---|---|
| `Dft.forward` | `dft_chirp_N-128_fs-8000_v1_2026-08-07` | 1e-13 | **1.05e-15** | ✓ |
| `Dft.forward` | `dft_complexexp_N-32_k0-5_fs-8000_v1_2026-08-07` | 1e-13 | **1.44e-16** | ✓ |
| `Dft.forward` | `dft_offbin_N-64_fs-8000_v1_2026-08-07` | 1e-13 | **2.56e-16** | ✓ |
| `Dft.forward` | `dft_twotone_N-64_fs-8000_v1_2026-08-07` | 1e-13 | **4.64e-16** | ✓ |
| `Dft.inverse` | all four above (fed MATLAB's spectrum) | 1e-12 | **1.12e-15** | ✓ |
| `Fft.forwardDit` | all 6 power-of-two fixtures | 1e-13 | **5.35e-16** | ✓ |
| `Fft.forwardDif` | all 6 power-of-two fixtures | 1e-13 | **5.20e-16** | ✓ |
| `Fft.inverse` | all 6 (fed MATLAB's spectrum) | 1e-12 | **9.18e-16** | ✓ |
| `Windows.*` | 16 fixtures: 4 windows × N∈{33,64} × both conventions | 1e-13 | **6.66e-16** | n/a |
| `Goertzel` | vs MATLAB-verified `Dft`, every bin, N ∈ {1,2,5,8,16,37,64} | 1e-10 | **1.55e-13** | grows with N (see note) |
| `FirDesign.*` | 18 fixtures: 4 types × 4 windows × scaled/noscale | 1e-12 | **4.44e-16** | n/a |
| `IirDesign` bilinear | 6 fixtures: `butter` LP orders 2–8, HP orders 2–4 | 1e-11 | **2.67e-15** | n/a |
| `IirDesign` impulse inv. | 4 fixtures vs `impinvar`, orders 1–4 | 1e-11 | **1.53e-16** | n/a |

Error-vs-N sweep for the round trip (`DftTest`), confirming machine-precision behaviour rather than a flat floor:

| N | 4 | 8 | 16 | 32 | 64 | 128 | 256 |
|---|---|---|---|---|---|---|---|
| max err | 5.6e-17 | 2.8e-16 | 2.5e-16 | 6.7e-16 | 8.9e-16 | 1.1e-15 | 2.0e-15 |

Error rises roughly with accumulated rounding as N grows and never plateaus at a macroscopic value — which is the check that would have caught a structural bug.

FFT-vs-naive-DFT relative error across N (`FftTest`):

| N | 8 | 16 | 32 | 64 | 128 | 256 | 512 | 1024 |
|---|---|---|---|---|---|---|---|---|
| rel. err | 1.0e-16 | 4.3e-16 | 2.5e-16 | 3.8e-16 | 7.1e-16 | 8.2e-16 | 1.2e-15 | 1.7e-15 |

**The FFT is more accurate than the naive DFT, not just faster.** Measured against MATLAB at N=1024: FFT 2.644e-16, naive DFT 6.023e-16. The FFT accumulates rounding over log₂(1024)=10 butterfly stages, while the naive DFT sums 1024 terms per bin. This is asserted as a test, not just noted.

**Convention confirmed empirically, not assumed:** the complex-exponential fixture `exp(+j2πk₀n/N)` with k₀=5, N=32 transforms to a peak at **bin 5** (not bin 27) of magnitude **exactly 32.0** (not 1.0). That single fixture pins down both the exponent sign and the absence of forward scaling, against MATLAB.

---

## 8. Feature status

| Feature | Phase | Status |
|---|---|---|
| Environment + smoke test | 0 | **COMPLETE** — builds, tests, installs, and runs on the phone |
| DSP core kernels | 1A | **COMPLETE** — 155 tests, 0 failures |
| MATLAB fixture pipeline | 1B | **COMPLETE** — 50 fixtures, all verified |
| Six screens | 1C | **COMPLETE** — all six confirmed rendering on the phone; screenshots in `docs/screenshots/` |
| Live microphone | 2 | **COMPLETE** — permission flow, capture, spectrum, spectrogram, live FIR filtering |
| Submission polish | 3 | **COMPLETE** — coverage table, `DEMO.md`, signed release APK |

---

## 9. Changelog

### 2026-08-06 — Project initiation

**Built:**
- Project documentation foundation: `DEVELOPMENT.md`, `README.md`, `PLAN.md`, `CONCEPTS.md`, `MISTAKES.md`.

**Decided:**
- Staged scope — Phase 1 deterministic visualizer, Phase 2 live microphone, with Phase 2 as the explicit cut line if the deadline tightens.
- Kotlin + Jetpack Compose; NDK/C++ rejected as disproportionate for a course project.
- Physical phone over USB rather than emulator, driven by 7.7 GB RAM, virtualization being off, and scarce disk.
- MATLAB as golden-reference oracle, confirmed available with Signal Processing Toolbox.
- Pure-Kotlin `dsp/` package with zero Android imports — the decision that makes fast verification possible.
- Android Studio + SDK to be installed on D: per preference, with a measured fallback to E: for the Gradle cache if space runs short.

**Completed from Phase 0:**
- 0.5 — `git init` on `main`, Android/Gradle `.gitignore`, initial commit `03c762e`.
- 0.6 — disk baseline measured.

**Verified:**
- No Android toolchain present (no JDK, Studio, SDK, Gradle). Git and Python present.
- MATLAB R2025a with Signal Processing Toolbox 25.1 confirmed via MCP.
- Machine specs and free disk space measured and recorded in §4.
- Free space cross-checked with two independent methods (`Win32_LogicalDisk` and `Get-PSDrive`) after the D:/E: figures shifted mid-session — both agree.

**Changed mid-session:**
- D: free space went from 13.7 GB to 20.5 GB; E: from 13.2 GB to 6.3 GB. The disk risk that dominated planning is substantially reduced, but the planned E: fallback for `GRADLE_USER_HOME` is no longer viable and was reassigned to C:. `DEVELOPMENT.md`, `PLAN.md`, and §4 were all updated rather than left carrying the stale numbers.

**Open:**
- Phase 0 is blocked on the Android Studio install, which needs a GUI installer.
- Phone's Android version still unknown; sets final `minSdk`.

### 2026-08-06 (later) — Toolchain installed, project scaffolded, first build green

**Built:**
- `DspLab/` Gradle project scaffolded by hand: AGP 9.3.1, Kotlin 2.4.10, Compose BOM 2026.06.01, Gradle 9.7.0, `compileSdk` 37, `minSdk` 26.
- Version catalog at `DspLab/gradle/libs.versions.toml`.
- `MainActivity.kt` — Phase 0 Compose smoke screen.
- `HarnessSmokeTest.kt` — proves the JVM test harness runs (and *only* that; noted in the file itself, since a test that passes on first write is not evidence about code).

**Verified:**
- `.\gradlew.bat test` → **BUILD SUCCESSFUL**, both tests pass.
- `.\gradlew.bat assembleDebug` → 11.1 MB debug APK.
- Gradle distribution SHA-256 matched Gradle's published checksum before being staged locally.
- All dependency repositories reachable from the JVM (probed per host).

**Negative results / problems hit:**
- **Phone still `unauthorized`** — the on-device "Allow USB debugging?" prompt has not been accepted, so `installDebug` has never run and the Phase 0 gate is **not** met. The build half is done; the on-device half is not.
- GitHub unreachable from the JVM; worked around and documented in §4.
- `org.jetbrains.kotlin.android` rejected under AGP 9 — removed.
- Three entries added to `MISTAKES.md`, including a false "checksum MISMATCH" caused by comparing against an unparsed value.

**Decided:**
- `GRADLE_USER_HOME` left at its C: default rather than moved to D:. The cache grows, and keeping it on C: (30.9 GB free) protects the tight drive. This supersedes the plan's D:-relocation assumption.

### 2026-08-06 (end of session) — Phone identified; Phase 0 gate one step short

**Verified:**
- Phone authorized: **Xiaomi 2406ERN9CI, Android 15, API 35, arm64-v8a**. API 35 ≥ `minSdk` 26, so the provisional `minSdk` stands unchanged.

**Negative result — the Phase 0 gate is NOT met:**
- `installDebug` fails with `INSTALL_FAILED_USER_RESTRICTED`. Plain `adb install` fails the same way, which isolates it to Xiaomi device policy rather than the build. **Everything upstream of installation works**: dependencies resolve, Kotlin compiles, tests pass, the APK builds and is signed. The app has still never run on hardware, so the toolchain is not yet proven end to end.
- Fix is a phone-side toggle (**Install via USB**), documented in §4.

**Disk:** D: 15.5 GB free after the full toolchain plus a build. `~/.gradle` on C: is 0.86 GB. No relocation needed.

### 2026-08-06 (final) — PHASE 0 COMPLETE

**Verified end to end on hardware:**
- `Install via USB` enabled on the phone; `installDebug` → **BUILD SUCCESSFUL, installed on 1 device**.
- App launched via `am start` and confirmed as `topResumedActivity` (pid 12327) — not merely installed, but *running in the foreground*.
- Compose renders correctly on the device. Evidence: `docs/screenshots/phase0-smoke_device-2406ERN9CI_android-15_api-35_2026-08-06.png`

**The Phase 0 gate is met.** Kotlin compiles → JVM tests run → APK builds → installs → runs on a real phone. Every link in that chain is now demonstrated rather than assumed, which is what Phase 1A depends on: from here, a DSP kernel can be written, tested in milliseconds on the JVM, and shipped to the phone without any unknown in between.

**Minor note:** capturing the screenshot via PowerShell's `>` redirection corrupted the PNG (BOM prepended, bytes mangled). `adb pull` is the correct route for binary data off the device. Logged in `MISTAKES.md`.

**Next:** Phase 1A begins with `Complex.kt` and `Dft.kt` — starting from the hand-computable 4-point DFT of `[1,0,0,0]` → all ones, written and observed failing before any implementation exists.

### 2026-08-07 — PHASE 1A COMPLETE: the whole DSP core

**Built** (all pure Kotlin, zero `android.*` imports):

| File | What it provides |
|---|---|
| `Complex.kt` · `Polynomials.kt` | complex arithmetic; polynomial multiply/evaluate/roots |
| `SignalGen.kt` | sine, cosine, square, sawtooth, chirp, noise, impulse, step, sums |
| `Dft.kt` · `Fft.kt` | naive O(N²) reference; radix-2 DIT and DIF |
| `Windows.kt` | rectangular, Hann, Hamming, Blackman, both conventions |
| `Goertzel.kt` | single-bin detection, arbitrary frequencies, DTMF |
| `FirDesign.kt` | windowed sinc (LP/HP/BP/BS) + frequency sampling |
| `IirDesign.kt` | Butterworth via bilinear and impulse invariance, `Zpk` form |
| `Filter.kt` | direct form I/II, cascade biquads, streaming state |
| `Multirate.kt` | decimation, interpolation, rational I/D conversion |

**Verified:** 155 tests, 0 failures. 50 MATLAB fixtures, every kernel that has a MATLAB counterpart matching to ≤ 4.4e-16 (worst case across all fixture families).

**Bugs the tests caught** (each is a case the code got wrong and a test found):
- Goertzel returned `e^{jwN}·X(w)` — correct on-bin, wrong everywhere else.
- Frequency sampling at even N produced ~1e-16 instead of a filter (half-integer group delay).
- `toSecondOrderSections` broke at order 8 from root-finding a repeated root.

**A test that was itself wrong:** the interpolation image check searched at 15 kHz while scanning only to 8 kHz, so it passed while measuring nothing. Its negative-control twin exposed it. Now in `MISTAKES.md` as: for every "this quantity is small" assertion, add the paired case where the same measurement must be large.

**Approach changed once, deliberately:** second-order sections are built from `Zpk` (zeros and poles carried forward) rather than recovered from coefficients by root-finding. Cascade-vs-direct agreement went from failing to 1.5e-14 at order 8.

**Next:** Phase 1C — Compose Canvas chart primitives, then the six screens.

### 2026-08-07 — Phase 1C: chart primitives, app shell, all six screens

**Built:**
- `ui/charts/Charts.kt` — `TimePlot`, `SpectrumPlot`, `PoleZeroPlot`, `OverlaySpectrumPlot`. Drawing decimates to a min/max envelope per pixel column, so a 4096-point signal renders correctly (and quickly) into ~1000 pixels without the aliasing that naive subsampling would introduce.
- `ui/components/Controls.kt` — stateless `ChoiceRow`, `ValueSlider`, `IntSlider`, `InfoCard`. All state is hoisted to the screen.
- Six screens, one per syllabus unit, plus a module-list shell.

**Design decisions:**
- **No navigation library.** Six flat screens with no arguments to pass; a single `rememberSaveable` index plus `BackHandler` does the whole job and survives rotation.
- **No experimental Compose APIs.** `TopAppBar` and `ExposedDropdownMenuBox` are still opt-in, so the header is a plain `Row` and choices use stable `FilterChip`s.
- **The DFT-vs-FFT race runs on `Dispatchers.Default`.** A 2048-point naive DFT is ~4 million complex operations and would freeze the UI thread outright.

**Verified:**
- `assembleDebug` and `installDebug` succeed.
- App launches and is `topResumedActivity`; logcat shows no exceptions from the package.

**Initially blocked, then resolved:** the first capture attempt returned black frames. The phone was locked and asleep, and `KEYCODE_WAKEUP`, `KEYCODE_POWER` and `svc power stayon` were all refused (`mWakefulness=Asleep`, `mDreamingLockscreen=true`) — the same Xiaomi permission family as the earlier install restriction. Unlocking the phone by hand resolved it. Worth remembering: **adb cannot wake or unlock this device; screenshots need the phone unlocked with the screen on.**

### 2026-08-07 — PHASE 1 COMPLETE: all six screens confirmed on device

Each screen was navigated to via `adb input tap` and captured. Screenshots are in `docs/screenshots/phase1c-*`, named with the CO they cover and the device.

**Verified visually and found correct:**

| Screen | What the screenshot confirms |
|---|---|
| Signal Generator | 500 Hz sine showing 32 cycles over 512 samples at fs=8000; a single spectral line |
| DFT/FFT Explorer | Textbook leakage skirts from a rectangular window on the 1000.5 Hz off-bin tone |
| FIR Designer | Windowed-sinc impulse response with side lobes, 41 taps at order 40, sharp roll-off |
| IIR Designer | Live prewarping arithmetic (0.9425 → 1.0191, ratio 1.081×), monotonic Butterworth |
| IIR pole-zero | 4 poles in conjugate pairs inside the unit circle, 4 coincident zeros at z=−1, decaying impulse response, "2 second-order sections" |
| Multirate | Filter switch plus the live fold-frequency readout ("would fold to 1000 Hz") |
| Processors | Reference text across all six architecture topics |

**One bug found only by looking.** Coincident zeros were drawn on top of one another, so a Butterworth lowpass's n-fold zero at z=−1 appeared as a single marker and the multiplicity was invisible. Repeated roots now render as nested rings. No unit test would have caught this — the values were all correct; only the picture was misleading. A reminder that "the tests pass" and "the app communicates the right thing" are different claims.

### 2026-08-07 — PHASE 3 COMPLETE: submission ready

**Built:**
- **Syllabus coverage table** (§2): 17 topics, each mapped to implementation file, screen, and the specific measured evidence behind it. Deferred topics listed explicitly.
- **`DEMO.md`**: an 8–10 minute walkthrough with ★ priorities, the exact numbers to quote, expected questions, and a troubleshooting table.
- **Signed release APK**, `dist/DspLab_v1.0_EC1305_minSdk26_2026-08-07.apk`.

**Verified:**
- Release APK is **0.95 MB against 11.2 MB debug** — an 11× reduction from R8.
- Signature confirmed via `apksigner verify --print-certs`.
- **Installed and run on the phone**, all six screens walked, no exceptions from the package. Minification breaks things that only surface at runtime, so a shrunk build that was never executed would not have been evidence of anything.
- `versionName=1.0`, `minSdk=26`, `targetSdk=37` confirmed from `dumpsys package`.

**A stale-documentation bug fixed.** The syllabus mapping table in §2 still read "Not started" on every row while the entire app was built and tested. It had been written during planning and never revisited — precisely the failure DEVELOPMENT.md §2.1 warns about, where two places claim different things and the wrong one is the readable one. Replaced with the evidence-bearing coverage table.

**Project status:** Phases 0, 1 and 3 complete. Phase 2 (live microphone) remains the pre-agreed cut line and was not built.

### 2026-08-07 — PHASE 2 COMPLETE: live microphone

The pre-agreed cut line turned out not to be needed.

**Built:**
- `audio/RingBuffer.kt` — **pure Kotlin, no android imports**, so it is unit tested on the JVM like everything in `dsp/`.
- `audio/AudioCapture.kt` — the only Android-dependent piece of the audio path, deliberately thin: open the device, copy blocks into the ring, close it. Reads on a dedicated `THREAD_PRIORITY_URGENT_AUDIO` thread.
- `ui/charts/Spectrogram.kt` — rolling history plus a level meter.
- `ui/screens/LiveAudioScreen.kt` — permission flow, live spectrum, spectrogram, real-time FIR filtering.

**The claim that mattered, and it held: no new signal processing was written.** The screen uses `Windows`, `Fft`, `FirDesign` and `Filter` exactly as Phase 1 left them. Live audio turned out to be a new *data source*, not new mathematics — which is what a correctly factored core is supposed to buy.

**Verified on device:**
- Permission: `granted=false` → rationale → system prompt → `granted=true`.
- `AudioRecord` at 44100 Hz PCM_FLOAT, 20 s of continuous capture with no dropouts logged.
- A 1000 Hz lowpass produces a **sharp spectral cliff at 1000 Hz**, and the spectrogram captured the before/after transition in one frame — broadband on the left, only the low band surviving on the right.
- Leaving the screen released the microphone (OS indicator went out), confirming the `DisposableEffect` teardown.

**Why `RingBuffer` is pure Kotlin.** Its worst failure mode is wraparound scrambling sample *order*, and a shuffled block still produces a perfectly plausible spectrum. It cannot be caught by looking at the app — only by exact comparison in a test. There are 10, including a concurrent writer/reader case asserting monotonic ordering.

**One test of mine was wrong again.** The concurrency test first asserted a snapshot could hold "at most two distinct values". With a 4096-sample buffer, 256-sample blocks and a 1024-sample snapshot, four blocks fit by construction — four values is correct, not a defect. Replaced with an ordering assertion, which is what actually detects tearing and does not depend on the block arithmetic.

**Design decisions:**
- Synchronised ring buffer rather than lock-free. The critical sections are two array copies over a few thousand doubles; correctness is worth far more than the microseconds a lock-free version saves.
- The spectrogram blits **one** bitmap instead of thousands of `drawRect` calls.
- A perceptually ordered colour ramp, not a rainbow — rainbow maps invert perceived lightness partway along and invent edges the data does not contain.

**Release build verified.** `Install via USB` had reverted on the phone and blocked three install attempts; once re-enabled, v1.1 installed and **all seven screens were walked on the signed, minified build with no crashes and no R8 breakage.** Live Audio confirmed capturing at 44100 Hz with the level meter, spectrum and spectrogram live under minification.

**A small artifact bug caught at the same time:** the APK filename said v1.1 while the manifest still read `versionName=1.0`. Corrected to `versionCode=2 / versionName=1.1`. An artifact whose name claims a version its manifest denies is exactly the kind of thing that wastes an hour six months later.

### 2026-08-08 — `CONCEPTS.md`: Android section written against this repo's code

The Android material in `CONCEPTS.md` covered vocabulary — lifecycle, recomposition, dispatchers — but not the working knowledge of how an app is actually wired. Added a **"Reading this app's Android code"** section that closes that gap by walking the real files rather than explaining generically:

- **A reading order** (`MainActivity` → `Controls` → `SignalGeneratorScreen` → `Charts` → `LiveAudioScreen` → `AudioCapture`), easiest to hardest.
- **Line-by-line walkthroughs** of `MainActivity.kt` and `LiveAudioScreen.kt` — between them they touch navigation, state, effects, lifecycle, permissions and threading.
- **Topics previously missing entirely:** effect selection (`LaunchedEffect` vs `DisposableEffect` vs `rememberCoroutineScope`) and why effect *keys* are the whole design of the analysis loop; the three-tier state model and **why this app has no `ViewModel`**; runtime vs install-time permissions; modifier ordering; resources and what the manifest does before any code runs; the version catalog and what a BOM buys.
- **What a larger app would add and why this one doesn't** — `ViewModel`, Navigation Compose, repository, DI, `Flow`, Room — with the audio pipeline named as the clearest candidate, since it polls every 40 ms where a `Flow` would be idiomatic.
- **One wart left visible on purpose**: the empty `Column` used as a spacer at `MainActivity.kt:119`, where `Spacer` is the idiom.

Every code claim in the section was verified against the files before committing rather than written from memory — the empty-`Column` line number, `testImplementation(libs.gson)` being test-only, `platform(libs.androidx.compose.bom)`, the `rememberSaveable` + `Module.valueOf` + `runCatching` navigation, `BackHandler(enabled = …)`, and `uses-feature required="false"`.
