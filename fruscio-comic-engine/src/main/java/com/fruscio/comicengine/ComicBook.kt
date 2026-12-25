package com.fruscio.comicengine

import java.io.Closeable
import java.io.InputStream

/**
 * A CBZ or CBR opened for reading: the page names in reading order, taken from the archive directory without
 * inflating anything. Call [close] when done.
 */
class ComicBook private constructor(private val archive: ComicArchive, val pages: List<String>) : Closeable {

    /** Read on first use: in a solid RAR it can mean extracting everything before it, which the reader never needs. */
    val info: ComicInfo by lazy {
        archive.names.firstOrNull { it.substringAfterLast('/').equals("ComicInfo.xml", true) }
            ?.let { name -> runCatching { ComicInfo.parse(archive.open(name).bufferedReader().use { it.readText() }) }.getOrNull() }
            ?: ComicInfo.EMPTY
    }

    /** The raw image of page [index]. Blocking: call off the main thread. */
    fun openPage(index: Int): InputStream = archive.open(pages[index])

    fun indexOfPage(name: String) = pages.indexOf(name)

    override fun close() = archive.close()

    companion object {
        /** Throws if the file is not a zip or a RAR, or has no image in it. */
        fun open(path: String): ComicBook {
            val archive = ComicArchive.of(path)
            try {
                val pages = archive.names.filter { PageNames.isPage(it) }.sortedWith(PageNames.naturalOrder)
                require(pages.isNotEmpty()) { "no pages in $path" }
                return ComicBook(archive, pages)
            } catch (t: Throwable) {
                archive.close()
                throw t
            }
        }
    }
}
