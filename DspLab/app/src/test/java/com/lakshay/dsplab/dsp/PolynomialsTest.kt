package com.lakshay.dsplab.dsp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * Polynomial helpers used by the IIR designs.
 *
 * Tested directly rather than only through IirDesign: the stability test there
 * asserts |pole| < 1, which a root finder returning small garbage would also
 * satisfy. These cases have hand-known answers.
 */
class PolynomialsTest {

    private fun c(re: Double, im: Double = 0.0) = Complex(re, im)

    @Test
    fun `multiplying (x-2)(x-3) gives x^2 - 5x + 6`() {
        val p = arrayOf(c(1.0), c(-2.0))
        val q = arrayOf(c(1.0), c(-3.0))
        val r = Polynomials.multiply(p, q)
        assertEquals(3, r.size)
        assertEquals(1.0, r[0].re, 1e-15)
        assertEquals(-5.0, r[1].re, 1e-15)
        assertEquals(6.0, r[2].re, 1e-15)
    }

    @Test
    fun `multiplying conjugate factors gives real coefficients`() {
        // (x - (a+bi))(x - (a-bi)) = x^2 - 2a x + (a^2+b^2)
        val a = 0.3
        val b = 0.7
        val r = Polynomials.multiply(
            arrayOf(c(1.0), -c(a, b)),
            arrayOf(c(1.0), -c(a, -b))
        )
        assertEquals(-2 * a, r[1].re, 1e-15)
        assertEquals(a * a + b * b, r[2].re, 1e-15)
        for (coeff in r) {
            assertTrue("coefficient $coeff should be real", abs(coeff.im) < 1e-15)
        }
    }

    @Test
    fun `evaluate matches direct substitution`() {
        // p(x) = x^2 - 5x + 6, p(4) = 16 - 20 + 6 = 2
        val p = arrayOf(c(1.0), c(-5.0), c(6.0))
        assertEquals(2.0, Polynomials.evaluate(p, c(4.0)).re, 1e-15)
        assertEquals(0.0, Polynomials.evaluate(p, c(2.0)).re, 1e-14)
        assertEquals(0.0, Polynomials.evaluate(p, c(3.0)).re, 1e-14)
    }

    @Test
    fun `roots of x^2 - 5x + 6 are 2 and 3`() {
        val r = Polynomials.roots(doubleArrayOf(1.0, -5.0, 6.0))
        assertEquals(2, r.size)
        val values = r.map { it.re }.sorted()
        assertEquals(2.0, values[0], 1e-10)
        assertEquals(3.0, values[1], 1e-10)
        for (root in r) assertTrue("root $root should be real", abs(root.im) < 1e-10)
    }

    @Test
    fun `roots of x^2 + 1 are plus and minus i`() {
        val r = Polynomials.roots(doubleArrayOf(1.0, 0.0, 1.0))
        assertEquals(2, r.size)
        for (root in r) {
            assertEquals("real part", 0.0, root.re, 1e-10)
            assertEquals("magnitude", 1.0, root.abs(), 1e-10)
        }
        assertTrue("should be a conjugate pair", r[0].im * r[1].im < 0)
    }

    @Test
    fun `roots of a known cubic are recovered`() {
        // (x-0.5)(x+0.3)(x-0.8)
        val expected = doubleArrayOf(-0.3, 0.5, 0.8)
        var p = arrayOf(Complex.ONE)
        for (e in expected) p = Polynomials.multiply(p, arrayOf(Complex.ONE, Complex(-e, 0.0)))
        val coeffs = DoubleArray(p.size) { p[it].re }

        val found = Polynomials.roots(coeffs).map { it.re }.sorted()
        assertEquals(3, found.size)
        for (i in expected.indices) {
            assertEquals("root $i", expected[i], found[i], 1e-9)
        }
    }

    @Test
    fun `every returned root actually satisfies the polynomial`() {
        // The general check: whatever the finder returns, p(root) must vanish.
        val coeffs = doubleArrayOf(1.0, -0.4, 0.85, -0.2, 0.05)
        val complexCoeffs = Array(coeffs.size) { Complex(coeffs[it], 0.0) }
        for (root in Polynomials.roots(coeffs)) {
            val residual = Polynomials.evaluate(complexCoeffs, root).abs()
            assertTrue("p($root) = $residual, should be ~0", residual < 1e-9)
        }
    }

    @Test
    fun `spectral radius identifies a stable denominator`() {
        // Poles at 0.9 and -0.5 -> radius 0.9, stable.
        val stable = doubleArrayOf(1.0, -0.4, -0.45)
        assertEquals(0.9, Polynomials.spectralRadius(stable), 1e-9)
        // Pole at 1.2 -> unstable.
        val unstable = doubleArrayOf(1.0, -1.2)
        assertTrue(Polynomials.spectralRadius(unstable) > 1.0)
    }
}
