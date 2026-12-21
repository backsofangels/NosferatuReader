package com.nosferatu.launcher.ui

import com.nosferatu.launcher.data.EbookEntity

private fun wordSet(x: String) = x.lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }.toSet()

private val leadingYear = Regex("^\\d{4}\\s*[-–]\\s*")

/**
 * Title as shown in lists. Some files carry "Author - 1980 - Title" as title:
 * the author prefix and the year are dropped when the rest is not empty.
 */
fun EbookEntity.displayTitle(): String {
    var t = title.trim()
    val a = author?.trim().orEmpty()
    // The prefix is the author in any word order: fixing the author name must not undo this cleanup.
    val dash = Regex("\\s[-–]\\s").find(t)
    if (a.isNotEmpty() && dash != null && wordSet(t.substring(0, dash.range.first)) == wordSet(a)) t = t.substring(dash.range.last + 1)
    t = leadingYear.replace(t, "")
    return t.ifBlank { title }
}

/** "Last, First" becomes "First Last"; any other form is shown as is (no way to tell the order apart). */
fun String.displayAuthor(): String {
    val parts = split(",", limit = 2).map { it.trim() }
    return if (parts.size == 2 && parts.all { it.isNotEmpty() }) "${parts[1]} ${parts[0]}" else trim()
}

/** "Eco Umberto" becomes "Umberto Eco": the first word moves to the end. For files whose creator is written surname first. */
fun String.firstWordLast(): String {
    val w = trim().split(Regex("\\s+"))
    return if (w.size < 2) trim() else (w.drop(1) + w.first()).joinToString(" ")
}
