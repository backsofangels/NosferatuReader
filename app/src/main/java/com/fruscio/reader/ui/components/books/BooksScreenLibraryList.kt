package com.fruscio.reader.ui.components.books

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.material3.Text
import androidx.compose.ui.res.stringResource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.dimensionResource
import com.fruscio.reader.data.EbookEntity
import com.fruscio.reader.library.LibraryFilterTab
import com.fruscio.reader.ui.states.LibraryUiState
import com.fruscio.reader.ui.LocalAppColors
import com.fruscio.reader.ui.displayTitle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BooksScreenLibraryList(
    state: LibraryUiState,
    onOpenBook: (EbookEntity) -> Unit,
    onToggleAuthor: (String) -> Unit,
    onMarkFinished: (EbookEntity) -> Unit = {},
    onResetProgress: (EbookEntity) -> Unit = {},
    onFixAuthor: (EbookEntity) -> Unit = {},
    onDeleteFile: (EbookEntity) -> Unit = {}
) {
    var actionBook by remember { mutableStateOf<EbookEntity?>(null) }
    var resetBook by remember { mutableStateOf<EbookEntity?>(null) }
    resetBook?.let { book ->
        val colors = LocalAppColors.current
        AlertDialog(
            onDismissRequest = { resetBook = null },
            containerColor = colors.bg,
            title = { Text(stringResource(id = com.fruscio.reader.R.string.book_reset_confirm), color = colors.onBg) },
            text = { Text(book.displayTitle(), color = colors.onBgMuted, maxLines = 2) },
            confirmButton = { TextButton(onClick = { onResetProgress(book); resetBook = null }) { Text(stringResource(id = com.fruscio.reader.R.string.book_reset_progress), color = colors.onBg) } },
            dismissButton = { TextButton(onClick = { resetBook = null }) { Text(stringResource(id = com.fruscio.reader.R.string.cancel), color = colors.onBg) } }
        )
    }
    var deleteBook by remember { mutableStateOf<EbookEntity?>(null) }
    deleteBook?.let { book ->
        val colors = LocalAppColors.current
        AlertDialog(
            onDismissRequest = { deleteBook = null },
            containerColor = colors.bg,
            title = { Text(stringResource(id = com.fruscio.reader.R.string.book_delete_confirm), color = colors.onBg) },
            text = { Text(book.displayTitle() + "\n" + book.filePath.substringAfterLast('/'), color = colors.onBgMuted) },
            confirmButton = { TextButton(onClick = { onDeleteFile(book); deleteBook = null }) { Text(stringResource(id = com.fruscio.reader.R.string.book_delete_file), color = colors.onBg) } },
            dismissButton = { TextButton(onClick = { deleteBook = null }) { Text(stringResource(id = com.fruscio.reader.R.string.cancel), color = colors.onBg) } }
        )
    }
    actionBook?.let { book ->
        val colors = LocalAppColors.current
        ModalBottomSheet(
            onDismissRequest = { actionBook = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = colors.bg,
            contentColor = colors.onBg
        ) {
            Column(Modifier.padding(horizontal = dimensionResource(id = com.fruscio.reader.R.dimen.spacing_lg)).padding(bottom = dimensionResource(id = com.fruscio.reader.R.dimen.spacing_lg))) {
                Text(book.displayTitle(), style = MaterialTheme.typography.titleLarge, maxLines = 2)
                listOfNotNull(
                    com.fruscio.reader.R.string.book_mark_finished to onMarkFinished,
                    com.fruscio.reader.R.string.book_reset_progress to { b: EbookEntity -> resetBook = b },
                    (com.fruscio.reader.R.string.book_fix_author to onFixAuthor).takeIf { book.author?.trim()?.contains(' ') == true },
                    com.fruscio.reader.R.string.book_delete_file to { b: EbookEntity -> deleteBook = b },
                    com.fruscio.reader.R.string.cancel to { _: EbookEntity -> }
                ).forEach { (label, action) ->
                    Text(
                        text = stringResource(id = label),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = dimensionResource(id = com.fruscio.reader.R.dimen.row_min_height))
                            .clickable { action(book); actionBook = null }
                            .wrapContentHeight(Alignment.CenterVertically)
                    )
                }
            }
        }
    }

    val unknownAuthor = stringResource(id = com.fruscio.reader.R.string.unknown_author)
    val groupedBooks = remember(state.books, unknownAuthor) { state.books.groupBy { it.author ?: unknownAuthor } }
    val seriesBooks = remember(state.books) { state.books.filter { it.series != null }.groupBy { it.series!! } }

    if (state.books.isEmpty() && state.query.isNotBlank()) {
        Text(
            text = stringResource(id = com.fruscio.reader.R.string.search_empty),
            color = LocalAppColors.current.onBg.copy(alpha = 0.5f),
            modifier = Modifier.fillMaxWidth().background(LocalAppColors.current.bg).padding(dimensionResource(id = com.fruscio.reader.R.dimen.spacing_16))
        )
        return
    }

    val count: @Composable (Modifier) -> Unit = { modifier ->
        Text(
            text = androidx.compose.ui.res.pluralStringResource(com.fruscio.reader.R.plurals.sync_result_books, state.books.size, state.books.size),
            color = LocalAppColors.current.onBgMuted,
            style = MaterialTheme.typography.bodyMedium,
            modifier = modifier
        )
    }

    if (state.booksFilterTab != LibraryFilterTab.AUTHORS && state.booksFilterTab != LibraryFilterTab.SERIES) {
        val margin = dimensionResource(id = com.fruscio.reader.R.dimen.spacing_lg)
        LazyVerticalGrid(
            columns = GridCells.Adaptive(dimensionResource(id = com.fruscio.reader.R.dimen.grid_cell)),
            modifier = Modifier.fillMaxSize().background(LocalAppColors.current.bg),
            contentPadding = PaddingValues(start = margin, end = margin, top = margin),
            horizontalArrangement = Arrangement.spacedBy(margin),
            verticalArrangement = Arrangement.spacedBy(margin)
        ) {
            items(state.books, key = { it.id }) { book ->
                BooksScreenBookCell(book = book, onClick = { onOpenBook(book) }, onLongClick = { actionBook = book })
            }
            item(key = "count", span = { GridItemSpan(maxLineSpan) }) { count(Modifier.padding(bottom = margin)) }
        }
        return
    }

    LazyColumn(modifier = Modifier.fillMaxSize().background(LocalAppColors.current.bg)) {
        when (state.booksFilterTab) {
            LibraryFilterTab.AUTHORS -> {
                expandableGroup(
                    groups = groupedBooks,
                    // expandedAuthors holds the authors the user toggled: all are open until closed.
                    expandedKeys = groupedBooks.keys - state.expandedAuthors,
                    onToggle = onToggleAuthor,
                    headerContent = { author, isExpanded ->
                        BooksScreenAuthorItem (
                            author = author,
                            bookCount = groupedBooks[author]?.size ?: 0,
                            isExpanded = isExpanded,
                            onToggle = { onToggleAuthor(author) }
                        )
                    },
                    itemContent = { book ->
                        BooksScreenBookItem(
                            book = book,
                            showAuthor = false,
                            onClick = { onOpenBook(book) },
                            onLongClick = { actionBook = book }
                        )
                    },
                    // An author with one book: the row alone, with the author under the title, no header to open.
                    singleContent = { book ->
                        BooksScreenBookItem(
                            book = book,
                            showAuthor = true,
                            authorFirst = true,
                            onClick = { onOpenBook(book) },
                            onLongClick = { actionBook = book }
                        )
                    }
                )
            }

            else -> {
                expandableGroup(
                    groups = seriesBooks,
                    expandedKeys = seriesBooks.keys - state.expandedAuthors,
                    onToggle = onToggleAuthor,
                    headerContent = { series, isExpanded ->
                        BooksScreenAuthorItem(author = series, raw = true, bookCount = seriesBooks[series]?.size ?: 0, isExpanded = isExpanded, onToggle = { onToggleAuthor(series) })
                    },
                    itemContent = { book ->
                        BooksScreenBookItem(book = book, showAuthor = true, onClick = { onOpenBook(book) }, onLongClick = { actionBook = book })
                    }
                )
            }

        }
        item(key = "count") { count(Modifier.padding(dimensionResource(id = com.fruscio.reader.R.dimen.spacing_lg))) }
    }
}

