@file:OptIn(kotlin.ExperimentalStdlibApi::class)
package com.fruscio.reader.ui.screens.settings

import kotlin.math.roundToInt
import android.content.Intent
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.activity.compose.BackHandler
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.ui.res.painterResource
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.dimensionResource
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import com.fruscio.reader.ui.components.common.SingleChoiceOptionRow
import com.fruscio.reader.ui.components.common.SectionHeader
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import com.fruscio.reader.library.FontCatalog
import com.fruscio.reader.ui.components.fontsettings.FontChip
import com.fruscio.reader.library.LibraryConfig
import com.fruscio.reader.ui.LocalAppColors
import com.fruscio.reader.ui.components.fontsettings.FontSizeStepper
import com.fruscio.reader.ui.components.fontsettings.LineSpacingStepper
import com.fruscio.reader.ui.components.fontsettings.SideMarginStepper
import com.fruscio.reader.ui.components.fontsettings.SwitchRow
import com.fruscio.reader.ui.components.fontsettings.VerticalMarginStepper
import com.fruscio.reader.R
import com.fruscio.reader.update.Releases
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

private const val LAUNCHER_PACKAGE = "com.fruscio.launcher"
private const val DOWNLOADER_PACKAGE = "com.fruscio.downloader"
// Placeholder: replace with the action the launcher exports.
private const val LAUNCHER_SETTINGS_ACTION = "com.fruscio.launcher.action.SETTINGS"

sealed class SettingsNavigation {
    object Main : SettingsNavigation()
    data class Category(val categoryRes: Int) : SettingsNavigation()
    data class SubMenu(val key: SettingKey, val parentCategoryRes: Int? = null) : SettingsNavigation()
}

@Composable
fun SettingsScreen(libraryConfig: LibraryConfig, onLibraryFolderChanged: () -> Unit = {}, onExportDatabase: () -> Unit = {}, onWipeLibrary: () -> Unit = {}) {
    var currentNav by remember { mutableStateOf<SettingsNavigation>(SettingsNavigation.Main) }

    val colors = LocalAppColors.current

    // The system Back goes up one level; on the main list it is left to the app.
    BackHandler(enabled = currentNav !is SettingsNavigation.Main) {
        currentNav = when (val nav = currentNav) {
            is SettingsNavigation.SubMenu -> nav.parentCategoryRes?.let { SettingsNavigation.Category(it) } ?: SettingsNavigation.Main
            else -> SettingsNavigation.Main
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(colors.bg)) {
        when (val nav = currentNav) {
            is SettingsNavigation.Main -> {
                SettingsMainList(onOpenCategory = { categoryRes ->
                    currentNav = SettingsNavigation.Category(categoryRes)
                }, contentColor = colors.onBg, config = libraryConfig)
            }

            is SettingsNavigation.Category -> {
                val context = LocalContext.current
                val items = settingsList.filter { it.categoryRes == nav.categoryRes && (it.key != SettingKey.CHECK_UPDATES || !Releases.hasLauncher(context)) }
                CategorySubMenu(
                    title = stringResource(id = nav.categoryRes),
                    items = items,
                    config = libraryConfig,
                    onBack = { currentNav = SettingsNavigation.Main },
                    onOpenSetting = { key ->
                        when (key) {
                            SettingKey.EXPORT_DATABASE -> onExportDatabase()
                            SettingKey.WIPE_LIBRARY -> onWipeLibrary()
                            else -> currentNav = SettingsNavigation.SubMenu(key, parentCategoryRes = nav.categoryRes)
                        }
                    }
                )
            }

            is SettingsNavigation.SubMenu -> {
                val back = { currentNav = if (nav.parentCategoryRes != null) SettingsNavigation.Category(nav.parentCategoryRes) else SettingsNavigation.Main }
                when (nav.key) {
                    SettingKey.HELP -> AboutMenu(licenses = false, help = true, onBack = back, onGo = { currentNav = SettingsNavigation.Category(it) })
                    SettingKey.ABOUT -> AboutMenu(licenses = false, onBack = back)
                    SettingKey.LICENSES -> AboutMenu(licenses = true, onBack = back)
                    SettingKey.LIBRARY_FOLDER -> FolderPickerMenu(
                        title = stringResource(id = R.string.setting_library_folder),
                        startPath = libraryConfig.rootPath,
                        onBack = back,
                        onPick = { path ->
                            libraryConfig.rootPath = path
                            onLibraryFolderChanged()
                            back()
                        }
                    )
                    else -> currentNav = SettingsNavigation.Main
                }
            }
        }
    }
}

/** On/off settings shown as a switch in the row, no page of their own. */
private fun booleanSetting(key: SettingKey, c: LibraryConfig): Pair<Boolean, (Boolean) -> Unit>? = when (key) {
    SettingKey.FORCE_BOLD -> c.forceBold to c::updateForceBold
    SettingKey.PUBLISHER_STYLES -> c.publisherStyles to c::updatePublisherStyles
    SettingKey.VOLUME_KEYS -> c.volumeKeys to c::updateVolumeKeys
    SettingKey.INVERT_TOUCHES -> c.invertTouches to c::updateInvertTouches
    SettingKey.AUTOMATIC_SCAN -> c.automaticScan to c::updateAutomaticScan
    SettingKey.JUSTIFY -> c.justify to c::updateJustify
    SettingKey.HYPHENATION -> c.hyphenation to c::updateHyphenation
    SettingKey.KEEP_SCREEN_ON -> c.keepScreenOn to c::updateKeepScreenOn
    SettingKey.LOCK_COVER -> c.lockCover to c::updateLockCover
    SettingKey.STATUS_CLOCK -> c.statusClock to c::updateStatusClock
    SettingKey.STATUS_BATTERY -> c.statusBattery to c::updateStatusBattery
    SettingKey.STATUS_TITLE -> c.statusTitle to c::updateStatusTitle
    SettingKey.STATUS_PERCENT -> c.statusPercent to c::updateStatusPercent
    else -> null
}

/** What a row that opens a page shows on its right: the current choice. */
@Composable
private fun currentValueText(key: SettingKey, c: LibraryConfig): String? {
    return when (key) {
        SettingKey.LIBRARY_FOLDER -> c.rootPath.substringAfterLast('/')
        SettingKey.ABOUT -> versionName(androidx.compose.ui.platform.LocalContext.current)
        else -> null
    }
}

/** A few exclusive choices shown as chips in the row itself; the one nearest to the saved value is selected. */
@Composable
private fun <T> ChoiceRow(
    label: String?, // null when the page header already says it
    options: List<T>,
    labelRes: (T) -> Int,
    value: (T) -> Float,
    current: Float,
    onSelect: (T) -> Unit,
    family: ((T) -> FontFamily)? = null
) {
    val selected = options.minByOrNull { abs(value(it) - current) }
    Column(Modifier.fillMaxWidth().padding(vertical = dimensionResource(id = R.dimen.spacing_sm))) {
        label?.let { Text(it, style = MaterialTheme.typography.titleMedium, color = LocalAppColors.current.onBg) }
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(top = dimensionResource(id = R.dimen.spacing_sm)),
            horizontalArrangement = Arrangement.spacedBy(dimensionResource(id = R.dimen.spacing_sm))
        ) {
            options.forEach { o ->
                FontChip(stringResource(id = labelRes(o)), family?.invoke(o) ?: FontFamily.Default, o == selected) { onSelect(o) }
            }
        }
    }
}

