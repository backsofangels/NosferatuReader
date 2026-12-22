package com.fruscio.reader.ui.components.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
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
import com.fruscio.reader.ui.rememberCoverFieldColor
import kotlin.math.roundToInt

private fun percent(book: EbookEntity) = (book.progression.coerceIn(0.0, 1.0) * 100).roundToInt()

// A huge book can be started and still round to 0%: say "just started", not "0%".
@Composable
private fun percentLabel(pct: Int) = if (pct == 0) stringResource(R.string.just_started) else stringResource(R.string.read_percent_format, pct.toString())

// Ochre of the dark theme: the only one light enough to read on a darkened field.
private val FieldProgress = Color(0xFFD3A84A)

/**
 * The book to pick up again, on a field coloured from its cover. The whole field opens the book.
 * [top] sits in the upper right corner (the sync button).
 */
@Composable
fun HomeContinueItem(book: EbookEntity, onClick: () -> Unit, modifier: Modifier = Modifier, coverWidth: androidx.compose.ui.unit.Dp, top: @Composable (Color) -> Unit = {}) {
    val dark = LocalAppColors.current.bg.luminance() < 0.2f
    val field = rememberCoverFieldColor(book.coverPath, dark)
    val text = if (dark) Color(0xFFE8E6E1) else Color.White
    val pct = percent(book)
    Column(
        modifier.background(field).clickable(onClick = onClick)
            .padding(start = dimensionResource(R.dimen.spacing_lg), end = dimensionResource(R.dimen.spacing_lg), bottom = dimensionResource(R.dimen.spacing_xl)),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.fillMaxWidth().heightIn(min = dimensionResource(R.dimen.touch_target_min)), contentAlignment = Alignment.CenterEnd) { top(text) }
        BookCover(book, Modifier.width(coverWidth).padding(top = dimensionResource(R.dimen.spacing_sm)))
        Text(
            book.displayTitle(), style = MaterialTheme.typography.headlineSmall, color = text, textAlign = TextAlign.Center,
            maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = dimensionResource(R.dimen.spacing_16))
        )
        Text(
            book.author?.displayAuthor() ?: stringResource(R.string.unknown_author), style = MaterialTheme.typography.bodyLarge,
            color = text.copy(alpha = 0.85f), textAlign = TextAlign.Center, modifier = Modifier.padding(top = dimensionResource(R.dimen.spacing_xs))
        )
        ProgressLine(
            pct / 100f, Modifier.padding(top = dimensionResource(R.dimen.spacing_16)).widthIn(max = dimensionResource(R.dimen.home_progress_max)).fillMaxWidth().height(dimensionResource(R.dimen.progress_thick)),
            track = text.copy(alpha = 0.25f), fill = FieldProgress
        )
        Text(percentLabel(pct), style = MaterialTheme.typography.bodyMedium, color = text, modifier = Modifier.padding(top = dimensionResource(R.dimen.spacing_sm)))
        Box(
            Modifier
                .padding(top = dimensionResource(R.dimen.spacing_16))
                .clip(RoundedCornerShape(dimensionResource(R.dimen.radius_button)))
                .background(text)
                .clickable(role = Role.Button, onClick = onClick)
                .heightIn(min = dimensionResource(R.dimen.touch_target_min))
                .padding(horizontal = dimensionResource(R.dimen.spacing_xl)),
            contentAlignment = Alignment.Center
        ) { Text(stringResource(R.string.button_continue), style = MaterialTheme.typography.titleMedium, color = field) }
    }
}

/** A book on a shelf: cover, title and, for one already started, how far it is. */
@Composable
fun HomeReadingNowItem(modifier: Modifier = Modifier, book: EbookEntity, showPercent: Boolean = true, onClick: () -> Unit) {
    val colors = LocalAppColors.current
    Column(modifier.width(dimensionResource(R.dimen.home_other_cover)).clickable(onClick = onClick)) {
        BookCover(book, Modifier.fillMaxWidth())
        Text(
            book.displayTitle(), style = MaterialTheme.typography.bodyMedium.copy(fontFamily = TitleFont), maxLines = 2, overflow = TextOverflow.Ellipsis,
            color = colors.onBg, modifier = Modifier.padding(top = dimensionResource(R.dimen.spacing_sm))
        )
        if (showPercent) {
            ProgressLine(percent(book) / 100f, Modifier.padding(top = dimensionResource(R.dimen.spacing_xs)).fillMaxWidth().height(dimensionResource(R.dimen.progress_thin)))
            Text(percentLabel(percent(book)), style = MaterialTheme.typography.bodySmall, color = colors.onBgMuted, modifier = Modifier.padding(top = dimensionResource(R.dimen.spacing_xs)))
        }
    }
}
