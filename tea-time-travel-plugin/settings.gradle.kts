import org.jetbrains.intellij.platform.gradle.extensions.intellijPlatform

rootProject.name = "Tea-time-travel-plugin"

pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
}

plugins {
    id("org.jetbrains.intellij.platform.settings") version "2.19.0"
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

include(":plugin")

// tea-core and the protocol come from the sources next to the plugin instead of their published artifacts
includeBuild("..")

dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS

    repositories {
        mavenCentral()
        google()

        intellijPlatform {
            defaultRepositories()
        }
    }
}
