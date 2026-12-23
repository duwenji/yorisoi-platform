// Places, routes, photos, weather and the map. Published with the other modules.
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

description = "Places, routes, photos, weather and the map."

android {
    namespace = "io.github.duwenji.yorisoi.kit.geo"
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
    // The spot kinds a search asks for (SpotKind).
    api(project(":core-format"))
    // What a request is for and its conditions (REQ-REQUESTS F-5: RequestPlaces).
    api(project(":kit-requests"))
    // The bar on top of the frequent ways screen.
    implementation(project(":kit-ui"))

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    // The screens of the frequent ways (FrequentWaysScreen).
    implementation(libs.compose.material3)
    // The facility icons and the buttons over the map (MapOverlays, MapUp).
    implementation(libs.compose.material.icons.extended)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.kotlinx.coroutines.android)
    // Searching ahead along the frequent ways in the background (WayPrefetchWorker).
    implementation(libs.androidx.work.runtime)
    implementation(libs.osmdroid.android)
    implementation(libs.okhttp)

    testImplementation(libs.junit)
    testImplementation(libs.okhttp.mockwebserver)
    // The real org.json; Android's is a stub in local unit tests.
    testImplementation(libs.json)
}
