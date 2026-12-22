package com.fruscio.reader.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverColorTest {
    private fun field(vararg colors: Pair<Long, Int>, dark: Boolean = false) =
        coverFieldColor(colors.flatMap { (c, n) -> List(n) { c.toInt() } }.toIntArray(), dark)

    private fun r(c: Int) = c shr 16 and 0xFF
    private fun g(c: Int) = c shr 8 and 0xFF
    private fun b(c: Int) = c and 0xFF

    @Test fun redCoverGivesDarkRed() {
        val c = field(0xFFC0202AL to 100)
        assertTrue(r(c) > g(c) * 2 && r(c) > b(c) * 2)
        assertTrue(contrastWithWhite(c) >= 7.0)
    }

    @Test fun greyWhiteAndBlackCoversGivePetrol() {
        assertEquals(0xFF17453F.toInt(), field(0xFF808080L to 100))
        assertEquals(0xFF17453F.toInt(), field(0xFFFFFFFFL to 90, 0xFF000000L to 10))
        assertEquals(0xFF123631.toInt(), field(0xFF808080L to 100, dark = true))
    }

    @Test fun smallAccentOnBlackStillCounts() {
        val c = field(0xFF050505L to 90, 0xFFC0202AL to 10)
        assertTrue(r(c) > g(c) * 2)
    }

    @Test fun yellowIsDarkenedUntilWhiteReads() {
        assertTrue(contrastWithWhite(field(0xFFFFE000L to 100)) >= 7.0)
        assertTrue(contrastWithWhite(field(0xFFFFE000L to 100, dark = true)) >= 7.0)
    }
}