@Composable
fun CategorySubMenu(
    title: String,
    items: List<SettingItem>,
    config: LibraryConfig,
    onBack: () -> Unit,
    onOpenSetting: (SettingKey) -> Unit
) {
    val bg = LocalAppColors.current.bg
    val contentColor = LocalAppColors.current.onBg
    val pad = dimensionResource(id = R.dimen.spacing_lg)

    Column(modifier = Modifier.fillMaxSize().background(bg).verticalScroll(rememberScrollState())) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(pad),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(painter = painterResource(id = R.drawable.ic_arrow_back), contentDescription = stringResource(id = R.string.cd_back), tint = contentColor)
            }
            Text(text = title, style = MaterialTheme.typography.headlineSmall, color = contentColor)
        }
        HorizontalDivider(thickness = dimensionResource(id = R.dimen.divider_1), color = LocalAppColors.current.divider)

        Box(Modifier.padding(horizontal = pad)) {
            when (items.firstOrNull()?.categoryRes) {
                R.string.category_appearance -> PagePreview(config)
                R.string.category_status_bar -> StatusBarPreview(config)
                R.string.category_navigation -> TapZonePreview(config)
            }
        }

        items.forEachIndexed { index, item ->
            val toggle = booleanSetting(item.key, config)
            groupTitle(item.key)?.let {
                Text(stringResource(id = it), style = MaterialTheme.typography.titleLarge, color = contentColor,
                    modifier = Modifier.padding(start = pad, top = if (index == 0) pad else dimensionResource(id = R.dimen.spacing_lg), bottom = dimensionResource(id = R.dimen.spacing_xs)))
            }
            Box(Modifier.fillMaxWidth().padding(horizontal = pad)) {
                when {
                    toggle != null -> SwitchRow(stringResource(id = item.titleRes), toggle.first, toggle.second)
                    item.key == SettingKey.FONT_CHOICE -> {
                        val context = LocalContext.current
                        Column {
                            ChoiceRow(stringResource(id = item.titleRes), FontChoiceOption.entries, { it.labelRes }, { it.value }, config.fontChoice, { config.updateFontChoice(it.value) },
                                family = { FontCatalog.typeface(context, it.value.toInt())?.let { t -> FontFamily(t) } ?: FontFamily.Serif })
                        }
                    }
                    // Setting the locales recreates the activity with the new strings.
                    item.key == SettingKey.LANGUAGE -> Column {
                        val current = LanguageOption.current()
                        LanguageOption.entries.forEach { option ->
                            SingleChoiceOptionRow(stringResource(option.labelRes), option == current, { AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(option.tag)) })
                        }
                    }
                    item.key == SettingKey.BACKGROUND_COLOR -> ChoiceRow(stringResource(id = item.titleRes), BackgroundColorOption.entries, { it.labelRes }, { it.value }, config.backgroundMode, { config.updateBackgroundMode(it.value) })
                    item.key == SettingKey.BRIGHTNESS -> ChoiceRow(stringResource(id = item.titleRes), BrightnessOption.entries, { it.labelRes }, { it.value }, config.brightness, { config.updateBrightness(it.value) })
                    item.key == SettingKey.TAP_ZONE -> ChoiceRow(stringResource(id = item.titleRes), TapZoneOption.entries, { it.labelRes }, { it.value }, config.tapCenter, { config.updateTapCenter(it.value) })
                    item.key == SettingKey.VOLUME_STEP -> ChoiceRow(stringResource(id = item.titleRes), VolumeStepOption.entries, { it.labelRes }, { it.value }, config.volumeStep, { config.updateVolumeStep(it.value) })
                    item.key == SettingKey.FONT_SIZE -> FontSizeStepper(config) {}
                    item.key == SettingKey.LINE_SPACING -> LineSpacingStepper(config) {}
                    item.key == SettingKey.MARGINS -> SideMarginStepper(config) {}
                    item.key == SettingKey.VERTICAL_MARGINS -> VerticalMarginStepper(config) {}
                    item.key == SettingKey.CHECK_UPDATES -> CheckUpdatesRow()
                    else -> Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenSetting(item.key) }
                            .heightIn(min = dimensionResource(id = R.dimen.row_min_height)),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(text = stringResource(id = item.titleRes), color = contentColor.copy(alpha = 0.87f), style = MaterialTheme.typography.bodyLarge)
                        Spacer(modifier = Modifier.weight(1f))
                        currentValueText(item.key, config)?.let {
                            Text(text = it, color = LocalAppColors.current.onBgMuted, style = MaterialTheme.typography.bodyMedium)
                        }
                        if (item.key != SettingKey.EXPORT_DATABASE && item.key != SettingKey.WIPE_LIBRARY) Text(text = "›", color = LocalAppColors.current.onBgMuted, fontSize = 20.sp, modifier = Modifier.padding(start = dimensionResource(id = R.dimen.spacing_sm)))
                    }
                }
            }

            if (index < items.size - 1) {
                HorizontalDivider(modifier = Modifier.padding(horizontal = pad), thickness = dimensionResource(id = R.dimen.divider_1), color = LocalAppColors.current.divider)
            }
        }
    }
}


