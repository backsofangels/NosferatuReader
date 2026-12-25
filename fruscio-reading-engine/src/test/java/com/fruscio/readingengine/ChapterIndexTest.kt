package com.fruscio.readingengine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChapterIndexTest {
    private val idx = ChapterIndex(900, intArrayOf(100, 400, 800), intArrayOf(130, 520, 1010))

    @Test fun markForPicksTheLastMarkAtOrBefore() {
        assertEquals(-1, idx.markFor(50))
        assertEquals(0, idx.markFor(100))
        assertEquals(0, idx.markFor(399))
        assertEquals(1, idx.markFor(400))
        assertEquals(2, idx.markFor(10_000))
        assertEquals(-1, idx.markForHtml(129))
        assertEquals(1, idx.markForHtml(1009))
    }

    @Test fun encodeDecodeRoundTrip() {
        val back = ChapterIndex.decode(idx.encode())!!
        assertEquals(900, back.textLength)
        assertEquals(listOf(100, 400, 800), back.textOffsets.toList())
        assertEquals(listOf(130, 520, 1010), back.htmlOffsets.toList())
    }

    @Test fun stylesFlagRoundTrips() {
        assertEquals(true, ChapterIndex.decode(idx.encode())!!.styles)
        assertEquals(false, ChapterIndex.decode(ChapterIndex(5, intArrayOf(1), intArrayOf(2), false).encode())!!.styles)
    }

    @Test fun decodeRejectsGarbage() {
        assertNull(ChapterIndex.decode("abc"))
        assertNull(ChapterIndex.decode("10 5"))
        assertNull(ChapterIndex.decode("7 10 5:6")) // not a styles flag
    }

    @Test fun emptyIndexRoundTrips() {
        assertEquals(0, ChapterIndex.decode(ChapterIndex(42, IntArray(0), IntArray(0)).encode())!!.textOffsets.size)
    }
}
