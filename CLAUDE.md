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


## 2. Modules and tech stack

| Item | Value |
|---|---|
| Gradle modules | `:app` (application), `:nosferatu-reading-engine` (native EPUB renderer, branch `feature/native`, see its README), plus `:readium-shared`, `:readium-streamer`, `:readium-navigator`, `:readium-adapter-pdfium-document`, `:readium-adapter-pdfium-navigator` (Readium 3.1.2 built from source in `readium/`, see `readium/README.md`) |
| Language | Kotlin (2.1.0) |
| UI | Jetpack Compose (BOM 2025.01.00, Material3) + XML views in the reader screens |
| Persistence | Room 2.8.4 via KSP, plus SharedPreferences |
| Concurrency | Kotlin coroutines 1.10.2, Flows |
| EPUB metadata | epublib 3.1 + custom OPF/zip parsing (`EpubParser`, `OpfMetadata`, `TocParser`) |
| EPUB reader | Readium Kotlin toolkit 3.1.2, vendored in `readium/` (BSD-3-Clause, license kept in `readium/LICENSE`); local patches are listed in `readium/README.md` |
| Images | Coil 2.7.0 |
| AGP / Gradle | AGP 8.13.2, Gradle wrapper 8.14.4 |
| compileSdk / targetSdk | 36 / 36 |
| minSdk (`:app`) | 25 |
| JVM target | 1.8 with core library desugaring (`desugar_jdk_libs` 2.1.5) |
| Dependency versions | `gradle/libs.versions.toml` is the single source |

Repositories are declared in `settings.gradle` with `FAIL_ON_PROJECT_REPOS`. Besides Google and Maven Central, the build needs `https://github.com/psiegman/mvn-repo/raw/master/releases` and JitPack. Do not add project-level repositories.

## 3. Repository layout

