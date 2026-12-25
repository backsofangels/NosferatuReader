package com.fruscio.readingengine

import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.style.AlignmentSpan
import android.text.style.LeadingMarginSpan
import android.text.style.RelativeSizeSpan

/** First-line indent of every plain body paragraph, like a printed book. Skips what the book already indents, centres or sets apart. */
internal object ParagraphIndent {
    private class Span(px: Int) : LeadingMarginSpan.Standard(px, 0)

    /**
     * The text is shared by relayouts and the main thread may be drawing a layout of it, so it is never changed here:
     * if it already carries the indent for [px] it is returned as is, otherwise the indent goes on a copy.
     */
    fun apply(text: Spannable, px: Int): Spannable {
        val old = text.getSpans(0, text.length, Span::class.java)
        if (old.isNotEmpty() && old[0].getLeadingMargin(true) == px) return text
        // shortcut: a font size change copies the chapter text on each pass until the cache entry is replaced; upgrade if it shows in profiling.
        val out = SpannableStringBuilder(text)
        for (o in old) out.removeSpan(o)
        // One span for each run of paragraphs, not one each: every setSpan goes through all the spans of the text.
        // A LeadingMarginSpan indents the first line of each paragraph it covers. Set after the loop, or [plain] would see them.
        val runs = ArrayList<IntRange>()
        var run = -1
        val n = out.length
        var start = 0
        while (start < n) {
            var end = out.indexOf('\n', start)
            if (end < 0) end = n
            val c = out[start]
            // An empty line, an image or an em-space indent from the book's CSS stays as it is.
            if (end - start > 1 && c != '\u2003' && c != '\uFFFC' && c != '\n' && plain(out, start)) {
                if (run < 0) run = start
            } else if (run >= 0) {
                runs.add(run until start)
                run = -1
            }
            start = end + 1
        }
        if (run >= 0) runs.add(run until n)
        for (r in runs) out.setSpan(Span(px), r.first, r.last + 1, Spannable.SPAN_PARAGRAPH)
        return out
    }

    /** No alignment or margin from the book, and not a heading (those come out larger). */
    private fun plain(text: Spannable, at: Int): Boolean {
        for (s in text.getSpans(at, at + 1, Any::class.java)) {
            if (s is AlignmentSpan || s is LeadingMarginSpan) return false
            if (s is RelativeSizeSpan && s.sizeChange > 1f) return false
        }
        return true
    }
}
