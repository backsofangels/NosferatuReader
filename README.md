# Fruscio

A minimalist and high-contrast e-reader specifically designed for **Fruscio OS**.

## Purpose

Fruscio evolves from a simple invisible bridge into a complete native reading experience. Built with a brutalist and functional philosophy, it is optimized for tablet devices, including low-spec ones (tested on a 1 GB Nexus 7), and designed to eliminate every distraction between the reader and the text.

## Features

* **Native Reading Engine**: the text of each chapter is laid out with `StaticLayout` on a Canvas, with no WebView, so books open fast on old tablets. It reads EPUB: spine, a CSS subset, anchors, internal links and footnotes.
* **Brutalist Interface**: Library, home and settings written in Jetpack Compose, with a high-contrast (Black/White) design for maximum legibility. Three background modes: default, cream, dark.
* **Library Management**: Local file synchronization with metadata extraction (Title, Author, Covers, Table of Contents). Only the files directly in the chosen folder are scanned, no subfolders.
* **Immersive Experience**: Full-screen reading mode with minimal progress indicators, on-demand typographic controls, table of contents and bookmarks.
* **Persistence**: Automatically saves the last reading position and user preferences (font size, font, background) using Room and SharedPreferences.

EPUB and CBZ are supported today (folder scan, metadata, covers, reader, reading position). PDF is not discovered or opened yet, and CBR is not done.

## Requirements

* **Android SDK**: 25 (Nougat 7.1.2) or higher.
* **Target SDK**: 36 (Android 15+).
* **Target Environment**: Fruscio OS (or any AOSP-based system).

## Project Structure
Single Gradle module (`:app`), organized into the following main packages:
* ``data``: Handles database entities and DAOs.
* ``library``: Scans the root folder, manages covers, and handles configurations.
* ``parser``: Metadata and table-of-contents extraction for EPUB files.
* ``repository``: Synchronizes the file system with the database.
* ``reader``: The reading activity (it hosts `fruscio-reading-engine`), bookmarks and the settings sheet.
* ``ui``: Compose components for the Home, Library and Settings screens.

See [CLAUDE.md](CLAUDE.md) for architecture, conventions and known issues.

## Build Instructions

This project uses the standard Gradle build system. You can build the APK using Android Studio or via the command line:

```bash
# Clean and sync tasks
./gradlew clean

# Build debug APK
./gradlew assembleDebug

# Build release APK
./gradlew assembleRelease

# Run unit tests
./gradlew test
```

 ##License
This project is distributed under the **Apache License 2.0**.
