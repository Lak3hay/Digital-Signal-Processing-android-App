package com.lakshay.dsplab.dsp

import com.google.gson.Gson
import java.io.File

/**
 * Loader for MATLAB golden-reference fixtures produced by matlab/gen_fixtures.m.
 *
 * Test-only. Field names match the JSON exactly, so no @SerializedName is needed.
 */
class FixtureConfig(
    val generator: String,
    val matlab_version: String,
    val function_call: String,
    val description: String,
    val convention: String,
    val N: Int,
    val fs_hz: Double,
    val date: String
)

/** Config for a plain-vector fixture (windows). No fs -- it does not apply. */
class VectorConfig(
    val generator: String,
    val matlab_version: String,
    val function_call: String,
    val description: String,
    val symmetry: String,
    val N: Int,
    val date: String
)

/** A single named vector of coefficients, e.g. a window. */
class VectorFixture(
    val config: VectorConfig,
    val values: DoubleArray
) {
    companion object {
        private val gson = Gson()

        fun load(fileName: String): VectorFixture {
            val f = File(MatlabFixture.fixturesDirForVectors(), fileName)
            require(f.isFile) { "fixture not found: ${f.absolutePath}" }
            return gson.fromJson(f.readText(), VectorFixture::class.java)
        }

        fun namesStartingWith(prefix: String): List<String> =
            MatlabFixture.namesStartingWith(prefix)
    }
}

/** Config for a rational-filter fixture (b and a coefficient arrays). */
class FilterConfig(
    val generator: String,
    val matlab_version: String,
    val function_call: String,
    val description: String,
    val order: Int,
    val date: String
)

/** A rational filter as MATLAB produced it: numerator b, denominator a. */
class FilterFixture(
    val config: FilterConfig,
    val b: DoubleArray,
    val a: DoubleArray
) {
    companion object {
        private val gson = Gson()

        fun load(fileName: String): FilterFixture {
            val f = File(MatlabFixture.fixturesDirForVectors(), fileName)
            require(f.isFile) { "fixture not found: ${f.absolutePath}" }
            return gson.fromJson(f.readText(), FilterFixture::class.java)
        }

        fun namesStartingWith(prefix: String): List<String> =
            MatlabFixture.namesStartingWith(prefix)
    }
}

class MatlabFixture(
    val config: FixtureConfig,
    val input_real: DoubleArray,
    val input_imag: DoubleArray,
    val output_real: DoubleArray,
    val output_imag: DoubleArray
) {
    /** The fixture's input signal as complex samples. */
    fun input(): Array<Complex> = Array(input_real.size) { Complex(input_real[it], input_imag[it]) }

    /** MATLAB's answer -- what our implementation must reproduce. */
    fun expected(): Array<Complex> = Array(output_real.size) { Complex(output_real[it], output_imag[it]) }

    /** True when every imaginary input part is exactly zero. */
    fun inputIsReal(): Boolean = input_imag.all { it == 0.0 }

    companion object {
        private val gson = Gson()

        /** Exposed so VectorFixture can resolve the same directory. */
        internal fun fixturesDirForVectors(): File = fixturesDir()

        private fun fixturesDir(): File {
            val url = MatlabFixture::class.java.classLoader!!.getResource("fixtures")
                ?: error(
                    "fixtures/ not found on the test classpath. " +
                        "Run matlab/gen_fixtures.m via the MATLAB MCP tool first."
                )
            return File(url.toURI())
        }

        fun load(fileName: String): MatlabFixture {
            val f = File(fixturesDir(), fileName)
            require(f.isFile) { "fixture not found: ${f.absolutePath}" }
            return gson.fromJson(f.readText(), MatlabFixture::class.java)
        }

        /** All fixture filenames starting with [prefix], sorted for stable test order. */
        fun namesStartingWith(prefix: String): List<String> =
            (fixturesDir().listFiles() ?: emptyArray())
                .filter { it.isFile && it.name.startsWith(prefix) && it.name.endsWith(".json") }
                .map { it.name }
                .sorted()
    }
}
