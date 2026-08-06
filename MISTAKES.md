# MISTAKES.md

**Append-only.** Entries are never edited or deleted, including ones that later look obvious. The value is in the accumulated pattern, and a log that gets tidied stops being evidence.

**Format:** `[class of error] → [why it matters] → [prevention rule]`

**Rules:**
- Every entry ties to a specific incident in *this* project. No hypotheticals.
- The prevention rule must be actionable — something checkable next time, not "be more careful."
- Add the entry when the bug is understood, not when it's fixed. Those are different moments.

---

## Entries

*None yet — this project started 2026-08-06.*

---

## Watchlist

Not mistakes yet — error classes this project is *structurally* set up to hit, recorded in advance so they're recognized fast rather than debugged from scratch. Each moves into Entries above (with its real incident) the first time it actually bites.

- **Convention mismatch read as an arithmetic bug.** MATLAB vs textbook DFT scaling, `fir1` Nyquist normalization, symmetric vs periodic windows. A uniform factor-of-N or factor-of-2 discrepancy is almost never a broken butterfly. → *Check the convention before debugging the math; see `CONCEPTS.md` § DSP conventions.*
- **Tolerance loosened until a test passes.** The tempting fix when a fixture comparison is "close." → *If a tolerance needs raising, sweep N first. Error that doesn't fall toward machine precision is structural, and no tolerance makes it correct.*
- **A test written after the code, passing on first run.** Proves nothing about the implementation. → *Run every new test against absent or broken code first and observe it fail.*
- **Disk exhaustion mid-build on D:.** Gradle caches grow quietly. → *Check free space before adding SDK components or dependencies; the 4 GB fallback trigger is in `README.md` §4.*
