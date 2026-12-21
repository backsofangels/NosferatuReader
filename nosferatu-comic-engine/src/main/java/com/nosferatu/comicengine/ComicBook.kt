package com.nosferatu.comicengine

import java.io.Closeable
import java.io.InputStream
import java.util.zip.ZipFile

/**
 * A CBZ opened for reading: the page names in reading order, taken from the zip directory without inflating anything.
 * Call [close] when done.
 */
class ComicBook private constructor(private val zip: ZipFile, val pages: List<String>, val info: ComicInfo) : Closeable {

    /** The raw image of page [index]. Blocking: call off the main thread. */
    fun openPage(index: Int): InputStream = zip.getInputStream(zip.getEntry(pages[index]))

    fun indexOfPage(name: String) = pages.indexOf(name)

    override fun close() = zip.close()

    companion object {
        /** Throws if the file is not a zip or has no image in it. */
        fun open(path: String): ComicBook {
            val zip = ZipFile(path)
            try {
                val pages = zip.entries().asSequence().filter { !it.isDirectory && PageNames.isPage(it.name) }
                    .map { it.name }.sortedWith(PageNames.naturalOrder).toList()
                require(pages.isNotEmpty()) { "no pages in $path" }
                val info = zip.entries().asSequence().firstOrNull { it.name.substringAfterLast('/').equals("ComicInfo.xml", true) }
                    ?.let { e -> runCatching { ComicInfo.parse(zip.getInputStream(e).bufferedReader().readText()) }.getOrNull() }
                    ?: ComicInfo.EMPTY
                return ComicBook(zip, pages, info)
            } catch (t: Throwable) {
                zip.close()
                throw t
            }
        }
    }
}
