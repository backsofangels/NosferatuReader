package com.nosferatu.readingengine

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class EpubBookTest {
    @get:Rule val tmp = TemporaryFolder()

    private val container = """<?xml version="1.0"?><container xmlns="urn:oasis:names:tc:opendocument:xmlns:container" version="1.0">
        <rootfiles><rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/></rootfiles></container>"""

    private fun opf(itemrefs: String, extraItems: String = "") = """<?xml version="1.0"?>
        <package xmlns="http://www.idpf.org/2007/opf" version="3.0">
          <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
            <dc:title>Il titolo</dc:title><dc:creator>Un Autore</dc:creator><dc:language>it</dc:language>
          </metadata>
          <manifest>
            <item id="c1" href="text/c1.xhtml" media-type="application/xhtml+xml"/>
            <item id="c2" href="text/c%202.xhtml" media-type="application/xhtml+xml"/>
            <item id="gone" href="text/gone.xhtml" media-type="application/xhtml+xml"/>
            $extraItems
          </manifest>
          <spine>$itemrefs</spine>
        </package>"""

    private fun epub(files: Map<String, ByteArray>): String {
        val f = tmp.newFile("book.epub")
        ZipOutputStream(f.outputStream()).use { z ->
            files.forEach { (name, bytes) -> z.putNextEntry(ZipEntry(name)); z.write(bytes); z.closeEntry() }
        }
        return f.path
    }

    private val chapter1 = "<html><body><p>uno</p></body></html>"
    private val chapter2 = "<html><body><p id=\"n1\">due</p>" + "x".repeat(300) + "</body></html>"
    private val png = byteArrayOf(1, 2, 3, 4)

    private fun standard() = EpubBook.open(epub(mapOf(
        "META-INF/container.xml" to container.toByteArray(),
        "OEBPS/content.opf" to opf("""<itemref idref="c1"/><itemref idref="c2"/><itemref idref="gone"/><itemref idref="unknown"/>""").toByteArray(),
        "OEBPS/text/c1.xhtml" to chapter1.toByteArray(),
        "OEBPS/text/c 2.xhtml" to chapter2.toByteArray(),
        "OEBPS/img/a.png" to png,
    )))

    @Test fun readsTitleAuthorAndLanguage() = standard().use {
        assertEquals("Il titolo", it.title)
        assertEquals("Un Autore", it.author)
        assertEquals("it", it.language)
    }

    /** A spine entry whose file is missing, or whose id is not in the manifest, is dropped; the order is the spine's. */
    @Test fun spineKeepsReadingOrderAndDropsBrokenItems() = standard().use {
        assertEquals(listOf("OEBPS/text/c1.xhtml", "OEBPS/text/c%202.xhtml"), it.spine.map { c -> c.href })
    }

    @Test fun htmlOfAPercentEncodedHrefIsFound() = standard().use {
        assertEquals(chapter1, it.html(0))
        assertEquals(chapter2, it.html(1))
    }

    @Test fun resourceIsResolvedRelativeToTheChapter() = standard().use {
        assertArrayEquals(png, it.resource(0, "../img/a.png"))
        assertArrayEquals(png, it.resource(1, "../img/a.png#frag"))
        assertNull(it.resource(0, "../img/missing.png"))
    }

    @Test fun linksResolveToSpineIndexAndFragment() = standard().use {
        assertEquals(1 to "n1", it.resolveLink(0, "c%202.xhtml#n1"))
        assertEquals(0 to "x", it.resolveLink(0, "#x"))
        assertEquals(1 to null, it.resolveLink(0, "c%202.xhtml"))
        assertNull(it.resolveLink(0, "nowhere.xhtml"))
    }

    @Test fun indexOfHrefIgnoresFragmentAndEncoding() = standard().use {
        assertEquals(1, it.indexOfHref("OEBPS/text/c 2.xhtml#a"))
        assertEquals(0, it.indexOfHref("OEBPS/text/c1.xhtml"))
        assertEquals(-1, it.indexOfHref("OEBPS/text/none.xhtml"))
    }

    @Test fun progressionWeighsChaptersByTheirSize() = standard().use {
        assertEquals(0.0, it.totalProgression(0, 0f), 1e-9)
        assertEquals(1.0, it.totalProgression(1, 1f), 1e-9)
        assertTrue(it.totalProgression(1, 0f) in 0.0..0.5) // chapter 1 is the shorter one
        val (index, fraction) = it.locate(it.totalProgression(1, 0.5f))
        assertEquals(1, index)
        assertEquals(0.5f, fraction, 1e-3f)
    }

    @Test(expected = IllegalStateException::class) fun notAnEpubIsRejected() {
        EpubBook.open(epub(mapOf("hello.txt" to "hi".toByteArray())))
    }

    @Test(expected = IllegalStateException::class) fun emptySpineIsRejected() {
        EpubBook.open(epub(mapOf(
            "META-INF/container.xml" to container.toByteArray(),
            "OEBPS/content.opf" to opf("""<itemref idref="unknown"/>""").toByteArray(),
        )))
    }
}
