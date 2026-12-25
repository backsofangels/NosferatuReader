# fruscio-reading-engine

Native EPUB page renderer for low-end tablets: one chapter of HTML is turned into a `Spanned` text,
laid out with `StaticLayout` and drawn on the canvas of a `View`. No WebView. It exists because on a
Nexus 7 (Tegra 3, 1 GB) the Readium WebView reader needs ~3.3 s to show the first page of a 480-chapter
epub, against ~1.0 s here with the whole app flow (see "Measurements"). It does not depend on `:app` or Readium.

Status: the app's default reader (`app/.../reader/NativeReaderActivity.kt` hosts it). The Readium reader that used to be the fallback has been removed.

## API

```kotlin
val book = EpubBook.open(epubPath)               // off the main thread; spine from the OPF, sizes from the zip directory
val reader = ReaderView(context)
reader.settings = ReaderSettings(theme = ReadingTheme.SEPIA, fontSizeScale = 0.85f, volumeKeys = true)
reader.listener = object : ReaderView.Listener { /* onTap(zone), onChapterEdge(forward), onPageChanged, onFirstContentDrawn */ }
reader.showHtml(book.html(0), startFraction = 0f) // main thread; 1f opens on the last page
// host key dispatch:
override fun dispatchKeyEvent(e: KeyEvent) = reader.handleKeyEvent(e) || super.dispatchKeyEvent(e)
```

The host owns chapter switching: on `onChapterEdge(forward)` it loads the next or previous chapter
(`showHtml(html, if (forward) 0f else 1f)`).

Position: `reader.pageProgress` (0..1 in the chapter, stable across relayouts) and `reader.pageRange()` (start and
end of the page on screen). `book.totalProgression(chapter, fraction)` and `book.locate(progression)` map between a
chapter position and the whole book, weighting chapters by their uncompressed size. `book.indexOfHref(href)` finds a
spine item from a TOC or locator href, tolerant of relative paths and fragments.

## Done

- Tap zones, same as the Readium reader: centre block (30-70% on both axes) goes to `Listener.onTap(CENTER)`,
  the right half turns forward and the left half back; `invertTouches` swaps them.
- Volume keys (up = forward, down = back) when `volumeKeys` is on.
- Three themes with the Readium colors: light `#FFFFFF/#121212`, sepia `#FAF4E8/#121212`, dark `#000000/#FEFEFE`.
- Font size: `fontSizeScale` times a 16dp body. Changing it keeps the reading point, with no drift across repeated
  changes. Stale layouts are dropped, so dragging the size slider does not queue seconds of work.
- Spine, chapter sizes, book title and author from the OPF; book-wide progress; href matching.
- First page first: the start of a chapter opened at 0 (~8000 chars) is laid out before the rest.
- CSS subset (`Css`, `HtmlClean`), read from `<style>` blocks, linked stylesheets and `style=` attributes. Selectors:
  tag, class, id and combinations, plus `body#x .cls` scoped under the real `<body>`; cascade by specificity then
  order. Properties: `font-style`, `font-weight`, `text-decoration` (underline, line-through), `vertical-align`
  (super, sub), `font-size` (larger/smaller only), `text-align`, `text-indent` (em spaces), `display:none`.
  Everything else (margins, colors, fonts, other selectors) is ignored.
- Font and bold: `ReaderSettings.typeface` (the host passes Literata or null for the system serif) and `bold` (all text bold;
  with a regular-only font this is synthetic bold). Changing either relays out and keeps the reading point; the parsed
  text is reused.
