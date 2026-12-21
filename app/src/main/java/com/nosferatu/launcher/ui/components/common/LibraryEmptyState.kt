package com.nosferatu.launcher.ui.components.common

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nosferatu.launcher.R
import com.nosferatu.launcher.ui.LocalAppColors

/** Home and Library with nothing to show: without file access it asks for it, otherwise it says where the books are searched. */
@Composable
fun LibraryEmptyState(hasPermission: Boolean, rootPath: String, onGrantPermission: () -> Unit) {
    val colors = LocalAppColors.current
    val pad = dimensionResource(id = R.dimen.spacing_16)
    Column(Modifier.fillMaxWidth().padding(pad), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(dimensionResource(id = R.dimen.spacing_sm))) {
        Text(
            text = stringResource(id = if (hasPermission) R.string.library_empty_title else R.string.permission_needed_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = colors.onBg
        )
        Text(
            text = if (hasPermission) stringResource(id = R.string.library_empty_body, rootPath) else stringResource(id = R.string.permission_needed_body),
            style = MaterialTheme.typography.bodyLarge,
            color = colors.onBgMuted
        )
        if (!hasPermission) {
            Text(
                text = stringResource(id = R.string.permission_grant),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = colors.onBg,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, colors.onBg)
                    .clickable(role = Role.Button) { onGrantPermission() }
                    .heightIn(min = dimensionResource(id = R.dimen.touch_target_min))
                    .wrapContentHeight(Alignment.CenterVertically)
            )
        }
    }
}
