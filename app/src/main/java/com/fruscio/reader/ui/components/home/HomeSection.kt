package com.fruscio.reader.ui.components.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import com.fruscio.reader.R
import com.fruscio.reader.ui.LocalAppColors

@Composable
fun HomeSection(
    title: String,
    modifier: Modifier = Modifier,
    // When set, the header opens the Library on that list.
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    Column(modifier.fillMaxWidth().padding(top = dimensionResource(R.dimen.spacing_md))) {
        Row(
            modifier = (if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .fillMaxWidth()
                .heightIn(min = dimensionResource(R.dimen.touch_target_min))
                .padding(horizontal = dimensionResource(R.dimen.spacing_lg)),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = LocalAppColors.current.onBg)
            if (onClick != null) Text(text = "›", style = MaterialTheme.typography.titleLarge, color = LocalAppColors.current.onBgMuted)
        }
        content()
    }
}
