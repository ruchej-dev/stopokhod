pluginManagement {
    repositories {
        google()
        mavenCentral()
        // Fallback mirror for Maven Central: repo.maven.apache.org rate-limits shared
        // GitHub Actions runners with HTTP 429 (see gradle.properties for retries).
        maven("https://maven-central.storage-download.googleapis.com/maven2/") {
            name = "MavenCentralMirror"
        }
        gradlePluginPortal()
    }
}

plugins {
    // Lets Gradle download the JDK 17 toolchain declared in the build when it is not installed locally.
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven("https://maven-central.storage-download.googleapis.com/maven2/") {
            name = "MavenCentralMirror"
        }
    }
}

rootProject.name = "Stopokhod"
include(":app")
include(":core:model")
include(":core:data")
include(":core:sensor")
include(":core:tracking")
include(":core:workout")
include(":core:designsystem")
include(":feature:today")
include(":feature:report")
include(":feature:profile")
include(":feature:settings")
include(":feature:info")
include(":feature:workout")
include(":baselineprofile")
include(":benchmark")
