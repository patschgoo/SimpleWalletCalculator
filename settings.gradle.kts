pluginManagement {
    repositories {
        google()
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
rootProject.name = "SimpleWallet"
include(":core")
// The Android app needs the Android SDK. Set -PcoreOnly=true to build just the money logic (e.g. without the SDK).
if (providers.gradleProperty("coreOnly").orNull != "true") include(":app")
