plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// NX Calculator (NX core app A1, work/nx-core-apps/PLAN.md): no extra libraries, the shared NX kit from ../nx_common.
// Signed afterwards with the public AOSP platform key (see sign.sh), like the other NX system apps.
android {
    namespace = "dev.nx1.calculator"
    compileSdk = 36

    defaultConfig {
        applicationId = "dev.nx1.calculator"
        minSdk = 34
        targetSdk = 36
        versionCode = 8
        versionName = "1.1.5"
    }

    sourceSets["main"].java.srcDir("../../nx_common/src")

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
    testImplementation("junit:junit:4.13.2")
}
