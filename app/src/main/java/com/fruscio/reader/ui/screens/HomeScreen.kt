package com.fruscio.reader.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.Modifier
// color handled via LocalAppColors
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.dimensionResource
import com.fruscio.reader.data.EbookEntity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.fruscio.reader.ui.components.home.HomeContinueItem
import com.fruscio.reader.ui.components.home.HomeReadingNowItem
import com.fruscio.reader.ui.components.home.HomeSection
import com.fruscio.reader.ui.components.common.LibraryEmptyState
import com.fruscio.reader.ui.components.home.TopActionBar
import com.fruscio.reader.ui.states.LibraryUiState
import com.fruscio.reader.ui.states.SyncResult
import com.fruscio.reader.ui.LocalAppColors
import com.fruscio.reader.ui.components.books.StatusFilter
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalConfiguration
import com.fruscio.reader.R

@Composable
fun HomeScreen(
    uiState: LibraryUiState,
    onOpenBook: (EbookEntity) -> Unit,
    onSyncClick: () -> Unit,
    rootPath: String = "",
    onGrantPermission: () -> Unit = {},
    onOpenLibrary: (com.fruscio.reader.ui.components.books.StatusFilter) -> Unit = {}
) {
    // Only books that really have progress, the one read last first.
    val reading = remember(uiState.books) {
        uiState.books.filter { it.progression > 0.0 && it.progression < 0.99 }.sortedByDescending { it.lastReadAt }
    }

    val toStart = remember(uiState.books) { uiState.books.filter { it.progression <= 0.0 }.sortedByDescending { it.id } }
    val finished = remember(uiState.books) { uiState.books.filter { it.progression >= 0.99 }.sortedByDescending { it.lastReadAt } }
    val colors = LocalAppColors.current
    val hero = reading.firstOrNull()?.takeIf { uiState.hasPermission }
    // Without a failure to report, sync is only an icon and a word in a corner.
    val bare = uiState.hasPermission && uiState.books.isNotEmpty() && uiState.syncResult != SyncResult.Failed
    val configuration = LocalConfiguration.current
    val coverWidth = (configuration.screenWidthDp * 0.4f).dp.coerceAtMost(260.dp)

    val heroItem: @Composable (Modifier) -> Unit = { modifier ->
        hero?.let { book ->
            HomeContinueItem(book, { onOpenBook(book) }, modifier, coverWidth) { tint ->
                if (bare) TopActionBar(isScanning = uiState.isScanning, syncResult = null, onSyncClick = onSyncClick, compact = true, tint = tint)
            }
        }
    }

    val shelves: LazyListScope.() -> Unit = {
        if (!uiState.hasPermission || uiState.books.isEmpty()) {
            item { LibraryEmptyState(uiState.hasPermission, rootPath, onGrantPermission) }
        }
        if (uiState.hasPermission) {
            shelf(R.string.other_reading, reading.drop(1), true, onOpenBook) { onOpenLibrary(StatusFilter.READING) }
            shelf(R.string.home_to_start, toStart, false, onOpenBook) { onOpenLibrary(StatusFilter.UNREAD) }
            shelf(R.string.home_finished, finished, false, onOpenBook) { onOpenLibrary(StatusFilter.FINISHED) }
        }
        if (bare) item {
            Text(
                text = pluralStringResource(R.plurals.sync_result_books, uiState.books.size, uiState.books.size) + " · " +
                    stringResource(R.string.home_stats, reading.size, finished.size),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onBgMuted,
                modifier = Modifier.padding(dimensionResource(R.dimen.spacing_lg))
            )
        }
    }

    Column(Modifier.fillMaxSize().background(colors.bg)) {
        if (!bare) TopActionBar(isScanning = uiState.isScanning, syncResult = uiState.syncResult, onSyncClick = onSyncClick)
        LazyColumn(Modifier.fillMaxSize()) {
            if (bare && hero == null) item {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                    TopActionBar(isScanning = uiState.isScanning, syncResult = null, onSyncClick = onSyncClick, compact = true)
                }
            }
            if (hero != null) item { heroItem(Modifier.fillMaxWidth()) }
            shelves()
        }
    }
}

private fun LazyListScope.shelf(title: Int, books: List<EbookEntity>, showPercent: Boolean, onOpenBook: (EbookEntity) -> Unit, onHeader: () -> Unit) {
    if (books.isEmpty()) return
    item {
        HomeSection(title = stringResource(title), onClick = onHeader) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = dimensionResource(R.dimen.spacing_lg)),
                horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.spacing_16))
            ) {
                items(books, key = { it.id }) { book -> HomeReadingNowItem(book = book, showPercent = showPercent, onClick = { onOpenBook(book) }) }
            }
        }
    }
}
