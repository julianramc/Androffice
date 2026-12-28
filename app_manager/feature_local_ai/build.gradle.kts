// AI on the device: summarizes, answers, corrects and translates without the Internet. The model is
// downloaded once. Runs in its own process (see AndroidManifest.xml)
plugins {
    id("com.android.library")
    kotlin("android")
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "lib.localai"
    compileSdk = libs.versions.compileSdk.get().toInt()

    defaultConfig {
        minSdk = libs.versions.minSdk.get().toInt()
        consumerProguardFiles("consumer-rules.pro")
    }

    buildTypes {
        // JaCoCo report of the unit tests (createDebugUnitTestCoverageReport) for the CI's
        // coverage check
        getByName("debug") {
            enableUnitTestCoverage = true
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(project(":libtoolkit"))
    implementation(project(":libcompose"))

    implementation(libs.ktx)
    implementation(libs.appcompat)
    implementation(libs.fragmentKtx)
    implementation(libs.lifecycle.runtime)
    implementation(libs.lifecycle.viewmodel)
    implementation(libs.kotlin.coroutines.android)
    implementation(libs.compose.ui)
    implementation(libs.compose.material)
    implementation(libs.mediapipe.genai)

    testImplementation(libs.junit)
    // Android's org.json is only a stub on the JVM
    testImplementation("org.json:json:20260814")
    testImplementation(libs.kotlin.coroutines.test)
}
