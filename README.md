# Language Android app

The Android app and the Windows app of the picture-dictionary language course. They read the
same course files as the website and the iPhone app: the website repo's `site/api/v1` (see
`docs/api.md` there). Nothing of the course is copied into the app.

It is written in Kotlin with Compose Multiplatform, and it mirrors the iOS app
(`../Language iOS App`) file for file and type for type, so a change in one app is easy to find and
make in the other.

## Run it

1. Serve the website's `site` folder from the Mac. In the website folder:

   ```bash
   python3 -m http.server 8765 -d site --bind 127.0.0.1
   ```

2. Open this folder in Android Studio, pick the `androidApp` run configuration and a virtual phone
   (Device Manager), and press Run. The emulator reads the course from `http://10.0.2.2:8765/`,
   which is the Mac.

   From the command line instead:

   ```bash
   ./gradlew :androidApp:installDebug
   ```

3. The first time, allow "nearby devices" when Android asks: Android 17 asks before an app reaches
   the home network, and the course is on the Mac while we build. Release builds read the real
   server and do not ask.

On a real Android phone on the same Wi-Fi: run `python3 tools/serve-phone.py` in the website folder
(it prints the address), turn on Developer options and USB debugging on the phone, connect it, and
press Run. If the printed address is not the app's, tap Settings > Server address in the app.

## The Windows app

The same screens, in a desktop window (`desktopApp`). On the Mac, for trying it while building:

```bash
./gradlew :desktopApp:run
```

It reads the course from `http://127.0.0.1:8765/`. On a Windows PC on the same Wi-Fi, run
`python3 tools/serve-phone.py` in the website folder and type the address it prints in Settings >
Server address.

The installers (`Langjoy-0.1.0.exe` and `.msi`) can only be built on Windows. GitHub builds them: on
the repo's Actions tab, pick "Windows app" and press "Run workflow" (or push a tag such as `v0.1.0`).
When it finishes, the run's Artifacts box has `windows-installers.zip`. They install for the one
user, with no administrator, and add a Start menu entry and a desktop shortcut. They are not signed
yet, so Windows SmartScreen warns the first time ("More info" > "Run anyway"); a code-signing
certificate removes that before a public release.

The Mac app is not built from here: it is the iOS app's own Mac version (`../Language iOS App`).

## What is where

```
shared/src/commonMain/kotlin/   the app, the same on Android and the desktop
  models/     Kotlin types for the course files, one per schema in the website's schema/ folder
              (the iOS app's LanguageApp/Models, type for type)
  data/       Server (the address), API (every read of course data), CourseStore (course data and
              caches), Interface (the interface text and T), ProgressStore (what the learner has
              done, saved on the device), ImageStore, Speaker (recordings and the device's voice),
              Platform (what each system does: files, the web client, sound)
  design/     the look and the reusable pieces: colours and type, cards, level cards, progress bars,
              buttons, pictures and scene crops, coloured endings, the streak, icons by SF Symbol name
  screens/    the four tabs (Vocabulary, Grammar, Skills, Exams), the root view with its stacks of
              screens, settings
  lessons/    listening, reading, speaking, writing, grammar and exam screens
shared/src/androidMain/kotlin/  Android's part of Platform (MediaPlayer, TextToSpeech, files)
shared/src/desktopMain/kotlin/  the desktop's part: JavaFX plays the recordings, Windows' voice
                                (PowerShell) says the rest, Java Sound records
desktopApp/                     the Windows app: the window, its icon, the installer settings
shared/src/desktopTest/kotlin/  DecodeCheck: decodes every course file with the models
androidApp/                     the Android app: MainActivity, the manifest, the app's name
tools/
  check-models.sh   decodes every course file with the models, then runs check-ui.py
  check-ui.py       every T("...") of the app is in the website's ui/en.json and translated
```

## Checks

After the website's data or the models change:

```bash
./tools/check-models.sh
```

It decodes every course file with the Kotlin models (the same check as the iOS app's), checks that
every picture a file names is in the manifest, and that every interface text of the app (`T("...")`)
is in the website's `ui/en.json` and translated in `ui/uk.json`.

## Names

The app's name is not chosen yet. Everything inside uses neutral names; the name under the icon is
`app_name` in `androidApp/src/main/res/values/strings.xml`. The application ID
`com.karrarabdali.languages` is the same as the iOS bundle ID and cannot change after the first
upload to Google Play.
