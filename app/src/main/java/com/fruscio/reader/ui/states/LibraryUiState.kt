package com.fruscio.reader.ui.states

import com.fruscio.reader.data.EbookEntity
import com.fruscio.reader.library.LibraryFilterTab
import com.fruscio.reader.library.LibrarySort
import com.fruscio.reader.ui.ScreenSelectionTab

sealed interface SyncResult {
    data class Done(val bookCount: Int) : SyncResult
    data object Failed : SyncResult
}

data class LibraryUiState (
    val books: List<EbookEntity> = emptyList(),
    val isScanning: Boolean = false,
    val hasPermission: Boolean = false,
    val screenSelectionTab: ScreenSelectionTab = ScreenSelectionTab.Home,
    val booksFilterTab: LibraryFilterTab = LibraryFilterTab.ALL,
    val expandedAuthors: Set<String> = emptySet(),
    val sort: LibrarySort = LibrarySort.RECENT,
    val query: String = "",
    val error: String? = null,
    val syncResult: SyncResult? = null
)