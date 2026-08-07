# MISTAKES.md

**Append-only.** Entries are never edited or deleted, including ones that later look obvious. The value is in the accumulated pattern, and a log that gets tidied stops being evidence.

**Format:** `[class of error] → [why it matters] → [prevention rule]`

**Rules:**
- Every entry ties to a specific incident in *this* project. No hypotheticals.
- The prevention rule must be actionable — something checkable next time, not "be more careful."
- Add the entry when the bug is understood, not when it's fixed. Those are different moments.

---

## Entries

- **2026-08-06 — Concluded "the network works" from a probe run in a different runtime than the one doing the work.** PowerShell downloaded the Gradle distribution successfully, so network access was treated as a solved question; the JVM then failed on the same URL. Two build cycles were spent on the wrapper before the real boundary (GitHub unreachable *from the JVM only*) was found. → A capability verified in runtime A says nothing about runtime B. Reachability, TLS, proxy handling, and DNS all differ between PowerShell, the JVM, and the Gradle daemon. → *When a tool fails on the network, probe from that tool's own runtime before concluding anything about "the network." A ten-line JVM probe answered in one run what two build cycles had not.*

- **2026-08-06 — Reported a definitive "MISMATCH — DO NOT USE" from a comparison against a value that had failed to parse.** `Invoke-WebRequest.Content` returned a `byte[]` rather than a string, `.Trim()` threw, `$published` stayed empty, and the empty string compared unequal to the real hash. The output looked like a genuine integrity failure on a 143 MB binary. → An unparsed or empty value compared against a real one yields a confident, wrong negative — indistinguishable from a true failure at a glance. → *Before comparing parsed data, assert the parsed value is non-empty and well-formed. A comparison whose inputs were never validated is not evidence in either direction.*

- **2026-08-07 — Applied a linear-phase ramp valid for odd length to an even-length design.** Frequency sampling uses group delay M=(N−1)/2. For odd N that is an integer and the resulting spectrum is conjugate-symmetric, so the inverse transform is real. For even N it is a half-integer, `e^{−j2πM} = −1`, and the spectrum comes out *anti*-conjugate-symmetric — the inverse transform is imaginary and taking `.re` returned ~1e-16 instead of the filter. → The failure was silent and total: a plausible-looking array of near-zero coefficients rather than an exception. Had the test asserted only "coefficients are symmetric" it would have passed, since all-zeros is symmetric. → *When a derivation divides by 2 or halves an index, check the even and odd cases separately — they are different derivations. And prefer a test that asserts a positive value the code must produce over one that asserts a structural property zeros would satisfy.*

- **2026-08-07 — Assumed a formula verified at integer bins generalised to non-integer ones.** The Goertzel resonator returns `e^{jwN}·X(w)`, and that factor is unity *only* when `w·N` is a multiple of 2π — that is, only exactly on a DFT bin. Seven integer-bin tests and a DTMF detection test all passed against the uncorrected version; only the off-bin test, comparing the complex value against a direct sum, failed. → A special case that makes an error term vanish will hide that error completely. Integer bins zero out the phase factor; magnitude-only checks zero it out again, since |e^{jwN}|=1. Two independent blind spots stacked. → *When a derivation has a term that vanishes under the conditions you are testing, construct a case where it does not vanish. And whenever a quantity is complex, assert the complex value somewhere — magnitude-only assertions cannot see phase.*

- **2026-08-06 — Documented a build command in `DEVELOPMENT.md` without ever running it.** `.\gradlew.bat test --tests "*FftTest*"` was written into the commands section during project setup and failed the first time it was actually needed: `test` is an aggregate lifecycle task and rejects `--tests`. The working form is `testDebugUnitTest --tests`. → A wrong command in the canonical docs is worse than no command; it is trusted and costs a debug cycle at the exact moment someone needs it. → *Every command written into `DEVELOPMENT.md` or `README.md` must be executed once before it is committed. An untested command is a claim, not documentation.*

- **2026-08-06 — Piped binary data through PowerShell's `>` redirection and got a corrupted file.** `adb exec-out screencap -p > out.png` produced a 85 KB file that was not a PNG: PowerShell prepended a UTF-8 BOM (`ef bb bf`) and mangled the stream, because `>` is a *text* redirection that applies encoding. `adb pull` produced a valid 50 KB PNG from the same source. → Corruption was silent — the file existed, had a plausible size, and only failed when something actually parsed it. A checksum or size check would have passed. → *Never route binary through PowerShell's `>`, `Out-File`, or `Set-Content`. Use the tool's own file-output mode (`adb pull`, `curl -o`, `-OutFile`) or `[System.IO.File]::WriteAllBytes`. Verify binaries by magic bytes, not by size.*

- **2026-08-06 — Scaffolded a build file from remembered plugin conventions instead of the installed toolchain's rules.** Applied `org.jetbrains.kotlin.android` alongside AGP 9.3.1; AGP 9 has built-in Kotlin support and rejects it outright. Cost one 92-second configuration cycle. → Major-version toolchain migrations silently invalidate patterns that were correct a version earlier, and the scaffolding was otherwise sound. → *Resolve versions from the authoritative source, then check that major version's migration notes before writing build files. The version numbers here were correctly queried from Maven metadata; the plugin **structure** was assumed and was the thing that broke.*

---

## Watchlist

Not mistakes yet — error classes this project is *structurally* set up to hit, recorded in advance so they're recognized fast rather than debugged from scratch. Each moves into Entries above (with its real incident) the first time it actually bites.

- **Convention mismatch read as an arithmetic bug.** MATLAB vs textbook DFT scaling, `fir1` Nyquist normalization, symmetric vs periodic windows. A uniform factor-of-N or factor-of-2 discrepancy is almost never a broken butterfly. → *Check the convention before debugging the math; see `CONCEPTS.md` § DSP conventions.*
- **Tolerance loosened until a test passes.** The tempting fix when a fixture comparison is "close." → *If a tolerance needs raising, sweep N first. Error that doesn't fall toward machine precision is structural, and no tolerance makes it correct.*
- **A test written after the code, passing on first run.** Proves nothing about the implementation. → *Run every new test against absent or broken code first and observe it fail.*
- **Disk exhaustion mid-build on D:.** Gradle caches grow quietly. → *Check free space before adding SDK components or dependencies; the 4 GB fallback trigger is in `README.md` §4.*
