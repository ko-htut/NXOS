plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// NX Browser: the NX web browser on the system WebView (no extra engine). Signed afterwards with the public AOSP
// platform key (see sign.sh); shipped in /system/app/NXBrowser and given the BROWSER role.
android {
    namespace = "dev.nx1.browser"
    compileSdk = 36

    defaultConfig {
        applicationId = "dev.nx1.browser"
        minSdk = 33
        targetSdk = 36
        versionCode = 2
        versionName = "1.0.1"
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
