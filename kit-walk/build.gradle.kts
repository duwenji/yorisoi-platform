// What the two walking apps, SanpoGuide and TabiGuide, share (yorisoi-tabiguide docs/design/architecture.md ②):
// what to say and when, the spots' narrations, the material, the walks kept, the settings and the developer's
// record, the walk itself (WalkService) and how the parts are put together (WalkApplication). Each app gives
// what differs in its WalkProfile: its prompt pack (core-walk-prompts), its built-in channels and its build's values.
// Published with the other modules.
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
}

description = "What the walking apps share: the walk, what to say and when, the spots' narrations, the material, the walks kept, the settings, the developer's record and how the parts are put together."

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

    testImplementation(libs.junit)
    // The real org.json; Android's is a stub in local unit tests.
    testImplementation(libs.json)
}
