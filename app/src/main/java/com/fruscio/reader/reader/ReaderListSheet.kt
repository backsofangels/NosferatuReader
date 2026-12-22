package com.fruscio.reader.reader

import android.app.Activity
import android.app.AlertDialog
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fruscio.reader.R
import com.fruscio.reader.ui.LocalAppColors
import com.fruscio.reader.ui.TitleFont

/** Index or bookmarks. The chapter being read is bold, in the progress colour, and the list opens on it. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ReaderListSheet(host: ReaderHost, kind: SheetKind, close: () -> Unit) {
    val colors = LocalAppColors.current
    val context = LocalContext.current
    var entries by remember { mutableStateOf(host.sheetEntries(kind)) }
    val state = rememberLazyListState((entries.indexOfFirst { it.current } - 2).coerceAtLeast(0))
    val side = dimensionResource(R.dimen.spacing_lg)

    fun confirmRemove(position: Int) {
        // The activity, not the sheet: its theme is the one that colours the reader's dialog.
        val dialog = AlertDialog.Builder(host as Activity)
            .setTitle(R.string.remove_bookmark_title)
            .setPositiveButton(R.string.remove_bookmark) { _, _ ->
                host.removeBookmark(position)
                entries = host.sheetEntries(kind)
                Toast.makeText(context, R.string.bookmark_removed, Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton(R.string.action_cancel, null)
            .show()
        dialog.window?.let { androidx.core.view.WindowCompat.getInsetsController(it, it.decorView).hide(androidx.core.view.WindowInsetsCompat.Type.statusBars()) }
    }

    Column(Modifier.fillMaxWidth().padding(vertical = dimensionResource(R.dimen.spacing_16))) {
        Text(
            stringResource(if (kind == SheetKind.TOC) R.string.toc_title else R.string.bookmarks_title),
            style = MaterialTheme.typography.headlineSmall,
            color = colors.onBg,
            modifier = Modifier.padding(start = side, end = side, bottom = dimensionResource(R.dimen.spacing_sm))
        )
        if (entries.isEmpty()) {
            Text(stringResource(R.string.bookmarks_empty_hint), color = colors.onBgMuted, modifier = Modifier.padding(side))
        }
        LazyColumn(Modifier.heightIn(max = (LocalConfiguration.current.screenHeightDp * 0.7f).dp), state = state) {
            itemsIndexed(entries) { position, entry ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(if (entry.current) colors.selectedRowBackground else colors.bg)
                        .combinedClickable(
                            onClick = { close(); host.openEntry(kind, position) },
                            onLongClick = if (kind == SheetKind.BOOKMARKS) ({ confirmRemove(position) }) else null
                        )
                        .heightIn(min = dimensionResource(R.dimen.row_min_height))
                        .padding(horizontal = side, vertical = dimensionResource(R.dimen.spacing_sm)),
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        entry.title,
                        fontFamily = TitleFont,
                        fontSize = 17.sp,
                        fontWeight = if (entry.current) FontWeight.Bold else FontWeight.Normal,
                        color = if (entry.current) colors.accent else colors.onBg,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    entry.meta?.let { Text(it, fontSize = 13.sp, color = colors.onBgMuted) }
                }
            }
        }
    }
}
