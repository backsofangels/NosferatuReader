package com.nosferatu.launcher.ui.screens.settings

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.clickable
import com.nosferatu.launcher.R
import com.nosferatu.launcher.ui.LocalAppColors

private const val REPO_URL = "https://github.com/backsofangels/NosferatuReader"

// Name, licence. Full texts: readium/LICENSE, FONTS.md and app/src/main/assets/fonts/licenses/.
// Update when a dependency is added; epublib's licence was taken from its project listings (LGPL-3.0).
private val thirdParty = listOf(
    "Readium Kotlin Toolkit" to "BSD-3-Clause",
    "epublib" to "LGPL-3.0",
    "Jetpack Compose, AndroidX, Room" to "Apache-2.0",
    "Material Components" to "Apache-2.0",
    "Coil" to "Apache-2.0",
    "Kotlin coroutines" to "Apache-2.0",
    "SLF4J" to "MIT",
    "Literata" to "SIL OFL 1.1",
    "Lora" to "SIL OFL 1.1",
    "Source Serif 4" to "SIL OFL 1.1",
    "Atkinson Hyperlegible" to "SIL OFL 1.1",
)

internal fun versionName(context: Context): String =
    runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "?"

/** About page (version, source) or the third-party licence list, depending on [licenses]. */
@Composable
fun AboutMenu(licenses: Boolean, onBack: () -> Unit, help: Boolean = false, onGo: (Int) -> Unit = {}) {
    val colors = LocalAppColors.current
    val context = LocalContext.current
    Column(modifier = Modifier.fillMaxSize().background(colors.bg)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(dimensionResource(id = R.dimen.spacing_16)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(dimensionResource(id = R.dimen.touch_target_min))) {
                Icon(painter = painterResource(id = R.drawable.ic_arrow_back), contentDescription = stringResource(id = R.string.cd_back), tint = colors.onBg)
            }
            Text(
                text = stringResource(id = if (help) R.string.setting_help else if (licenses) R.string.setting_licenses else R.string.setting_about),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = colors.onBg
            )
        }
        HorizontalDivider(thickness = dimensionResource(id = R.dimen.divider_1), color = colors.onBg.copy(alpha = 0.2f))
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(dimensionResource(id = R.dimen.spacing_16)),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)
        ) {
            if (help) {
                listOf(
                    Triple(R.string.help_menu_title, R.string.help_menu_body, null),
                    Triple(R.string.help_pages_title, R.string.help_pages_body, R.string.category_navigation),
                    Triple(R.string.help_library_title, R.string.help_library_body, R.string.category_library),
                    Triple(R.string.help_actions_title, R.string.help_actions_body, null),
                    Triple(R.string.help_settings_title, R.string.help_settings_body, R.string.category_appearance),
                ).forEach { (t, b, go) ->
                    Box(Modifier.heightIn(min = dimensionResource(id = R.dimen.touch_target_min)).then(if (go != null) Modifier.clickable { onGo(go) } else Modifier)) {
                        Line(stringResource(id = t), stringResource(id = b) + if (go != null) "  ›" else "")
                    }
                }
            } else if (licenses) {
                thirdParty.forEach { (name, license) -> Line(name, license) }
                Text(stringResource(id = R.string.licenses_note), style = MaterialTheme.typography.bodySmall, color = colors.onBg.copy(alpha = 0.6f))
            } else {
                Line(stringResource(id = R.string.app_name), versionName(context))
                val uri = androidx.compose.ui.platform.LocalUriHandler.current
                Box(Modifier.heightIn(min = dimensionResource(id = R.dimen.touch_target_min)).clickable { runCatching { uri.openUri(REPO_URL) } }) { Line(stringResource(id = R.string.about_source), REPO_URL) }
                Text(stringResource(id = R.string.about_license_note), style = MaterialTheme.typography.bodySmall, color = colors.onBg.copy(alpha = 0.6f))
            }
        }
    }
}

@Composable
private fun Line(title: String, value: String) {
    val colors = LocalAppColors.current
    Column {
        Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, color = colors.onBg)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = colors.onBg.copy(alpha = 0.7f))
    }
}
