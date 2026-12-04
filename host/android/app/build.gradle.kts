plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("dev.flutter.flutter-gradle-plugin")
}

android {
    namespace = "com.snake.host"
    compileSdk = 35
    ndkVersion = "27.0.12077973"

    defaultConfig {
        applicationId = "com.snake.host"
        minSdk = 28
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"

        // Test phase: one ABI only. The engine ships arm64-v8a; 32-bit hooks
        // land in B3, so there is no reason to package three dead ABIs here.
        ndk {
            // Default keeps a device build small; CI also ships an emulator ABI
            // so the test APK is not limited to arm64 hardware.
            abiFilters += (providers.gradleProperty("snakeAbis").orNull
                ?: "arm64-v8a").split(",")
        }
    }

    signingConfigs {
        // Test key, committed on purpose: a key generated per CI run makes every
        // new artifact refuse to update the previous install. Not a secret, and
        // not used for anything but local/test installs.
        create("test") {
            storeFile = file("test-keystore.jks")
            storePassword = "snaketest"
            keyAlias = "snake"
            keyPassword = "snaketest"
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