```
app/src/main/java/com/nosferatu/launcher/
  NosferatuApp.kt            Application class: manual DI wiring (DB, parser, scanner, repository, LibraryConfig)
  data/                      Ebook (domain), EbookEntity, BookDao, TocEntryEntity, TocDao, database/AppDatabase
  library/                   LibraryConfig (prefs), LibraryScanner, LibraryViewModel(+Factory), CoverManager,
                             ReaderConfig, LibraryFilterTab, FlowExtension
  parser/                    BookParser (strategy dispatch), ParserStrategy, EpubParser, TocParser, OpfMetadata
  repository/                LibraryRepository (filesystem <-> Room sync, TOC persistence, position updates)
  reader/                    NativeReaderActivity (default reader, hosts the engine), ReaderHost (contract with the settings sheet), ReaderStatusBar,
                             ReaderActivity (Readium host, fallback), ManifestCache,
                             BookmarkStore/Bookmark, EpubCacheManager, ReaderSettingsBottomSheet,
                             ThemeAwareCssInjector, TestNavigatorFragment, TestReaderInjector
  ui/                        MainActivity (Compose shell, permissions, openBook), AppColors, Navigation,
                             screens/ (HomeScreen, settings/*), components/ (books, common, home, fontsettings),
                             states/LibraryUiState
app/src/main/res/            layout/activity_reader.xml, bottom_sheet_toc.xml, item_toc*.xml, reader_settings_popup.xml,
                             reader_status_bar.xml; values/ (colors, dimens, strings, themes, attrs); font/literata_regular.ttf
app/src/main/assets/fonts/   literata_regular.ttf (also used by the CSS injector)
app/src/main/assets/scripts/reader/  JS run inside the reader page (anchor-save.js, anchor-restore.js: keep the reading point on a font size change); loaded by ReaderActivity.readerScript()
nosferatu-reading-engine/     Native reader library (StaticLayout on a Canvas, no WebView): ReaderView, themes, tap zones, volume keys, font size. the default reader's engine, see its README
readium/                     Vendored Readium 3.1.2 modules (shared, streamer, navigator, adapters/pdfium) with Groovy build glue; edit freely, log changes in readium/README.md
app/src/test/                JVM/Robolectric unit tests (see section 9)
app/src/androidTest/         Instrumented UI and reader tests (not run in CI)
docs/                        local untracked notes only (.gitignore has a docs/*.md rule)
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
- **Default reader: the native engine.** `MainActivity.openBook()` launches `reader.NativeReaderActivity`, which hosts `nosferatu-reading-engine` (`ReaderView`: one chapter of HTML laid out with `StaticLayout` on a Canvas, no WebView) inside the same `activity_reader.xml` (the bars follow the reading theme: a theme change from the settings sheet calls `recreate()`, the position survives through `STATE_LOCATOR`) (menu, seek bar, footer, bookmarks, TOC list). `EpubBook` reads the spine from the OPF and chapter sizes from the zip directory (progress = size-weighted). Positions are saved as Readium-compatible locators (href + progression + totalProgression) through `LibraryRepository.updateBookPosition` on an app-level scope (a viewModelScope write was cancelled by Back on the Nexus 7), so a book resumes across both readers. If the engine throws on open it shows a toast and closes (no Readium fallback). The engine reads a CSS subset (italic/bold/align/indent/hidden by class, tag, id, `body#x .cls`), `#id` anchors (TOC fragments) and internal links/footnotes (Back returns to the link). Opening mid-chapter and the next chapter are fast: the host keeps a `ChapterIndex` per book in `cacheDir/nre_index_*` (safe to delete) and prefetches the next chapter. The `force_bold` and `font_choice` settings apply (Literata or system serif, no low-memory exception unlike Readium). Plain paragraphs get a 1.2 em first-line indent (`ParagraphIndent`, applied in `ReaderView.build()`; skipped for aligned, indented or headline paragraphs). Not in the engine yet: CSS margins/colors, tables, justification. To use Readium again, set `android:enabled="true"` on `ReaderActivity` in the manifest and point `openBook()` at it.
- **Readium reader: switched off.** `ReaderActivity` is `enabled="false"` and `exported="false"` in the manifest; nothing starts it. The code stays. MuPDF (the `:lib` module and `NosferatuDocumentActivity`) was removed; it is in git history before the removal commit if needed.
- `ReaderActivity` (Readium, disabled) hosts an `EpubNavigatorFragment`. It persists the locator in `onStop()`, loads TOC from DB first with runtime fallback, and handles the TOC bottom sheet and CSS/font injection. Under 1.5 GB RAM it runs in lean mode (publisher styles off, no bold, no Literata). `openPublication` opens the original zip directly (the extracted-cache step was removed: `AssetRetriever` rejects directories). `ManifestCache` stores the parsed Readium manifest in `cacheDir/readium_manifests/`, keyed by path and invalidated by size/mtime. A hit skips the OPF/nav parse: `pub_open` ~2.0 s to ~0.7 s on the Nexus 7. Bump `ManifestCache.FORMAT` when upgrading Readium. Manifests with obfuscated fonts are not cached. Positions saved earlier by MuPDF are page numbers, not Readium locators, and may not restore correctly.

### Persistence
- Room database `nosferatu_library.db`, **version 7**, with `fallbackToDestructiveMigration(true)`. No `Migration` objects exist.
- Entities: `EbookEntity` (includes `tocImported: Boolean` and `series: String?`, read from `calibre:series` or an EPUB3 `belongs-to-collection`; the Library shows a "Serie" tab only when some book has one; the long-press menu has "Nome prima del cognome", which moves the first word of the author to the end and survives rescans while the file is unchanged; no unique index on `filePath`), `TocEntryEntity` (flattened TOC rows per `bookId`, no FK, so the sync deletes them explicitly).
- DAOs: `BookDao` (`getAllBooksFlow`, `insertBook` returns `Long`, `updateReadingProgress`, `deleteBook`, `getBookByPath`, `updateBook`, `deleteBooks`), `TocDao` (`getForBook`, `insertAll`, `deleteForBook`, `replaceForBook`).
- `exportSchema = false`. There is no `schemas/` directory, even though `app/build.gradle` passes `room.schemaLocation` to KSP.
- **Dev phase:** the app is not in production. A schema bump that resets the library and reading positions is accepted. Say so in the final message when you bump the version. Add a real `Migration` only if the user asks, or once the app ships.

