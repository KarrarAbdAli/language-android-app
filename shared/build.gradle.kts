plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidKmpLibrary)
    alias(libs.plugins.kotlinSerialization)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

/// The system JavaFX's native parts are for: the one this build runs on, as an installer is
/// always built on its own system (Windows installers on Windows).
val javafxPlatform: String = run {
    val os = System.getProperty("os.name").lowercase()
    val arm = System.getProperty("os.arch") in setOf("aarch64", "arm64")
    when {
        "win" in os -> "win"
        "mac" in os -> if (arm) "mac-aarch64" else "mac"
        else -> if (arm) "linux-aarch64" else "linux"
    }
}

// The whole app: models, data, design, screens, lessons, quiz. The same folders as the iOS app's
// LanguageApp/. commonMain runs everywhere; androidMain and desktopMain hold only what each system
// does its own way (sound, the device voice, the microphone, where files go).
kotlin {
    android {
        namespace = "com.karrarabdali.languages.shared"
        compileSdk {
            version = release(37) { minorApiLevel = 2 }
        }
        minSdk = 26
        androidResources { enable = true }
    }
    // Windows (and the Mac, for quick checks): the same code as a desktop app.
    jvm("desktop")

    compilerOptions {
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }

    sourceSets {
        commonMain.dependencies {
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.ui)
            implementation(libs.compose.material3)
            implementation(libs.compose.resources)
            implementation(libs.compose.icons)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.datetime)
            implementation(libs.ktor.client.core)
            implementation(libs.ktor.client.okhttp)
            implementation(libs.okio)
            implementation(libs.settings)
        }
        androidMain.dependencies {
            implementation(libs.kotlinx.coroutines.android)
            implementation(libs.androidx.activity.compose)
        }
        val desktopMain by getting {
            dependencies {
                implementation(compose.desktop.currentOs)
                implementation(libs.kotlinx.coroutines.swing)
                // JavaFX's media player plays the recordings (mp3) and the exam recordings streamed
                // from the web; Java alone plays no mp3. Its jars hold the native parts of one system.
                val fx = libs.versions.javafx.get()
                for (module in listOf("base", "graphics", "media")) implementation("org.openjfx:javafx-$module:$fx:$javafxPlatform")
            }
        }
        val desktopTest by getting {
            dependencies {
                implementation(kotlin("test"))
            }
        }
    }
}

compose.resources {
    publicResClass = true
    packageOfResClass = "com.karrarabdali.languages.resources"
}

// tools/check-models.sh: the decode check reads the website's course files.
tasks.withType<Test>().configureEach {
    systemProperty(
        "courseApi",
        providers.gradleProperty("courseApi")
            .getOrElse(rootDir.resolve("../Languages Website/site/api/v1").absolutePath),
    )
    testLogging { showStandardStreams = true; exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
}
