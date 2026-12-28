plugins {
    // Declared here so the plugin classpath is resolved once for every module,
    // including :samples:guest which applies the application plugin.
    // Versions are pinned in gradle/libs.versions.toml; the host Gradle root
    // reads the same values from its own gradle.properties.
    id("com.android.application") version "8.7.3" apply false
    id("com.android.library") version "8.7.3" apply false
    id("org.jetbrains.kotlin.android") version "2.0.21" apply false
    id("org.jetbrains.kotlin.jvm") version "2.0.21" apply false
}

subprojects {
    group = "com.cortex.engine"
    version = "1.0.0"

    tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }
}