- Line spacing: `ReaderSettings.lineSpacing` (multiple of the font's line height, 1.5 by default). Changing it relays out and
  keeps the reading point; chapters with images are parsed again, because the images are scaled to leave room for it.
- Publisher styles: `ReaderSettings.publisherStyles` (true by default). Off, the cleaner ignores the book's stylesheets, classes and
  `style` attributes (no CSS read or parsed, ids and anchors still work), so a chapter is plain text and opens faster. The parse
  cache, the cleaned-HTML cache and each [ChapterIndex] remember the mode; an index from the other mode is not used for a window.
- Side margin: `ReaderSettings.sideMargin` (fraction of the view width per side, 0.1 by default). Changing it relays out like
  the font size; the drawing and link taps use the margin of the layout on screen, so a page never shifts before the new layout is ready.
- Prefetch: once a chapter is fully laid out, the host calls `prefetch(html, resources, key)` for the next one, which is
  parsed in the background and kept (the last 3 chapters stay cached, keyed on the `String` instance the host passes).
  Turning to the next chapter then costs only the layout.
- HTML to text: `HtmlText`, one pass over the cleaned HTML, with the same text and spans as `Html.fromHtml` and 3 to 15 times
  faster (every `setSpan` of the framework converter goes through all the spans before it). It stops at markup it does not
  know (badly nested tags, `<font>`, colors) and leaves that chapter to `Html.fromHtml`.
- Images: the parse reads only their size. The bitmap is decoded for the page about to show and the one after it, and kept in
  an LRU cache of four page areas, so a chapter full of pictures does not fill the memory.
- Last page and `#id` of a long chapter: the same window as below, taken from the end of the source or around the tag with
  that id. An id that is not found waits for the whole chapter.
  Once the whole chapter is ready, the pages before the one on screen are filled backwards, so that a back tap shows a
  full page; the short one is the first of the chapter.
- Closing the view drops the queued work; a step already running ends on its own.
- Open in the middle: `onChapterIndexed(key, ChapterIndex)` reports, after a whole-chapter parse, the text offset and
  source HTML offset of a paragraph every ~3000 characters. Pass it back as `showHtml(..., index = ...)` (the app keeps it per book
  in the cache dir) and a restore at a fraction cleans and parses only ~12000 characters of HTML from the paragraph before the position;
  the first page starts exactly at the saved point and later pages break like the full layout, so the swap to the whole
  chapter is not visible.
- Seek without an index (first visit, or after a `ChapterIndex.VERSION` bump): the window starts at the last `<p>` at or
  before the same fraction of the source HTML, and offsets and page count are estimates. When the whole chapter is ready,
  the text of the page on screen is looked up in it and a page is forced to start there, so the swap is not visible
  (the page before it may be short).
- Settings change (font, size, spacing) on a long chapter already parsed: the paragraphs from the reading point on are
  cut from the parsed text and laid out first, with that line at the top of the page; the whole chapter follows 600 ms
  later and keeps the same page. A change within
  600 ms of the last one cancels it. Until it is ready the page count is the part's and turning back from the first page does nothing.
- Two threads: what goes on screen first (window, start of a chapter, part from the cache, short chapters) runs apart
  from the whole-chapter parse and layout, which cannot be interrupted and takes seconds. A chapter already parsed is
  opened or seeked through a part too.
- Anchors: every element with an `id` (or `<a name>`) gets its text offset. `showHtml(..., startAnchor)` and
  `goToAnchor(id)` open or move to it; TOC entries with `#fragment` land on it.
- Links: a tap on a link goes to `Listener.onLinkClicked(href)`, with 10dp of slop for footnote marks. The app
  resolves it with `EpubBook.resolveLink`, jumps (other chapter, or another place in the same one), and Back returns to
  where the link was tapped. Web and mail links do nothing.

## Not done yet

Top and bottom margins, CSS margins and colors, tables, justified text (`StaticLayout` justifies only from API 26; the target device is API 25).

Dropped on purpose: selection and highlights, vertical text, fixed-layout EPUB.

## Known limits

- A chapter with a `<style>`, `<script>` or `<svg>` block in its body gets no index marks, so opening it mid-way takes
  the whole-chapter path.
- The text model is the one of `Html.fromHtml`: no tables, no float, no embedded fonts; the CSS is the subset above.
- The CSS pass costs about 0.5 s on a 63 KB chapter (prepare +140 ms, parse +420 ms) on the background thread. The parsed text
  is reused across relayouts unless the chapter has images (those are scaled to the page).
- Sizes come from dp and the view size, so it adapts to other tablets, but the proportions (default side margin 10%
  of the width, 18dp top and bottom, default line spacing 1.5) were tuned on one 800x1280 screen only.
- Parse and layout cost grows with the chapter: ~140 ms parse and ~230 ms layout for 32 KB, ~370 ms and ~1.1 s for 204 KB,
  on the background thread. Opening a chapter at fraction 0 shows the first page before that finishes; opening in the
  middle does the same with or without a [ChapterIndex] (see above; without one only for chapters of 48,000 characters
  or more with `<p>` paragraphs), and so do a TOC `#id` jump and fraction 1 (last page) in chapters of that size. While only part of the chapter is laid out,
  turning past its edge waits.
- Page boundaries depend on the view height: a relayout (the system bar showing) can move them. The reading point is
  kept as a text offset, so the same text stays on screen.

## Measurements (Nexus 7 2012, Android 7.1.2, debug build with AOT, Lovecraft "Tutti i romanzi", 480 chapters)

| | Readium WebView reader | this engine |
|---|---|---|
| Library tap to first text, restoring mid chapter | 3219-3593 ms | ~1000-1070 ms (63 KB chapter: 3300 ms without the index, ~1400 ms with it; Eco 214 KB chapter: 7000 ms, ~1300 ms) |
| One chapter alone at fraction 0 (head page first) | | ~400 ms (before the app wiring) |
| Next chapter, first page drawn | | ~110 ms after the read; with prefetch only the layout (~360 ms for 1264 lines) |
| Previous chapter (last page) | | ~45 ms |
| Page turn, tap to drawn | | 10-27 ms |
| Process PSS with a book open | 108 MB | 66 MB |

The ~1.0 s includes the activity, the OPF and spine (~350-450 ms until the book is open) and the parse and layout of
the chapter being restored.

## Test on a device

Open a book from the library. Unit tests of the pure logic (pagination, tap zones, progress, hrefs):
`.\gradlew.bat :fruscio-reading-engine:testDebugUnitTest`.
