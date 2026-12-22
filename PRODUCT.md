# Product

<!-- impeccable:product-schema 1 -->

## Platform

android

## Users

Readers using a tablet running Fruscio OS (or any AOSP-based device, minSdk 25). Their job: read ebooks from a local folder tree, long sessions, with no distractions between them and the text.

## Product Purpose

Fruscio is a native e-reader. It scans local storage for ebooks, extracts metadata and covers into a library, opens a book in a distraction-free reader, and remembers the reading position. Success: a reader opens the app, finds the book, and reads without friction or visual noise.

## Positioning

A calm, firm, high-contrast minimal reader. Chosen by the user as the differentiator: a stripped-down reading surface built for legibility, with no store, no accounts, no cloud sync. Books stay as files on the device.

## Operating Context

- Device: tablets on Fruscio OS or any AOSP-based system.
- Books live in a user-chosen local folder. The scanner reads only the files directly in that folder, no subfolders (Kobo style).
- Reading happens full-screen with on-demand typographic controls and minimal progress indicators.
- Reader engine: `fruscio-reading-engine`, for EPUB: native text layout on a Canvas, no WebView.

## Capabilities and Constraints

- Formats the user requires future work to preserve as first-class: EPUB, PDF, CBZ.
- Current state: EPUB (native text reader) and CBZ (comic reader, `fruscio-comic-engine`) work end to end: parser, scanner discovery, reader, reading position. PDF is in the data model but has no `ParserStrategy`; CBR is not done. The former MuPDF and Readium readers were removed.
- Reading preferences persisted: font size, font choice, bold, background mode, volume keys, invert touches. Line height and margins are not persisted.
- Three background modes: Default (#F8F8F6), Cream (#F3EAD3), Dark (#161616).
- Undecided: how PDF should appear in the library (same grid as EPUB and CBZ, or separate).

## Brand Commitments

- Name: Fruscio (repo `fruscio`, package `com.fruscio.reader`).
- Stated visual character by the user: calm, firm, high-contrast minimal. Recorded as positioning, not as a visual spec.

## Evidence on Hand

- README.md and CLAUDE.md describe the product. No user research, testimonials, or metrics exist in the repository. Future work must not invent any.

## Product Principles

- Remove every distraction between the reader and the text.
- Keep books as local files. No account, no cloud dependency.
- Legibility on a high-contrast tablet comes before decoration.
- Ship the reading path first: scanning, opening, and position memory must keep working.

## Accessibility & Inclusion

Not yet established. Open decision: required standard (for example, text scaling and contrast targets). Record here once the user decides.
