plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// NX Phone (NX core app A7, work/nx-core-apps/PLAN.md): no extra libraries, the shared NX kit from ../nx_common.
// Signed afterwards with the public AOSP platform key (see sign.sh), like the other NX system apps.
android {
    namespace = "dev.nx1.phone"
    compileSdk = 36

    defaultConfig {
        applicationId = "dev.nx1.phone"
        minSdk = 34
        targetSdk = 36
        versionCode = 7
        versionName = "1.1.3"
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