// --- EXTENSIONS ---

/**
 * Handles the rendering logic for expandable groups (e.g., Authors, Genres, Formats).
 * Provides a reusable pattern for displaying headers with collapsible content within a LazyList.
 */
private fun <T> LazyListScope.expandableGroup(
    groups: Map<String, List<T>>,
    expandedKeys: Set<String>,
    onToggle: (String) -> Unit,
    headerContent: @Composable (String, Boolean) -> Unit,
    itemContent: @Composable (T) -> Unit,
    singleContent: (@Composable (T) -> Unit)? = null
) {
    val groupEntries = groups.entries.toList()

    groupEntries.forEachIndexed { groupIndex, (key, items) ->

        if (singleContent != null && items.size == 1) {
            item(key = "single_$key") { singleContent(items[0]) }
            if (groupIndex < groupEntries.size - 1) item(key = "div_$key") { ListDivider() }
            return@forEachIndexed
        }

        item(key = "header_$key") {
            headerContent(key, expandedKeys.contains(key))
        }

        if (expandedKeys.contains(key)) {
            itemsIndexed(items) { itemIndex, item ->
                itemContent(item)
                if (itemIndex < items.size - 1) {
                    ListDivider()
                }
            }
        }

        if (groupIndex < groupEntries.size - 1) {
            item {
                ListDivider()
            }
        }
    }
}

@Composable
private fun ListDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(dimensionResource(id = com.fruscio.reader.R.dimen.divider_thin))
            .padding(horizontal = dimensionResource(id = com.fruscio.reader.R.dimen.spacing_16))
    ) {
        HorizontalDivider(
            modifier = Modifier
                .fillMaxWidth(0.9f)
                .align(Alignment.Center),
            thickness = dimensionResource(id = com.fruscio.reader.R.dimen.divider_thin),
            color = LocalAppColors.current.divider
        )
    }
}