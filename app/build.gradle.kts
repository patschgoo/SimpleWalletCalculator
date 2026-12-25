import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// CI passes the run number so every APK can update the one before it.
val buildNumber = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()

android {
    namespace = "app.simplewallet"
    compileSdk = 35

    defaultConfig {
        applicationId = "app.simplewallet"
        minSdk = 26
        targetSdk = 35
        versionCode = buildNumber
        versionName = "1.0.$buildNumber"
    }

    signingConfigs {
        // A private key from the SIGNING_* secrets wins. Without it, a shared debug key in the repo
        // keeps the signature the same between builds, so updates install over the old app.
        create("app") {
            val ks = System.getenv("SIGNING_KEYSTORE_PATH")
            if (ks != null) {
                storeFile = file(ks)
                storePassword = System.getenv("SIGNING_PASSWORD")
                keyAlias = System.getenv("SIGNING_ALIAS") ?: "simplewallet"
                keyPassword = System.getenv("SIGNING_PASSWORD")
            } else {
                storeFile = file("debug-shared.keystore")
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("app")
        }
        debug {
            signingConfig = signingConfigs.getByName("app")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

dependencies {
    implementation(project(":core"))
    val bom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(bom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
    // Fingerprint or face for the app lock.
    implementation("androidx.biometric:biometric:1.1.0")
    // Newer fragment than biometric brings, so activity results work in a FragmentActivity.
    implementation("androidx.fragment:fragment-ktx:1.8.5")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    // Pay & cards: draws loyalty cards as barcodes / QR codes (offline).
    implementation("com.google.zxing:core:3.5.3")
    // Pay & cards, pairing: scans codes with the camera, all on the phone (open source, no Google services).
    implementation("com.journeyapps:zxing-android-embedded:4.3.0")
    // Sharing with a partner (pick 12): Nearby sync over Bluetooth / Wi-Fi, no internet.
    implementation("com.google.android.gms:play-services-nearby:19.3.0")
}
