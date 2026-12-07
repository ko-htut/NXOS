plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// NX GSF ID: dev tool, briefly device owner (test-only admin) to read the Google
// Services Framework ID. GMS gives it only to the device owner (see Admin.kt). Not part of NX OS releases.
android {
    namespace = "dev.nx1.gsfid"
    compileSdk = 36
    defaultConfig {
        applicationId = "dev.nx1.gsfid"
        minSdk = 34
        targetSdk = 36
        versionCode = 1
        versionName = "0.1"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
