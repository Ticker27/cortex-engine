pluginManagement {
    val flutterSdkPath: String = run {
        // CI sets FLUTTER_ROOT; a local checkout keeps it in local.properties.
        System.getenv("FLUTTER_ROOT")?.takeIf { it.isNotBlank() }?.let { return@run it }

        val propsFile = file("local.properties")
        if (!propsFile.exists()) {
            error("flutter.sdk missing: set FLUTTER_ROOT or run `flutter pub get`")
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
    id("org.jetbrains.kotlin.android") version "2.0.21" apply false
    id("org.jetbrains.kotlin.jvm") version "2.0.21" apply false
}

rootProject.name = "vortexion_host"

include(":app")
