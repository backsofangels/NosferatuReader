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
