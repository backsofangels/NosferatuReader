# Product

<!-- impeccable:product-schema 1 -->

## Platform

android

## Users

Readers using a tablet running Nosferatu OS (or any AOSP-based device, minSdk 25). Their job: read ebooks from a local folder tree, long sessions, with no distractions between them and the text.

## Product Purpose

NosferatuReader is a native e-reader. It scans local storage for ebooks, extracts metadata and covers into a library, opens a book in a distraction-free reader, and remembers the reading position. Success: a reader opens the app, finds the book, and reads without friction or visual noise.

## Positioning

A calm, firm, high-contrast minimal reader. Chosen by the user as the differentiator: a stripped-down reading surface built for legibility, with no store, no accounts, no cloud sync. Books stay as files on the device.

## Operating Context

- Device: tablets on Nosferatu OS or any AOSP-based system.
- Books live in a user-chosen local folder. The scanner reads only the files directly in that folder, no subfolders (Kobo style).
- Reading happens full-screen with on-demand typographic controls and minimal progress indicators.
- Reader engine: `nosferatu-reading-engine`, for EPUB: native text layout on a Canvas, no WebView.

## Capabilities and Constraints

- Formats the user requires future work to preserve as first-class: EPUB, PDF, CBZ.
- Current state: only EPUB works end to end (parser, scanner discovery, reader). PDF and CBZ exist in the data model but have no `ParserStrategy`, and the reader is the native engine only (the former MuPDF and Readium readers were removed). Supporting PDF and CBZ again needs both discovery and a reader, and is an open product decision.
- Reading preferences persisted: font size, font choice, bold, background mode, volume keys, invert touches. Line height and margins are not persisted.
- Three background modes: Default (#FFFFFF), Cream (#FFF8E1), Dark (#222222).
- Undecided: how PDF and CBZ should appear in the library (same grid as EPUB or separate).

## Brand Commitments

- Name: NosferatuReader (repo `nosferatu-launcher`, package `com.nosferatu.launcher`).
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
