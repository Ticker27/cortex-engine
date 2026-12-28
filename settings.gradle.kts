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
    // Register the shared version catalog so `alias(libs.plugins.*)` resolves
    // in every module of this root (engine/*, samples/guest).
    versionCatalogs {
        create("libs") {
            from(files("gradle/libs.versions.toml"))
        }
    }
}

rootProject.name = "cortex-engine"

include(":engine:api")
include(":engine:core")
include(":engine:native")
include(":engine:stub")
include(":samples:guest")
