// The mood (time of day, season, sky, place) and what follows from it: the screen's colors and
// type, the scene drawn over a walk, and which background sound plays. Published with
// the other modules.
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

description = "The mood (time of day, season, sky, place): colors and type, the scene, the background sound."

android {
    namespace = "io.github.duwenji.yorisoi.kit.mood"
    compileSdk = 35

    defaultConfig {
        minSdk = 26
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    // The mood reads the weather and nearby spots (kit-geo) and picks a sound (kit-voice) the way
    // a channel asks (SoundChoice in core-format).
    api(project(":kit-geo"))
    // The mood's words on screen in the app's language (REQ-LANGUAGES).
    implementation(project(":core-text"))
    api(project(":kit-voice"))
    api(project(":core-format"))
    // The time of day follows the Sun's times at the place (REQ-ENVIRONMENT F-2).
    api(project(":kit-calendar"))
    // With no mood, the yorisoi green.
    implementation(project(":kit-ui"))

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
}
