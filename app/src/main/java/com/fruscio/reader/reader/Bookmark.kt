package com.fruscio.reader.reader

data class Bookmark(
    val locatorJson: String,
    val href: String,
    val progression: Double,
    val chapterTitle: String?,
    val createdAt: Long
)
