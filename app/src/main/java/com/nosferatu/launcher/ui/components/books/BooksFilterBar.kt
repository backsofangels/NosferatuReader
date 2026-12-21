package com.nosferatu.launcher.ui.components.books

import androidx.compose.foundation.background
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.text.font.FontFamily
import com.nosferatu.launcher.ui.components.fontsettings.FontChip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.nosferatu.launcher.R
import com.nosferatu.launcher.library.LibraryFilterTab
import com.nosferatu.launcher.ui.LocalAppColors
import com.nosferatu.launcher.ui.states.LibraryUiState

@Composable
fun BooksFilterBar(
    uiState: LibraryUiState,
    filter: LibraryFilterTab,
    onFilterChange: (LibraryFilterTab) -> Unit,
    onSortClick: () -> Unit,
    onQueryChange: (String) -> Unit,
    status: StatusFilter = StatusFilter.ALL,
    onStatusChange: (StatusFilter) -> Unit = {}
) {
    val colors = LocalAppColors.current
    var searching by remember { mutableStateOf(uiState.query.isNotEmpty()) }
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    androidx.compose.runtime.LaunchedEffect(searching) { if (searching) focus.requestFocus() }
    Column(modifier = Modifier.background(colors.bg)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = dimensionResource(id = R.dimen.touch_target_min))
                .padding(horizontal = dimensionResource(id = R.dimen.spacing_16), vertical = dimensionResource(id = R.dimen.spacing_sm)),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(dimensionResource(id = R.dimen.spacing_20))
        ) {
            BooksScreenFilterTabItem(stringResource(id = R.string.tab_books), filter == LibraryFilterTab.ALL, onClick = { onFilterChange(LibraryFilterTab.ALL) })
            BooksScreenFilterTabItem(stringResource(id = R.string.tab_authors), filter == LibraryFilterTab.AUTHORS, onClick = { onFilterChange(LibraryFilterTab.AUTHORS) })
            // Series only when some book declares one (calibre:series or an EPUB3 collection).
            if (filter == LibraryFilterTab.SERIES || uiState.books.any { it.series != null }) {
                BooksScreenFilterTabItem(stringResource(id = R.string.tab_series), filter == LibraryFilterTab.SERIES, onClick = { onFilterChange(LibraryFilterTab.SERIES) })
            }
            Spacer(modifier = Modifier.weight(1f))
            // The author tab is always ordered by author; the sort button is for the plain list.
            if (filter == LibraryFilterTab.ALL) {
                Text(
                    text = stringResource(id = R.string.sort_label, stringResource(id = uiState.sort.labelRes)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onBgMuted,
                    modifier = Modifier.clickable { onSortClick() }
                )
            }
            Icon(
                painter = painterResource(id = R.drawable.ic_search),
                contentDescription = stringResource(id = R.string.cd_search),
                tint = colors.onBg,
                modifier = Modifier
                    .size(24.dp)
                    .clickable {
                        searching = !searching
                        if (!searching) onQueryChange("")
                    }
            )
        }
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = dimensionResource(id = R.dimen.spacing_16), vertical = dimensionResource(id = R.dimen.spacing_xs)),
            horizontalArrangement = Arrangement.spacedBy(dimensionResource(id = R.dimen.spacing_sm))
        ) {
            StatusFilter.entries.forEach { f ->
                FontChip(stringResource(id = f.labelRes), FontFamily.Default, f == status, compact = true) { onStatusChange(f) }
            }
        }
        if (searching) {
            Box(modifier = Modifier.fillMaxWidth().padding(horizontal = dimensionResource(id = R.dimen.spacing_16), vertical = 8.dp)) {
                BasicTextField(
                    value = uiState.query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onBg),
                    cursorBrush = SolidColor(colors.onBg),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus)
                )
                if (uiState.query.isEmpty()) {
                    Text(text = stringResource(id = R.string.search_hint), style = MaterialTheme.typography.bodyLarge, color = colors.onBg.copy(alpha = 0.4f))
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(dimensionResource(id = R.dimen.divider_1))
                .background(colors.onBg.copy(alpha = 0.3f))
        )
    }
}


/** Quick filter of the Library list by reading state. Not saved: it resets with the app. */
enum class StatusFilter(val labelRes: Int) {
    ALL(R.string.filter_all), READING(R.string.filter_reading), UNREAD(R.string.filter_unread), FINISHED(R.string.filter_finished);

    fun matches(book: com.nosferatu.launcher.data.EbookEntity): Boolean = when (this) {
        ALL -> true
        READING -> book.progression > 0.0 && book.progression < 0.99
        UNREAD -> book.progression <= 0.0
        FINISHED -> book.progression >= 0.99
    }
}
