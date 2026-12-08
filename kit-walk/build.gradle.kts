// What the two walking apps, SanpoGuide and TabiGuide, share (yorisoi-tabiguide docs/design/architecture.md ②):
// what to say and when, the spots' narrations, the material, the walks kept, the settings and the developer's
// record. Each app gives what differs: its prompt pack (core-walk-prompts) and its build's values.
// Published with the other modules.
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
}

description = "What the walking apps share: what to say and when, the spots' narrations, the material, the walks kept, the settings and the developer's record."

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
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.core.ktx)
    implementation(libs.okhttp)

    testImplementation(libs.junit)
    // The real org.json; Android's is a stub in local unit tests.
    testImplementation(libs.json)
}
