package com.fruscio.reader.ui.components.home

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.fruscio.reader.R
import com.fruscio.reader.ui.LocalAppColors
import com.fruscio.reader.ui.states.SyncResult

@Composable
fun TopActionBar(
    isScanning: Boolean,
    syncResult: SyncResult?,
    onSyncClick: () -> Unit,
    // Only the icon, floating over the content: no bar of its own when the Home has books to show.
    compact: Boolean = false,
    modifier: Modifier = Modifier,
    tint: androidx.compose.ui.graphics.Color? = null
) {
    val transition = rememberInfiniteTransition(label = "sync_rotation")
    val rotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rotation"
    )

    val colors = LocalAppColors.current
    val content = tint ?: colors.onBg
    val label = stringResource(id = if (isScanning) R.string.button_sync_busy else R.string.button_sync)

    Column(
        modifier = if (compact) modifier else modifier
            .fillMaxWidth()
            .background(colors.bg)
    ) {
        Row(
            modifier = (if (compact) Modifier else Modifier.fillMaxWidth())
                .heightIn(min = dimensionResource(id = R.dimen.touch_target_min))
                .clickable(enabled = !isScanning, role = Role.Button, onClick = onSyncClick)
                .padding(horizontal = dimensionResource(id = R.dimen.spacing_16)),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_sync_icon),
                contentDescription = label,
                modifier = Modifier
                    .size(dimensionResource(id = R.dimen.icon_small))
                    .rotate(if (isScanning) rotation else 0f),
                tint = content
            )
            Text(
                text = label,
                modifier = Modifier.padding(start = dimensionResource(id = R.dimen.spacing_sm)),
                style = MaterialTheme.typography.labelLarge,
                color = content
            )
        }
        // Only a failure is worth a line: the count of books is on the Library.
        val result = syncResult?.takeUnless { compact || isScanning || it is SyncResult.Done }
        if (result != null) {
            Text(
                text = when (result) {
                    is SyncResult.Done -> pluralStringResource(R.plurals.sync_result_books, result.bookCount, result.bookCount)
                    SyncResult.Failed -> stringResource(R.string.sync_failed)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = dimensionResource(id = R.dimen.spacing_16), end = dimensionResource(id = R.dimen.spacing_16), bottom = dimensionResource(id = R.dimen.spacing_sm)),
                textAlign = TextAlign.End,
                style = MaterialTheme.typography.labelMedium,
                color = colors.onBgMuted
            )
        }
        if (!compact) HorizontalDivider(
            modifier = Modifier.fillMaxWidth(),
            thickness = dimensionResource(id = R.dimen.divider_thin),
            color = colors.divider
        )
    }
}
