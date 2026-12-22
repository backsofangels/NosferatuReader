package com.fruscio.reader.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import com.fruscio.reader.R
import com.fruscio.reader.library.FontCatalog
import com.fruscio.reader.library.LibraryConfig
import com.fruscio.reader.ui.LocalAppColors
import com.fruscio.reader.ui.TitleFont

/** A rounded, outlined block: the miniature of a page. */
@Composable
private fun PageCard(height: Int?, content: @Composable BoxScope.() -> Unit) {
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(dimensionResource(R.dimen.radius_button))
    Box(
        Modifier.fillMaxWidth().padding(vertical = dimensionResource(R.dimen.spacing_sm))
            .then(if (height != null) Modifier.height(height.dp) else Modifier)
            .clip(shape).background(colors.bg).border(dimensionResource(R.dimen.divider_1), colors.divider, shape),
        content = content
    )
}

private val Int.dp get() = androidx.compose.ui.unit.Dp(this.toFloat())

/** The page as the reader will set it: font, size, line spacing, weight and side margins. */
@Composable
fun PagePreview(config: LibraryConfig) {
    val context = LocalContext.current
    val family = FontCatalog.typeface(context, config.fontChoice.toInt())?.let { FontFamily(it) } ?: FontFamily.Serif
    val size = 16 * config.fontSizeScale
    PageCard(null) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            Text(
                stringResource(R.string.font_preview_sample), fontFamily = family, fontSize = size.sp, lineHeight = (size * 1.17f * config.lineSpacing).sp,
                fontWeight = if (config.forceBold) FontWeight.Bold else FontWeight.Normal, color = LocalAppColors.current.onBg,
                maxLines = 3, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = maxWidth * config.sideMargin, vertical = dimensionResource(R.dimen.spacing_md))
            )
        }
    }
}

@Composable
fun StatusBarPreview(config: LibraryConfig) {
    val colors = LocalAppColors.current
    PageCard(112) {
        val small = MaterialTheme.typography.bodySmall
        val pad = Modifier.padding(dimensionResource(R.dimen.spacing_md))
        if (config.statusClock) Text("12:00", style = small, color = colors.onBg, modifier = pad.align(Alignment.TopStart))
        if (config.statusBattery) Text("80%", style = small, color = colors.onBg, modifier = pad.align(Alignment.TopEnd))
        val footer = listOfNotNull(stringResource(R.string.preview_book_title).takeIf { config.statusTitle }, "33%".takeIf { config.statusPercent }).joinToString(" · ")
        Text(footer, style = small.copy(fontFamily = TitleFont), color = colors.onBgMuted, modifier = pad.align(Alignment.BottomCenter))
    }
}

/** Same geometry as `PageLogic.tapZone`: a centred block opens the menu, each half outside it turns the page. */
@Composable
fun TapZonePreview(config: LibraryConfig) {
    val colors = LocalAppColors.current
    val previous = stringResource(R.string.zone_previous)
    val next = stringResource(R.string.zone_next)
    PageCard(180) {
        val style = MaterialTheme.typography.bodyMedium
        Row(Modifier.fillMaxSize()) {
            listOf(if (config.invertTouches) next else previous, if (config.invertTouches) previous else next).forEachIndexed { i, label ->
                Text(
                    label, style = style, color = colors.onBgMuted, textAlign = if (i == 0) TextAlign.Start else TextAlign.End,
                    modifier = Modifier.weight(1f).align(Alignment.Bottom).padding(dimensionResource(R.dimen.spacing_md))
                )
            }
        }
        Box(
            Modifier.align(Alignment.Center).fillMaxSize(config.tapCenter)
                .background(colors.surface).border(dimensionResource(R.dimen.divider_1), colors.onBgMuted),
            contentAlignment = Alignment.Center
        ) { Text(stringResource(R.string.zone_menu), style = style, color = colors.onBg, textAlign = TextAlign.Center) }
    }
}
