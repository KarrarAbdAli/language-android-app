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

// shared: the whole app (screens, data, models), for Android now and Windows later.
// androidApp: starts it on Android.
include(":shared", ":androidApp")
