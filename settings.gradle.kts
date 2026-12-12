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

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

rootProject.name = "DopaminDetox"

include(":app")
include(":core:core-ui")
include(":core:core-data")
include(":feature:feature-blocking")
include(":feature:feature-settings")
include(":feature:feature-stats")
include(":feature:feature-cooldown")
include(":feature:feature-adultblock")
