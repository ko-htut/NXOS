plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// NX Gallery: the NX photo and video gallery on MediaStore (no extra libraries). Signed afterwards with the public AOSP
// platform key (see sign.sh); shipped in /system/app/NXGallery.
android {
    namespace = "dev.nx1.gallery"
    compileSdk = 36

    defaultConfig {
        applicationId = "dev.nx1.gallery"
        minSdk = 33
        targetSdk = 36
        versionCode = 3
        versionName = "1.1.1"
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
