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
        mavenCentral()
    }
}

rootProject.name = "scorp"

include(":core")
include(":app")
