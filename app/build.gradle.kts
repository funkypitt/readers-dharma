plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Google Play bundle only: ./gradlew bundleRelease -PplayStore
// Play accepts outside links for tax-exempt donations only, so that build keeps Dharma Seed's links and has none on teachers' pages or in the player.
val playStore = providers.gradleProperty("playStore").isPresent

android {
    namespace = "com.freedomfighter.readersdharma"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.freedomfighter.readersdharma"
        minSdk = 29
        targetSdk = 36
        versionCode = 10
        versionName = "1.4.4"
        ndk { abiFilters += listOf("arm64-v8a") }
        buildConfigField("boolean", "PLAY_STORE", playStore.toString())
    }

    buildTypes {
        debug {
            ndk { abiFilters += listOf("x86_64") }
        }
        release {
            // Google Play requires optimised, obfuscated code from February 2027. Resources are left whole.
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    androidResources {
        noCompress += listOf("pack")
    }

    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
    }

    ndkVersion = "27.1.12297006"
    buildFeatures {
        compose = true
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    lint {
        disable += "ProduceStateDoesNotAssignValue"
    }
}

dependencies {
    implementation(project(":speech"))
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("androidx.media3:media3-exoplayer:1.5.1")
    implementation("androidx.media3:media3-session:1.5.1")
    debugImplementation("androidx.compose.ui:ui-tooling")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20231013")
}
