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

rootProject.name = "snake-engine"

include(":engine:api")
include(":engine:core")
include(":engine:native")
include(":engine:stub")
include(":samples:guest")
