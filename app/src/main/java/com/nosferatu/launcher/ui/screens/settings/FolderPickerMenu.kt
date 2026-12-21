package com.nosferatu.launcher.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import com.nosferatu.launcher.R
import com.nosferatu.launcher.ui.LocalAppColors
import java.io.File

/** Walks the folders of the device from [startPath]; the one shown when "use this folder" is tapped goes to [onPick]. */
@Composable
fun FolderPickerMenu(title: String, startPath: String, onBack: () -> Unit, onPick: (String) -> Unit) {
    val colors = LocalAppColors.current
    var dir by remember { mutableStateOf(File(startPath).takeIf { it.isDirectory } ?: File("/")) }
    val folders = remember(dir) {
        dir.listFiles { f -> f.isDirectory && !f.isHidden }?.sortedBy { it.name.lowercase() } ?: emptyList()
    }
    val parent = dir.parentFile?.takeIf { it.canRead() }

    Column(modifier = Modifier.fillMaxSize().background(colors.bg)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(dimensionResource(id = R.dimen.spacing_16)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(dimensionResource(id = R.dimen.touch_target_min))) {
                Icon(painter = painterResource(id = R.drawable.ic_arrow_back), contentDescription = stringResource(id = R.string.cd_back), tint = colors.onBg)
            }
            Text(text = title.uppercase(), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = colors.onBg)
        }
        HorizontalDivider(thickness = dimensionResource(id = R.dimen.divider_1), color = colors.onBg.copy(alpha = 0.2f))
        Text(
            text = dir.absolutePath,
            style = MaterialTheme.typography.bodySmall,
            color = colors.onBg.copy(alpha = 0.6f),
            modifier = Modifier.padding(horizontal = dimensionResource(id = R.dimen.spacing_16), vertical = 8.dp)
        )
        FolderRow(stringResource(id = R.string.folder_use_this), bold = true) { onPick(dir.absolutePath) }
        HorizontalDivider(color = colors.onBg.copy(alpha = 0.12f))
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            if (parent != null) item { FolderRow(stringResource(id = R.string.folder_up)) { dir = parent } }
            items(folders, key = { it.absolutePath }) { f -> FolderRow(f.name) { dir = f } }
            if (folders.isEmpty()) item {
                Text(
                    text = stringResource(id = R.string.folder_empty),
                    color = colors.onBg.copy(alpha = 0.5f),
                    modifier = Modifier.padding(dimensionResource(id = R.dimen.spacing_16))
                )
            }
        }
    }
}

@Composable
private fun FolderRow(label: String, bold: Boolean = false, onClick: () -> Unit) {
    Text(
        text = label,
        style = MaterialTheme.typography.bodyLarge,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        color = LocalAppColors.current.onBg.copy(alpha = 0.87f),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .heightIn(min = dimensionResource(id = R.dimen.row_min_height))
            .padding(dimensionResource(id = R.dimen.spacing_16))
    )
}
