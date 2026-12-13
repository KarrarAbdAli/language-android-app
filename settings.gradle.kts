rootProject.name = "LanguageApp"

pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}

// shared: the whole app (screens, data, models), for Android and Windows.
// androidApp: starts it on Android. desktopApp: starts it on Windows and packs the installer.
include(":shared", ":androidApp", ":desktopApp")
