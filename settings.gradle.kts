pluginManagement {
  includeBuild("build-logic")
  repositories {
    google {
      content {
        includeGroupByRegex("com\\.android.*")
        includeGroupByRegex("com\\.google.*")
        includeGroupByRegex("androidx.*")
      }
    }
    mavenCentral()
    gradlePluginPortal()
  }
}
plugins {
  id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
dependencyResolutionManagement {
  repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
  repositories {
    google()
    mavenCentral()
  }
}

rootProject.name = "Git Good"

include(":app")

// Core
include(":core:model")
include(":core:contracts")
include(":core:domain")
include(":core:testing")
include(":core:ui-common")
include(":core:database")
include(":core:prefs")

// Pure-JVM Math Engines
include(":engine:capacity")
include(":engine:prediction")
include(":engine:calibration")
include(":engine:xp")

// Platform & External I/O Adapters
include(":infra:timer")
include(":infra:gemini")
include(":infra:portability")
include(":infra:fitnotes")

// Vertical UI Feature Slices
include(":feature:today")
include(":feature:workout")
include(":feature:debrief")
include(":feature:branches")
include(":feature:datalab")
include(":feature:history")
include(":feature:character")
include(":feature:library")
include(":feature:settings")

// Pure-JVM Developer Tooling
include(":tools:sim")
