plugins {
    id("org.jetbrains.kotlin.jvm") version "2.0.21"
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}

// The api module is the only pure-JVM module, so it is the only one whose
// contracts can be exercised without an Android runtime.
tasks.withType<Test>().configureEach {
    useJUnit()
    testLogging {
        events("failed", "skipped")
    }
}
