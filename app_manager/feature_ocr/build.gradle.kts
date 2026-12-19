// Reads the text of photos and scanned PDFs on the device, without the Internet
plugins {
    id("com.android.library")
    kotlin("android")
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "lib.ocr"
    compileSdk = libs.versions.compileSdk.get().toInt()

    defaultConfig {
        minSdk = libs.versions.minSdk.get().toInt()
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
    implementation(libs.pdfbox.android)
    // Its model comes inside the app (about 4 MB for each ABI): no Google Play services, no Internet
    implementation(libs.mlkit.text.recognition)

    testImplementation(libs.junit)
}
