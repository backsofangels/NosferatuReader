package com.nosferatu.launcher.ui.components.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.dimensionResource
import com.nosferatu.launcher.ui.LocalAppColors

@Composable
fun HomeSection(
    title: String,
    modifier: Modifier = Modifier,
    // When set, the header opens the Library on that list.
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = dimensionResource(id = com.nosferatu.launcher.R.dimen.spacing_lg))
    ) {
        androidx.compose.foundation.layout.Row(
            modifier = (if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .fillMaxWidth()
                .padding(start = dimensionResource(id = com.nosferatu.launcher.R.dimen.spacing_16), end = dimensionResource(id = com.nosferatu.launcher.R.dimen.spacing_16), bottom = dimensionResource(id = com.nosferatu.launcher.R.dimen.spacing_sm)),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween
        ) {
            Text(
                text = title.uppercase(),
                style = MaterialTheme.typography.labelLarge,
                color = LocalAppColors.current.onBg
            )
            if (onClick != null) Text(text = "›", style = MaterialTheme.typography.titleMedium, color = LocalAppColors.current.onBgMuted)
        }
        content()
    }
}