# CLAUDE.md — fruscio

Guide for AI agents and contributors working in this repository. Read this first. Deeper topic docs are listed in [Documentation map](#documentation-map).

## 1. What this project is

Fruscio (repo `fruscio`, package `com.fruscio.reader`) is an Android e-reader app for any AOSP-based tablet (minSdk 25). Its job:

1. Scan a local folder tree for ebooks.
2. Extract metadata and covers, and store them in Room.
3. Show a library/home UI in Jetpack Compose.
4. Open a book in a distraction-free reader and remember the reading position.

Current state: EPUB, CBZ and CBR have a parser and a reader. PDF is in the data model but not discoverable by the scanner.

Git: `develop` and `main` are the integration branches; work happens on feature branches and lands through PRs (small CI changes went straight to `develop`). Releases are tags `v*.*.*` (the last ones are `v0.1.0-alpha-N`).

Schema 7 is the 1.0 baseline: a schema change must keep the library and the reading positions (see section 4, Persistence).

Name history: the project was called NosferatuReader (package `com.nosferatu.launcher`) until the rename to Fruscio (`feature/rename`). The new `applicationId` installs as a separate app, so the library and positions of an old install are not carried over. The GitHub remote and the local folder may still carry the old name.


## 2. Modules and tech stack

| Item | Value |
|---|---|
| Gradle modules | `:app` (application), `:fruscio-reading-engine` (native EPUB renderer, see its README) and `:fruscio-comic-engine` (CBZ/CBR pages on a Canvas; RAR through junrar). Readium was removed (it is in git history before the removal commit) |
| Language | Kotlin (2.1.0) |
| UI | Jetpack Compose (BOM 2025.01.00, Material3) + XML views in the reader screens |
| Persistence | Room 2.8.4 via KSP, plus SharedPreferences |
| Concurrency | Kotlin coroutines 1.10.2, Flows |
| EPUB metadata | custom OPF/zip parsing (`EpubParser`, `OpfMetadata`, `TocParser`), no EPUB library |
| EPUB reader | `fruscio-reading-engine`: `StaticLayout` on a Canvas, no WebView, no third-party reader library |
| Images | Coil 2.7.0 |
| AGP / Gradle | AGP 8.13.2, Gradle wrapper 8.14.4 |
| compileSdk / targetSdk | 36 / 36 |
| minSdk (`:app`) | 25 |
| JVM target | 1.8 with core library desugaring (`desugar_jdk_libs_nio` 2.1.5: the `_nio` variant is needed by junrar below Android 8) |
| Dependency versions | `gradle/libs.versions.toml` is the single source |

Repositories are declared in `settings.gradle` with `FAIL_ON_PROJECT_REPOS`. Besides Google and Maven Central, only JitPack is declared. Do not add project-level repositories.

## 3. Repository layout

```
app/src/main/java/com/fruscio/reader/
  FruscioApp.kt            Application class: manual DI wiring (DB, parser, scanner, repository, LibraryConfig)
  data/                      Ebook (domain), EbookEntity, BookDao, TocEntryEntity, TocDao, database/AppDatabase
  library/                   LibraryConfig (prefs), LibraryScanner, LibraryViewModel(+Factory), CoverManager,
                             ReaderConfig, LibraryFilterTab, FlowExtension
  parser/                    BookParser (strategy dispatch), ParserStrategy, EpubParser, TocParser, OpfMetadata
  update/                    Releases (latest GitHub release, launcher check), UpdateJob (6 h JobScheduler job, notification)
  repository/                LibraryRepository (filesystem <-> Room sync, TOC persistence, position updates)
  reader/                    ReaderListSheet (index, bookmarks), NativeReaderActivity (default reader, hosts the engine), ReaderHost (contract with the settings sheet), ReaderStatusBar,
                             ComicReaderActivity (CBZ/CBR, same layout and bookmarks), BookmarkStore/Bookmark, ReaderSettingsBottomSheet
  ui/                        MainActivity (Compose shell, permissions, openBook), AppColors, Navigation,
                             screens/ (HomeScreen, settings/*), components/ (books, common, home, fontsettings),
                             states/LibraryUiState
app/src/main/res/            layout/activity_reader.xml, reader_settings_popup.xml,
                             reader_status_bar.xml; values/ (colors, dimens, strings, themes, attrs); font/literata_regular.ttf
app/src/main/assets/fonts/   bundled fonts (see FONTS.md)
app/src/main/baseline-prof.txt  ART profile rules for our own packages (new packages need a line)
fruscio-comic-engine/       Comic reader library: ComicBook (zip or RAR pages, ComicInfo.xml), PageDecoder, ComicView (page, swipe, pinch zoom), see its README
fruscio-reading-engine/     Native reader library (StaticLayout on a Canvas, no WebView): ReaderView, themes, tap zones, volume keys, font size. the default reader's engine, see its README
maestro/                     Maestro E2E flows and run.ps1 (full suite, or `-Smoke`)
app/src/test/                JVM/Robolectric unit tests (see section 9)
app/src/androidTest/         Instrumented UI tests (not run in CI)
docs/                        local untracked notes only (.gitignore has a docs/*.md rule)
.github/workflows/ci.yml       CI: unit tests and debug build on PRs and pushes to develop/main (also called by release.yml)
.github/workflows/release.yml  Release: needs ci, builds the release APK, signs it and publishes it on tags
```

Do not commit anything from `.gradle/`, `.kotlin/`, `build/`, `.idea/`, `.vscode/`, `local.properties`, `.env`, `.secrets`, `*.keystore`, `*.jks`, `*.log`, or `*.apk`. These are in `.gitignore`. `.env` and `.secrets` hold local CI and act configuration. Never read them into chat, quote them, or commit them.

## 4. Architecture and data flow

### Wiring
- Manual DI only. No Hilt, no Koin.
- `FruscioApp` owns lazy singletons: `AppDatabase`, `LibraryConfig`, `CoverManager`, `BookParser` (strategy map), `LibraryScanner`, and `LibraryRepository`.
- `FruscioApp.libraryConfig` is the app-wide instance. Activities should reuse it rather than building their own. Some older code still creates `LibraryConfig(this)` locally. This is a known inconsistency (see section 11).
- `LibraryViewModel` is created through `LibraryViewModelFactory`.

### Library sync
```
LibraryViewModel.scanBooks()
  -> LibraryRepository.syncLibrary()
     -> removeDuplicateBooks()                    (one row per filePath; keeps row with reading position, then highest progression, then newest id)
     -> LibraryScanner.scanDirectory()           (Kobo-style: only files directly in the root folder, no subfolders)
     -> rows read once, matched by filePath; a file with an unchanged date and tocImported is skipped
     -> BookParser.parseMetadata()                (strategy by EbookFormat; EPUB -> EpubParser, which reads the ZIP once and also returns TOC via TocParser.parseOpened)
     -> BookDao.insertBook()                      (REPLACE on the existing id: keeps id, lastLocationJson, progression)
     -> TocDao.replaceForBook()                   (from metadata.toc; only if tocDao present and tocImported == false or file changed)
     -> cover: old cover file deleted only after the row points at the new one
     -> orphans: rows whose filePath is no longer on disk are deleted (toc rows and cover file too)
```
- `RawMetadata.toc` carries TOC items from the parser. There is no second TOC pass for EPUB.
- Scanner depth and exclusions are intentional. Do not change them unless the user asks.
- `LibraryScanner.extractMetadata` catches parser exceptions and returns null. `EbookFormat.fromExtension` throws on unknown extensions, so any new caller must guard against that.

- "Elimina file" in the book long-press menu (`LibraryRepository.deleteBookFile`, after a confirm dialog) deletes the file, row, TOC, cover and bookmarks. Below Android 11 `MainActivity` asks for `WRITE_EXTERNAL_STORAGE` first.

### Reader
- `MainActivity.openBook()` launches `reader.NativeReaderActivity`, which hosts `fruscio-reading-engine` (`ReaderView`: one chapter of HTML laid out with `StaticLayout` on a Canvas, no WebView) inside `activity_reader.xml` (menu, seek bar, footer, bookmarks, TOC list). It passes `BOOK_TITLE` and `BOOK_AUTHOR` from the library row, so the top bar matches the Library; the values read from the file only fill in what is empty. The bars follow the reading theme: a theme change from the settings sheet calls `recreate()`, the position survives through `STATE_LOCATOR`.
- `EpubBook` reads the spine from the OPF and chapter sizes from the zip directory (progress = size-weighted). Positions are saved as locators in the Readium JSON shape (href + progression + totalProgression) through `LibraryRepository.updateBookPosition` on an app-level scope (a viewModelScope write was cancelled by Back on the Nexus 7). If the engine throws on open it shows a toast and closes.
- Chapter HTML becomes text through `HtmlText` (engine), 3 to 15 times faster than `Html.fromHtml` and with the same text and spans; markup it does not know goes to `Html.fromHtml`. Positions and saved indexes count characters of that text: `HtmlTextTest` compares the two, extend it when you change either.
- Chapter images are decoded when their page is near (`PageImage`, LRU sized on the view); the text keeps only their box.
- The menu views (chapter title, page text, seek bar) are filled only while the menu is open (`updateMenu`, both readers).
- The engine reads a CSS subset (italic/bold/align/indent/hidden by class, tag, id, `body#x .cls`), `#id` anchors (TOC fragments) and internal links/footnotes (Back returns to the link). Opening mid-chapter and the next chapter are fast: the host keeps a `ChapterIndex` per book in `cacheDir/nre_index_*` (safe to delete) and prefetches the next chapter. `force_bold`, `font_choice` and `publisher_styles` apply. Plain paragraphs get a 1.2 em first-line indent (`ParagraphIndent`, one span per run of paragraphs, applied in `ReaderView.build()` on a copy: the cached text is shared with the draw pass and is never changed; skipped for aligned, indented or headline paragraphs). Not in the engine yet: CSS margins/colors, tables, justification of images.
- Page colors are the ones of the app shell (`ReadingTheme` in the engine: light `#F8F8F6`, cream `#F3EAD3`, dark `#161616`), so the page has no band against the bars.
- Both readers ignore the status bar inset (`setDecorFitsSystemWindows(false)`, padding from navigation bar and cutout only, transparent bar colour): a sheet shows the bar for a moment, and a page that shrinks lays the whole chapter out twice.
- Sheets: index, bookmarks and the settings are one bottom sheet (`ReaderSettingsBottomSheet`, `SheetKind`), fed by the activity through `ReaderHost`. The index opens on the current chapter (bold, progress colour); long press on a bookmark asks before removing it (the only `AlertDialog` left; `ReaderListSheet` hides the status bar after `show()`). On the dark theme sheets and bars use the surface colour (`readerPanelColor`). A marked page shows a ribbon in the corner.
- MuPDF and Readium were removed for weight and speed on low-spec devices; both are in git history.

### Comics (CBZ, CBR)
- `ComicParser` (registered for `EbookFormat.CBZ` and `CBR` in `FruscioApp`) takes title, series and writer from `ComicInfo.xml`, else the file name; the cover is the first page. `MainActivity.openBook()` starts `ComicReaderActivity` when `book.format` is `CBZ` or `CBR`.
- `ComicReaderActivity` reuses `activity_reader.xml` (the index button is hidden) and implements `ReaderHost`. Position: same locator JSON as EPUB, `href` = page name in the zip, `totalProgression` = page/(count-1), saved in `onStop` through `updateBookPosition`. Bookmarks are one per page (`BookmarkStore`, href = page name; all books share one preference value and are told apart by the entry's `bookKey`, the file name). The "Lettura" button opens the short comic sheet: `comic_rtl`, `comic_fit_width`, brightness and theme (the colour around the page). Theme and brightness are the same preferences as the text reader's; keep-screen-on, tap and volume settings are only in Settings.
- `ComicBook` picks zip or RAR by the magic bytes, not the extension. RAR (4 and 5, junrar) pages are extracted on first use to `cacheDir/comic_pages`, deleted on close and at app start; a solid archive is extracted in order up to the wanted page, so a jump far ahead is slow. Password protected archives and dictionaries over 64 MB fail to open. junrar is under the UnRar licence.

### Persistence
- Room database `fruscio_library.db`, **version 7** (the 1.0 baseline), with no destructive fallback. No `Migration` objects exist yet.
- Entities: `EbookEntity` (includes `tocImported: Boolean` and `series: String?`, read from `calibre:series` or an EPUB3 `belongs-to-collection`; the Library shows a "Serie" tab only when some book has one; the long-press menu has "Nome prima del cognome", which moves the first word of the author to the end and survives rescans while the file is unchanged; no unique index on `filePath`), `TocEntryEntity` (flattened TOC rows per `bookId`, no FK, so the sync deletes them explicitly).
- DAOs: `BookDao` (`getAllBooksFlow`, `insertBook` returns `Long`, `updateReadingProgress`, `deleteBook`, `getBookByPath`, `updateBook`, `deleteBooks`), `TocDao` (`getForBook`, `insertAll`, `deleteForBook`, `replaceForBook`).
- `exportSchema = true`: KSP writes `app/schemas/<AppDatabase FQN>/<version>.json`. Commit these files and never edit or delete an old one.
- **Changing the schema:** bump the version, prefer `@AutoMigration` (new NOT NULL columns need `@ColumnInfo(defaultValue = ...)`), commit the new JSON. Hand-written SQL runs on old SQLite (minSdk 25): no `RENAME COLUMN` or `DROP COLUMN`, recreate the table. `MigrationTest` fails when a version 7 database no longer opens with its rows. A database newer than the app (older build installed over a newer one) makes the app crash, on purpose: the data stays.

### Updates
- Only without `com.fruscio.launcher` (with it, the launcher updates the app). `UpdateJob` runs every 6 hours with a network, persisted across reboots, and notifies once per release; the tap opens the GitHub releases page. Settings > Informazioni > Cerca aggiornamenti checks by hand. Versions compare on the numeric part only. Android 13+ asks `POST_NOTIFICATIONS` once, after storage is granted. This is the only network access of the app.

### Settings
- `LibraryConfig` persists to SharedPreferences `library_prefs`. It exposes observable Compose state (`mutableFloatStateOf`, `mutableStateOf`).
- Keys (`LibraryConfig.kt`): `root_path`, `background_mode` (default 0), `font_size_scale` (default 0.85), `font_choice`, `force_bold`, `line_spacing` (default 1.5, range 1.0..2.0; presets in Settings, slider in the reader sheet), `side_margin` (default 0.1 = 10% of the width per side, range 0.02..0.18; top and bottom are fixed), `publisher_styles` (default true; false makes the reader ignore the book's CSS, which is faster), `volume_keys`, `invert_touches`, `justify` (Android 8+ only, hidden below), `hyphenation` (locale from the book's dc:language), `brightness` (-1 = system; slider with its value and a "Sistema" chip in the reader sheet; the slider is dimmed while on system), `keep_screen_on`, `lock_cover` (default off; `ui/LockWallpaper.kt` puts the cover of the book being read on the lock screen, `lock_cover_applied` remembers it so that turning it off clears only our wallpaper), `status_clock`/`status_battery`/`status_title`/`status_percent` (reader status items), `tap_center` (size of the menu tap block, default 0.4), `volume_step` (0 page, 1 chapter), `vertical_margin` (top and bottom, fraction of the page height, default 0.02, range 0.01..0.08), `automatic_scan` (default true: scan on every app start once storage permission is granted). Settings > Gestione libreria > Esporta Database copies `fruscio_library.db` to the Downloads folder. The library folder is picked in Settings (`FolderPickerMenu`, sets `root_path` and rescans). Library sort (recent/title/author, saved as `library_sort`) and search (in memory only) live in `LibraryViewModel`. Settings > Informazioni has the About page and the third-party licence list (`AboutMenu.kt`, a static list: update it when a dependency or font is added). The Settings list rows show the values in force for Appearance (font, size) and Library (folder). Settings > Gestione libreria > Reset Libreria (test aid, debug builds only via `BuildConfig.DEBUG`, asks confirmation) deletes every book row, TOC and cover; the epubs stay and the next scan imports them again.
- The "Scarica libri" row of the Settings list opens `com.fruscio.downloader` and shows only when it is installed (`<queries>` in the manifest).
- The last two rows of the Settings list (device settings, launcher settings) show only when `com.fruscio.launcher` is installed (`<queries>` in the manifest). The launcher action in `SettingsScreen.kt` is a placeholder.
- `ReaderConfig.kt` exists in `library/`. Check it before adding reader-only settings so you do not duplicate keys.
- Every new numeric setting uses `mutableFloatStateOf` so Compose observes it.

## 5. Theming

Three background modes, stored as a Float under `background_mode` in `library_prefs`:

| Value | Name | Hex |
|---|---|---|
| 0 | Default | `#F8F8F6` |
| 1 | Cream | `#F3EAD3` |
| 2 | Dark | `#161616` |

The same page, text, divider and progress colors are written in three places: `ui/AppColors.kt`, `ReadingTheme` (engine) and `res/values/colors.xml` (reader views). Change them together. `accent` is the ochre used only for reading progress (bar, bookmark ribbon) and for the current chapter in the index.

- `ui/AppColors.kt`: `AppColors` (semantic tokens, including `selectedRowBackground`), `LocalAppColors`, `bgColorFor()`, `contentColorFor()`, `appColorsFor()`.
- `MainActivity` provides `LocalAppColors`, reads the saved mode at startup and sets the system status bar color and icon contrast from it.
- `NativeReaderActivity` calls `setTheme()` with one of `Theme_Fruscio`, `_Cream`, `_Dark`, and this must happen before `setContentView()`.
- The reader's delete confirm (`android.app.AlertDialog`) gets its colors from `android:alertDialogTheme` in each reader theme (`ReaderDialog.Light`/`.Dark` in `themes.xml`, buttons not all-caps). Pass no custom colors and use app strings (no `android.R.string.cancel`) so they translate with the rest.
- Do not hard-code per-theme overlay colors. Use `LocalAppColors.current.selectedRowBackground` and similar tokens.

## 6. Typography and fonts

- Expected resource name: `literata_regular`. The font file is `app/src/main/res/font/literata_regular.ttf`; `assets/fonts/` holds only the fonts read from there.
- Place fonts under `res/font/`. Never use `res/fonts/`, because the resource merger fails with "file name must end with .xml".
- `MainActivity` and the reader resolve `literata_regular` at runtime and fall back to system fonts if missing. If you rename it, update both.
- Font choices (`font_choice`: 0 system serif, 1 Literata, 2 Lora, 3 Source Serif 4, 4 Atkinson Hyperlegible) are resolved by `library/FontCatalog`, used by the reader and the app shell. Extra fonts are loaded from `assets/fonts/` and are variable or regular files without a bold: bold is synthesized. All bundled fonts are OFL; licence files are in `assets/fonts/licenses/` and the list is in `FONTS.md`. Add a font only with an OFL (or similar permissive) licence, and add its licence file and a `FONTS.md` row.

## 7. UI conventions

- Look: clean and calm, no shadows or animation, no all-caps headers, no 1dp boxes around controls. Titles use Literata (`ui/TitleFont.kt`), the rest follows `font_choice`. Covers go through `components/common/BookCover` (radius `radius_cover`), progress through `ProgressLine`.
- Home: the book read last sits on a field coloured from its cover (`ui/CoverColor.kt`: main hue, darkened until white text has 7:1; petrol for grey, black or missing covers; cached per cover path, computed off the main thread).
- Library: the Libri tab is a grid, Autori and Serie are lists; the status filter is a menu; book actions open in a bottom sheet. Navigation is text tabs with an underline. All activities are locked to portrait.
- Settings: Aspetto, Barra di stato and Navigazione start with a preview (`SettingsPreviews.kt`; `TapZonePreview` must match `PageLogic.tapZone`).
- App shell (home, library, settings) is Compose-only.
- The reader screen is XML (`activity_reader.xml`) plus a `ComposeView` for settings overlays (`TextSettingsOverlay`, `ReaderSettingsBottomSheet`).
- Settings single-choice rows: use `ui/components/common/SingleChoiceOptionRow.kt`. Do not add trailing checkmarks or radio buttons without product sign-off.
- `ChoiceRow` in `SettingsScreen.kt` shows exclusive choices as chips and preselects the preset nearest to the saved value. Keep this behavior: custom slider values must map to the closest preset.
- Use dimension tokens from `res/values/dimens.xml` (for example `row_min_height = 56dp`) through `dimensionResource()`, not hard-coded dp, where practical.
- Localization: English in `res/values/strings.xml` (fallback), plus `values-it`, `-es`, `-fr`, `-de`, `-pt` (Brazilian, also the pt-PT fallback). Every new string goes in all of them; names that must not be translated get `translatable="false"`. No literals in Kotlin or layouts. The language setting (Settings > Lingua, its own row in the main list; System plus one `SingleChoiceOptionRow` per language) uses `AppCompatDelegate.setApplicationLocales`; AppCompat stores it (not `LibraryConfig`), and it applies to Activity contexts only, so do not take UI strings from the application context. A new language also goes in `res/xml/locales_config.xml` and `LanguageOption`.
- A book without an author has `author = null`; the UI shows `unknown_author`. `LibraryRepository.allBooks` also maps the old stored placeholder `Autore Sconosciuto` to null.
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
- Release builds are unsigned locally. CI signs them. R8 and resource shrinking are on: a resource looked up by name needs an entry in `app/src/main/res/raw/keep.xml`. A new language also goes in `localeFilters` (`app/build.gradle`).
- `app/proguard-rules.pro` keeps `reader.**`. After changing a dependency, try the shrunk build (`perf`) on the emulator.
- After `adb install` the app runs in `interpret-only` (JIT, no AOT) on Android 7. Timings taken then are about 2x slower for the reader open. Before measuring performance run `adb shell cmd package compile -m speed -f com.fruscio.reader`.
- The `perf` build type is `release` signed with the debug key (not debuggable), for tests of the shrunk app and timings: `.\gradlew.bat :app:assemblePerf`.
- `gradle.properties` sets `ksp.useKSP2=true`: with KSP1 the build fails with `AbstractMethodError` (`typeParametersSerializers`) as soon as Room reads an existing schema JSON.
- `gradle.properties` sets `org.gradle.caching=true` and `parallel=true`. Use `--no-build-cache` if you suspect a stale cached result.

## 9. Tests

- Unit tests live in `app/src/test/java/com/fruscio/reader/`:
  - `data/`: `BookDaoTest`, `MigrationTest`, `EbookFormatTest`, `EbookTest`, `TocDaoTest`
  - `ui/`: `CoverColorTest` (cover field colour), `LockWallpaperTest`
  - `update/`: `ReleasesTest` (version comparison)
  - `library/`: `CoverManagerTest`, `LibraryScannerTest`, `LibraryViewModelTest`
  - `parser/`: `BookParserTest`, `RawMetadataTest`, `TocParserTest`
  - `repository/`: `LibraryRepositoryTest`, `LibraryRepositorySyncTest`
  - `android/util/Log.kt`: test shim for `android.util.Log`
- `fruscio-comic-engine/src/test`: `ComicBookTest` (natural order, page filter, `ComicInfo.xml`, empty archive).
- `app/src/test/.../ui/BookTitleTest`: titles and authors as shown (author prefix dropped, name order).
- `fruscio-reading-engine/src/test`: `PageLogicTest`, `BookMathTest`, `HtmlCleanTest`, `CssTest`, `ChapterIndexTest` (JVM) and `EpubBookTest`, `ParagraphIndentTest`, `HtmlTextTest`, `ReaderViewTest` (Robolectric, the EPUB for the first is built in a temp zip): 77 tests. Run with `.\gradlew.bat :fruscio-reading-engine:testDebugUnitTest`.
- Test stack: JUnit 4, Mockito 4.11 (inline), mockito-kotlin, kotlinx-coroutines-test, Robolectric 4.10.3, Room testing helpers.
- Mockito on Java 21 needs `-Dnet.bytebuddy.experimental=true`. It is already set in `app/build.gradle`.
- Maestro E2E suite in `maestro/` (flows `00_*.yaml`..`22_*.yaml` plus `99_empty_and_permission` (it clears app data, keep it last), shared steps in `maestro/lib/`, test books in `maestro/fixtures/`, pushed by `run.ps1` only for the flows tagged `fixtures`). Run `.\maestro\run.ps1` (`-Build` to assemble first, `-Flow '03_*'` for one flow, `-Smoke` for the flows tagged `tags: [smoke]`: 00, 01, 02, 03, 06, 07, about 3 minutes) on an emulator only: it refuses non-emulator serials, installs the debug APK, wipes app data, sets `root_path=/sdcard/Books` and grants storage, then runs every flow (about 5 min; the smoke subset about 3). Needs the 5 test epubs in `/sdcard/Books` (or `-BooksDir`). Maestro lives in `C:\Users\backs\maestro` (on PATH). The reader text is a Canvas, so flows assert the footer (`immersive_footer_text`), the seek bar and other view ids, not the page text. The app does not scan on start: `00_sync` presses Sync. Run the smoke subset after each implementation and the full suite before a release; add a flow for each new feature (tag it `smoke` only if it is a main path).
- Instrumented tests: `LibraryInstrumentedTest`, `LibraryScreenTest`, `SettingsScreenTest`. They are not run in CI.
- `jacocoTestReport` task exists for debug unit-test coverage.
- Current status (last run on this tree): `:app:testDebugUnitTest` 46 tests and `:fruscio-reading-engine:testDebugUnitTest` 77 tests pass. Maestro full suite: 22 of 22 flows passed before the restyling of 2026-12-22 (not re-run since).
- Known gap: no EPUB-fixture end-to-end test of `syncLibrary()` through the real parser. Check whether `LibraryRepositorySyncTest` covers it before adding one.

## 10. CI

- `.github/workflows/ci.yml` (`test` job): JDK 17, `:app:testDebugUnitTest`, `:fruscio-reading-engine:testDebugUnitTest` and `assembleDebug` on PRs and pushes to `develop` and `main`; it is also `workflow_call`, with `concurrency` that cancels the older run. Failing runs upload the test reports. To make it block merges, require the `test` check in the branch rules on GitHub (not set by the file).
- `.github/workflows/release.yml`: only on tags `v*.*.*` and manual dispatch. Job `ci` calls `ci.yml`; `build` needs it (JDK 17, `./gradlew assembleRelease`, uploads the unsigned APK); `sign-and-release` runs only on `refs/tags/v*`, signs with the repository secrets and creates a GitHub Release. The step that installs the Android SDK runs only under `act`.
- Maestro is not in CI (it needs an emulator): run the smoke subset locally.
- Workflow comments are in Italian. Keep them as they are unless asked.

## 11. Known issues and technical debt

1. **Migrations.** Schema 7 is the baseline and nothing is wiped any more: every version bump needs a migration (section 4).
2. **Duplicate `LibraryConfig` fallback.** `ReaderSettingsBottomSheet` falls back to `LibraryConfig(ctx)` when the host is not a `ReaderHost`; with `NativeReaderActivity` it uses the app-wide instance.
3. **Format support is EPUB, CBZ and CBR.** PDF is in `EbookFormat` but has no `ParserStrategy`. The scanner filters on `supportedFormats`, so they are skipped. Maestro covers CBZ (`20_comic`) and CBR (`21_cbr`, not run yet).
4. **Storage permissions.** `MANAGE_EXTERNAL_STORAGE` plus legacy `READ/WRITE_EXTERNAL_STORAGE` with `maxSdkVersion`. This needs a clear permission UX.
5. **Tests and language.** Maestro and `androidTest` assert Italian text; `maestro/run.ps1` sets the app language to `it` on Android < 13.
6. **Version.** `release.yml` sets them from the tag: `versionName` is the tag without the `v`, `versionCode` is the number of `v*` tags (so never delete a released tag). The values in `app/build.gradle` are only for local builds.
7. **Licensing.** The project is Apache-2.0: `LICENSE`, `README.md` and the `FruscioApp.kt` header agree. The only source header is in `FruscioApp.kt`. Do not change license text without asking.
8. **Build artifacts in repo root.** `build.log` and `mupdf-font-debug.log` are untracked logs and are gitignored. Do not treat them as sources.
9. **Still open from the inefficiency review**: reader saves that go through a full `LibraryViewModel` instead of the repository directly. Verify it against the code before changing it.
10. **`ReaderView.onDraw` crash seen once** (`ArrayIndexOutOfBoundsException length=0; index=1`); the `ParagraphIndent` copy-on-write is the suspected fix, not reproduced since. If it recurs, take the full `adb logcat -b crash`.

## 12. Working rules for agents

- Before editing, grep every caller of the function you change. Fix the root cause once in shared code.
- Preserve log tags and diagnostic messages in sync, parser, and reader code (`LibraryRepository`, `BookParser`, `NativeReaderActivity`). They are intentional.
- In `NativeReaderActivity.onCreate`, call `setTheme()` before `setContentView()`.
- When you add a reading preference, add it to `LibraryConfig`, to the settings (`SettingKey`, `SettingsItem`) and to the engine settings that `NativeReaderActivity` builds.
- Reader sheets take their colors from the reading theme; a new list goes in `ReaderListSheet`, not in an `AlertDialog`. A dialog that must stay a dialog hides the status bar after `show()`.
- The scanner is root-only (Kobo-style, no subfolders). Changed on the user's request. Do not add recursion unless the user asks.
- When you change entities, bump the version and add the migration in the same change (section 4). Never add a destructive fallback.
- When you add a format, wire the `ParserStrategy` in `FruscioApp` first. Do not assume PDF works.
- Do not run `git push`, merge PRs, or change remotes without explicit instructions.
- Do not run the Maestro suite, and never touch the physical Nexus 7 (serial `015d3248d9340207`), unless the user says so: it holds the book being read. Maestro and `adb` tests run on the emulator only.
- Keep this file accurate. When you change structure, reader wiring, DB version, or build commands, update the relevant section.

## 13. Documentation map

| File | Purpose | Status |
|---|---|---|
| `README.md` | Product overview and build commands | Current (2026-12-19) |
| `AGENTS.md` | Pointer to this file | Current |
| `PRODUCT.md` | Product context and principles | Current |
| `FONTS.md` | Bundled fonts and licences | Current |
| `fruscio-reading-engine/README.md` | Engine notes and measurements | Current, except the historical Readium comparison |
| `docs/*.md` | Local notes, not tracked (`.gitignore` has `docs/*.md`) | Not reviewed, may be stale (`READIUM_OPTIMIZATION.md` is obsolete) |

When the docs contradict the code, the code wins. Fix the doc or flag it.

## 14. Environment notes

- Shell on the dev machine is Windows 11 with PowerShell and Git Bash. Use `gradlew.bat` in PowerShell.
- Android Studio project files (`.idea/`) are local. Do not commit them.
- Local tooling config (`.actrc`, `.secrets`, `.env`) is for running CI locally with `act`. It is gitignored and must not be shared.