### Settings
- `LibraryConfig` persists to SharedPreferences `library_prefs`. It exposes observable Compose state (`mutableFloatStateOf`, `mutableStateOf`).
- Keys (`LibraryConfig.kt`): `root_path`, `background_mode` (default 0), `font_size_scale` (default 0.85), `font_choice`, `force_bold`, `line_spacing` (default 1.5, range 1.0..2.0; presets in Settings, slider in the reader sheet; Readium applies it only with publisher styles off), `side_margin` (default 0.1 = 10% of the width per side, range 0.02..0.18; top and bottom are fixed), `publisher_styles` (default true; false makes the native reader ignore the book's CSS, which is faster; Readium gets it too, always off in lean mode), `volume_keys`, `invert_touches`, `justify` (Android 8+ only, hidden below), `hyphenation` (locale from the book's dc:language), `brightness` (-1 = system; slider in the reader sheet), `keep_screen_on`, `status_clock`/`status_battery`/`status_title`/`status_percent` (reader status items), `tap_center` (size of the menu tap block, default 0.4), `volume_step` (0 page, 1 chapter), `vertical_margin` (top and bottom, fraction of the page height, default 0.02, range 0.01..0.08), `automatic_scan` (default true: scan on every app start once storage permission is granted). Settings > Gestione libreria > Esporta Database copies `nosferatu_library.db` to the Downloads folder. The library folder is picked in Settings (`FolderPickerMenu`, sets `root_path` and rescans). Library sort (recent/title/author, saved as `library_sort`) and search (in memory only) live in `LibraryViewModel`. Settings > Informazioni has the About page and the third-party licence list (`AboutMenu.kt`, a static list: update it when a dependency or font is added). Settings > Gestione libreria > Reset Libreria (test aid, debug builds only via `BuildConfig.DEBUG`, asks confirmation) deletes every book row, TOC and cover; the epubs stay and the next scan imports them again.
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
- Reader dialogs (index, bookmarks, `android.app.AlertDialog`) get their colors from `android:alertDialogTheme` in each reader theme (`ReaderDialog.Light`/`.Dark` in `themes.xml`, colors from the `reader*` attrs). Pass no custom colors and use app strings (no `android.R.string.cancel`) so they translate with the rest.
- Do not hard-code per-theme overlay colors. Use `LocalAppColors.current.selectedRowBackground` and similar tokens.

## 6. Typography and fonts

- Expected resource name: `literata_regular`. The font file lives in both `app/src/main/res/font/literata_regular.ttf` and `app/src/main/assets/fonts/literata_regular.ttf`.
- Place fonts under `res/font/`. Never use `res/fonts/`, because the resource merger fails with "file name must end with .xml".
- `MainActivity` and `ReaderActivity` resolve `literata_regular` at runtime and fall back to system fonts if missing. If you rename it, update both.
- Readium does not reliably honor `fontFamily` for EPUB body text. `ThemeAwareCssInjector` and `ReaderActivity` inject CSS and `@font-face` through reflection-heavy code. This is fragile. Prefer official APIs when possible.

- Font choices (`font_choice`: 0 system serif, 1 Literata, 2 Lora, 3 Source Serif 4, 4 Atkinson Hyperlegible) are resolved by `library/FontCatalog`, used by the reader and the app shell. Extra fonts are loaded from `assets/fonts/` and are variable or regular files without a bold: bold is synthesized. All bundled fonts are OFL; licence files are in `assets/fonts/licenses/` and the list is in `FONTS.md`. Add a font only with an OFL (or similar permissive) licence, and add its licence file and a `FONTS.md` row.

## 7. UI conventions

