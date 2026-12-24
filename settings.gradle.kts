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

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // FFmpeg decoders for Media3 (plays AC3, DTS, DivX, WMA and other
        // codecs the phone has no hardware decoder for).
        maven {
            url = uri("https://jitpack.io")
            content { includeGroupByRegex("com\\.github\\.anilbeesetti.*") }
        }
    }
}

rootProject.name = "AVA"
include(":app")
