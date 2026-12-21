package com.nosferatu.launcher.ui.components.books

import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.background
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.dimensionResource
import coil.compose.AsyncImage
import com.nosferatu.launcher.data.EbookEntity
import java.io.File
import kotlin.math.roundToInt
import com.nosferatu.launcher.ui.LocalAppColors

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BooksScreenBookItem(
    book: EbookEntity,
    showAuthor: Boolean = true,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {}
) {
    val moreLabel = stringResource(id = com.nosferatu.launcher.R.string.cd_book_actions)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(dimensionResource(id = com.nosferatu.launcher.R.dimen.spacing_16)),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(dimensionResource(id = com.nosferatu.launcher.R.dimen.cover_width))
                .aspectRatio(2f / 3f)
                .border(dimensionResource(id = com.nosferatu.launcher.R.dimen.divider_thin), LocalAppColors.current.onBg.copy(alpha = 0.4f))
        ) {
            if (book.coverPath != null) {
                AsyncImage(
                    model = File(book.coverPath),
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(LocalAppColors.current.surface)
                        .border(dimensionResource(id = com.nosferatu.launcher.R.dimen.divider_thin), LocalAppColors.current.onBg.copy(alpha = 0.4f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = book.title,
                        modifier = Modifier.padding(dimensionResource(id = com.nosferatu.launcher.R.dimen.spacing_xs)),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                        color = LocalAppColors.current.onBg
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = dimensionResource(id = com.nosferatu.launcher.R.dimen.spacing_md))
        ) {
            Text(
                text = book.title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                color = LocalAppColors.current.onBg,
                fontSize = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            if (showAuthor) {
                if (book.author == null) {
                    Text(
                        text = stringResource(id = com.nosferatu.launcher.R.string.unknown_author),
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalAppColors.current.onBgMuted,
                        fontSize = 13.sp
                    )
                } else {
                    Text(
                        text = book.author,
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalAppColors.current.onBgMuted,
                        fontSize = 13.sp
                    )
                }
            }
            val pct = (book.progression.coerceIn(0.0, 1.0) * 100).roundToInt()
            if (pct > 0) {
                Row(Modifier.padding(top = dimensionResource(id = com.nosferatu.launcher.R.dimen.spacing_xs)), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(96.dp).height(4.dp).background(LocalAppColors.current.progressTrack)) {
                        Box(Modifier.fillMaxWidth(pct / 100f).fillMaxSize().background(LocalAppColors.current.onBg))
                    }
                    Text(
                        text = stringResource(id = com.nosferatu.launcher.R.string.read_percent_format, pct.toString()),
                        modifier = Modifier.padding(start = dimensionResource(id = com.nosferatu.launcher.R.dimen.spacing_sm)),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = LocalAppColors.current.onBg
                    )
                }
            }
        }

        Text(
            text = "⋯",
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            color = LocalAppColors.current.onBg,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .semantics { contentDescription = moreLabel }
                .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onLongClick)
                .size(dimensionResource(id = com.nosferatu.launcher.R.dimen.touch_target_min))
                .wrapContentSize(Alignment.Center)
        )
    }
}
