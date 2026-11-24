plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// NX Setup: the first-boot wizard (HOME + SETUP_WIZARD, priv-app). Signed afterwards with the public AOSP
// platform key (see sign.sh). Shipped in /system/priv-app/NXSetup with a privapp-permissions allowlist.
android {
    namespace = "dev.nx1.setup"
    compileSdk = 36

    defaultConfig {
        applicationId = "dev.nx1.setup"
        minSdk = 36
        targetSdk = 36
        versionCode = 5
        versionName = "1.1"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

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
