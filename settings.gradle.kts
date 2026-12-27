pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); mavenCentral() }
}
rootProject.name = "VioletRelayMobile"
include(":app", ":airsonic-sender")
project(":airsonic-sender").projectDir = file("airsonic/airsonic-sender")
