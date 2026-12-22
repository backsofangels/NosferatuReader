package com.fruscio.reader.ui.components.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.fruscio.reader.R
import com.fruscio.reader.data.EbookEntity
import com.fruscio.reader.ui.LocalAppColors
import com.fruscio.reader.ui.displayTitle
import com.fruscio.reader.ui.displayAuthor
import java.io.File
import kotlin.math.roundToInt

private fun percent(book: EbookEntity) = (book.progression.coerceIn(0.0, 1.0) * 100).roundToInt()

@Composable
private fun Cover(book: EbookEntity, modifier: Modifier) {
    val colors = LocalAppColors.current
    Box(modifier.aspectRatio(2f / 3f).border(1.dp, colors.onBg.copy(alpha = 0.5f))) {
        if (book.coverPath != null) {
            AsyncImage(model = File(book.coverPath), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Text(book.displayTitle(), modifier = Modifier.padding(12.dp).align(Alignment.Center), fontSize = 14.sp, textAlign = TextAlign.Center, color = colors.onBg)
        }
    }
}

/** The book to pick up again: big cover, title, a progress bar and one button. */
@Composable
fun HomeContinueItem(book: EbookEntity, onClick: () -> Unit) {
    val colors = LocalAppColors.current
    val pct = percent(book)
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = dimensionResource(R.dimen.spacing_16)),
        horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.spacing_lg))
    ) {
        Cover(book, Modifier.width(dimensionResource(R.dimen.home_continue_cover)))
        Column(Modifier.weight(1f).align(Alignment.CenterVertically)) {
            Text(book.displayTitle(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = colors.onBg, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Text(book.author?.displayAuthor() ?: stringResource(R.string.unknown_author), style = MaterialTheme.typography.bodyLarge, color = colors.onBgMuted, modifier = Modifier.padding(top = dimensionResource(R.dimen.spacing_xs)))
            Box(Modifier.padding(top = dimensionResource(R.dimen.spacing_16)).fillMaxWidth().height(4.dp).background(colors.progressTrack)) {
                Box(Modifier.fillMaxWidth(pct / 100f).fillMaxHeight().background(colors.onBg))
            }
            Text(if (pct == 0) stringResource(R.string.just_started) else stringResource(R.string.read_percent_format, pct.toString()), fontSize = 14.sp, color = colors.onBg, modifier = Modifier.padding(top = dimensionResource(R.dimen.spacing_xs)))
            Box(
                Modifier
                    .padding(top = dimensionResource(R.dimen.spacing_16))
                    .heightIn(min = dimensionResource(R.dimen.touch_target_min))
                    .border(1.dp, colors.onBg)
                    .padding(horizontal = dimensionResource(R.dimen.spacing_lg)),
                contentAlignment = Alignment.Center
            ) { Text(stringResource(R.string.button_continue), fontWeight = FontWeight.Bold, color = colors.onBg) }
        }
    }
}

@Composable
fun HomeReadingNowItem(modifier: Modifier = Modifier, book: EbookEntity, showPercent: Boolean = true, onClick: () -> Unit) {
    Column(modifier.width(dimensionResource(R.dimen.home_other_cover)).clickable(onClick = onClick).padding(4.dp)) {
        Cover(book, Modifier.fillMaxWidth())
        if (!showPercent) Text(
            book.displayTitle(), fontSize = 13.sp, maxLines = 3, overflow = TextOverflow.Ellipsis,
            color = LocalAppColors.current.onBg, modifier = Modifier.padding(top = 8.dp)
        ) else Text(
            stringResource(R.string.read_percent_format, percent(book).toString()),
            fontSize = 13.sp, color = LocalAppColors.current.onBg, modifier = Modifier.padding(top = 8.dp)
        )
    }
}
