package com.fruscio.reader.data

import com.fruscio.reader.parser.TocItem

data class Ebook(
    val title: String,
    val author: String?,
    val filePath: String,
    val format: EbookFormat,
    val coverImage: CoverImage? = null,
    val toc: List<TocItem> = emptyList(),
    val series: String? = null
) {
    fun toEntity(lastModified: Long, coverPath: String?): EbookEntity {
        return EbookEntity(
            title = this.title,
            author = this.author,
            series = this.series,
            filePath = this.filePath,
            lastModified = lastModified,
            format = this.format.name,
            coverPath = coverPath,
            lastLocationJson = null,
            progression = 0.0,
            tocImported = false
        )
    }
}

class CoverImage(val data: ByteArray)

enum class EbookFormat {
    EPUB, PDF, CBZ, CBR;

    companion object {
        fun fromExtension(extension: String): EbookFormat = when (extension.lowercase()) {
            "epub" -> EPUB
            "pdf" -> PDF
            "cbz" -> CBZ
            "cbr" -> CBR
            else -> throw IllegalArgumentException("Extension not supported: $extension")
        }
    }
}