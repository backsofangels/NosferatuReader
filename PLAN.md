# PLAN.md: inefficiencies and fixes

> Status 2026-12-19: F1, F2, F4 and F7 are done (commit `250c4a6`). F3 (cover decode) and F9 (recomposition work) are still open. F8 is partly done: `MainActivity` uses the app-wide `LibraryConfig`, but `ReaderActivity` and `ReaderSettingsBottomSheet` still build their own. Since this plan was written the scanner became root-only (no `maxDepth(2)`), MuPDF and `lib/` were removed, and `ReaderActivity` (Readium) is the only reader. Where the text below mentions depth 2, `lib/`, the dormant `ReaderActivity` or `NosferatuDocumentActivity`, it is out of date.

## 1. Objective

Remove the inefficiencies found in the library sync path, the EPUB parsing path, and the library UI, starting with a data bug that duplicates book rows. Keep the reading path, scan depth (`maxDepth(2)`), dot-folder and `Android` exclusions, and all diagnostic log tags unchanged. Do not change the database schema unless a real `Migration` is written (see Guardrails).

Findings come from reading the code. Nothing was measured on a device, and no test was run to reproduce the duplicate-row bug. Task 1 is that reproduction.

---

## 2. Scope

### In scope
- `LibraryRepository.syncLibrary()`: duplicate rows, redundant queries, orphan cleanup.
- `CoverManager`: cover file leaks and full-resolution decoding.
- `EpubParser` / `TocParser`: double ZIP open and OPF parse per book.
- `LibraryViewModel` / `MainActivity`: sync triggers and duplicate `LibraryConfig`.
- `BooksScreenLibraryList`, `HomeScreen`: per-recomposition work.
- Unused DAO methods and helpers.

### Out of scope
- Vendored MuPDF code in `lib/` (own license, do not edit).
- `ReaderActivity` (dormant) and its Readium and CSS code.
- Scanner depth and exclusions.
- New features, new formats (PDF and CBZ discovery).
- Log messages and tags (CLAUDE.md says preserve them).
- Search or indexing.

---

## 3. Product intent

- The library shows each book once. Reading progress belongs to the book, not to a row that a re-sync can orphan.
- Re-syncing an unchanged library is cheap and does not change what the user sees.
- Covers look the same before and after a re-sync.

---

## 4. Codebase context

- `LibraryRepository.syncLibrary()` walks files from `LibraryScanner`, reads each with `BookParser`/`EpubParser`, writes `EbookEntity` via `BookDao.insertBook` (`OnConflictStrategy.REPLACE`), then parses the TOC with `TocParser` and stores it through `TocDao.replaceForBook`.
- `EbookEntity.id` is `autoGenerate = true`. There is no `@Index` or unique constraint on `filePath`. So `REPLACE` never conflicts, and every re-insert adds a new row.
- `Ebook.toEntity()` sets `lastLocationJson = null`, `progression = 0.0`, `tocImported = false`. The new row therefore starts with no reading position.
- `TocEntryEntity` has an index on `bookId` and no foreign key. Deleting a book does not delete its TOC rows.
- `CoverManager.saveCover` writes a new UUID-named JPEG on every call. `deleteCover` exists but has no callers.
- `MainActivity` triggers `viewModel.scanBooks()` from `LaunchedEffect(Unit)`, from the runtime permission callback, and from the all-files-access callback.

---

## 5. Constraints

- No DB schema change without a real `Migration`. `AppDatabase` uses `fallbackToDestructiveMigration(true)`, so a version bump wipes the library and reading positions.
- Keep the `scanBooks()` concurrency guard (`_isScanning`).
- Keep `TocDao.replaceForBook` transactional.
- Min SDK 25. `BitmapFactory` options and `Bitmap.recycle()` are available.

---

## 6. Guardrails

- Do not change scan depth, dot-folder or `Android` exclusions.
- Do not remove or rename log tags or diagnostic messages.
- Do not edit `lib/`.
- Do not change the DB version in this plan.
- Do not delete user data. Duplicate cleanup must keep the row that holds reading progress (Task 2).

