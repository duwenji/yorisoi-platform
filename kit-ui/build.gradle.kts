// The look every yorisoi app shares: the green, the bar on top of a screen and the launcher
// icon's background. Published with the other modules.
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

description = "The look every yorisoi app shares: the green, the bar on top of a screen, the launcher icon's background."

android {
    namespace = "io.github.duwenji.yorisoi.kit.ui"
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
    // The app's language (REQ-LANGUAGES), which AppLocales turns into Android's locale.
    api(project(":core-text"))
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    // The icons in the system bars over a dark page (SystemBarIcons).
    implementation(libs.androidx.core.ktx)
    // Going back from a spot or the pulled-up list (MainFrame).
    implementation(libs.androidx.activity.compose)
    implementation(libs.compose.material3)
    // The companion card's and the channel picker's icons.
    implementation(libs.compose.material.icons.extended)

    testImplementation(libs.junit)
}
