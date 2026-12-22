package com.fruscio.reader.ui.components.books

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.semantics.Role
import com.fruscio.reader.R
import com.fruscio.reader.ui.LocalAppColors
import com.fruscio.reader.ui.components.common.underline

@Composable
fun BooksScreenFilterTabItem(label: String, active: Boolean, onClick: () -> Unit) {
    val colors = LocalAppColors.current
    Box(
        Modifier.heightIn(min = dimensionResource(R.dimen.touch_target_min)).selectable(selected = active, role = Role.Tab, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label, style = MaterialTheme.typography.titleLarge, color = if (active) colors.onBg else colors.onBgMuted,
            modifier = Modifier.underline(active, colors.onBg).padding(vertical = dimensionResource(R.dimen.spacing_xs))
        )
    }
}
