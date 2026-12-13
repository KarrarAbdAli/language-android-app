import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

/// The app's name for now (the brand is still open): the window, the installer and the Start menu use it.
val appName = "Langjoy"

dependencies {
    implementation(project(":shared"))
    implementation(compose.desktop.currentOs)
    implementation(libs.kotlinx.coroutines.swing)
    // the window's title bar in Windows' dark mode
    implementation(libs.jna.platform)
}

// The Windows app: the same screens as the Android app (the shared module), in a desktop window.
// `./gradlew :desktopApp:run` starts it; on Windows, `packageExe` and `packageMsi` build the installers
// (build/compose/binaries/main/exe and msi). The Mac app is the iOS app's own Mac version, not this.
compose.desktop {
    application {
        mainClass = "com.karrarabdali.languages.MainKt"
        jvmArgs += listOf("-Dapp.name=$appName")
        nativeDistributions {
            targetFormats(TargetFormat.Exe, TargetFormat.Msi)
            packageName = appName
            packageVersion = "0.1.0"
            description = "A picture-dictionary language course"
            vendor = appName
            // the whole Java runtime goes in, so no part the app or JavaFX needs is missing; once the
            // installer is tried on Windows, `suggestRuntimeModules` can trim it to a list with modules(...)
            includeAllModules = true
            windows {
                iconFile.set(project.file("icons/app.ico"))
                menuGroup = appName
                shortcut = true
                dirChooser = true
                // installs for the learner alone, so no administrator is needed
                perUserInstall = true
                // keep this for good: Windows knows a new version of the app by it
                upgradeUuid = "C1396EAF-6E7F-4F6E-9500-3AAC8C9355DB"
            }
        }
        buildTypes.release.proguard {
            isEnabled.set(false)
        }
    }
}
