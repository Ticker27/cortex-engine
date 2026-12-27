plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("dev.flutter.flutter-gradle-plugin")
}

android {
    namespace = "com.vortexion.host"
    compileSdk = 35
    ndkVersion = "27.0.12077973"

    defaultConfig {
        applicationId = "com.vortexion.host"
        // ADR-008 (PROPOSED, docs/DECISIONS.md): inherited proven defaults
        // until the Architecture Owner confirms SDK/ABI targets.
        minSdk = 28
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"

        ndk {
            abiFilters += (providers.gradleProperty("vortexionAbis").orNull
                ?: "arm64-v8a").split(",")
        }

        // Per-variant CMake flags. The CMakeLists path itself belongs to the
        // module-level externalNativeBuild below (Android docs, AGP 8.7 DSL).
        externalNativeBuild {
            cmake {
                arguments += "-DANDROID_STL=c++_static"
                cppFlags += "-std=c++17"
            }
        }
    }

    // libvcore.so from the repo-level native/ tree (single source of truth).
    externalNativeBuild {
        cmake {
            path = file("../../../../native/CMakeLists.txt")
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
            isShrinkResources = false
        }
        release {
            isMinifyEnabled = false
            isShrinkResources = false
            // Skeleton artifacts only: debug signing so CI output installs
            // directly. Production signing via GitHub Secrets lands in
            // Phase 10 (docs/phases/phase-10-*.md); never commit a keystore.
            signingConfig = signingConfigs.getByName("debug")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        aidl = true
    }

    packaging {
        jniLibs {
            excludes += "**/libVkLayer_khronos_validation.so"
        }
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }
}

flutter {
    source = "../.."
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}
