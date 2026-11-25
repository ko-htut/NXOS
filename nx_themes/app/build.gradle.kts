plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// NX Themes: make, change and apply NX themes (Monet seed, style, appearance, wallpaper), the NX wallpaper
// collection and the NX live wallpaper. Signed with the public AOSP platform key (sign.sh) for
// WRITE_SECURE_SETTINGS, MODIFY_DAY_NIGHT_MODE and SET_WALLPAPER_COMPONENT.
android {
    namespace = "dev.nx1.themes"
    compileSdk = 36

    defaultConfig {
        applicationId = "dev.nx1.themes"
        minSdk = 36
        targetSdk = 36
        versionCode = 23
        versionName = "2.10"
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