/** Asks GitHub now. The answer shows in the row, so it does not depend on notifications; a new release opens with a tap. */
@Composable
private fun CheckUpdatesRow() {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf<String?>(null) }
    var found by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = !checking) {
                if (found) {
                    runCatching { context.startActivity(Releases.pageIntent()) }.onFailure { Log.w("SettingsScreen", "No browser", it) }
                    return@clickable
                }
                checking = true
                status = context.getString(R.string.update_checking)
                scope.launch {
                    val result = withContext(Dispatchers.IO) { runCatching { Releases.newVersion(context) } }
                    val version = result.getOrNull()
                    found = version != null
                    status = when {
                        result.isFailure -> context.getString(R.string.update_failed)
                        version == null -> context.getString(R.string.update_none)
                        else -> context.getString(R.string.update_available, version) + " ›"
                    }
                    checking = false
                }
            }
            .heightIn(min = dimensionResource(id = R.dimen.row_min_height)),
        verticalArrangement = Arrangement.Center
    ) {
        Text(stringResource(R.string.setting_check_updates), color = colors.onBg.copy(alpha = 0.87f), style = MaterialTheme.typography.bodyLarge)
        status?.let { Text(it, color = colors.onBgMuted, style = MaterialTheme.typography.bodyMedium) }
    }
}

/** Section title shown above the first row of each group of Aspetto e tipografia. */
private fun groupTitle(key: SettingKey): Int? = when (key) {
    SettingKey.FONT_CHOICE -> R.string.group_text
    SettingKey.BACKGROUND_COLOR -> R.string.group_page
    SettingKey.BRIGHTNESS -> R.string.group_screen
    else -> null
}

