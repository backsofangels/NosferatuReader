package com.nosferatu.readingengine

import org.junit.Assert.assertEquals
import org.junit.Test

class BookMathTest {
    private val sizes = longArrayOf(100, 300, 600)

    @Test fun totalProgressionWeighsChaptersBySize() {
        assertEquals(0.0, BookMath.totalProgression(sizes, 0, 0f), 1e-9)
        assertEquals(0.05, BookMath.totalProgression(sizes, 0, 0.5f), 1e-9)
        assertEquals(0.1, BookMath.totalProgression(sizes, 1, 0f), 1e-9)
        assertEquals(0.7, BookMath.totalProgression(sizes, 2, 0.5f), 1e-9)
        assertEquals(1.0, BookMath.totalProgression(sizes, 2, 1f), 1e-9)
    }

    @Test fun locateInvertsTotalProgression() {
        assertEquals(0 to 0f, BookMath.locate(sizes, 0.0))
        assertEquals(1 to 0f, BookMath.locate(sizes, 0.1))
        assertEquals(2 to 0.5f, BookMath.locate(sizes, 0.7))
        assertEquals(2 to 1f, BookMath.locate(sizes, 1.0))
    }

    @Test fun emptyBook() {
        assertEquals(0.0, BookMath.totalProgression(LongArray(0), 0, 0.5f), 0.0)
        assertEquals(0 to 0f, BookMath.locate(LongArray(0), 0.5))
    }

    @Test fun resolveHandlesDotSegments() {
        assertEquals("OEBPS/text/a.xhtml", BookMath.resolve("OEBPS", "text/a.xhtml"))
        assertEquals("OEBPS/text/a.xhtml", BookMath.resolve("OEBPS/nav", "../text/a.xhtml"))
        assertEquals("a.xhtml", BookMath.resolve("", "./a.xhtml"))
    }

    @Test fun indexOfHrefMatchesRelativeTocLinks() {
        val spine = listOf("OEBPS/text/c1.xhtml", "OEBPS/text/c2.xhtml", "OEBPS/other/c2.xhtml", "OEBPS/caf%C3%A9.xhtml").map(BookMath::normalize)
        assertEquals(0, BookMath.indexOfHref(spine, "OEBPS/text/c1.xhtml"))
        assertEquals(1, BookMath.indexOfHref(spine, "../text/c2.xhtml#sec"))
        assertEquals(1, BookMath.indexOfHref(spine, "text/c2.xhtml"))
        assertEquals(3, BookMath.indexOfHref(spine, "café.xhtml"))
        assertEquals(-1, BookMath.indexOfHref(spine, "missing.xhtml"))
        assertEquals(-1, BookMath.indexOfHref(spine, "#frag"))
    }
}