- App shell (home, library, settings) is Compose-only.
- The reader screen is XML (`activity_reader.xml`) plus a `ComposeView` for settings overlays (`TextSettingsOverlay`, `ReaderSettingsBottomSheet`).
- Settings single-choice rows: use `ui/components/common/SingleChoiceOptionRow.kt`. Do not add trailing checkmarks or radio buttons without product sign-off.
- `ChoiceRow` in `SettingsScreen.kt` shows exclusive choices as chips and preselects the preset nearest to the saved value. Keep this behavior: custom slider values must map to the closest preset.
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
- After `adb install` the app runs in `interpret-only` (JIT, no AOT) on Android 7. Timings taken then are about 2x slower for the reader open. Before measuring performance run `adb shell cmd package compile -m speed -f com.nosferatu.launcher`.
- `app/build.gradle` has a `perf` build type (R8 on, debug-signed, `debuggable` still true) for local measurements only: `.\gradlew.bat :app:assemblePerf`.
- `gradle.properties` sets `org.gradle.caching=true` and `parallel=true`. Use `--no-build-cache` if you suspect a stale cached result.

## 9. Tests

- Unit tests live in `app/src/test/java/com/nosferatu/launcher/`:
  - `data/`: `BookDaoTest`, `EbookFormatTest`, `EbookTest`, `TocDaoTest`
  - `library/`: `CoverManagerTest`, `LibraryScannerTest`, `LibraryViewModelTest`
  - `parser/`: `BookParserTest`, `RawMetadataTest`, `TocParserTest`
  - `repository/`: `LibraryRepositoryTest`, `LibraryRepositorySyncTest`
  - `android/util/Log.kt`: test shim for `android.util.Log`
- `nosferatu-reading-engine/src/test`: `PageLogicTest`, `BookMathTest`, `HtmlCleanTest`, `CssTest`, `ChapterIndexTest` (40 JVM tests of pagination, tap zones, progress, href matching, HTML cleanup and the CSS subset). Run with `.\gradlew.bat :nosferatu-reading-engine:testDebugUnitTest`.
- Test stack: JUnit 4, Mockito 4.11 (inline), mockito-kotlin, kotlinx-coroutines-test, Robolectric 4.10.3, Room testing helpers.
- Mockito on Java 21 needs `-Dnet.bytebuddy.experimental=true`. It is already set in `app/build.gradle`.
- Maestro E2E suite in `maestro/` (flows `00_*.yaml`..`18_*.yaml` (18 clears app data, keep it last), shared steps in `maestro/lib/`). Run `.\maestro\run.ps1` (`-Build` to assemble first, `-Flow '03_*'` for one flow) on an emulator only: it refuses non-emulator serials, installs the debug APK, wipes app data, sets `root_path=/sdcard/Books` and grants storage, then runs every flow (about 5 min). Needs the 5 test epubs in `/sdcard/Books` (or `-BooksDir`). Maestro lives in `C:\Users\backs\maestro` (on PATH). The reader text is a Canvas, so flows assert the footer (`immersive_footer_text`), the seek bar and other view ids, not the page text. The app does not scan on start: `00_sync` presses Sync. Run the suite after each implementation; add a flow for each new feature.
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

