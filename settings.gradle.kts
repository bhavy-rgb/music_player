pluginManagement {
    repositories {
        // Kotlin and Compose publish their plugin markers to Maven Central, so
        // the build needs no other plugin repository.
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        // Compose Desktop pulls androidx.annotation, androidx.collection and the
        // lifecycle libraries, which are published to Google's Maven only.
        google()
        mavenCentral()
    }
}

rootProject.name = "scorp"

include(":core")
include(":app")
