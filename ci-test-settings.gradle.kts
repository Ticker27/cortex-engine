// Minimal settings for the CI unit-test job: only the pure-JVM engine:api
// module is configured, so Gradle never touches the Android SDK or AGP.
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
    versionCatalogs {
        create("libs") {
            from(files("gradle/libs.versions.toml"))
        }
    }
}

rootProject.name = "cortex-engine"

include(":engine:api")
