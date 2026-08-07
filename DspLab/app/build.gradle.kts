import java.util.Properties

plugins {
    // AGP 9+ has built-in Kotlin support -- applying org.jetbrains.kotlin.android
    // alongside it is an error. See https://kotl.in/gradle/agp-built-in-kotlin
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Release signing credentials, if they are present on this machine.
// keystore.properties is gitignored and the .jks lives outside the repo, so a
// fresh clone still builds -- it just cannot produce a signed release.
val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.exists()) {
        keystorePropertiesFile.inputStream().use { load(it) }
    }
}
val hasSigningConfig = keystoreProperties.getProperty("storeFile") != null

android {
    namespace = "com.lakshay.dsplab"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.lakshay.dsplab"
        minSdk = 26
        targetSdk = 37
        // Bumped for Phase 2 (Live Audio). The APK filename and the manifest
        // must agree -- an artifact whose name claims a version its manifest
        // denies is the kind of thing that wastes an hour six months later.
        versionCode = 2
        versionName = "1.1"
    }

    signingConfigs {
        if (hasSigningConfig) {
            create("release") {
                storeFile = file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            // Shrinking and obfuscation are on: this is the APK that gets
            // submitted, and R8 roughly halves it. Verified by installing the
            // release build on the phone and walking every screen -- a shrunk
            // build that was never run is not evidence of anything.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (hasSigningConfig) {
                signingConfig = signingConfigs.getByName("release")
            }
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