---

## 7. Findings

Ranked by impact. "Verified" means read in the code; "Needs test" means the claim should be reproduced before it is fixed.

### F1. Duplicate book rows on re-sync (bug, high). Needs test.
- Current: `insertBook` uses `REPLACE` with `id = 0`, so every re-import of a changed file inserts a new row. The old row remains with its reading position. `getBookByPath` (`SELECT * ... WHERE filePath = :path`) returns an arbitrary match.
- Impact: duplicate books in the library and "Reading now". The new row resets progress to 0. `tocImported` checks read the wrong row.
- Files: `data/BookDao.kt`, `repository/LibraryRepository.kt`, `data/Ebook.kt`.

### F2. Cover files leak and are re-created every parse (high).
- Current: `saveCover` writes a new UUID file each time. The old `coverPath` is never deleted. `deleteCover` has no callers.
- Impact: unbounded growth in `filesDir/covers`, plus wasted decode and encode work.
- Files: `library/CoverManager.kt`, `repository/LibraryRepository.kt`.

### F3. Covers are decoded at full resolution (high, memory).
- Current: `BitmapFactory.decodeByteArray` with no options, then `scale`. The full bitmap is never recycled.
- Impact: a 2000×3000 cover is about 24 MB of ARGB per book during sync, and this runs on a low-memory tablet.
- Files: `library/CoverManager.kt`.

### F4. Each EPUB is opened and its OPF parsed twice (medium).
- Current: `EpubParser.parse` and `TocParser.parse` each open the ZIP, read `container.xml`, and parse the OPF.
- Impact: roughly double I/O and XML work for every changed book.
- Files: `parser/EpubParser.kt`, `parser/TocParser.kt`, `repository/LibraryRepository.kt`.

### F5. Redundant DB reads per file (medium).
- Current: `getBookByPath` is called twice, `isTocImported` once more, and `getBookByPath` again after insert. `insertBook` returns `Unit`, so the new id must be re-read.
- Impact: 3–4 extra queries per file.
- Files: `repository/LibraryRepository.kt`, `data/BookDao.kt`.

### F6. Full sync on every app launch and on every permission callback (medium). Product decision.
- Current: `LaunchedEffect(Unit)` calls `checkAndRequestPermissions()`, which calls `onPermissionResult`, which calls `scanBooks()`. The all-files-access callback can trigger a second scan. Rotation re-runs the effect.
- Impact: a full directory walk and one query round per file each time.
- Files: `ui/MainActivity.kt`, `library/LibraryViewModel.kt`.

### F7. Orphan cleanup leaves TOC rows and covers behind (medium).
- Current: `deleteByPaths` removes `books` rows only. `toc_entries` rows stay (no FK cascade), and cover files stay.
- Impact: stale rows and files. Covered by F2 once cover deletion exists.
- Files: `repository/LibraryRepository.kt`, `data/TocDao.kt`, `data/BookDao.kt`.

### F8. Duplicate `LibraryConfig` in `MainActivity` (low).
- Current: `remember { LibraryConfig(this@MainActivity) }` creates a second instance. CLAUDE.md lists this as known debt.
- Impact: preferences written by one instance may not reach the other.
- Files: `ui/MainActivity.kt`, `NosferatuApp.kt`.

### F9. Per-recomposition work in list and home (low).
- Current: `BooksScreenLibraryList` calls `groupBy` on every recomposition in the Authors tab. `HomeScreen` filters and sorts `uiState.books` on every recomposition.
- Impact: small for typical library sizes; grows with library size.
- Files: `ui/components/books/BooksScreenLibraryList.kt`, `ui/screens/HomeScreen.kt`.

### F10. Unknown-author key mismatch (low, correctness).
- Current: `LibraryViewModel` sorts Authors by `"Sconosciuto"`. `BooksScreenLibraryList` groups by `"Autore Sconosciuto"`. Also `Ebook.toEntity` stores the parser's `"Autore Sconosciuto"` string.
- Impact: unknown-author books sort inconsistently.
- Files: `library/LibraryViewModel.kt`, `ui/components/books/BooksScreenLibraryList.kt`.