private val fontNames = listOf(R.string.font_choice_default, R.string.font_choice_literata, R.string.font_choice_lora, R.string.font_choice_source_serif, R.string.font_choice_atkinson)

/** Row subtitle: for Appearance and Library the values in force, for the rest what the group holds. */
@Composable
private fun categorySummary(category: Int, config: LibraryConfig): String? = when (category) {
    R.string.category_appearance -> stringResource(R.string.summary_appearance_value, stringResource(fontNames[config.fontChoice.toInt().coerceIn(0, fontNames.lastIndex)]), (config.fontSizeScale * 100).roundToInt())
    R.string.category_status_bar -> stringResource(R.string.summary_status_bar)
    R.string.category_navigation -> stringResource(R.string.summary_navigation)
    R.string.category_library -> java.io.File(config.rootPath).name.takeIf { it.isNotBlank() }?.let { stringResource(R.string.summary_library_value, it) } ?: stringResource(R.string.summary_library)
    R.string.setting_language -> stringResource(LanguageOption.current().labelRes)
    R.string.category_about -> stringResource(R.string.summary_about)
    else -> null
}

@Composable
private fun SettingsMainList(onOpenCategory: (Int) -> Unit, contentColor: Color, config: LibraryConfig) {
    val groupedSettings = settingsList.groupBy { it.categoryRes }.entries.toList()
    val context = LocalContext.current
    val hasLauncher = remember { Releases.hasLauncher(context) }
    // Null when the downloader is not installed: then there is no row.
    val downloader = remember { context.packageManager.getLaunchIntentForPackage(DOWNLOADER_PACKAGE) }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 8.dp)
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = dimensionResource(id = R.dimen.spacing_lg), vertical = dimensionResource(id = R.dimen.spacing_16)),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = stringResource(id = R.string.settings_title), style = MaterialTheme.typography.headlineSmall, color = contentColor)
            }
        }

        groupedSettings.forEachIndexed { index, entry ->
            val category = entry.key

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenCategory(category) }
                        .heightIn(min = dimensionResource(id = R.dimen.row_min_height))
                        .padding(horizontal = dimensionResource(id = R.dimen.spacing_lg), vertical = dimensionResource(id = R.dimen.spacing_md)),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(text = stringResource(id = category), color = contentColor, style = MaterialTheme.typography.titleLarge)
                        categorySummary(category, config)?.let {
                            Text(text = it, color = LocalAppColors.current.onBgMuted, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    Text(text = "›", color = LocalAppColors.current.onBgMuted)
                }
            }

        }

        if (downloader != null) item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        // It can be removed while this screen is open.
                        runCatching { context.startActivity(downloader) }
                            .onFailure { Log.w("SettingsScreen", "Downloader not opened", it) }
                    }
                    .heightIn(min = dimensionResource(id = R.dimen.row_min_height))
                    .padding(horizontal = dimensionResource(id = R.dimen.spacing_lg), vertical = dimensionResource(id = R.dimen.spacing_md))
            ) {
                Text(text = stringResource(R.string.setting_downloader), color = contentColor, style = MaterialTheme.typography.titleLarge)
                Text(text = stringResource(R.string.summary_downloader), color = LocalAppColors.current.onBgMuted, style = MaterialTheme.typography.bodyMedium)
            }
        }


        // Leaves the app: the launcher has no other way into the device's own settings.
        if (hasLauncher) item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { context.startActivity(Intent(android.provider.Settings.ACTION_SETTINGS)) }
                    .padding(horizontal = dimensionResource(id = R.dimen.spacing_lg), vertical = dimensionResource(id = R.dimen.spacing_md))
            ) {
                Text(text = stringResource(R.string.setting_device), color = contentColor, style = MaterialTheme.typography.titleLarge)
                Text(text = stringResource(R.string.summary_device), color = LocalAppColors.current.onBgMuted, style = MaterialTheme.typography.bodyMedium)
            }
        }

        if (hasLauncher) item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        runCatching { context.startActivity(Intent(LAUNCHER_SETTINGS_ACTION).setPackage(LAUNCHER_PACKAGE)) }
                            .onFailure { Log.w("SettingsScreen", "Launcher settings not opened", it) }
                    }
                    .heightIn(min = dimensionResource(id = R.dimen.row_min_height))
                    .padding(horizontal = dimensionResource(id = R.dimen.spacing_lg), vertical = dimensionResource(id = R.dimen.spacing_md)),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = stringResource(R.string.setting_launcher), color = contentColor, style = MaterialTheme.typography.titleLarge)
            }
        }
    }
}