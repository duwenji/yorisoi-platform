// What the two walking apps, SanpoGuide and TabiGuide, share (yorisoi-tabiguide docs/design/architecture.md ②):
// what to say and when, the spots' narrations, the material, the walks kept, the settings and the developer's
// record, the walk itself (WalkService), the screens (WalkActivity) and how the parts are put together (WalkApplication). Each app gives
// what differs in its WalkProfile: its prompt pack (core-walk-prompts), its built-in channels and its build's values.
// Published with the other modules.
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

description = "What the walking apps share: the walk, what to say and when, the spots' narrations, the material, the walks kept, the settings, the developer's record, the screens and how the parts are put together."

android {
    namespace = "io.github.duwenji.yorisoi.kit.walk"
    compileSdk = 35

    defaultConfig {
        minSdk = 26
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    // android.util.Log is a stub in local unit tests; let it do nothing.
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    api(project(":core-walk-prompts"))
    api(project(":kit-app"))
    api(project(":kit-companion"))
    api(project(":kit-voice"))
    api(project(":kit-local-materials"))
    api(project(":kit-songs"))
    api(project(":kit-ui"))
    api(project(":kit-billing"))
    // WalkService is a LifecycleService.
    api(libs.androidx.lifecycle.service)
    implementation(libs.kotlinx.coroutines.android)
    // The walk's location (WalkService) and the map's user agent (WalkApplication).
    implementation(libs.play.services.location)
    implementation(libs.osmdroid.android)
    implementation(libs.androidx.core.ktx)
    implementation(libs.okhttp)
    implementation(libs.kotlinx.coroutines.play.services)

    // The screens (ui).
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.extended)
    // WalkActivity is a ComponentActivity the app's MainActivity extends.
    api(libs.androidx.activity.compose)
    // A dependency pulls in a Fragment older than 1.3, too old for the ActivityResult API
    // (lint: InvalidFragmentVersionForActivityResult).
    implementation(libs.androidx.fragment)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    // Test tickets' QR codes (API-CHANNEL-LIST): Google's scanner UI, so the app needs no camera permission.
    implementation(libs.play.services.code.scanner)

    testImplementation(libs.junit)
    // The real org.json; Android's is a stub in local unit tests.
    testImplementation(libs.json)
}
