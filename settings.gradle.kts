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
    // Single source for the shared version catalog. The test job runs with
    // -PengineOnly=true and skips the Android modules below, so it never needs
    // the Android SDK — but the catalog itself is always registered here,
    // exactly once, so `alias(libs.plugins.*)` resolves in every module.
    versionCatalogs {
        create("libs") {
            from(files("gradle/libs.versions.toml"))
        }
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
