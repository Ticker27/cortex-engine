plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("dev.flutter.flutter-gradle-plugin")
}

android {
    namespace = "com.cortex"
    compileSdk = 35
    // NDK version is pinned once in gradle.properties; engine/native uses the
    // same property so the two roots cannot drift apart.
    ndkVersion = providers.gradleProperty("ndkVersion").get()

    defaultConfig {
        applicationId = "com.cortex"
        minSdk = 28
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"

        // ABI filter is shared with engine/native through the cortexAbis
        // property; the default matches the engine's so a plain build and a
        // CI build package the same set.
        ndk {
            abiFilters += (providers.gradleProperty("cortexAbis").orNull
                ?: "arm64-v8a,x86_64").split(",")
        }
    }

    signingConfigs {
        // Test key, committed on purpose: a key generated per CI run makes every
        // new artifact refuse to update the previous install. Not a secret, and
        // not used for anything but local/test installs.
        create("test") {
            storeFile = file("test-keystore.jks")
            storePassword = "cortextest"
            keyAlias = "cortex"
            keyPassword = "cortextest"
        }
    }

    buildTypes {
        debug {
            // AGP rejects shrinkResources without code shrinking; keep both off
            // until there are keep rules that survive R8 for the engine stubs.
            isMinifyEnabled = false
            isShrinkResources = false
        }
        release {
            isMinifyEnabled = false
            isShrinkResources = false
            // Test phase: the release build is AOT (libapp.so like the reference
            // engine) but signed with the debug key so it installs directly.
            signingConfig = signingConfigs.getByName("test")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // Debug builds ship Flutter's Vulkan validation layer (~13 MB) which this
    // test phase never exercises. Drop it instead of carrying dead weight.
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
    implementation(project(":engine:api"))
    implementation(project(":engine:core"))
    implementation(project(":engine:stub"))
}
