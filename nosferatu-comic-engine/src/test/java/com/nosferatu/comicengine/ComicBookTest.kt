package com.nosferatu.comicengine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ComicBookTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun cbz(vararg entries: Pair<String, String>): String {
        val f = File(tmp.root, "t.cbz")
        ZipOutputStream(f.outputStream()).use { z ->
            for ((name, body) in entries) { z.putNextEntry(ZipEntry(name)); z.write(body.toByteArray()); z.closeEntry() }
        }
        return f.path
    }

    @Test fun naturalOrderPutsTwoBeforeTen() {
        val sorted = listOf("p10.jpg", "p2.jpg", "P1.jpg", "p02a.jpg").sortedWith(PageNames.naturalOrder)
        assertEquals(listOf("P1.jpg", "p2.jpg", "p02a.jpg", "p10.jpg"), sorted)
    }

    @Test fun onlyRealImagesArePages() {
        assertTrue(PageNames.isPage("ch1/001.JPG"))
        assertTrue(PageNames.isPage("a.webp"))
        assertFalse(PageNames.isPage("__MACOSX/001.jpg"))
        assertFalse(PageNames.isPage("ch1/._001.jpg"))
        assertFalse(PageNames.isPage("ComicInfo.xml"))
        assertFalse(PageNames.isPage("Thumbs.db"))
    }

    @Test fun openKeepsPagesInReadingOrderAndReadsInfo() {
        val book = ComicBook.open(cbz(
            "10.jpg" to "x", "2.jpg" to "x", "__MACOSX/2.jpg" to "x", "notes.txt" to "x",
            "ComicInfo.xml" to "<ComicInfo><Title>A &amp; B</Title><Series>Saga</Series><Number>3</Number><Writer> Vaughan </Writer></ComicInfo>",
        ))
        book.use {
            assertEquals(listOf("2.jpg", "10.jpg"), it.pages)
            assertEquals(ComicInfo("A & B", "Saga", "3", "Vaughan"), it.info)
            assertEquals(1, it.indexOfPage("10.jpg"))
        }
    }

    @Test fun noInfoMeansEmpty() {
        ComicBook.open(cbz("1.png" to "x")).use { assertNull(it.info.title) }
    }

    @Test(expected = IllegalArgumentException::class) fun archiveWithoutImagesFails() {
        ComicBook.open(cbz("readme.txt" to "x"))
    }
}
