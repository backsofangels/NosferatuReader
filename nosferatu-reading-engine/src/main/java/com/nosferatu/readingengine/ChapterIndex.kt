package com.nosferatu.readingengine

/**
 * Pairs of (text offset, offset in the cleaned HTML) at paragraph starts spread through a chapter, plus the text length.
 * Once a chapter has been parsed whole, this lets a later open at a position in the middle parse just the stretch of HTML
 * around it instead of the whole chapter. Valid only for the same book file and the same [VERSION] of the cleaner.
 */
class ChapterIndex(val textLength: Int, val textOffsets: IntArray, val htmlOffsets: IntArray) {

    /** Index of the last pair that starts at or before [textOffset], or -1 if there is none. */
    fun markFor(textOffset: Int): Int {
        var lo = 0
        var hi = textOffsets.size - 1
        var found = -1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (textOffsets[mid] <= textOffset) { found = mid; lo = mid + 1 } else hi = mid - 1
        }
        return found
    }

    /** One line of text: the length, then `text:html` pairs. */
    fun encode(): String = buildString {
        append(textLength)
        for (i in textOffsets.indices) append(' ').append(textOffsets[i]).append(':').append(htmlOffsets[i])
    }

    companion object {
        /** Bump when [HtmlClean] or [Css] change what they produce, so saved indexes are dropped. */
        const val VERSION = 1

        fun decode(line: String): ChapterIndex? = try {
            val parts = line.trim().split(' ')
            val pairs = parts.drop(1).map { it.split(':') }
            ChapterIndex(parts[0].toInt(), IntArray(pairs.size) { pairs[it][0].toInt() }, IntArray(pairs.size) { pairs[it][1].toInt() })
        } catch (_: Exception) { null }
    }
}
