# My Library

Offline Android app for books, games and CDs. Kotlin, Jetpack Compose, Room. Package `eu.belgium.valeriya.book`.

1. Open this folder in a current Android Studio (one that supports Android Gradle Plugin 9.5).
2. Let Gradle sync, and accept the download of Android SDK Platform 37 if asked.
3. Press Run, or build from a terminal with `./gradlew assembleDebug`.
   The APK ends up in `app/build/outputs/apk/debug/`.

Unit tests: `./gradlew testDebugUnitTest`

| Folder | Contents |
|---|---|
| `data/` | Database, ZIP backup, stored covers, CSV import, online lookup, statistics, series, sorting, suggestions |
| `ui/` | Screens and the view model |
| `PdfReport.kt` | Draws the PDF reports |
| `CoverPhoto.kt` | Shrinks your own cover photos |

Needs Android 9 or newer. Scanning uses ZXing inside the app, without Google Play services; the camera permission is asked at the first scan.
