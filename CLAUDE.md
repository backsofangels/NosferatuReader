# CLAUDE.md — nosferatu-launcher

Guide for AI agents and contributors working in this repository. Read this first. Deeper topic docs are listed in [Documentation map](#documentation-map).

## 1. What this project is

NosferatuReader (repo `nosferatu-launcher`, package `com.nosferatu.launcher`) is an Android e-reader app for the "Nosferatu OS" device family (any AOSP-based tablet, minSdk 25). Its job:

1. Scan a local folder tree for ebooks.
2. Extract metadata and covers, and store them in Room.
3. Show a library/home UI in Jetpack Compose.
4. Open a book in a distraction-free reader and remember the reading position.

Current state: EPUB is the only format with a parser wired in. PDF and CBZ exist in the data model but are not discoverable by the scanner.

Git: branch `feature/refactoring` is checked out. `develop` and `main` are the integration branches.

Project is in development, not production. Schema bumps that wipe the library are accepted (see section 4, Persistence).

Work plan: `PLAN.md` (repo root) tracks the inefficiency fixes in progress. Task F1 (duplicate rows) is done.

## 2. Modules and tech stack

| Item | Value |
|---|---|
| Gradle modules | `:app` (application), `:lib` (Android library, MuPDF "mini" reader) |
| Language | Kotlin (2.1.0) + some Java in `:lib` |
| UI | Jetpack Compose (BOM 2025.01.00, Material3) + XML views in the reader screens |
| Persistence | Room 2.8.4 via KSP, plus SharedPreferences |
| Concurrency | Kotlin coroutines 1.10.2, Flows |
| EPUB metadata | epublib 3.1 + custom OPF/zip parsing (`EpubParser`, `OpfMetadata`, `TocParser`) |
| EPUB reader | Readium Kotlin toolkit 3.1.2 (`readium-shared`, `-streamer`, `-navigator`, `-adapter-pdfium`) |
| PDF/CBZ reader | MuPDF `com.artifex.mupdf:fitz:1.27.1` through the `:lib` module (`com.artifex.mupdf.mini.*`) |
| Images | Coil 2.7.0 |
| AGP / Gradle | AGP 8.13.2, Gradle wrapper 8.14.4 |
| compileSdk / targetSdk | 36 / 36 (`:lib` uses compile 34, target 35, min 21) |
| minSdk (`:app`) | 25 |
| JVM target | 1.8 with core library desugaring (`desugar_jdk_libs` 2.1.5) |
| Dependency versions | `gradle/libs.versions.toml` is the single source |

Repositories are declared in `settings.gradle` with `FAIL_ON_PROJECT_REPOS`. Besides Google and Maven Central, the build needs `https://github.com/psiegman/mvn-repo/raw/master/releases`, JitPack, and `https://maven.ghostscript.com`. Do not add project-level repositories.

## 3. Repository layout

```
app/src/main/java/com/nosferatu/launcher/
  NosferatuApp.kt            Application class: manual DI wiring (DB, parser, scanner, repository, LibraryConfig)
  data/                      Ebook (domain), EbookEntity, BookDao, TocEntryEntity, TocDao, database/AppDatabase
  library/                   LibraryConfig (prefs), LibraryScanner, LibraryViewModel(+Factory), CoverManager,
                             ReaderConfig, LibraryFilterTab, FlowExtension
  parser/                    BookParser (strategy dispatch), ParserStrategy, EpubParser, TocParser, OpfMetadata
  repository/                LibraryRepository (filesystem <-> Room sync, TOC persistence, position updates)
  reader/                    NosferatuDocumentActivity (MuPDF host, PRIMARY reader), ReaderActivity (Readium, alternate),
                             BookmarkStore/Bookmark, EpubCacheManager, ReaderSettingsBottomSheet,
                             ThemeAwareCssInjector, TestNavigatorFragment, TestReaderInjector
  ui/                        MainActivity (Compose shell, permissions, openBook), AppColors, Navigation,
                             screens/ (HomeScreen, settings/*), components/ (books, common, home, fontsettings),
                             states/LibraryUiState
app/src/main/res/            layout/activity_reader.xml, bottom_sheet_toc.xml, item_toc*.xml, reader_settings_popup.xml,
                             reader_status_bar.xml; values/ (colors, dimens, strings, themes, attrs); font/literata_regular.ttf
app/src/main/assets/fonts/   literata_regular.ttf (also used by the CSS injector)
app/src/test/                JVM/Robolectric unit tests (see section 9)
app/src/androidTest/         Instrumented UI and reader tests (not run in CI)
lib/src/main/java/com/artifex/mupdf/mini/   MuPDF mini reader: DocumentActivity, PageView, OutlineActivity, Worker, ...
lib/src/main/res/            MuPDF layouts, drawables, styles (its own theme and colors)
docs/                        UI notes and reader optimization notes (.gitignore has a docs/*.md rule; check before adding new docs)
.github/workflows/release.yml  CI: build release APK, sign on tag, publish GitHub release
```

Do not commit anything from `.gradle/`, `.kotlin/`, `build/`, `.idea/`, `.vscode/`, `local.properties`, `.env`, `.secrets`, `*.keystore`, `*.jks`, `*.log`, or `*.apk`. These are in `.gitignore`. `.env` and `.secrets` hold local CI and act configuration. Never read them into chat, quote them, or commit them.

## 4. Architecture and data flow

### Wiring
- Manual DI only. No Hilt, no Koin.
- `NosferatuApp` owns lazy singletons: `AppDatabase`, `LibraryConfig`, `CoverManager`, `BookParser` (strategy map), `LibraryScanner`, and `LibraryRepository`.
- `NosferatuApp.libraryConfig` is the app-wide instance. Activities should reuse it rather than building their own. Some older code still creates `LibraryConfig(this)` locally. This is a known inconsistency (see section 11).
- `LibraryViewModel` is created through `LibraryViewModelFactory`.

### Library sync
```
LibraryViewModel.scanBooks()
  -> LibraryRepository.syncLibrary()
     -> removeDuplicateBooks()                    (one row per filePath; keeps row with reading position, then highest progression, then newest id)
     -> LibraryScanner.scanDirectory()           (Kobo-style: only files directly in the root folder, no subfolders)
     -> BookParser.parseMetadata()                (strategy by EbookFormat; EPUB -> EpubParser, which reads the ZIP once and also returns TOC via TocParser.parseOpened)
     -> BookDao.insertBook()                      (REPLACE on the existing id: keeps id, lastLocationJson, progression)
     -> TocDao.replaceForBook()                   (from metadata.toc; only if tocDao present and tocImported == false or file changed)
     -> cover: old cover file deleted only after the row points at the new one
     -> orphans: rows whose filePath is no longer on disk are deleted (toc rows and cover file too)
```
- `RawMetadata.toc` carries TOC items from the parser. There is no second TOC pass for EPUB.
- Scanner depth and exclusions are intentional. Do not change them unless the user asks.
- `LibraryScanner.extractMetadata` catches parser exceptions and returns null. `EbookFormat.fromExtension` throws on unknown extensions, so any new caller must guard against that.

### Reader paths (important, and the docs disagree)
- **Switch.** `MainActivity.kt` has `USE_READIUM_READER` (currently `true`). `openBook()` launches Readium `reader.ReaderActivity` when true, MuPDF `reader.NosferatuDocumentActivity` when false. Set it to `false` to go back to MuPDF.
- **Readium path (active).** `ReaderActivity` hosts an `EpubNavigatorFragment`. It persists the locator in `onStop()`, loads TOC from DB first with runtime fallback, and handles the TOC bottom sheet and CSS/font injection. Under 1.5 GB RAM it runs in lean mode (publisher styles off, no bold, no Literata). `openPublication` opens the original zip directly (the extracted-cache step was removed: `AssetRetriever` rejects directories). `ManifestCache` stores the parsed Readium manifest in `cacheDir/readium_manifests/`, keyed by path and invalidated by size/mtime. A hit skips the OPF/nav parse: `pub_open` ~2.0 s to ~0.7 s on the Nexus 7. Bump `ManifestCache.FORMAT` when upgrading Readium. Manifests with obfuscated fonts are not cached. Locators stored by Readium differ from MuPDF page numbers, so switching readers can misread the saved position.
- **MuPDF path.** `NosferatuDocumentActivity` extends MuPDF's `com.artifex.mupdf.mini.DocumentActivity` and adds host integration: reader settings, bookmark toggle, bookmarks list, status bar, bookmark icon refresh. Its reflow layout is slow on low-spec devices (13.7 s for the Lovecraft EPUB on the Nexus 7). `BookmarkStore` is shared by both readers.
- `AGENTS.md` and parts of `TECH-STATUS.md` describe Readium as the main reader, which is true again behind the flag. Check them against the code before trusting them.

### Persistence
- Room database `nosferatu_library.db`, **version 5**, with `fallbackToDestructiveMigration(true)`. No `Migration` objects exist.
- Entities: `EbookEntity` (includes `tocImported: Boolean`; no unique index on `filePath`), `TocEntryEntity` (flattened TOC rows per `bookId`, no FK, so the sync deletes them explicitly).
- DAOs: `BookDao` (`getAllBooksFlow`, `insertBook` returns `Long`, `updateReadingProgress`, `deleteBook`, `getBookByPath`, `updateBook`, `deleteBooks`), `TocDao` (`getForBook`, `insertAll`, `deleteForBook`, `replaceForBook`).
- `exportSchema = false`. There is no `schemas/` directory, even though `app/build.gradle` passes `room.schemaLocation` to KSP.
- **Dev phase:** the app is not in production. A schema bump that resets the library and reading positions is accepted. Say so in the final message when you bump the version. Add a real `Migration` only if the user asks, or once the app ships.

### Settings
- `LibraryConfig` persists to SharedPreferences `library_prefs`. It exposes observable Compose state (`mutableFloatStateOf`, `mutableStateOf`).
- Keys (`LibraryConfig.kt`): `root_path`, `background_mode` (default 0), `font_size_scale` (default 0.85), `font_choice`, `force_bold`, `volume_keys`, `invert_touches`. Line height and page margins are not persisted; `AGENTS.md` mentions them, but the code does not.
- `ReaderConfig.kt` exists in `library/`. Check it before adding reader-only settings so you do not duplicate keys.
- Every new numeric setting uses `mutableFloatStateOf` so Compose observes it.

## 5. Theming

Three background modes, stored as a Float under `background_mode` in `library_prefs`:

| Value | Name | Hex | Readium `Theme` |
|---|---|---|---|
| 0 | Default | `#FFFFFF` | `Theme.LIGHT` |
| 1 | Cream | `#FFF8E1` | `Theme.SEPIA` |
| 2 | Dark | `#222222` | `Theme.DARK` |

- `ui/AppColors.kt`: `AppColors` (semantic tokens, including `selectedRowBackground`), `LocalAppColors`, `bgColorFor()`, `contentColorFor()`, `appColorsFor()`.
- `MainActivity` provides `LocalAppColors` and reads the saved mode at startup.
- `ReaderActivity` calls `setTheme()` with one of `Theme_NosferatuReader`, `_Cream`, `_Dark`, and this must happen before `setContentView()`.
- The MuPDF reader has its own theme in `lib/src/main/res/values/styles.xml` and hard-coded colors in its layouts. Those are a known gap (see `GAPS.md`).
- Do not hard-code per-theme overlay colors. Use `LocalAppColors.current.selectedRowBackground` and similar tokens.

## 6. Typography and fonts

- Expected resource name: `literata_regular`. The font file lives in both `app/src/main/res/font/literata_regular.ttf` and `app/src/main/assets/fonts/literata_regular.ttf`.
- Place fonts under `res/font/`. Never use `res/fonts/`, because the resource merger fails with "file name must end with .xml".
- `MainActivity` and `ReaderActivity` resolve `literata_regular` at runtime and fall back to system fonts if missing. If you rename it, update both.
- Readium does not reliably honor `fontFamily` for EPUB body text. `ThemeAwareCssInjector` and `ReaderActivity` inject CSS and `@font-face` through reflection-heavy code. This is fragile. Prefer official APIs when possible.

## 7. UI conventions

- App shell (home, library, settings) is Compose-only.
- Reader screens are XML (`activity_reader.xml`, MuPDF layouts) plus a `ComposeView` for settings overlays (`TextSettingsOverlay`, `ReaderSettingsBottomSheet`).
- Settings single-choice rows: use `ui/components/common/SingleChoiceOptionRow.kt`. Do not add trailing checkmarks or radio buttons without product sign-off.
- `SelectionSubMenu` in `SettingsScreen.kt` preselects the preset nearest to the saved value. Keep this behavior: custom slider values must map to the closest preset.
- Use dimension tokens from `res/values/dimens.xml` (for example `row_min_height = 56dp`) through `dimensionResource()`, not hard-coded dp, where practical.
- Many UI strings are hard-coded Italian literals in Kotlin (for example "Indice non disponibile"). Localization is not in place yet. If you add new strings, prefer `strings.xml`, but match the existing style when editing nearby code.
- Buttons in the in-reader overlay intentionally have no border decoration.

## 8. Build and run

Use the Gradle wrapper. On this Windows machine, use PowerShell and `gradlew.bat`.

```powershell
.\gradlew.bat clean
.\gradlew.bat assembleDebug
.\gradlew.bat assembleRelease
.\gradlew.bat test --console=plain
```

- If `processDebugResources` fails with an `IOException` about `R.jar`, it is a Windows file lock. Run `.\gradlew.bat clean assembleDebug`.
- Validate every code change at least with `assembleDebug`. Run `test` when you touch parser, DAO, repository, or view-model code.
- Instrumented tests (`app/src/androidTest`) need a device or emulator. Run them only when asked.
- Release builds are unsigned locally. CI signs them.
- `app/build.gradle` declares `proguard-rules.pro` for release, but that file does not exist. `minifyEnabled` is false, so the build still passes today. Add the file before enabling minification.
- `gradle.properties` sets `org.gradle.caching=true` and `parallel=true`. Use `--no-build-cache` if you suspect a stale cached result.

## 9. Tests

- Unit tests live in `app/src/test/java/com/nosferatu/launcher/`:
  - `data/`: `BookDaoTest`, `EbookFormatTest`, `EbookTest`, `TocDaoTest`
  - `library/`: `CoverManagerTest`, `LibraryScannerTest`, `LibraryViewModelTest`
  - `parser/`: `BookParserTest`, `RawMetadataTest`, `TocParserTest`
  - `repository/`: `LibraryRepositoryTest`, `LibraryRepositorySyncTest`
  - `android/util/Log.kt`: test shim for `android.util.Log`
- Test stack: JUnit 4, Mockito 4.11 (inline), mockito-kotlin, kotlinx-coroutines-test, Robolectric 4.10.3, Room testing helpers.
- Mockito on Java 21 needs `-Dnet.bytebuddy.experimental=true`. It is already set in `app/build.gradle`.
- Instrumented tests: `ReaderActivityTest`, `ReaderNavigatorSimulatedTest`, `LibraryInstrumentedTest`, `LibraryScreenTest`, `SettingsScreenTest`. They are not run in CI.
- `jacocoTestReport` task exists for debug unit-test coverage.
- Current status (last run on this tree): `:app:testDebugUnitTest` passes, 31 tests across 12 classes. New since the first version of this file: `repository/LibraryRepositorySyncTest` (4 tests) and two `BookDaoTest` cases.
- Known gap: no EPUB-fixture end-to-end test of `syncLibrary()` through the real parser. Check whether `LibraryRepositorySyncTest` covers it before adding one.

## 10. CI

`.github/workflows/release.yml`:
- Triggers: push to `develop`, tags `v*.*.*`, PRs to `main`, manual dispatch.
- Job `build`: JDK 17 (Temurin), `./gradlew assembleRelease`, uploads unsigned APK.
- Job `sign-and-release`: only on `refs/tags/v*`. Signs the APK with secrets and creates a GitHub Release.
- CI does **not** run unit tests or `assembleDebug`. Add a test step before relying on CI as a gate.
- Workflow comments are in Italian. Keep them as they are unless asked.

## 11. Known issues and technical debt

Verified in the code or docs at session start:

1. **Destructive DB migrations.** `fallbackToDestructiveMigration(true)` at version 5. Accepted during dev (see section 4). Revisit before any production release.
2. **Two readers behind a flag.** `USE_READIUM_READER` in `MainActivity.kt` picks the reader (see section 4). Readium is the current default. Ask which reader a reader change targets if it is not clear.
3. **Duplicate `LibraryConfig` instances.** Verified: `NosferatuApp`, `MainActivity` (`remember { LibraryConfig(...) }`), `NosferatuDocumentActivity` (`overlayLibraryConfig`), `ReaderActivity`, and `ReaderSettingsBottomSheet` (creates one per use) each build their own. Each has its own observable state, so a change in one screen is not seen by the others until recreation.
4. **Format support is EPUB only.** PDF and CBZ are in `EbookFormat` but have no `ParserStrategy`. The scanner filters on `supportedFormats`, so they are skipped.
5. **Storage permissions.** `MANAGE_EXTERNAL_STORAGE` plus legacy `READ/WRITE_EXTERNAL_STORAGE` with `maxSdkVersion`. This needs a clear permission UX.
6. **Hard-coded Italian strings** across Kotlin and some XML, so localization is blocked.
7. **Reflection-based CSS/font injection** in `ReaderActivity` and `ThemeAwareCssInjector`. Brittle across Readium and WebView versions.
8. **Debug flags in production code.** `NosferatuApp.onCreate()` calls `WebView.setWebContentsDebuggingEnabled(true)` unconditionally. The manifest sets `android:debuggable="true"` on `<application>`. The user has accepted both for now, since the app is not shipping. Gate both before any release.
9. **Missing `app/proguard-rules.pro`.** See section 8.
10. **Licensing is inconsistent.** `README.md` says Apache-2.0. The `NosferatuApp.kt` header and `LICENSE` text reference AGPL-3.0. `lib/build.gradle` publishes MuPDF under AGPL. Do not normalize license text without asking.
11. **Build artifacts in repo root.** `build.log` and `mupdf-font-debug.log` are untracked logs and are gitignored. Do not treat them as sources.
12. **Dead reader code.** `EpubCacheManager` is no longer used by `openPublication` (only orphan cleanup may touch it). `TestNavigatorFragment` and `TestReaderInjector` are test helpers. Remove what stays unused once the reader choice is settled.
13. **Still open from the inefficiency review** (see `PLAN.md`): cover decode at full resolution (`CoverManager` still uses `decodeByteArray` without `inSampleSize`), Compose recomposition work in `MainActivity` (typography and color scheme rebuilt each recomposition), and reader saves that go through a full `LibraryViewModel` instead of the repository directly. Verify each against the code before changing it.

## 12. Working rules for agents

- Before editing, grep every caller of the function you change. Fix the root cause once in shared code.
- Preserve log tags and diagnostic messages in sync, parser, and reader code (`LibraryRepository`, `BookParser`, `ReaderActivity`, `NosferatuDocumentActivity`). They are intentional.
- In `ReaderActivity.onCreate`, call `setTheme()` before `setContentView()`.
- When you add a reading preference, update both the initial `EpubPreferences` block in `ReaderActivity.onCreate` and `applyReaderPreferences()`.
- The scanner is root-only (Kobo-style, no subfolders). Changed on the user's request. Do not add recursion unless the user asks.
- When you change entities or DAOs, state the data-loss impact in the final message. Bumping the version is accepted during dev. Add a Room `Migration` only if the user asks.
- When you add a format, wire the `ParserStrategy` in `NosferatuApp` first. Do not assume PDF or CBZ works.
- Do not edit `lib/` (MuPDF) unless the task needs it. It is a vendored module with its own licensing.
- Do not run `git push`, merge PRs, or change remotes without explicit instructions.
- Keep this file accurate. When you change structure, reader wiring, DB version, or build commands, update the relevant section.

## 13. Documentation map

| File | Purpose | Status |
|---|---|---|
| `README.md` | Product overview and build commands | Partly stale (says Readium is the engine) |
| `AGENTS.md` | Older agent guide, mostly accurate about data flow and TOC | Partly stale: calls Readium the main reader |
| `TECH-STATUS.md` | Technical status and risk analysis (Italian) | Current on MuPDF as primary reader |
| `GAPS.md` | Gap analysis between `activity_reader` and MuPDF `document_activity` (Italian) | Active plan for MuPDF UI parity |
| `PLAN-UI-ALIGNMENT.md`, `PLAN-Template.md` | UI alignment plan and plan template | Working docs |
| `MuPDF-DOCS.md` | MuPDF integration notes | Reference |
| `PLAN.md` | Inefficiency review and fix plan (F1 done) | Active work plan |
| `docs/READIUM_OPTIMIZATION.md`, `docs/UI-CHANGES.md`, `docs/UI-NOTES.md`, `docs/UI-REVIEW-Kobo-Kindle.md` | Reader and UI notes | Reference |

When the docs contradict the code, the code wins. Fix the doc or flag it.

## 14. Environment notes

- Shell on the dev machine is Windows 11 with PowerShell and Git Bash. Use `gradlew.bat` in PowerShell.
- Android Studio project files (`.idea/`) are local. Do not commit them.
- Local tooling config (`.actrc`, `.secrets`, `.env`) is for running CI locally with `act`. It is gitignored and must not be shared.
