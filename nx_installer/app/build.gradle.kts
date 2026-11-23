plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// NX Installer replaces the GSI's PackageInstaller as a system-app update, so it
// keeps that package name and is signed afterwards with the same public AOSP
// platform key (see sign.sh). versionCode must stay above the factory build (37).
android {
    namespace = "com.android.packageinstaller"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.android.packageinstaller"
        minSdk = 36
        targetSdk = 36
        versionCode = 4001
        versionName = "NX 1.1"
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
