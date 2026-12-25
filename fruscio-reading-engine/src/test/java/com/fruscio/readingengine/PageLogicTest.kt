package com.fruscio.readingengine

import org.junit.Assert.assertEquals
import org.junit.Test

class PageLogicTest {

    // Lines of height 20, no gaps.
    private fun paginate(heights: List<Int>, pageHeight: Int): List<Int> {
        val tops = heights.runningFold(0) { acc, h -> acc + h }
        return PageLogic.paginate(heights.size, { tops[it] }, { tops[it + 1] }, pageHeight)
    }

    @Test fun paginateFillsPagesWithWholeLines() {
        assertEquals(listOf(0, 3, 6, 9), paginate(List(10) { 20 }, 70))
    }

    @Test fun paginateExactFitKeepsLineOnPage() {
        assertEquals(listOf(0, 3), paginate(List(4) { 20 }, 60))
    }

    @Test fun paginateEmptyAndTallLine() {
        assertEquals(listOf(0), paginate(emptyList(), 100))
        // a 150px line never fits in 100px: it still gets a page and does not loop
        assertEquals(listOf(0, 1, 2), paginate(listOf(20, 150, 20), 100))
    }

    @Test fun pageForOffsetFindsPageHoldingOffset() {
        val starts = listOf(0, 100, 250, 400)
        assertEquals(0, PageLogic.pageForOffset(starts, 0))
        assertEquals(0, PageLogic.pageForOffset(starts, 99))
        assertEquals(1, PageLogic.pageForOffset(starts, 100))
        assertEquals(2, PageLogic.pageForOffset(starts, 399))
        assertEquals(3, PageLogic.pageForOffset(starts, 9999))
    }

    @Test fun reachedCountsElementsUpToTheEndOfThePage() {
        val starts = listOf(0, 100, 250)
        assertEquals(true, PageLogic.reached(99, starts, 0, false))
        assertEquals(false, PageLogic.reached(100, starts, 0, false))
        assertEquals(true, PageLogic.reached(900, starts, 2, false))
        assertEquals(true, PageLogic.reached(null, starts, 0, false))
        assertEquals(false, PageLogic.reached(null, starts, 0, true))
    }

    @Test fun tapZonesMatchTheReadiumReader() {
        // 800x1200: centre block is x 240..560, y 360..840
        assertEquals(TapZone.CENTER, PageLogic.tapZone(400f, 600f, 800, 1200, false))
        assertEquals(TapZone.FORWARD, PageLogic.tapZone(700f, 600f, 800, 1200, false))
        assertEquals(TapZone.BACKWARD, PageLogic.tapZone(100f, 600f, 800, 1200, false))
        // same x as the centre but above it: still a side tap, right half goes forward
        assertEquals(TapZone.FORWARD, PageLogic.tapZone(450f, 100f, 800, 1200, false))
        assertEquals(TapZone.BACKWARD, PageLogic.tapZone(350f, 100f, 800, 1200, false))
    }

    @Test fun centerSizeSetsTheMenuBlock() {
        // 800x1200: with 0.2 the block is x 320..480, y 480..720; with 0.6 it is x 160..640, y 240..960
        assertEquals(TapZone.FORWARD, PageLogic.tapZone(500f, 600f, 800, 1200, false, center = 0.2f))
        assertEquals(TapZone.CENTER, PageLogic.tapZone(400f, 600f, 800, 1200, false, center = 0.2f))
        assertEquals(TapZone.CENTER, PageLogic.tapZone(600f, 300f, 800, 1200, false, center = 0.6f))
        assertEquals(TapZone.FORWARD, PageLogic.tapZone(700f, 300f, 800, 1200, false, center = 0.6f))
    }

    @Test fun invertSwapsSides() {
        assertEquals(TapZone.BACKWARD, PageLogic.tapZone(700f, 600f, 800, 1200, true))
        assertEquals(TapZone.FORWARD, PageLogic.tapZone(100f, 600f, 800, 1200, true))
        assertEquals(TapZone.CENTER, PageLogic.tapZone(400f, 600f, 800, 1200, true))
    }

    @Test fun paginateFromAFirstLineIgnoresEarlierLines() {
        val tops = List(11) { it * 10 }
        assertEquals(listOf(2, 5, 8), PageLogic.paginate(10, { tops[it] }, { tops[it + 1] }, 30, firstLine = 2))
    }

    @Test
    fun aForcedBreakStartsAPageThere() {
        val top = { l: Int -> l * 10 }
        val bottom = { l: Int -> l * 10 + 10 }
        assertEquals(listOf(0, 3, 5, 8), PageLogic.paginateWithBreak(10, top, bottom, 30, 5))
        assertEquals(PageLogic.paginate(10, top, bottom, 30), PageLogic.paginateWithBreak(10, top, bottom, 30, 6))
        assertEquals(PageLogic.paginate(10, top, bottom, 30), PageLogic.paginateWithBreak(10, top, bottom, 30, 0))
    }

    @Test
    fun goingBackFromABreakThePagesAreFull() {
        val top = { l: Int -> l * 10 }
        val bottom = { l: Int -> l * 10 + 10 }
        assertEquals(listOf(0, 2, 5, 8), PageLogic.paginateBackFrom(10, top, bottom, 30, 5))
        assertEquals(PageLogic.paginate(10, top, bottom, 30), PageLogic.paginateBackFrom(10, top, bottom, 30, 6))
        assertEquals(PageLogic.paginate(10, top, bottom, 30), PageLogic.paginateBackFrom(10, top, bottom, 30, 0))
        assertEquals(listOf(0, 1, 2, 3), PageLogic.paginateBackFrom(4, top, bottom, 5, 2)) // lines taller than the page
    }

    @Test
    fun nearestIndexOfPicksTheClosestRepeat() {
        assertEquals(0, PageLogic.nearestIndexOf("ab..ab..ab", "ab", 1))
        assertEquals(4, PageLogic.nearestIndexOf("ab..ab..ab", "ab", 5))
        assertEquals(8, PageLogic.nearestIndexOf("ab..ab..ab", "ab", 99))
        assertEquals(8, PageLogic.nearestIndexOf("........ab", "ab", 0))
        assertEquals(-1, PageLogic.nearestIndexOf("ab", "cd", 1))
    }

    @Test
    fun paragraphsAroundKeepsThemWhole() {
        val text = "aaaa\nbbbb\ncccc\ndddd"
        assertEquals(5 until 15, PageLogic.paragraphsAround(text, 7, 3))
        assertEquals(0 until 5, PageLogic.paragraphsAround(text, 0, 0))
        assertEquals(15 until 19, PageLogic.paragraphsAround(text, 17, 100))
    }
}