1. **Destructive DB migrations.** `fallbackToDestructiveMigration(true)` at version 7. Accepted during dev (see section 4). Revisit before any production release.
2. **Two readers.** Native engine only; the Readium reader is disabled but its code and the `readium/` modules are still built (see section 4). MuPDF was removed for performance on low-spec devices.
3. **Duplicate `LibraryConfig` instances.** Verified: `MainActivity` uses the app-wide `NosferatuApp.libraryConfig`, but `ReaderActivity` builds its own (`by lazy { LibraryConfig(this) }`) and `ReaderSettingsBottomSheet` builds more (fallback at line 46, another at line 122). Each has its own observable state, so a change in the reader is not seen by the app shell until recreation.
4. **Format support is EPUB only.** PDF and CBZ are in `EbookFormat` but have no `ParserStrategy`. The scanner filters on `supportedFormats`, so they are skipped.
5. **Storage permissions.** `MANAGE_EXTERNAL_STORAGE` plus legacy `READ/WRITE_EXTERNAL_STORAGE` with `maxSdkVersion`. This needs a clear permission UX.
6. **Hard-coded Italian strings** across Kotlin and some XML, so localization is blocked.
7. **Reflection-based CSS/font injection** in `ReaderActivity` and `ThemeAwareCssInjector`. Brittle across Readium and WebView versions.
8. **Debug flags in production code.** The manifest sets `android:debuggable="true"` on `<application>`. The user has accepted it for now, since the app is not shipping. Gate it before any release. (The `WebView.setWebContentsDebuggingEnabled` call in `NosferatuApp` was removed: it crashed the idle handler on images without a WebView and cost ~300 ms.)
9. **Missing `app/proguard-rules.pro`.** See section 8.
10. **Licensing is inconsistent.** `README.md` says Apache-2.0. The `NosferatuApp.kt` header and `LICENSE` text reference AGPL-3.0. Do not normalize license text without asking.
11. **Build artifacts in repo root.** `build.log` and `mupdf-font-debug.log` are untracked logs and are gitignored. Do not treat them as sources.
12. **Dead reader code.** `EpubCacheManager` is no longer used by `openPublication` (only orphan cleanup may touch it). `TestNavigatorFragment` and `TestReaderInjector` are test helpers. Remove what stays unused once the reader choice is settled.
13. **`ReaderActivity` position saves.** It saves in `onStop()` through `LibraryViewModel.saveBookPosition`, which now uses a process-level scope (viewModelScope was cancelled by Back before the write landed). Fixed, not yet seen on a device.
14. **Still open from the inefficiency review**: cover decode at full resolution (`CoverManager` still uses `decodeByteArray` without `inSampleSize`), Compose recomposition work in `MainActivity` (typography and color scheme rebuilt each recomposition), and reader saves that go through a full `LibraryViewModel` instead of the repository directly. Verify each against the code before changing it.

## 12. Working rules for agents

- Before editing, grep every caller of the function you change. Fix the root cause once in shared code.
- Preserve log tags and diagnostic messages in sync, parser, and reader code (`LibraryRepository`, `BookParser`, `ReaderActivity`). They are intentional.
- In `ReaderActivity.onCreate`, call `setTheme()` before `setContentView()`.
- When you add a reading preference, update both the initial `EpubPreferences` block in `ReaderActivity.onCreate` and `applyReaderPreferences()`.
- The scanner is root-only (Kobo-style, no subfolders). Changed on the user's request. Do not add recursion unless the user asks.
- When you change entities or DAOs, state the data-loss impact in the final message. Bumping the version is accepted during dev. Add a Room `Migration` only if the user asks.
- When you add a format, wire the `ParserStrategy` in `NosferatuApp` first. Do not assume PDF or CBZ works.
- Do not run `git push`, merge PRs, or change remotes without explicit instructions.
- Keep this file accurate. When you change structure, reader wiring, DB version, or build commands, update the relevant section.

## 13. Documentation map

| File | Purpose | Status |
|---|---|---|
| `README.md` | Product overview and build commands | Current (2026-12-19) |
| `AGENTS.md` | Pointer to this file | Current |
| `PRODUCT.md` | Product context and principles | Current |
| `FONTS.md` | Bundled fonts and licences | Current |
| `nosferatu-reading-engine/README.md`, `readium/README.md` | Engine and vendored Readium notes | Current |
| `docs/READIUM_OPTIMIZATION.md`, `docs/UI-REVIEW-Kobo-Kindle.md` | Local notes, not tracked (`.gitignore` has `docs/*.md`) | Not reviewed, may be stale |

When the docs contradict the code, the code wins. Fix the doc or flag it.

## 14. Environment notes

- Shell on the dev machine is Windows 11 with PowerShell and Git Bash. Use `gradlew.bat` in PowerShell.
- Android Studio project files (`.idea/`) are local. Do not commit them.
- Local tooling config (`.actrc`, `.secrets`, `.env`) is for running CI locally with `act`. It is gitignored and must not be shared.
