package com.nosferatu.readingengine

import android.net.Uri
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.Closeable
import java.io.InputStream
import java.util.zip.ZipFile

/**
 * An EPUB opened for reading: its spine (reading order) and a size per chapter, taken from the zip directory
 * without inflating anything, so opening costs a few milliseconds even for a book with hundreds of chapters.
 * Call [close] when done.
 */
class EpubBook private constructor(
    private val zip: ZipFile,
    val title: String?,
    val author: String?,
    /** `dc:language` of the package file, e.g. "it" or "en-GB". */
    val language: String?,
    val spine: List<Chapter>,
) : Closeable {

    /** [href] is as written in the package file (percent-encoded, relative to the zip root, like a Readium locator). */
    class Chapter(val href: String, internal val entry: String, internal val size: Long)

    private val sizes = LongArray(spine.size) { spine[it].size.coerceAtLeast(1L) }
    private val hrefs = spine.map { BookMath.normalize(it.href) }

    /** The XHTML of chapter [index]. Blocking: call off the main thread. */
    fun html(index: Int): String =
        zip.getInputStream(zip.getEntry(spine[index].entry)).use { it.readBytes().toString(Charsets.UTF_8) }

    /** Bytes of a file (image, stylesheet) that chapter [index] refers to by a path relative to itself, or null. Blocking. */
    fun resource(index: Int, src: String): ByteArray? = try {
        val dir = spine[index].entry.substringBeforeLast('/', "")
        zip.getEntry(BookMath.resolve(dir, Uri.decode(src.substringBefore('#'))))?.let { e -> zip.getInputStream(e).use { it.readBytes() } }
    } catch (_: Exception) { null }

    /**
     * Where a link written in chapter [chapter] points: the spine index and the element id after `#` (null if none).
     * A link with no path stays in the chapter. Null if the target is not in the spine.
     */
    fun resolveLink(chapter: Int, href: String): Pair<Int, String?>? {
        val fragment = href.substringAfter('#', "").ifEmpty { null }?.let { Uri.decode(it) }
        val path = href.substringBefore('#')
        if (path.isEmpty()) return chapter to fragment
        val index = indexOfHref(BookMath.resolve(spine[chapter].href.substringBeforeLast('/', ""), path))
        return if (index < 0) null else index to fragment
    }

    /** Index of the spine item that [href] points at (fragment ignored, tolerant of relative paths), or -1. */
    fun indexOfHref(href: String): Int = BookMath.indexOfHref(hrefs, href)

    /** Position in the whole book, 0..1, of [fraction] of chapter [index]. */
    fun totalProgression(index: Int, fraction: Float): Double = BookMath.totalProgression(sizes, index, fraction)

    /** Chapter index and fraction of it for a position in the whole book. */
    fun locate(progression: Double): Pair<Int, Float> = BookMath.locate(sizes, progression)

    override fun close() = zip.close()

    companion object {
        /** Blocking: call off the main thread. Throws if the file is not a readable EPUB with a non-empty spine. */
        fun open(path: String): EpubBook {
            val zip = ZipFile(path)
            try {
                val container = zip.getEntry("META-INF/container.xml") ?: error("no container.xml")
                val opfPath = zip.getInputStream(container).use { rootfile(it) } ?: error("no rootfile")
                val opfDir = opfPath.substringBeforeLast('/', "")
                val opf = zip.getInputStream(zip.getEntry(opfPath) ?: error("no OPF $opfPath")).use { parseOpf(it) }
                val spine = opf.idrefs.mapNotNull { id ->
                    val href = opf.manifest[id] ?: return@mapNotNull null
                    val full = BookMath.resolve(opfDir, href)
                    val entry = zip.getEntry(Uri.decode(full)) ?: return@mapNotNull null
                    Chapter(full, entry.name, entry.size)
                }
                if (spine.isEmpty()) error("empty spine")
                return EpubBook(zip, opf.title, opf.author, opf.language, spine)
            } catch (t: Throwable) {
                zip.close()
                throw t
            }
        }

        private class Opf(val title: String?, val author: String?, val language: String?, val manifest: Map<String, String>, val idrefs: List<String>)

        private fun rootfile(input: InputStream): String? {
            val p = Xml.newPullParser().apply { setInput(input, null) }
            while (p.next() != XmlPullParser.END_DOCUMENT) {
                if (p.eventType == XmlPullParser.START_TAG && p.name == "rootfile") return p.getAttributeValue(null, "full-path")
            }
            return null
        }

        private fun parseOpf(input: InputStream): Opf {
            val p = Xml.newPullParser().apply { setInput(input, null) }
            val manifest = HashMap<String, String>()
            val idrefs = ArrayList<String>()
            var title: String? = null
            var author: String? = null
            var language: String? = null
            while (p.next() != XmlPullParser.END_DOCUMENT) {
                if (p.eventType != XmlPullParser.START_TAG) continue
                when (p.name.substringAfter(':')) {
                    "item" -> {
                        val id = p.getAttributeValue(null, "id")
                        val href = p.getAttributeValue(null, "href")
                        if (id != null && href != null) manifest[id] = href
                    }
                    "itemref" -> p.getAttributeValue(null, "idref")?.let { idrefs.add(it) }
                    "title" -> if (title == null) title = p.nextText().trim()
                    "creator" -> if (author == null) author = p.nextText().trim()
                    "language" -> if (language == null) language = p.nextText().trim()
                }
            }
            return Opf(title, author, language, manifest, idrefs)
        }
    }
}
