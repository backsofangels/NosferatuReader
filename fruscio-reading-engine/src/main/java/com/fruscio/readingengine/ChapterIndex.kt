package com.fruscio.readingengine

/**
 * Pairs of (text offset, offset in the source HTML) at paragraph starts spread through a chapter, plus the text length.
 * Once a chapter has been parsed whole, this lets a later open at a position in the middle clean and parse just the stretch of HTML
 * around it instead of the whole chapter. Valid only for the same book file, the same [VERSION] of the cleaner and the same
 * [styles] (whether the book's CSS was applied: the text differs, so do its offsets).
 */
class ChapterIndex(val textLength: Int, val textOffsets: IntArray, val htmlOffsets: IntArray, val styles: Boolean = true) {

    /** Index of the last pair that starts at or before [textOffset], or -1 if there is none. */
    fun markFor(textOffset: Int): Int = lastUpTo(textOffsets, textOffset)

    /** Like [markFor], for an offset in the source HTML. */
    fun markForHtml(htmlOffset: Int): Int = lastUpTo(htmlOffsets, htmlOffset)

    private fun lastUpTo(offsets: IntArray, value: Int): Int {
        var lo = 0
        var hi = offsets.size - 1
        var found = -1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (offsets[mid] <= value) { found = mid; lo = mid + 1 } else hi = mid - 1
        }
        return found
    }

    /** One line of text: the styles flag (1 or 0), the length, then `text:html` pairs. */
    fun encode(): String = buildString {
        append(if (styles) 1 else 0).append(' ').append(textLength)
        for (i in textOffsets.indices) append(' ').append(textOffsets[i]).append(':').append(htmlOffsets[i])
    }

    companion object {
        /** Bump when [HtmlClean] or [Css] change what they produce, so saved indexes are dropped. */
        const val VERSION = 3

        fun decode(line: String): ChapterIndex? = try {
            val parts = line.trim().split(' ')
            val pairs = parts.drop(2).map { it.split(':') }
            val flag = parts[0].toInt()
            require(flag == 0 || flag == 1)
            ChapterIndex(parts[1].toInt(), IntArray(pairs.size) { pairs[it][0].toInt() }, IntArray(pairs.size) { pairs[it][1].toInt() }, flag == 1)
        } catch (_: Exception) { null }
    }
}
