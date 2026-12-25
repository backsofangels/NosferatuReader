<div align="center">

<img src="assets/banner.png" alt="Fruscio: open-source ebook and comic reader" width="720">

[![CI](https://github.com/backsofangels/fruscio/actions/workflows/ci.yml/badge.svg)](https://github.com/backsofangels/fruscio/actions/workflows/ci.yml)
![Android 7.1+](https://img.shields.io/badge/Android-7.1%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.1-7F52FF?logo=kotlin&logoColor=white)
[![License](https://img.shields.io/badge/license-Apache%202.0-blue)](LICENSE)

[Website](https://backsofangels.github.io/fruscio/) · [What it does](#what-it-does) · [Performance](#performance) · [Requirements](#requirements) · [Build](#build) · [Tests](#tests) · [CI](#continuous-integration)

</div>

---

Fruscio is an e-reader for any AOSP-based tablet. It has a high-contrast interface and one job: put the text in front of you with nothing in between. It runs on low-spec hardware (tested on a 1 GB Nexus 7).

## What it does

* **Reads EPUB and CBZ.** EPUB text is laid out with `StaticLayout` on a Canvas, with no WebView, so books open quickly on old tablets. The engine handles the spine, a CSS subset, anchors, internal links and footnotes. CBZ pages are drawn on a Canvas with swipe and pinch zoom.
* **Scans one folder.** The library syncs with the folder you pick and reads title, author, series, cover and table of contents. Only files directly in that folder are scanned, not subfolders.
* **Stays out of the way.** Reading is full screen, with a thin progress strip. Font, size, spacing, margins, brightness, table of contents and bookmarks are one tap away.
* **Remembers.** The last position of each book and your settings are saved with Room and SharedPreferences.
* **Three backgrounds.** White, cream and dark.
* **Six languages.** English, Italian, Spanish, French, German and Portuguese, following the device or picked in Settings.

PDF is in the data model but the scanner does not pick it up yet. CBR is not implemented.

## Performance

Measured on a Nexus 7 (2012, Android 7.1.2) with a shrunk, AOT-compiled build and a library of 8 books.

| Action | Time |
|---|---|
| Cold start to first frame | about 1 s |
| Reopen a book in the middle of a chapter | 0.3-0.5 s |
| Seek into a large chapter never opened before | 0.3-0.5 s |
| Change font size or line spacing, visible page laid out | 0.1-0.2 s |
| Turn a page, median frame (text / comic) | 12-22 ms / 14-16 ms |
| Memory (PSS) | 25-52 MB |

Long chapters show the visible part first; the rest of the chapter follows in the background, and page counts settle once it is ready. Seek and text changes were measured on one long novel. Frame times are drawing times, not touch-to-screen latency.

## Requirements

* Android 7.1 (API 25) or higher on the device.
* Target SDK 36.
* To build: JDK 17, the Android SDK, and the Gradle wrapper in the repo. Kotlin is 2.1.0 and AGP is 8.13.2; versions are in `gradle/libs.versions.toml`.

## Project structure

Three Gradle modules:

* `:app` is the application.
  * `data`: Room entities and DAOs.
  * `library`: folder scan, covers, settings.
  * `parser`: metadata and table-of-contents extraction.
  * `repository`: syncs the file system with the database.
  * `reader`: the reader activities, bookmarks and the settings sheet.
  * `ui`: Compose screens for Home, Library and Settings.
* `:fruscio-reading-engine` is the native EPUB renderer. See its [README](fruscio-reading-engine/README.md).
* `:fruscio-comic-engine` shows CBZ pages.

[CLAUDE.md](CLAUDE.md) covers architecture, conventions and known issues. [FONTS.md](FONTS.md) lists the bundled fonts and their licences.

## Build

Use the Gradle wrapper. On Windows, run `gradlew.bat` in PowerShell; elsewhere, `./gradlew`.

```powershell
.\gradlew.bat assembleDebug
.\gradlew.bat assembleRelease
```

`assembleRelease` shrinks code and resources with R8 and produces an unsigned APK. CI signs it. `:app:assemblePerf` builds the same thing signed with the debug key, to try it on an emulator.

If `processDebugResources` fails with an `IOException` about `R.jar`, a Windows process is holding the file. Run `.\gradlew.bat clean assembleDebug`.

## Tests

Unit tests run on the JVM, with Robolectric where Android classes are needed:

```powershell
.\gradlew.bat :app:testDebugUnitTest
.\gradlew.bat :fruscio-reading-engine:testDebugUnitTest
.\gradlew.bat :fruscio-comic-engine:testDebugUnitTest
```

The instrumented tests in `app/src/androidTest` need a device or emulator and do not run in CI.

End-to-end flows are in `maestro/`, run with [Maestro](https://maestro.mobile.dev) on an emulator only (the script refuses physical devices). `.\maestro\run.ps1` runs the full suite, and `-Smoke` runs the main flows in about three minutes. The flows need five test EPUBs in `/sdcard/Books`; the two extra test books are in `maestro/fixtures/`.

## Continuous integration

* `ci.yml` runs on pull requests and pushes to `develop` and `main`. It runs the `:app` and `:fruscio-reading-engine` unit tests and `assembleDebug` on JDK 17, and uploads the test reports when it fails.
* `release.yml` runs on tags `v*.*.*`. It calls `ci.yml`, builds the release APK, signs it with the repository secrets and publishes a GitHub Release.

## License

Apache License 2.0. See [LICENSE](LICENSE).
