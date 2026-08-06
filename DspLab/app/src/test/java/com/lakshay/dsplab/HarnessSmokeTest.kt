package com.lakshay.dsplab

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Proves the JVM unit-test harness itself runs. That is all it proves.
 *
 * Deliberately trivial: per DEVELOPMENT.md a test that passes the moment it is
 * written is worthless as evidence about *code*. This one is evidence about
 * the *harness* -- that `gradlew test` compiles and executes tests at all,
 * which is the Phase 0 gate. Every DSP test from Phase 1A onward must instead
 * be observed failing before its implementation exists.
 */
class HarnessSmokeTest {

    @Test
    fun `jvm unit tests execute`() {
        assertEquals(4, 2 + 2)
    }

    @Test
    fun `doubles are IEEE 754 as MATLAB fixtures assume`() {
        // 0.1 + 0.2 != 0.3 exactly, in MATLAB and on the JVM alike. If this
        // ever failed, comparing against MATLAB fixtures bit-for-bit would be
        // built on sand.
        assertEquals(0.30000000000000004, 0.1 + 0.2, 0.0)
    }
}