### F11. Unused code (low).
- Unused DAO methods: `BookDao.getBookById`, `isBookImported`, `deleteBook`, `upsertBook`, `updateCoverPath`. `TocDao.insertAll` is used only by `replaceForBook`.
- `CoverManager.deleteCover` (used after F2).
- `EpubCacheManager` is used only by the dormant `ReaderActivity`. Keep it until that path is retired.

### Not confirmed (check later)
- `saveBookPosition` on each page change in `NosferatuDocumentActivity` may write the DB often. Check the call frequency on a device before changing it.
- Log calls with string templates in parser loops. Keep them (Guardrails).

---

## 8. Target behavior

- A changed book keeps one row. Its `id`, `lastLocationJson` and `progression` survive a re-sync.
- Existing duplicate rows are merged once: keep the row with a non-null `lastLocationJson` (or the highest `progression`), delete the others with their TOC rows.
- An unchanged book does no cover, ZIP or TOC work.
- A changed book replaces its cover file: the old `coverPath` is deleted after the new one is written.
- Covers are decoded with `inSampleSize` so the decoded bitmap is at most about 2× the target size.
- Removing a file from disk removes its `books` row, `toc_entries` rows and cover file.
- Authors grouping and sorting use one unknown-author key.

---

## 9. Implementation strategy

- Fix identity in code, not in the schema. In `syncLibrary`, if `existingBook != null`, update that row by `id` (`copy(...)`) and keep its reading fields. Do not call `insertBook` for an existing path. This avoids a migration.
- Add `insertBook` returning the row id only if the insert path is still needed. Prefer no change to the DAO for F5 if the update path covers it.
- Cover: decode bounds first (`inJustDecodeBounds`), then decode with `inSampleSize`. Recycle the source bitmap after scaling.
- Keep one ZIP/OPF pass if F4 is done, shared between `EpubParser` and `TocParser`. If that is too large for one change, do F4 last.
- F6: decide the trigger policy first (see Open questions). Do not change scan behavior silently.

---

## 10. Files to inspect first

- `app/src/main/java/com/nosferatu/launcher/repository/LibraryRepository.kt`
- `app/src/main/java/com/nosferatu/launcher/data/BookDao.kt`
- `app/src/main/java/com/nosferatu/launcher/data/Ebook.kt`
- `app/src/main/java/com/nosferatu/launcher/library/CoverManager.kt`
- `app/src/main/java/com/nosferatu/launcher/parser/EpubParser.kt`
- `app/src/main/java/com/nosferatu/launcher/parser/TocParser.kt`
- `app/src/main/java/com/nosferatu/launcher/library/LibraryViewModel.kt`
- `app/src/test/java/com/nosferatu/launcher/data/BookDaoTest.kt`
- `app/src/test/java/com/nosferatu/launcher/repository/LibraryRepositoryTest.kt`

---

## 11. Proposed file changes

### Modify
- `repository/LibraryRepository.kt` (F1, F2, F5, F7)
- `data/BookDao.kt` (F5, F11)
- `library/CoverManager.kt` (F2, F3)
- `parser/EpubParser.kt`, `parser/TocParser.kt` (F4, optional)
- `library/LibraryViewModel.kt` (F6, F10)
- `ui/MainActivity.kt` (F6, F8)
- `ui/components/books/BooksScreenLibraryList.kt` (F9, F10)
- `ui/screens/HomeScreen.kt` (F9)

### Create
- None. Tests go in existing test files.

### Do not touch unless necessary
- `data/database/AppDatabase.kt` (no version bump)
- `lib/**`
- `reader/**`

---

## 12. Data model / state model

No schema change.

- `EbookEntity`: identity stays `id`, with `filePath` as the natural key checked in code. Reading fields (`lastLocationJson`, `progression`) belong to the row and must survive a re-sync.
- Cover file: `coverPath` points to a file under `filesDir/covers`. Replacing a cover deletes the old file.

