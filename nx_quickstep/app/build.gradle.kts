plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// NX Quickstep: the NX recents provider (config_recentsComponentName). Signed afterwards with the
// public AOSP platform key (see sign.sh) so it holds the signature permissions Quickstep needs.
android {
    namespace = "dev.nx1.quickstep"
    compileSdk = 36

    defaultConfig {
        applicationId = "dev.nx1.quickstep"
        minSdk = 36
        targetSdk = 36
        versionCode = 47
        versionName = "0.14.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    // Platform-signed system app: hidden APIs are allowed at runtime.
    lint {
        disable += setOf("BlockedPrivateApi", "PrivateApi", "DiscouragedPrivateApi", "ProtectedPermissions")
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
