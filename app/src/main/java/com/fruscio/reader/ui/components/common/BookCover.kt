package com.fruscio.reader.ui.components.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import coil.compose.AsyncImage
import com.fruscio.reader.R
import com.fruscio.reader.data.EbookEntity
import com.fruscio.reader.ui.LocalAppColors
import com.fruscio.reader.ui.TitleFont
import com.fruscio.reader.ui.displayTitle
import java.io.File

/** Cover at 2:3; a book without one shows its title on the surface colour. */
@Composable
fun BookCover(book: EbookEntity, modifier: Modifier = Modifier) {
    val colors = LocalAppColors.current
    Box(modifier.aspectRatio(2f / 3f).clip(RoundedCornerShape(dimensionResource(R.dimen.radius_cover))).background(colors.surface)) {
        if (book.coverPath != null) {
            AsyncImage(model = File(book.coverPath), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Text(
                book.displayTitle(), modifier = Modifier.align(Alignment.Center).padding(dimensionResource(R.dimen.spacing_sm)),
                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = TitleFont),
                textAlign = TextAlign.Center, maxLines = 5, overflow = TextOverflow.Ellipsis, color = colors.onBg
            )
        }
    }
}

/** Thin bar, only for reading progress. */
@Composable
fun ProgressLine(fraction: Float, modifier: Modifier = Modifier, track: androidx.compose.ui.graphics.Color = LocalAppColors.current.progressTrack, fill: androidx.compose.ui.graphics.Color = LocalAppColors.current.accent) {
    Box(modifier.background(track)) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).fillMaxSize().background(fill))
    }
}
