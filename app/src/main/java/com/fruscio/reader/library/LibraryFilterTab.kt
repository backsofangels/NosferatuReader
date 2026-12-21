package com.fruscio.reader.library

import com.fruscio.reader.R

enum class LibraryFilterTab {
    ALL,
    AUTHORS,
    SERIES
}

/** Order of the book list; the next one is what a tap on the sort button picks. */
enum class LibrarySort(val labelRes: Int) {
    RECENT(R.string.sort_recent),
    TITLE(R.string.sort_title),
    AUTHOR(R.string.sort_author);

    fun next() = entries[(ordinal + 1) % entries.size]
}
