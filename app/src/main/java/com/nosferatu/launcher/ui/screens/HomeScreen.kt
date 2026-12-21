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
import com.nosferatu.launcher.ui.components.home.TopActionBar
import com.nosferatu.launcher.ui.states.LibraryUiState
import com.nosferatu.launcher.ui.LocalAppColors

@Composable
fun HomeScreen(
    uiState: LibraryUiState,
    onOpenBook: (EbookEntity) -> Unit,
    onSyncClick: () -> Unit
) {
    // Only books that really have progress, the one read last first.
    val reading = remember(uiState.books) {
        uiState.books.filter { it.progression > 0.0 && it.progression < 0.99 }.sortedByDescending { it.lastReadAt }
    }

    val bg = LocalAppColors.current.bg

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(bg)
    ) {
        item {
            TopActionBar(
                isScanning = uiState.isScanning,
                syncResult = uiState.syncResult,
                onSyncClick = onSyncClick
            )
        }

        if (reading.isEmpty()) {
            item {
                Text(
                    text = stringResource(id = com.nosferatu.launcher.R.string.home_nothing_reading),
                    modifier = Modifier.padding(dimensionResource(id = com.nosferatu.launcher.R.dimen.spacing_16)),
                    style = MaterialTheme.typography.bodyLarge,
                    color = LocalAppColors.current.onBgMuted
                )
            }
        } else {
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
    }
}
