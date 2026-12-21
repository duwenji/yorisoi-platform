import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// The user's requests (REQ-REQUESTS): what can be asked for (a meal, a toilet, a station...), the conditions
// that map onto map data, whether a place is open now, which places to offer and how the fixed line says them.
// Searching the map and the screens are the apps' and kit-geo's. Plain JVM; no network (org.json is compile-only: Android has it).
plugins {
    alias(libs.plugins.kotlin.jvm)
}

description = "The user's requests: what can be asked for, the conditions, opening hours, which places to offer and the fixed lines."

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    // Words and the app's language, for the kinds' names and the fixed lines.
    api(project(":core-text"))
    // The AI's answer to the user's words (RequestReply); Android has org.json built in.
    compileOnly(libs.json)
    // The request prompt (core-prompt common/request/system) must spell the kinds, conditions and cuisines as here.
    testImplementation(project(":core-prompt"))
    testImplementation(libs.json)
    testImplementation(libs.junit)
}
