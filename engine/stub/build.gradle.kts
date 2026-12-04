plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
}

android {
    namespace = "com.snake.engine.stub"
    compileSdk = 35

    defaultConfig {
        minSdk = 28
        // Slots are declared in the manifest as :p0 .. :p(N-1). Changing the
        // count here must be mirrored in Engine.SLOT_COUNT.
        manifestPlaceholders["slotCount"] = 4
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    api(project(":engine:core"))
}