---

## 13. UI model

- `BooksScreenLibraryList`: `groupBy` wrapped in `remember(state.books)`. Unknown-author key moved to one constant.
- `HomeScreen`: `readingNowItems` wrapped in `remember(uiState.books)`.
- `MainActivity`: uses `(application as NosferatuApp).libraryConfig`.

No visual change.

---

## 14. Task breakdown

### Task 1: reproduce F1
**Goal** Confirm a re-import of a changed file produces two rows.

**Files**
- `app/src/test/java/com/nosferatu/launcher/data/BookDaoTest.kt`
- `app/src/test/java/com/nosferatu/launcher/repository/LibraryRepositoryTest.kt`

**Work**
- Add a test: insert a book, mark reading progress, then run the sync path with the same `filePath` and a new `lastModified`. Count rows with that path.

**Done when**
- The test fails on current code with 2 rows (or passes, which means F1 is wrong and the plan changes).

### Task 2: fix F1 and F5
**Status** F1 done (repo fix, merge, tests). F5 partly done: `isTocImported` dropped; post-insert re-read kept.
**Goal** One row per path. Reading progress kept.

**Files**
- `repository/LibraryRepository.kt`
- `data/BookDao.kt` (only if a new query is needed)

**Work**
- In `syncLibrary`, when `existingBook != null`, update that row by `id` with new metadata, `lastModified`, `coverPath` and `tocImported = false` if the file changed. Keep `lastLocationJson` and `progression`.
- Remove the second `getBookByPath` after insert. Use the known `id`.
- Replace `isTocImported` with `existingBook.tocImported`.
- One-time merge of existing duplicates: group by `filePath`, keep the row with a non-null `lastLocationJson` (else the highest `id`), copy progress onto it, delete the rest and their TOC rows.

**Done when**
- Task 1 test passes. Re-sync of unchanged and changed files produces one row each.
- Reading progress survives a sync.
- Merge removes duplicates and keeps the progress row.

### Task 3: fix F2 and F3
**Goal** No cover leaks. Smaller decode.

**Files**
- `library/CoverManager.kt`
- `repository/LibraryRepository.kt`

**Work**
- Decode with `inJustDecodeBounds`, compute `inSampleSize` for a 600 px target, decode, then scale to 600 and recycle the intermediates.
- Before saving a new cover for a changed book, call `coverManager.deleteCover(existingBook.coverPath)`.

**Done when**
- Re-syncing a changed book leaves one cover file for it.
- A test or assert covers the sample-size math.

### Task 4: fix F7
**Goal** Orphans leave nothing behind.

**Files**
- `repository/LibraryRepository.kt`
- `data/TocDao.kt`, `data/BookDao.kt`

**Work**
- For each orphan path, get its id and cover path, delete `toc_entries` for that id, delete the cover, then delete the `books` row.

**Done when**
- After deleting a file and syncing, no `toc_entries` or cover file for it remains.

### Task 5: fix F6 (after the product decision)
**Goal** Sync runs at the agreed times only.

**Files**
- `ui/MainActivity.kt`, `library/LibraryViewModel.kt`

**Work**
- Apply the chosen trigger policy. Remove the duplicate trigger on first grant.

**Done when**
- One scan per permission grant. Rotation does not start a scan.

### Task 6: fix F8, F9, F10
**Goal** UI and config cleanup.

**Files**
- `ui/MainActivity.kt`, `ui/components/books/BooksScreenLibraryList.kt`, `ui/screens/HomeScreen.kt`, `library/LibraryViewModel.kt`

**Work**
- Use the app `libraryConfig`. Wrap `groupBy` and the reading-now filter in `remember`. Use one unknown-author constant.

**Done when**
- No behavior change visible. Authors tab sorts unknown authors with the other unknowns.

### Task 7: F4 (optional, last)
**Goal** One ZIP and OPF parse per EPUB.

**Files**
- `parser/EpubParser.kt`, `parser/TocParser.kt`, `repository/LibraryRepository.kt`

