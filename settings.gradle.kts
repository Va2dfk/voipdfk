pluginManagement {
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

rootProject.name = "VoipDFK Phone"
include(":app")
// Module PJSIP inclus seulement une fois compilé par tools/build-pjsua2.sh (voir docs/PJSIP.md).
if (file("pjsua2/src/main/java/org/pjsip/pjsua2").isDirectory) include(":pjsua2")
