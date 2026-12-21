package com.nosferatu.launcher.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.Modifier
// color handled via LocalAppColors
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.dimensionResource
import com.nosferatu.launcher.data.EbookEntity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.nosferatu.launcher.ui.components.home.HomeContinueItem
import com.nosferatu.launcher.ui.components.home.HomeReadingNowItem
import com.nosferatu.launcher.ui.components.home.HomeSection
import com.nosferatu.launcher.ui.components.common.LibraryEmptyState
import com.nosferatu.launcher.ui.components.home.TopActionBar
import com.nosferatu.launcher.ui.states.LibraryUiState
import com.nosferatu.launcher.ui.states.SyncResult
import com.nosferatu.launcher.ui.LocalAppColors

@Composable
fun HomeScreen(
    uiState: LibraryUiState,
    onOpenBook: (EbookEntity) -> Unit,
    onSyncClick: () -> Unit,
    rootPath: String = "",
    onGrantPermission: () -> Unit = {}
) {
    // Only books that really have progress, the one read last first.
    val reading = remember(uiState.books) {
        uiState.books.filter { it.progression > 0.0 && it.progression < 0.99 }.sortedByDescending { it.lastReadAt }
    }

    val toStart = remember(uiState.books) { uiState.books.filter { it.progression <= 0.0 }.sortedByDescending { it.id }.take(4) }
    val finished = remember(uiState.books) { uiState.books.filter { it.progression >= 0.99 }.sortedByDescending { it.lastReadAt }.take(4) }
    val bg = LocalAppColors.current.bg

    val bare = uiState.hasPermission && uiState.books.isNotEmpty() && uiState.syncResult != SyncResult.Failed
    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().background(bg)) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(bg)
    ) {
        if (!bare) item {
            TopActionBar(
                isScanning = uiState.isScanning,
                syncResult = uiState.syncResult,
                onSyncClick = onSyncClick
            )
        }

        if (!uiState.hasPermission || uiState.books.isEmpty()) {
            item { LibraryEmptyState(uiState.hasPermission, rootPath, onGrantPermission) }
        } else if (reading.isEmpty() && toStart.isEmpty() && finished.isEmpty()) {
            item {
                Text(
                    text = stringResource(id = com.nosferatu.launcher.R.string.home_nothing_reading),
                    modifier = Modifier.padding(dimensionResource(id = com.nosferatu.launcher.R.dimen.spacing_16)),
                    style = MaterialTheme.typography.bodyLarge,
                    color = LocalAppColors.current.onBgMuted
                )
            }
        } else if (reading.isNotEmpty()) {
            item {
                HomeSection(title = stringResource(id = com.nosferatu.launcher.R.string.continue_reading)) {
                    HomeContinueItem(book = reading.first(), onClick = { onOpenBook(reading.first()) })
                }
            }
            val others = reading.drop(1).take(4)
            if (others.isNotEmpty()) {
                item {
                    HomeSection(title = stringResource(id = com.nosferatu.launcher.R.string.other_reading)) {
                        Row(
                            modifier = Modifier.padding(horizontal = dimensionResource(id = com.nosferatu.launcher.R.dimen.spacing_16)),
                            horizontalArrangement = Arrangement.spacedBy(dimensionResource(id = com.nosferatu.launcher.R.dimen.spacing_16))
                        ) {
                            others.forEach { book -> HomeReadingNowItem(book = book, onClick = { onOpenBook(book) }) }
                        }
                    }
                }
            }
        }
        if (uiState.hasPermission && toStart.isNotEmpty()) {
            item {
                HomeSection(title = stringResource(id = com.nosferatu.launcher.R.string.home_to_start)) {
                    Row(
                        modifier = Modifier.padding(horizontal = dimensionResource(id = com.nosferatu.launcher.R.dimen.spacing_16)),
                        horizontalArrangement = Arrangement.spacedBy(dimensionResource(id = com.nosferatu.launcher.R.dimen.spacing_16))
                    ) {
                        toStart.forEach { book -> HomeReadingNowItem(book = book, showPercent = false, onClick = { onOpenBook(book) }) }
                    }
                }
            }
        }
        if (uiState.hasPermission && finished.isNotEmpty()) {
            item {
                HomeSection(title = stringResource(id = com.nosferatu.launcher.R.string.home_finished)) {
                    Row(
                        modifier = Modifier.padding(horizontal = dimensionResource(id = com.nosferatu.launcher.R.dimen.spacing_16)),
                        horizontalArrangement = Arrangement.spacedBy(dimensionResource(id = com.nosferatu.launcher.R.dimen.spacing_16))
                    ) {
                        finished.forEach { book -> HomeReadingNowItem(book = book, showPercent = false, onClick = { onOpenBook(book) }) }
                    }
                }
            }
        }
    }
    if (bare) TopActionBar(
        isScanning = uiState.isScanning, syncResult = null, onSyncClick = onSyncClick, compact = true,
        modifier = Modifier.align(androidx.compose.ui.Alignment.TopEnd)
    )
    }
}
