import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// The walking apps' prompt pack, without its files: where the files are, which event has which file, the frame's
// values and how a channel's slots go into the prompts. SanpoGuide's and TabiGuide's `:prompts` keep only their
// files, built-in channels and review samples (yorisoi-tabiguide docs/design/architecture.md W-2). Plain JVM, so
// the channel management system's review tools render the prompts the apps send.
plugins {
    alias(libs.plugins.kotlin.jvm)
}

description = "The walking apps' prompt pack without its files: the files' names, the frame's values and how a channel's slots go into the prompts. Requires org.json on the classpath."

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
    api(project(":core-prompt"))
    api(project(":core-format"))
    api(project(":core-text"))

    testImplementation(libs.junit)
    testImplementation(libs.json)
}
