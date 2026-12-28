pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "cortex-engine"

// :engine:api is the pure-JVM contract module; it is always included so the
// unit tests can run without the Android SDK. The Android-backed modules are
// included unless the caller asks for the engine-only configuration.
include(":engine:api")
if (providers.gradleProperty("engineOnly").orNull != "true") {
    include(":engine:core")
    include(":engine:native")
    include(":engine:stub")
    include(":samples:guest")
}
