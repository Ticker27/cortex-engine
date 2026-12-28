plugins {
    id("com.android.library") version "8.7.3"
    id("org.jetbrains.kotlin.android") version "2.0.21"
}

android {
    namespace = "com.cortex.engine.stub"
    compileSdk = 35

    defaultConfig {
        minSdk = 28
        // Slots are declared in the manifest as :p0 .. :p(N-1). Changing the
        // count here must be mirrored in Engine.SLOT_COUNT.
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    api(project(":engine:core"))
}
