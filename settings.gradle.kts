pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); mavenCentral() }
}
rootProject.name = "SocialLink"
// The app for Android, and what every platform shares.
include(":app", ":shared")
// Windows, Linux and Mac. The iPhone app is in iosApp/ and is built with Xcode.
if (file("desktopApp/build.gradle.kts").exists()) include(":desktopApp")
