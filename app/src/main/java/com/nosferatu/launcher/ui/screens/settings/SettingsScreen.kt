@file:OptIn(kotlin.ExperimentalStdlibApi::class)
package com.nosferatu.launcher.ui.screens.settings

import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.activity.compose.BackHandler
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
import com.nosferatu.launcher.ui.components.common.SectionHeader
import com.nosferatu.launcher.ui.components.common.SingleChoiceOptionRow
import com.nosferatu.launcher.library.LibraryConfig
import com.nosferatu.launcher.ui.LocalAppColors
import com.nosferatu.launcher.ui.components.fontsettings.FontSizeStepper
import com.nosferatu.launcher.ui.components.fontsettings.LineSpacingStepper
import com.nosferatu.launcher.ui.components.fontsettings.SideMarginStepper
import com.nosferatu.launcher.ui.components.fontsettings.SwitchRow
import com.nosferatu.launcher.ui.components.fontsettings.VerticalMarginStepper
import com.nosferatu.launcher.R
import kotlin.math.abs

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
                }, contentColor = colors.onBg)
            }

            is SettingsNavigation.Category -> {
                val items = settingsList.filter { it.categoryRes == nav.categoryRes }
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
                    SettingKey.FONT_CHOICE -> SelectionSubMenu(
                        title = stringResource(id = R.string.setting_font_choice),
                        currentValue = libraryConfig.fontChoice,
                        options = FontChoiceOption.entries.toTypedArray(),
                        getLabelRes = { it.labelRes },
                        getValue = { it.value },
                        onBack = back,
                        onSelect = { libraryConfig.updateFontChoice(it.value) }
                    )
                    SettingKey.BACKGROUND_COLOR -> SelectionSubMenu(
                        title = stringResource(id = R.string.setting_background_color),
                        currentValue = libraryConfig.backgroundMode,
                        options = BackgroundColorOption.entries.toTypedArray(),
                        getLabelRes = { it.labelRes },
                        getValue = { it.value },
                        onBack = back,
                        onSelect = { libraryConfig.updateBackgroundMode(it.value) }
                    )
                    SettingKey.ABOUT -> AboutMenu(licenses = false, onBack = back)
                    SettingKey.LICENSES -> AboutMenu(licenses = true, onBack = back)
                    SettingKey.BRIGHTNESS -> SelectionSubMenu(
                        title = stringResource(id = R.string.setting_brightness),
                        currentValue = libraryConfig.brightness,
                        options = BrightnessOption.entries.toTypedArray(),
                        getLabelRes = { it.labelRes },
                        getValue = { it.value },
                        onBack = back,
                        onSelect = { libraryConfig.updateBrightness(it.value) }
                    )
                    SettingKey.TAP_ZONE -> SelectionSubMenu(
                        title = stringResource(id = R.string.setting_tap_zone),
                        currentValue = libraryConfig.tapCenter,
                        options = TapZoneOption.entries.toTypedArray(),
                        getLabelRes = { it.labelRes },
                        getValue = { it.value },
                        onBack = back,
                        onSelect = { libraryConfig.updateTapCenter(it.value) }
                    )
                    SettingKey.VOLUME_STEP -> SelectionSubMenu(
                        title = stringResource(id = R.string.setting_volume_step),
                        currentValue = libraryConfig.volumeStep,
                        options = VolumeStepOption.entries.toTypedArray(),
                        getLabelRes = { it.labelRes },
                        getValue = { it.value },
                        onBack = back,
                        onSelect = { libraryConfig.updateVolumeStep(it.value) }
                    )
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

@Composable
fun <T> SelectionSubMenu(
    title: String,
    currentValue: Float,
    options: Array<T>,
    getLabelRes: (T) -> Int,
    getValue: (T) -> Float,
    onBack: () -> Unit,
    onSelect: (T) -> Unit
) {
    // use the actual app theme colours, not derived from the setting value
    val bg = LocalAppColors.current.bg
    val contentColor = LocalAppColors.current.onBg

    Column(modifier = Modifier.fillMaxSize().background(bg)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(dimensionResource(id = R.dimen.spacing_16)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(dimensionResource(id = R.dimen.touch_target_min))) {
                Icon(painter = painterResource(id = R.drawable.ic_arrow_back), contentDescription = stringResource(id = R.string.cd_back), tint = contentColor)
            }
            Text(text = title.uppercase(), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = contentColor)
        }
        HorizontalDivider(thickness = dimensionResource(id = R.dimen.divider_1), color = contentColor.copy(alpha = 0.2f))

        // select the option whose value is nearest to the saved/current value
        val nearestOption = options.minByOrNull { abs(getValue(it) - currentValue) }

        options.forEach { option ->
            val isSelected = option == nearestOption
            SingleChoiceOptionRow(
                label = stringResource(id = getLabelRes(option)),
                selected = isSelected,
                onClick = { onSelect(option) }
            )
            HorizontalDivider(modifier = Modifier.padding(horizontal = dimensionResource(id = R.dimen.spacing_16)), thickness = dimensionResource(id = R.dimen.divider_thin), color = contentColor.copy(alpha = 0.12f))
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
    SettingKey.STATUS_CLOCK -> c.statusClock to c::updateStatusClock
    SettingKey.STATUS_BATTERY -> c.statusBattery to c::updateStatusBattery
    SettingKey.STATUS_TITLE -> c.statusTitle to c::updateStatusTitle
    SettingKey.STATUS_PERCENT -> c.statusPercent to c::updateStatusPercent
    else -> null
}

/** What a row that opens a page shows on its right: the current choice. */
@Composable
private fun currentValueText(key: SettingKey, c: LibraryConfig): String? {
    @Composable fun <T> nearest(options: Array<T>, value: (T) -> Float, current: Float, label: (T) -> Int) =
        options.minByOrNull { abs(value(it) - current) }?.let { stringResource(label(it)) }
    return when (key) {
        SettingKey.FONT_CHOICE -> nearest(FontChoiceOption.entries.toTypedArray(), { it.value }, c.fontChoice) { it.labelRes }
        SettingKey.BACKGROUND_COLOR -> nearest(BackgroundColorOption.entries.toTypedArray(), { it.value }, c.backgroundMode) { it.labelRes }
        SettingKey.BRIGHTNESS -> nearest(BrightnessOption.entries.toTypedArray(), { it.value }, c.brightness) { it.labelRes }
        SettingKey.TAP_ZONE -> nearest(TapZoneOption.entries.toTypedArray(), { it.value }, c.tapCenter) { it.labelRes }
        SettingKey.VOLUME_STEP -> nearest(VolumeStepOption.entries.toTypedArray(), { it.value }, c.volumeStep) { it.labelRes }
        SettingKey.LIBRARY_FOLDER -> c.rootPath.substringAfterLast('/')
        else -> null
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
    val pad = dimensionResource(id = R.dimen.spacing_16)

    Column(modifier = Modifier.fillMaxSize().background(bg).verticalScroll(rememberScrollState())) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(pad),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(painter = painterResource(id = R.drawable.ic_arrow_back), contentDescription = stringResource(id = R.string.cd_back), tint = contentColor)
            }
            Text(text = title.uppercase(), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = contentColor)
        }
        HorizontalDivider(thickness = dimensionResource(id = R.dimen.divider_1), color = contentColor.copy(alpha = 0.2f))

        items.forEachIndexed { index, item ->
            val toggle = booleanSetting(item.key, config)
            Box(Modifier.fillMaxWidth().padding(horizontal = pad)) {
                when {
                    toggle != null -> SwitchRow(stringResource(id = item.titleRes), toggle.first, toggle.second)
                    item.key == SettingKey.FONT_SIZE -> FontSizeStepper(config) {}
                    item.key == SettingKey.LINE_SPACING -> LineSpacingStepper(config) {}
                    item.key == SettingKey.MARGINS -> SideMarginStepper(config) {}
                    item.key == SettingKey.VERTICAL_MARGINS -> VerticalMarginStepper(config) {}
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
                        Text(text = "›", color = contentColor.copy(alpha = 0.4f), fontSize = 20.sp, modifier = Modifier.padding(start = dimensionResource(id = R.dimen.spacing_sm)))
                    }
                }
            }

            if (index < items.size - 1) {
                HorizontalDivider(modifier = Modifier.padding(horizontal = pad), thickness = dimensionResource(id = R.dimen.divider_thin), color = contentColor.copy(alpha = 0.12f))
            }
        }
    }
}


@Composable
private fun SettingsMainList(onOpenCategory: (Int) -> Unit, contentColor: Color) {
    val groupedSettings = settingsList.groupBy { it.categoryRes }.entries.toList()
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 8.dp)
    ) {
        // top title row, clickable to open first category
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { if (groupedSettings.isNotEmpty()) onOpenCategory(groupedSettings[0].key) }
                    .padding(dimensionResource(id = R.dimen.spacing_16)),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = stringResource(id = R.string.settings_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = contentColor)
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
                        .padding(dimensionResource(id = R.dimen.spacing_16)),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(id = category),
                        color = contentColor.copy(alpha = 0.87f),
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Text(text = "›", color = contentColor.copy(alpha = 0.4f))
                }
            }

            if (index < groupedSettings.size - 1) {
                item {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = dimensionResource(id = R.dimen.spacing_16)),
                        thickness = dimensionResource(id = R.dimen.divider_thin),
                        color = contentColor.copy(alpha = 0.12f)
                    )
                }
            }

            item {
                Spacer(modifier = Modifier.height(dimensionResource(id = R.dimen.spacing_16)))
            }
        }
    }
}