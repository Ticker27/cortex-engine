pluginManagement {
    val flutterSdkPath: String = run {
        // CI sets FLUTTER_ROOT; a local checkout keeps it in local.properties.
        System.getenv("FLUTTER_ROOT")?.takeIf { it.isNotBlank() }?.let { return@run it }

        val propsFile = file("local.properties")
        if (!propsFile.exists()) {
            error("flutter.sdk missing: set FLUTTER_ROOT or run `flutter create .`")
        }
        java.util.Properties().apply { propsFile.inputStream().use { load(it) } }
            .getProperty("flutter.sdk")
            ?: error("flutter.sdk is not set in local.properties")
    }
    includeBuild("$flutterSdkPath/packages/flutter_tools/gradle")

    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

plugins {
    id("dev.flutter.flutter-plugin-loader") version "1.0.0"
    id("com.android.application") version "8.7.3" apply false
    id("com.android.library") version "8.7.3" apply false
    id("org.jetbrains.kotlin.android") version "2.0.21" apply false
    id("org.jetbrains.kotlin.jvm") version "2.0.21" apply false
}

dependencyResolutionManagement {
    versionCatalogs {
        create("libs") {
            from(files("../../gradle/libs.versions.toml"))
        }
    }
}

rootProject.name = "cortex_host"

include(":app")

// The engine is a sibling Gradle tree so it can be built and unit-tested on its
// own; the Flutter host pulls the same sources in rather than depending on a
// published artifact.
include(":engine:api", ":engine:core", ":engine:native", ":engine:stub")
project(":engine:api").projectDir = file("../../engine/api")
project(":engine:core").projectDir = file("../../engine/core")
project(":engine:native").projectDir = file("../../engine/native")
project(":engine:stub").projectDir = file("../../engine/stub")

include(":samples:guest")
project(":samples:guest").projectDir = file("../../samples/guest")
