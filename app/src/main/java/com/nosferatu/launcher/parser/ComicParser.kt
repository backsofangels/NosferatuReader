package com.nosferatu.launcher.parser

import com.nosferatu.comicengine.ComicBook
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** CBZ: title, series and writer from `ComicInfo.xml` when there is one; the cover is the first page (CoverManager scales it). */
class ComicParser : ParserStrategy {
    override suspend fun parse(file: File): RawMetadata = withContext(Dispatchers.IO) {
        ComicBook.open(file.path).use { book ->
            val info = book.info
            val numbered = info.series?.let { s -> info.number?.let { "$s #$it" } }
            RawMetadata(
                title = info.title ?: numbered ?: file.nameWithoutExtension,
                author = info.writer,
                series = info.series,
                coverData = book.openPage(0).use { it.readBytes() },
            )
        }
    }
}
