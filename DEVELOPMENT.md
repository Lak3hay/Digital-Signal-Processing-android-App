# DEVELOPMENT.md

Working notes for anyone building on this repository: what the project is, how to build and test it, the architectural invariants that must not be broken, and the verification discipline the DSP code is held to.

Read this before changing anything under `dsp/`.

## Project

**DSP Lab** â€” an Android app that implements the EC1305 Digital Signal Processing syllabus as an interactive lab. Each syllabus unit is a screen you can manipulate. It is both a graded course deliverable and a learning vehicle.

- **Stack:** Kotlin + Jetpack Compose. Gradle project root is `DspLab/`; docs live at repo root.
- **Test target:** a physical Android phone over USB. **No emulator, no system images** â€” this machine has 7.7 GB RAM, hardware virtualization off, and tight disk.
- **Reference implementation:** MATLAB R2025a + Signal Processing Toolbox, reachable via the `matlab` MCP tools.

| Doc | Purpose |
|---|---|
| `PLAN.md` | Phase checklist. The anti-drift contract â€” tick items, don't invent new ones. |
| `README.md` | Living record of everything. Append at the end of every session. |
| `CONCEPTS.md` | **All** Android/Kotlin/DSP explanations go here, not into chat replies. |
| `MISTAKES.md` | Append-only error log. Never edit or delete past entries. |
| `DEMO.md` | Demonstration walkthrough with the measured numbers to quote. |

## Commands

```powershell
cd D:\DSP_Android_App_development_Project\DspLab
.\gradlew.bat test                       # JVM unit tests â€” the main loop, no device needed
.\gradlew.bat testDebugUnitTest --tests "*FftTest*"   # single test class
# NOTE: `test` is an aggregate lifecycle task and rejects --tests
# ("Unknown command-line option '--tests'"). Filtering needs testDebugUnitTest.
.\gradlew.bat assembleDebug              # build APK
.\gradlew.bat installDebug               # build + install on connected phone
.\gradlew.bat clean                      # reclaim disk

adb devices                              # confirm phone attached
adb logcat -s DspLab                     # app logs only
```

MATLAB fixtures regenerate via the MATLAB MCP tool `run_matlab_file` on `matlab/gen_fixtures.m`.

## Architecture

```
DspLab/app/src/main/java/com/lakshay/dsplab/
  dsp/     â† PURE KOTLIN. ZERO android.* IMPORTS. This invariant is load-bearing.
  ui/charts/   Compose Canvas plots (time, spectrum, pole-zero)
  ui/screens/  one screen per syllabus unit
  audio/       Phase 2 only (AudioRecord, ring buffer)
```

**Why the `dsp/` invariant matters:** with no Android dependency, every DSP kernel runs under plain JVM unit tests in milliseconds â€” no device, no emulator. That is what makes falsify-before-confirm practical here rather than aspirational. **If a file in `dsp/` needs an `android.*` import, the design is wrong â€” stop and reconsider, don't add the import.**

Screens map to syllabus units: Signal Generator (CO-1) Â· DFT/FFT Explorer (CO-2) Â· FIR Designer (CO-3) Â· IIR Designer (CO-3) Â· Multirate (CO-4) Â· Processors reference (theory only).

## Working rules

Distilled from the user's universal working rules. Section numbers refer to that source document.

### Verification

- **Â§1.2 Falsification before confirmation.** Before asserting a fix or feature works, write the test that fails if it doesn't. **Run it against the broken/absent code first and confirm it fails.** A fix that makes an already-passing test pass teaches nothing.
- **Start every new kernel with the hand-computable case.** 4-point DFT of `[1,0,0,0]` â†’ all ones. Impulse through a filter â†’ its impulse response. These are checkable by hand, so they cannot lie.
- **Sweep the input scale.** After a kernel passes, vary N and inspect the error. It must fall toward machine precision. **Error that stays flat as N varies is a structural failure, not a tolerance problem** â€” the most valuable single check in this project.
- **Two independent implementations agreeing is real evidence.** Cross-check the FFT against the naive DFT before trusting either.

### Comparing against MATLAB (Â§2.4)

- **Never compare mismatched definitions.** State the convention explicitly and assert it; do not assume it.
- **Known traps here:** MATLAB's `fft` applies no `1/N` scaling while `ifft` applies `1/N`; textbook conventions differ. `fir1` normalizes frequency so `1.0` means Nyquist (fs/2), not fs. Window definitions differ between symmetric and periodic forms.
- **When a fixture comparison fails, suspect the convention before the arithmetic.** Record the resolved convention in `CONCEPTS.md`.

### Artifacts (Â§3.1, Â§3.3)

- **Encode full scope in fixture/result filenames:** `fft_radix2_N-1024_fs-8000_sig-chirp_v1_2026-08-06.json`, never `fft_test.json`. This prevents a debug run silently overwriting a real result set.
- **Every generated artifact embeds its own config** â€” MATLAB version, exact function call, parameters, date. A result without its configuration is not reproducible and should not be cited.

### Code and changes

- **Â§2.1 Code is truth; comments are intent.** Trace the execution path rather than quoting a comment. If two places claim the same fact, find which one the running code reads, then fix the misleading one â€” never leave both in circulation.
- **Â§4.6 Surgical changes only.** Touch only what the request asks for. Every changed line should trace directly to the request. Remove orphans your change creates; leave pre-existing dead code alone unless asked.
- **Â§2.6 / Â§4.8 Two failures means change approach, not retry.** If an idiom fails twice, replace it â€” switch to a real parser, abstract the workaround, or ask. Never a third attempt at the same thing. If the same error recurs, write a minimal reproduction and trace the path instead of iterating blindly.

### Communication

- **Â§1.3 State negative results first.** If a fix works only in one case, or not at all, say so immediately and before the write-up.
- **Â§1.1 Name assumptions before coding.** Present tradeoffs rather than a single solution when several approaches exist. Stop and ask when genuinely confused rather than guessing.
- **Â§1.4 Flag scope creep explicitly.** Refactoring a module is not fixing a bug in it.
- **Â§4.7 Ask before:** deleting files, destructive operations, or long jobs (state duration and output location). **Proceed autonomously for:** iterative debugging, small test runs, refactoring within clear bounds.

### Disk (project-specific, non-negotiable)

Before installing SDK components or adding dependencies, check free space on D:. **Never install emulator or system-image SDK components** â€” they cost ~8 GB and this project tests on a physical phone.

As of 2026-08-06: D: 20.5 GB free (workable), C: 30.9 GB, **E: only 6.3 GB â€” not a viable fallback**. If D: drops below 4 GB, relocate `GRADLE_USER_HOME` to `C:\gradle-home` and record it in `README.md`.

## Documentation upkeep

At the end of each working session: append to `README.md` (built / verified / broken), tick `PLAN.md`, add any new explanation to `CONCEPTS.md`, and append any new error class to `MISTAKES.md`. Update carefully â€” these are cumulative records, so prefer appending over rewriting.
