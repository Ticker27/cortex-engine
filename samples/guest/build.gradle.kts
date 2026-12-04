plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
}

android {
    namespace = "com.cortex.guest"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.cortex.guest"
        minSdk = 28
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        // The guest is a test payload: unsigned-by-release is fine, it is never
        // installed into the system, only loaded by the engine.
        debug {
            isMinifyEnabled = false
        }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    // No dependencies on purpose: a guest that needs androidx would also need
    // the guest-only class loader path to resolve it, which is B4.
}
