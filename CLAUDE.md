# The Android app: notes for Claude Code

The Android app and the Windows app of the picture-dictionary language course. The course
content lives in the website repo, `../Languages Website`; the app reads its `site/api/v1` over HTTP.
The models and rules are in `docs/api.md` and `schema/` there.

This app is a port of the iOS app, `../Language iOS App`, and must stay its mirror: the same files,
the same type and function names, the same comments where they still fit. Read the iOS file first,
then write or change the Kotlin file of the same name. A feature is added to both apps.

## Mirroring the iOS app

| iOS | Here |
|---|---|
| `LanguageApp/Models/X.swift` | `shared/src/commonMain/kotlin/models/X.kt` |
| `LanguageApp/Data/X.swift` | `.../data/X.kt` (+ `Platform` for what differs by system) |
| `LanguageApp/Design/X.swift` | `.../design/X.kt` |
| `LanguageApp/Screens/X.swift` | `.../screens/X.kt` |
| `LanguageApp/Lessons/X.swift`, `Quiz/X.swift` | `.../lessons/X.kt`, `.../quiz/X.kt` |
| `struct` | `data class`; `let x: T?` is `val x: T? = null` |
| `enum` with cases that carry values (Pic, Question, Lesson, CourseUnit, UIText) | `sealed interface`; the structs implement it, a `TreeSerializer` picks the case |
| `enum Level: String` | `enum class Level` with `@SerialName("A1")` and `rawValue` |
| `Localized` and `t(lang)` | `Localized` with `t(lang)` (operator invoke) and `only(lang)` |
| `@Observable` store in `.environment` | class with `mutableStateOf` fields, given by `LocalCourseStore` / `LocalProgressStore` |
| `struct SomeView: View` | `@Composable fun SomeView(...)` |
| `NavigationLink(value:)`, `.navigationDestination(for:)` | `NavigationLink(value)`, the `when (link)` in `RootView.kt`'s `TabRoot` |
| `.onChange(of:)` | do the work where the value is changed, or `snapshotFlow { }.drop(1)` for a value a class changes |
| `.task { }` | `LaunchedEffect(key) { }`; `Task { }` for work that must outlive the screen goes to a store's own scope (`store.reload()`) |
| `Image(systemName: "clock")` | `Icon(symbol("clock"), ...)`: `design/Symbols.kt` maps the SF Symbol names |
| `.buttonStyle(.primary)`, `.secondary` | `PrimaryButton`, `SecondaryButton` |
| `UserDefaults`, `@AppStorage("key")` | `Settings()` (multiplatform-settings), the same keys; `var x by rememberStored("key", default)` |
| `NSRange` | `TextRange` (UTF-16 offsets, as on iOS) |

## Rules

- Course data is never copied into the app. It comes from the server through `data/API.kt`, and
  pictures through `data/ImageStore.kt`. The server address is set only in `data/Server.kt` and
  `Platform.standardServer`.
- `models/` mirrors the website's `schema/*.schema.json` and the iOS models. Those files use Kotlin
  and kotlinx.serialization only. When a schema changes, change the model here and in the iOS app,
  and run `./tools/check-models.sh`.
- Interface text is plain, short English written through `T("...")` (`data/Interface.kt`), never a
  bare string, reusing the website's wording. A new text goes into the website's `ui/en.json` and
  `ui/uk.json`; `./tools/check-models.sh` lists any that are missing. Only the temporary server
  screen stays in English.
- Every screen must work in light and dark mode, on a small phone (360 dp wide), on a tablet, and
  with TalkBack: give icon buttons a label (`tappable(label = ...)`), mark headings and selected chips.
- Pictures never take taps: the card or button around them does.
- Each screen gets its data through `AsyncContent`, which loads from `CourseStore` and shows a
  spinner or a "Try again" message.
- No secrets in the repo.
- The official exam papers are shown for review only: the State Commission has not given permission
  yet (the website's docs/official-exams.md). Remind the team before any Google Play release.

## What is ported

Everything: every iOS file has a Kotlin file of the same name, and the whole course, A1 to C2,
works on the emulator. That is all models (decoded against every course file), the data layer with
ReadAlong (the player) and VoiceRecorder, the four tabs, settings, the scene screen (SceneCanvas,
PinnedPictureLayout, PlayerBar, Loupe, the three games, the unit's grammar), the word lists, the
daily review, the quiz, every lesson kind (listening and reading with Story and the read-along text,
speaking and writing in TalkAndWrite, grammar with Learn, Try it and Practice), the mock exams and
the official papers. The website's gender symbols are drawn from `design/Assets.kt`, which stands in
for the iOS app's Assets.xcassets.

Things that work differently from iOS, on purpose:

- Scrolling a part of the content into view goes through `ViewAnchor` (`design/PinnedPicture.kt`):
  inside a `PinnedPictureLayout` it moves the content's own scroll, elsewhere it falls back to
  `BringIntoViewRequester`, which cannot reach a scroll above a pinned picture.
- `LoadedImage` centres what it holds. Anything placed by offsets on top of a picture (pins, dots)
  goes in a `Box(Modifier.matchParentSize())` so its offsets start at the picture's corner.
- `RichText` puts an ellipsis only on text with a line limit; other text always wraps whole.
- On a wide window (840 dp and more: the desktop, a tablet held sideways) the four tabs are a rail
  on the left instead of a bar at the bottom.

## The Windows app

`desktopApp/` starts the shared app in a desktop window; `shared/src/desktopMain` is the desktop's
part of `Platform`:

- Recordings (mp3) and the official exam recordings play with JavaFX's media player (Java alone plays
  no mp3). Its jars carry the native parts of one system, picked by the system the build runs on.
- Lines with no recording are said by Windows' own voice: a small C# helper through PowerShell,
  compiled once into the cache folder, which reports each word. On a Mac, `say` stands in.
- The learner's voice is recorded with Java Sound into a wav file.
- Alt+Left and the mouse's back button go back a screen (`DesktopBack`); the title bar follows
  Windows' dark mode.
- Installers are built on Windows only: `.github/workflows/windows.yml` runs
  `packageExe packageMsi` and keeps them as the run's artifact. Keep `upgradeUuid` in
  `desktopApp/build.gradle.kts` for good: Windows knows a new version of the app by it.
- The Mac app is the iOS app's Mac version, never this one.

None of the Windows-only parts (the voice, the dark title bar, the installer) can be tried on the Mac:
try them on a Windows PC after a change.

## Build and check

- Serve the course: in `../Languages Website`, `python3 -m http.server 8765 -d site --bind 127.0.0.1`.
  The emulator reaches it at `http://10.0.2.2:8765/`.
- JDK: Android Studio's own, `export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"`.
  It has no `jpackage`, so installers are built on GitHub (see The Windows app).
- The Windows app on the Mac: `./gradlew :desktopApp:run`.
- Build and install: `./gradlew :androidApp:installDebug`; run on the emulator with
  `adb shell am start -n com.karrarabdali.languages/.MainActivity`.
- `./tools/check-models.sh` after any change to models, data or interface text.

## Git

One branch, `main`, pushed straight to GitHub (`KarrarAbdAli/language-android-app`). Commits are in
Karrar's name, with no Claude co-author line.
