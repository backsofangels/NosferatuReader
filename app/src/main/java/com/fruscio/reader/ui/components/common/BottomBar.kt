package com.fruscio.reader.ui.components.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.fruscio.reader.R
import com.fruscio.reader.ui.LocalAppColors
import com.fruscio.reader.ui.ScreenSelectionTab

/** Text tabs, the selected one underlined: a bar at the bottom. */
@Composable
fun BottomBar(
    selectedTab: ScreenSelectionTab,
    onTabSelected: (ScreenSelectionTab) -> Unit
) {
    val colors = LocalAppColors.current
    Column(Modifier.background(colors.bg)) {
        Box(Modifier.fillMaxWidth().height(dimensionResource(R.dimen.divider_1)).background(colors.divider))
        Row(Modifier.fillMaxWidth()) {
            ScreenSelectionTab.entries.forEach { tab ->
                NavTab(tab, tab == selectedTab, Modifier.weight(1f), onTabSelected)
            }
        }
    }
}

@Composable
private fun NavTab(tab: ScreenSelectionTab, selected: Boolean, modifier: Modifier, onClick: (ScreenSelectionTab) -> Unit) {
    val colors = LocalAppColors.current
    Box(
        modifier.heightIn(min = dimensionResource(R.dimen.row_min_height)).selectable(selected = selected, role = Role.Tab) { onClick(tab) },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = stringResource(tab.labelRes),
            style = MaterialTheme.typography.titleSmall,
            color = if (selected) colors.onBg else colors.onBgMuted,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.underline(selected, colors.onBg).padding(vertical = dimensionResource(R.dimen.spacing_sm))
        )
    }
}

/** A line under the content that takes no layout space, so selecting a tab moves nothing. */
fun Modifier.underline(show: Boolean, color: androidx.compose.ui.graphics.Color) = drawBehind {
    if (show) drawRect(color, topLeft = Offset(0f, size.height - 2 * density), size = Size(size.width, 2 * density))
}