**Work**
- Pass the parsed OPF and open ZIP from one place to both parsers.

**Done when**
- One `ZipFile` open per changed EPUB in a sync, verified by a log count or a test.

### Task 8: F11
**Goal** Remove dead code after the above lands.

**Work**
- Delete unused `BookDao` methods (`getBookById`, `isBookImported`, `deleteBook`, `upsertBook`, `updateCoverPath`) if no test uses them. Keep `EpubCacheManager`.

**Done when**
- `assembleDebug` and `testDebugUnitTest` pass.

---

## 15. Suggested implementation order

1. Task 1 (reproduce F1). Stop if it does not reproduce.
2. Task 2 (F1, F5), including the duplicate merge.
3. Task 3 (F2, F3).
4. Task 4 (F7).
5. Task 6 (F8, F9, F10).
6. Task 5 (F6), after the open question is answered.
7. Task 7 (F4), optional.
8. Task 8 (F11).

---

## 16. Edge cases

- Book file missing on disk: orphan path, handled by Task 4.
- Book changed, cover now missing: new `coverPath` is null, old cover file deleted.
- Two rows with the same path already in the user's DB: merge in Task 2 keeps the progress row.
- Duplicate merge interrupted: each delete is per row, so a rerun is idempotent.
- Malformed EPUB: `EpubParser` falls back to file name (existing behavior, keep).
- Permission denied mid-sync: existing `scanBooks` error path, keep.

---

## 17. Performance requirements

- Unchanged book: no ZIP open, no cover decode, no TOC parse.
- Cover decode bounded by `inSampleSize`.
- No DB query per file beyond the one row lookup and the write.
- Recomposition does not recompute `groupBy` or the reading-now list when the books list is unchanged.

---

## 18. Accessibility requirements

No change. Keep existing content descriptions and touch targets.

---

## 19. Testing plan

### Build checks
- `./gradlew.bat assembleDebug`
- `./gradlew.bat testDebugUnitTest --console=plain`

### Manual checks (device or emulator)
- Sync twice with no file change: one row per book, covers unchanged.
- Change an EPUB's mtime, sync: one row, progress kept, cover file count unchanged.
- Delete a book file, sync: row, TOC rows and cover gone.
- Authors tab: unknown-author books grouped and sorted with the others.

### Regression checks
- Reading resume still works.
- Theme switching still works.
- Scan still ignores dot-folders and `Android`, and still stops at depth 2.

---

## 20. Acceptance criteria

- Task 1 test reproduces F1 before the fix and passes after it.
- Re-sync never creates a second row for a path.
- Reading progress survives a re-sync.
- After a re-sync of a changed book, its cover directory entry count is unchanged.
- Orphan cleanup leaves no `toc_entries` rows.
- `assembleDebug` and `testDebugUnitTest` pass.
- No DB version change. No schema change.

---

## 21. Definition of Done

- Code compiles. Unit tests pass.
- Each finding has a fix or a documented decision.
- Log tags and messages unchanged.
- No dead code introduced.
- Tradeoffs and limits noted in the PR description.

---

## 22. Deliverables expected from the coding agent

- Summary of files changed, per task.
- Commands run and their results.
- Result of the Task 1 reproduction, before and after.
- Known limitations (for example, existing duplicates merged by heuristic).
- Follow-up items: F4 if deferred, `saveBookPosition` frequency, CLAUDE.md known-issue updates.

---

## 23. Open questions

Stop and ask before doing these:

1. **F6 trigger policy.** Should a sync run on every app launch, only on the "Sincronizza" button, or only when the "Scansione Automatica" setting is on? Current behavior runs on every launch.
2. **Duplicate merge rule (F1).** Keep the row with reading progress, or the newest `id`, when both have progress? Proposed: keep the one with a non-null `lastLocationJson`, else the highest `id`.
3. **Schema.** Do you want a unique index on `filePath` in a real migration (v6), or code-only fix? Proposed: code-only, as above, because a version bump with the current destructive fallback wipes the library.
