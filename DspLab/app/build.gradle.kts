plugins {
    // AGP 9+ has built-in Kotlin support -- applying org.jetbrains.kotlin.android
    // alongside it is an error. See https://kotl.in/gradle/agp-built-in-kotlin
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.lakshay.dsplab"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.lakshay.dsplab"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "0.1-phase0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    debugImplementation(libs.androidx.ui.tooling)

    // JVM unit tests. The dsp/ package has no Android dependency, so every
    // kernel is exercised here -- no device, no emulator. See DEVELOPMENT.md.
    testImplementation(libs.junit)
    // Test-only: parses the MATLAB golden-reference fixtures. Deliberately not
    // an `implementation` dependency -- it must never reach the APK.
    testImplementation(libs.gson)
}
