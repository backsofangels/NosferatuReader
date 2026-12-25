package com.fruscio.readingengine

/** What a tap on the page means. */
enum class TapZone { BACKWARD, FORWARD, CENTER }

/** Pure helpers, kept free of Android types so they can be unit tested on the JVM. */
object PageLogic {

    /**
     * Returns the first line of every page. A page ends when the next line would not fit in
     * [pageHeight]; a line taller than a page still gets a page of its own. Pages start at [firstLine] (lines before it
     * belong to no page).
     */
    fun paginate(lineCount: Int, lineTop: (Int) -> Int, lineBottom: (Int) -> Int, pageHeight: Int, firstLine: Int = 0): List<Int> {
        val starts = ArrayList<Int>().apply { add(firstLine) }
        if (lineCount == 0) return starts
        var top = lineTop(firstLine)
        for (line in firstLine + 1 until lineCount) {
            if (lineBottom(line) - top > pageHeight) {
                starts.add(line)
                top = lineTop(line)
            }
        }
        return starts
    }

    /** [paginate] from the first line, but with a page starting at [breakLine] too (the page before it may be short). */
    fun paginateWithBreak(lineCount: Int, lineTop: (Int) -> Int, lineBottom: (Int) -> Int, pageHeight: Int, breakLine: Int): List<Int> {
        val before = if (breakLine > 0) paginate(breakLine, lineTop, lineBottom, pageHeight) else emptyList()
        return before + paginate(lineCount, lineTop, lineBottom, pageHeight, breakLine)
    }

    /**
     * Like [paginateWithBreak], but the pages before [breakLine] are filled backwards from it, so the short one is the first
     * of the chapter and not the one a back tap shows next.
     */
    fun paginateBackFrom(lineCount: Int, lineTop: (Int) -> Int, lineBottom: (Int) -> Int, pageHeight: Int, breakLine: Int): List<Int> {
        val before = ArrayList<Int>()
        var end = breakLine // the line after the page being filled
        for (line in breakLine - 1 downTo 0) {
            if (line < end - 1 && lineBottom(end - 1) - lineTop(line) > pageHeight) {
                before.add(line + 1)
                end = line + 1
            }
        }
        if (breakLine > 0) before.add(0)
        return before.asReversed() + paginate(lineCount, lineTop, lineBottom, pageHeight, breakLine)
    }

    /** Whole paragraphs of [text] from the one holding [at] to the one ending [chars] or more characters later. */
    fun paragraphsAround(text: CharSequence, at: Int, chars: Int): IntRange {
        val from = text.lastIndexOf('\n', at - 1) + 1
        val end = text.indexOf('\n', minOf(at + chars, text.length))
        return from until if (end < 0) text.length else end + 1
    }

    /** Where [part] occurs in [text] closest to [near], or -1. */
    fun nearestIndexOf(text: String, part: String, near: Int): Int {
        val after = text.indexOf(part, near.coerceAtLeast(0))
        val before = text.lastIndexOf(part, near)
        return when {
            after < 0 -> before
            before < 0 -> after
            else -> if (after - near < near - before) after else before
        }
    }

    /** Index of the page that holds [offset], given the text offset where each page starts. */
    fun pageForOffset(pageStartOffsets: List<Int>, offset: Int): Int {
        var lo = 0
        var hi = pageStartOffsets.size - 1
        while (lo < hi) {
            val mid = (lo + hi + 1) / 2
            if (pageStartOffsets[mid] <= offset) lo = mid else hi = mid - 1
        }
        return lo
    }

    /**
     * True if the element at [offset] starts before the end of [page]. A null [offset] (not in the laid out text) counts
     * as reached, except when only the start of the chapter is laid out ([headOnly]): then it lies further on.
     */
    fun reached(offset: Int?, pageStartOffsets: List<Int>, page: Int, headOnly: Boolean): Boolean {
        if (offset == null) return !headOnly
        return page + 1 >= pageStartOffsets.size || offset < pageStartOffsets[page + 1]
    }

    /**
     * The central block ([center] of the view on both axes, 0.4 = 30%..70% like the Readium reader) is [TapZone.CENTER],
     * everything else is a side tap; right half goes forward unless [invert] swaps the sides.
     */
    fun tapZone(x: Float, y: Float, width: Int, height: Int, invert: Boolean, center: Float = 0.4f): TapZone {
        val lo = 0.5f - center / 2
        val hi = 0.5f + center / 2
        if (x in width * lo..width * hi && y in height * lo..height * hi) return TapZone.CENTER
        val tapRight = x > width * 0.5f
        return if (tapRight != invert) TapZone.FORWARD else TapZone.BACKWARD
    }
}
