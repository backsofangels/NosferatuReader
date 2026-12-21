package com.nosferatu.launcher.ui.components.books

import com.nosferatu.launcher.ui.displayAuthor
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.dimensionResource
import com.nosferatu.launcher.R
import com.nosferatu.launcher.ui.LocalAppColors

@Composable
fun BooksScreenAuthorItem(
    author: String,
    raw: Boolean = false,
    bookCount: Int,
    isExpanded: Boolean,
    onToggle: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggle() }
            .padding(dimensionResource(id = com.nosferatu.launcher.R.dimen.spacing_16)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = if (raw) author else author.displayAuthor(),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = LocalAppColors.current.onBg
            )
            Text(
                text = androidx.compose.ui.res.pluralStringResource(R.plurals.author_book_count, bookCount, bookCount),
                style = MaterialTheme.typography.bodyMedium,
                color = LocalAppColors.current.onBgMuted
            )
        }
        Text(
            text = "›",
            fontSize = 20.sp,
            color = LocalAppColors.current.onBgMuted,
            modifier = Modifier.rotate(if (isExpanded) 90f else 0f)
        )
    }
}