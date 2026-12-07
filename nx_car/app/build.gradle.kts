plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// NX Drive for Android Auto (work/nx-car/PLAN.md, track B/C): a navigation-category car app that draws the
// whole map surface itself with GLES 3 — the NX Drive View (Atto 3 model, NX night style).
// Runs on the phone (NX1 with GApps dev build); no head-unit access, no car cameras.
android {
    namespace = "dev.nx1.car"
    compileSdk = 36

    defaultConfig {
        applicationId = "dev.nx1.car"
        minSdk = 29
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation("androidx.car.app:app:1.7.0")
}
