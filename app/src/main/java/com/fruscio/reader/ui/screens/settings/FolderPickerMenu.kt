package com.fruscio.reader.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fruscio.reader.R
import com.fruscio.reader.ui.LocalAppColors
import java.io.File

/** Walks the folders of the device from [startPath]; the one shown when "use this folder" is tapped goes to [onPick]. */
@Composable
fun FolderPickerMenu(title: String, startPath: String, onBack: () -> Unit, onPick: (String) -> Unit) {
    val colors = LocalAppColors.current
    var dir by remember { mutableStateOf(File(startPath).takeIf { it.isDirectory } ?: File("/")) }
    // One pass: sub-folders to walk into, and how many epub/cbz/cbr the scanner would find directly in this folder.
    val (folders, bookCount) = remember(dir) {
        val all = dir.listFiles()?.toList() ?: emptyList()
        all.filter { it.isDirectory && !it.isHidden }.sortedBy { it.name.lowercase() } to
            all.count { it.isFile && it.extension.lowercase() in setOf("epub", "cbz", "cbr") }
    }
    val parent = dir.parentFile?.takeIf { it.canRead() }
    val pad = dimensionResource(id = R.dimen.spacing_16)

    Column(modifier = Modifier.fillMaxSize().background(colors.bg)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(pad),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(dimensionResource(id = R.dimen.touch_target_min))) {
                Icon(painter = painterResource(id = R.drawable.ic_arrow_back), contentDescription = stringResource(id = R.string.cd_back), tint = colors.onBg)
            }
            Text(text = title, style = MaterialTheme.typography.headlineSmall, color = colors.onBg)
        }
        HorizontalDivider(thickness = dimensionResource(id = R.dimen.divider_1), color = colors.divider)
        Column(Modifier.padding(horizontal = pad, vertical = dimensionResource(id = R.dimen.spacing_sm))) {
            Text(text = dir.absolutePath, style = MaterialTheme.typography.bodyMedium, color = colors.onBgMuted)
            Text(
                text = if (bookCount > 0) stringResource(id = R.string.folder_books, bookCount) else stringResource(id = R.string.folder_no_books),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Bold,
                color = colors.onBg
            )
        }
        HorizontalDivider(color = colors.divider)
        LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (parent != null) item { FolderRow(stringResource(id = R.string.folder_up), up = true) { dir = parent } }
            items(folders, key = { it.absolutePath }) { f -> FolderRow(f.name) { dir = f } }
            if (folders.isEmpty()) item {
                Text(text = stringResource(id = R.string.folder_empty), color = colors.onBgMuted, modifier = Modifier.padding(pad))
            }
        }
        HorizontalDivider(color = colors.divider)
        Text(
            text = stringResource(id = R.string.folder_use_this),
            style = MaterialTheme.typography.titleMedium,
            color = colors.bg,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(pad)
                .clip(RoundedCornerShape(dimensionResource(id = R.dimen.radius_button)))
                .background(colors.onBg)
                .clickable { onPick(dir.absolutePath) }
                .heightIn(min = dimensionResource(id = R.dimen.touch_target_min))
                .wrapContentHeight(Alignment.CenterVertically)
        )
    }
}

@Composable
private fun FolderRow(label: String, up: Boolean = false, onClick: () -> Unit) {
    val colors = LocalAppColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .heightIn(min = dimensionResource(id = R.dimen.row_min_height))
            .padding(horizontal = dimensionResource(id = R.dimen.spacing_16)),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (up) Text("‹", color = colors.onBgMuted, fontSize = 20.sp, modifier = Modifier.padding(end = dimensionResource(id = R.dimen.spacing_sm)))
        Text(text = label, style = MaterialTheme.typography.bodyLarge, color = if (up) colors.onBgMuted else colors.onBg, modifier = Modifier.weight(1f))
        if (!up) Text("›", color = colors.onBgMuted, fontSize = 20.sp)
    }
    HorizontalDivider(modifier = Modifier.padding(horizontal = dimensionResource(id = R.dimen.spacing_16)), thickness = dimensionResource(id = R.dimen.divider_thin), color = colors.divider)
}
