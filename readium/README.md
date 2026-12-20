# Readium (vendored)

Source of the Readium Kotlin toolkit, built as part of this project instead of being pulled from Maven.

- Upstream: https://github.com/readium/kotlin-toolkit
- Version: tag `3.1.2` (commit `71074ea0c424eabbc39a93b48a4cefe366f7741b`)
- License: BSD-3-Clause, see [LICENSE](LICENSE). Keep it, and keep the per-file copyright headers, in every source and binary distribution.

## What is here

| Folder | Gradle module | Upstream path |
|---|---|---|
| `shared/` | `:readium-shared` | `readium/shared` |
| `streamer/` | `:readium-streamer` | `readium/streamer` (EPUB, PDF and CBZ parsers) |
| `navigator/` | `:readium-navigator` | `readium/navigator` (EPUB, PDF and CBZ/image navigators) |
| `adapters/pdfium/document/` | `:readium-adapter-pdfium-document` | `readium/adapters/pdfium/document` |
| `adapters/pdfium/navigator/` | `:readium-adapter-pdfium-navigator` | `readium/adapters/pdfium/navigator` |

CBZ has no adapter of its own: it lives in `streamer` (`parser/image/ImageParser`) and `navigator` (`image/`).

## What is not here

`lcp` (needs the proprietary EDRLab liblcp), `adapters/pspdfkit` (commercial PSPDFKit), `adapters/exoplayer`, `navigators/*`, `opds`, `test-app`, `demos`, and all upstream tests (`src/test`, `src/androidTest`).
Do not add `lcp` or `pspdfkit` without checking their licenses first.

## Build glue (ours, not upstream)

Upstream builds with a `buildSrc` convention plugin and Kotlin DSL. Here each module has a Groovy `build.gradle` that applies [readium-library.gradle](readium-library.gradle). Dependencies and versions match the upstream 3.1.2 POMs, so the runtime classpath is the same as with the Maven artifacts. The unused `media3` dependency of `navigator` was dropped.

## Local modifications

Keep this list up to date so the next upgrade can be re-applied.

- `navigator/.../pager/R2EpubPageFragment.kt` and `R2PagerAdapter.kt`: the previous and next reflowable pages start their `loadUrl` only after the current page is visible (`canLoadNow`, `startLoading`, 4 s fallback). On a single-renderer WebView (Android 7, Nexus 7) the current page became visible in ~0.8 s instead of ~1.6-2.1 s (3 opens each, Frankenstein, AOT compiled). Re-apply on upgrade.
- `navigator/.../epub/css/ReadiumCss.kt`: `injectHtml` no longer parses the chapter with Jsoup; `injectLang` finds the `<html>` and `<body>` tags with a regex (Jsoup cost ~100 ms on its first use, on the critical path of the first page). Nexus 7: first page visible ~70 ms faster on Frankenstein, ~170 ms on Lovecraft (medians of 3-4 opens).
- `navigator/src/main/assets/readium/readium-css/**/ReadiumCSS-after.css` (4 files: root, `rtl`, `cjk-horizontal`, `cjk-vertical`): removed `-webkit-perspective:1` from the `:root` rule. Nexus 7: first page visible ~270 ms faster on a 480-item epub (Lovecraft, medians of 4 opens in two batches, 3593 -> ~3300 ms). The property forced one composited layer as wide as the whole chapter. Page turns (tap, swipe, chapter boundary both ways) checked on the device, no blank or glitched page seen.

## Upgrading

Copy the same folders from the new upstream tag, re-apply the local modifications above, and bump `ManifestCache.FORMAT` in the app.
