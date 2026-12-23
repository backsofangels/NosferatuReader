package com.fruscio.reader.library

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fruscio.reader.repository.LibraryRepository
import com.fruscio.reader.ui.states.LibraryUiState
import com.fruscio.reader.ui.states.SyncResult
import com.fruscio.reader.data.EbookEntity
import com.fruscio.reader.ui.ScreenSelectionTab
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.collections.emptyList

class LibraryViewModel(
    private val repository: LibraryRepository,
    initialSort: LibrarySort = LibrarySort.RECENT,
    private val onSortChanged: (LibrarySort) -> Unit = {}
): ViewModel() {
    private val _tag = "LibraryViewModel"
    private val _isScanning = MutableStateFlow(false)
    private val _hasPermission = MutableStateFlow(false)
    private val _booksFilterTab = MutableStateFlow(LibraryFilterTab.ALL)
    private val _screenSelectionTab = MutableStateFlow(ScreenSelectionTab.Home)
    private val _error = MutableStateFlow<String?>(null)
    private val _syncResult = MutableStateFlow<SyncResult?>(null)
    private val _expandedAuthors = MutableStateFlow<Set<String>>(emptySet())
    private val _sort = MutableStateFlow(initialSort)
    private val _query = MutableStateFlow("")

    // Sorts books without an author after every name.
    private val UNKNOWN_LAST = "\uFFFF"

    private val _filteredBooks = combine(
        repository.allBooks,
        _booksFilterTab,
        _hasPermission,
        _sort,
        _query
    ) { books, filter, permission, sort, query ->
        if (!permission) return@combine emptyList()

        val q = query.trim()
        val found = if (q.isEmpty()) books else books.filter {
            it.title.contains(q, ignoreCase = true) || it.author?.contains(q, ignoreCase = true) == true
        }
        when (filter) {
            LibraryFilterTab.ALL -> when (sort) {
                LibrarySort.RECENT -> found.sortedByDescending { it.id }
                LibrarySort.TITLE -> found.sortedBy { it.title.lowercase() }
                LibrarySort.AUTHOR -> found.sortedWith(compareBy({ it.author?.lowercase() ?: UNKNOWN_LAST }, { it.title.lowercase() }))
            }
            LibraryFilterTab.AUTHORS -> found.sortedBy { it.author ?: UNKNOWN_LAST }
            LibraryFilterTab.SERIES -> found.filter { it.series != null }.sortedWith(compareBy({ it.series!!.lowercase() }, { it.title.lowercase() }))
        }
    }

    val uiState: StateFlow<LibraryUiState> = combine(
        _filteredBooks,
        _isScanning,
        _hasPermission,
        _screenSelectionTab,
        _booksFilterTab,
        _expandedAuthors,
        _error
    ) { books, scanning, permission, screenTab, filterTab, expanded, error ->
        LibraryUiState(
            books = books,
            isScanning = scanning,
            hasPermission = permission,
            screenSelectionTab = screenTab,
            booksFilterTab = filterTab,
            expandedAuthors = expanded,
            error = error
        )
    }.combine(_syncResult) { state, sync ->
        state.copy(syncResult = sync)
    }.combine(_sort) { state, sort ->
        state.copy(sort = sort)
    }.combine(_query) { state, query ->
        state.copy(query = query)
    }.stateIn(
        scope = viewModelScope,
        // Use Eagerly so StateFlow starts collecting immediately in JVM unit tests
        // (avoids tests needing to subscribe to observe uiState updates).
        started = SharingStarted.Eagerly,
        initialValue = LibraryUiState()
    )

    fun toggleAuthorExpansion(author: String) {
        val current = _expandedAuthors.value
        _expandedAuthors.value = if (current.contains(author)) {
            current - author
        } else {
            current + author
        }
    }

    // Testing helpers: synchronous accessors for unit tests to avoid relying on flow collection timing
    fun getExpandedAuthorsForTests(): Set<String> = _expandedAuthors.value
    fun getScreenSelectionTabForTests(): ScreenSelectionTab = _screenSelectionTab.value

    fun cycleSort() {
        _sort.value = _sort.value.next()
        onSortChanged(_sort.value)
    }

    suspend fun deleteBookFile(book: EbookEntity) = repository.deleteBookFile(book)

    fun wipeLibrary() {
        _syncResult.value = null
        viewModelScope.launch { repository.wipeLibrary() }
    }

    fun onQueryChange(query: String) { _query.value = query }

    fun onFilterChange(filter: LibraryFilterTab) {
        _booksFilterTab.value = filter
    }

    fun selectScreenTab(tab: ScreenSelectionTab) {
        if (_screenSelectionTab.value == tab) return

        _screenSelectionTab.value = tab
        // ViewModel should not access UI resources; log the enum name instead of a string resource
        Log.d(_tag, "Switching to screen: ${tab.name}")

        if (tab == ScreenSelectionTab.MyBooks) {
            _booksFilterTab.value = LibraryFilterTab.ALL
        }
    }

    fun onPermissionResult(isGranted: Boolean) {
        _hasPermission.value = isGranted
    }

    // Not viewModelScope: the reader saves in onStop, and Back clears its ViewModel and cancels that scope before the write lands.
    fun saveBookPosition(bookId: Long, location: String, progression: Double) {
        saveScope.launch {
            repository.updateBookPosition(bookId, location, progression)
        }
    }

    fun resetProgress(bookId: Long) { saveScope.launch { repository.resetProgress(bookId) } }

    fun setAuthor(bookId: Long, author: String) { saveScope.launch { repository.setAuthor(bookId, author) } }

    fun markFinished(bookId: Long) { saveScope.launch { repository.markFinished(bookId) } }

    /** Undo of mark finished / reset: puts back the position the row had. */
    fun restoreProgress(book: EbookEntity) { saveScope.launch { repository.restoreProgress(book) } }

    private companion object {
        val saveScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }

    //To be used for debug of parser only, to be removed after
    fun wipeAndScanBooks() {
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteBooks()
            scanBooks()
        }
    }

    fun scanBooks() {
        Log.d(_tag, "Scanning books")

        if (_isScanning.value) {
            Log.d(_tag, "Already scanning")
            return
        }

        viewModelScope.launch {
            _isScanning.value = true

            try {
                repository.syncLibrary()
                _syncResult.value = SyncResult.Done(repository.allBooks.first().size)
                Log.d(_tag, "Library synced successfully")
            } catch (e: Exception) {
                Log.e(_tag, "Error syncing library", e)
                _error.value = e.toString()
                _syncResult.value = SyncResult.Failed
            } finally {
                _isScanning.value = false
            }
        }
    }
}

