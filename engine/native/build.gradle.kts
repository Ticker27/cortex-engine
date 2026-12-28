plugins {
    id("com.android.library") version "8.7.3"
}

android {
    namespace = "com.cortex.engine.nativelib"
    compileSdk = 35
    // NDK version is pinned once in the root gradle.properties; the host root
    // reads the same property name from its own file.
    ndkVersion = providers.gradleProperty("ndkVersion").get()

    defaultConfig {
        minSdk = 28
        externalNativeBuild {
            cmake {
                cppFlags += listOf("-std=c++20", "-fno-exceptions", "-fno-rtti", "-Wall", "-Wextra")
                arguments += listOf("-DANDROID_STL=c++_static")
            }
        }
        ndk {
            // 32-bit needs a separate hook implementation. x86_64 exists so the
            // engine can be exercised on an emulator; the hook is inert there.
            // The filter is shared with the host app through cortexAbis.
            abiFilters += (providers.gradleProperty("cortexAbis").orNull
                ?: "arm64-v8a,x86_64").split(",")
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    packaging {
        jniLibs {
            useLegacyPackaging = false
        }
    }
}
