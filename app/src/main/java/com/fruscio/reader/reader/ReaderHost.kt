package com.fruscio.reader.reader

import android.content.Context
import android.text.format.DateFormat
import com.fruscio.reader.R
import com.fruscio.reader.library.LibraryConfig
import com.fruscio.reader.library.ReaderConfig
import java.util.Date
import kotlin.math.roundToInt

/** What the reader's bottom sheets need from the activity that hosts them. */
interface ReaderHost {
    fun provideLibraryConfig(): LibraryConfig
    fun provideReaderConfig(): ReaderConfig
    fun applyReaderPreferences()

    /** A comic has its own, shorter settings sheet and no index. */
    val isComic: Boolean get() = false

    /** Rows of the index or of the bookmark list; the positions below refer to the same order. */
    fun sheetEntries(kind: SheetKind): List<SheetEntry>
    fun openEntry(kind: SheetKind, position: Int)
    fun removeBookmark(position: Int)
}

enum class SheetKind { SETTINGS, TOC, BOOKMARKS }

class SheetEntry(val title: String, val meta: String? = null, val current: Boolean = false)

fun bookmarkEntries(context: Context, list: List<Bookmark>): List<SheetEntry> {
    val date = DateFormat.getMediumDateFormat(context)
    return list.mapIndexed { i, b ->
        val percent = (b.progression * 100).let { if (it > 0 && it < 1) "<1%" else "${it.roundToInt()}%" }
        SheetEntry(
            b.chapterTitle ?: context.getString(R.string.bookmark_default_name, i + 1),
            context.getString(R.string.bookmark_row_meta, percent, date.format(Date(b.createdAt))),
        )
    }
}
