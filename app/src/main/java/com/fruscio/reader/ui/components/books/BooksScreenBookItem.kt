package com.fruscio.reader.ui.components.books

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.fruscio.reader.R
import com.fruscio.reader.data.EbookEntity
import com.fruscio.reader.ui.LocalAppColors
import com.fruscio.reader.ui.TitleFont
import com.fruscio.reader.ui.components.common.BookCover
import com.fruscio.reader.ui.components.common.ProgressLine
import com.fruscio.reader.ui.displayAuthor
import com.fruscio.reader.ui.displayTitle
import kotlin.math.roundToInt

/** A row of the Authors and Series lists. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BooksScreenBookItem(
    book: EbookEntity,
    showAuthor: Boolean = true,
    // Authors tab: the author leads, the title is the line under it.
    authorFirst: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {}
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = dimensionResource(R.dimen.spacing_lg), vertical = dimensionResource(R.dimen.spacing_md)),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BookCover(book, Modifier.width(dimensionResource(R.dimen.cover_width)))
        Column(Modifier.weight(1f).padding(horizontal = dimensionResource(R.dimen.spacing_16))) {
            val author = book.author?.displayAuthor() ?: stringResource(R.string.unknown_author)
            Title(if (authorFirst) author else book.displayTitle())
            if (authorFirst) Subtitle(book.displayTitle()) else if (showAuthor) Subtitle(author)
            Progress(book, Modifier.padding(top = dimensionResource(R.dimen.spacing_xs)).width(dimensionResource(R.dimen.row_progress_width)))
        }
        MoreButton(onLongClick)
    }
}

/** A book of the grid: cover, title, author, menu. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BooksScreenBookCell(book: EbookEntity, onClick: () -> Unit, onLongClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onLongClick)) {
        BookCover(book, Modifier.fillMaxWidth())
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f).padding(top = dimensionResource(R.dimen.spacing_sm))) {
                Title(book.displayTitle(), lines = 2)
                Subtitle(book.author?.displayAuthor() ?: stringResource(R.string.unknown_author))
            }
            MoreButton(onLongClick)
        }
        Progress(book, Modifier.padding(top = dimensionResource(R.dimen.spacing_xs)).fillMaxWidth())
    }
}

@Composable
private fun Title(text: String, lines: Int = 1) = Text(
    text, style = MaterialTheme.typography.bodyLarge.copy(fontFamily = TitleFont), color = LocalAppColors.current.onBg,
    maxLines = lines, overflow = TextOverflow.Ellipsis
)

@Composable
private fun Subtitle(text: String) = Text(
    text, style = MaterialTheme.typography.bodySmall, color = LocalAppColors.current.onBgMuted,
    maxLines = 1, overflow = TextOverflow.Ellipsis
)

/** Only for a started book. A huge one can round to 0%: show it as under 1%, not as untouched. */
@Composable
private fun Progress(book: EbookEntity, modifier: Modifier) {
    if (book.progression <= 0.0) return
    val pct = (book.progression.coerceIn(0.0, 1.0) * 100).roundToInt()
    Column(modifier) {
        ProgressLine(maxOf(pct / 100f, 0.03f), Modifier.fillMaxWidth().height(dimensionResource(R.dimen.progress_thin)))
        Text(
            stringResource(R.string.read_percent_format, if (pct == 0) "<1" else pct.toString()),
            style = MaterialTheme.typography.bodySmall, color = LocalAppColors.current.onBgMuted,
            modifier = Modifier.padding(top = dimensionResource(R.dimen.spacing_xs))
        )
    }
}

@Composable
private fun MoreButton(onClick: () -> Unit) {
    val label = stringResource(R.string.cd_book_actions)
    Text(
        text = "⋯",
        style = MaterialTheme.typography.titleLarge,
        color = LocalAppColors.current.onBgMuted,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .semantics { contentDescription = label }
            .clickable(role = Role.Button, onClick = onClick)
            .size(dimensionResource(R.dimen.touch_target_min))
            .wrapContentSize(Alignment.Center)
    )
}
