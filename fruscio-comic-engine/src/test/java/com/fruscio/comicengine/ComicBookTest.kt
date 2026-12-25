package com.fruscio.comicengine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.CRC32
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

    // A RAR 4 with stored (uncompressed) entries, written by hand: there is no free RAR compressor.
    private fun cbr(vararg entries: Pair<String, String>, solid: Boolean = false, name: String = "t.cbr"): String {
        fun le(v: Long, bytes: Int) = ByteArray(bytes) { (v shr (8 * it)).toByte() }
        fun crc(b: ByteArray) = CRC32().apply { update(b) }.value
        fun block(body: ByteArray) = le(crc(body), 2) + body
        var out = "Rar!".toByteArray() + byteArrayOf(0x1a, 0x07, 0x00)
        out += block(byteArrayOf(0x73) + le(if (solid) 0x08 else 0, 2) + le(13, 2) + ByteArray(6))
        entries.forEachIndexed { i, (entry, text) ->
            val n = entry.toByteArray()
            val data = text.toByteArray()
            val flags = 0x8000L or (if (solid && i > 0) 0x10L else 0L)
            out += block(
                byteArrayOf(0x74) + le(flags, 2) + le(32L + n.size, 2) + le(data.size.toLong(), 4) + le(data.size.toLong(), 4) +
                    byteArrayOf(2) + le(crc(data), 4) + le(0x21, 4) + byteArrayOf(29, 0x30) + le(n.size.toLong(), 2) + le(0x20, 4) + n,
            ) + data
        }
        out += block(byteArrayOf(0x7b) + le(0x4000, 2) + le(7, 2))
        return File(tmp.root, name).apply { writeBytes(out) }.path
    }

    // Same for RAR 5: CRC32, then size-prefixed headers made of variable-length integers.
    private fun cbr5(vararg entries: Pair<String, String>): String {
        fun vint(v: Int): ByteArray = if (v < 128) byteArrayOf(v.toByte()) else byteArrayOf((v and 127 or 128).toByte()) + vint(v shr 7)
        fun le(v: Long) = ByteArray(4) { (v shr (8 * it)).toByte() }
        fun crc(b: ByteArray) = CRC32().apply { update(b) }.value
        fun block(body: ByteArray) = (vint(body.size) + body).let { le(crc(it)) + it }
        var out = "Rar!".toByteArray() + byteArrayOf(0x1a, 0x07, 0x01, 0x00)
        out += block(vint(1) + vint(0) + vint(0))
        for ((entry, text) in entries) {
            val n = entry.toByteArray()
            val data = text.toByteArray()
            // type, header flags (has data), data size, file flags (CRC), size, attributes, CRC, stored, host, name
            out += block(vint(2) + vint(2) + vint(data.size) + vint(4) + vint(data.size) + vint(0) + le(crc(data)) + vint(0) + vint(1) + vint(n.size) + n) + data
        }
        out += block(vint(5) + vint(0) + vint(0))
        return File(tmp.root, "five.cbr").apply { writeBytes(out) }.path
    }

    @Test fun rar5IsRead() {
        ComicBook.open(cbr5("10.jpg" to "ten", "2.jpg" to "two")).use {
            assertEquals(listOf("2.jpg", "10.jpg"), it.pages)
            assertEquals("two", it.text(0))
        }
    }

    private fun ComicBook.text(i: Int) = openPage(i).use { String(it.readBytes()) }

    @Test fun cbrReadsPagesInAnyOrderAndInfo() {
        for (solid in listOf(false, true)) {
            ComicBook.open(cbr(
                "dir\\10.jpg" to "ten", "dir\\2.jpg" to "two", "ComicInfo.xml" to "<ComicInfo><Title>T</Title></ComicInfo>", solid = solid,
            )).use {
                assertEquals(listOf("dir/2.jpg", "dir/10.jpg"), it.pages)
                assertEquals("two", it.text(0))
                assertEquals("ten", it.text(1))
                assertEquals("two", it.text(0))
                assertEquals("T", it.info.title)
            }
        }
    }

    @Test fun contentDecidesNotExtension() {
        ComicBook.open(cbr("1.jpg" to "rar", name = "a.cbz")).use { assertEquals("rar", it.text(0)) }
        val zipAsCbr = File(cbz("1.jpg" to "zip")).copyTo(File(tmp.root, "b.cbr")).path
        ComicBook.open(zipAsCbr).use { assertEquals("zip", it.text(0)) }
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
