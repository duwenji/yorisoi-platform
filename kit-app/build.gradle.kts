// What the apps put together from the kits in the same way: the preparer's hub and its work on a walk or ride
// (platform AGENT). Code that SanpoGuide, CycleGuide and TabiGuide would otherwise each keep a copy of
// (yorisoi-tabiguide docs/design/architecture.md ①). Published with the other modules.
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
}

description = "What the apps put together from the kits in the same way: the preparer's hub and its work on a walk or ride."

android {
    namespace = "io.github.duwenji.yorisoi.kit.app"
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
    api(project(":kit-agent"))
    api(project(":kit-agent-tools"))
    api(project(":kit-web"))
    api(project(":kit-geo"))
    api(project(":kit-llm"))
    api(project(":kit-calendar"))
    api(project(":kit-mood"))
    api(project(":kit-channel"))
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
    // The real org.json; Android's is a stub in local unit tests.
    testImplementation(libs.json)
}
