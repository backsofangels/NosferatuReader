package com.fruscio.reader.ui.components.fontsettings

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fruscio.reader.R
import com.fruscio.reader.library.FontCatalog
import com.fruscio.reader.library.LibraryConfig
import com.fruscio.reader.library.ReaderConfig
import com.fruscio.reader.ui.LocalAppColors
import com.fruscio.reader.ui.appColorsFor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

/** Quick reader settings in two pages (Testo, Pagina). Everything else lives in Settings. */
@Composable
fun ReaderTextSettings(
    libraryConfig: LibraryConfig,
    readerConfig: ReaderConfig,
    onPreferenceChanged: () -> Unit,
    onThemeChosen: (Int) -> Unit
) {
    val colors = LocalAppColors.current
    var page by rememberSaveable { mutableIntStateOf(0) }
    Column(Modifier.fillMaxWidth().background(colors.bg)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = dimensionResource(R.dimen.spacing_lg))) {
            SheetTab(stringResource(R.string.sheet_tab_text), page == 0, Modifier.weight(1f)) { page = 0 }
            SheetTab(stringResource(R.string.sheet_tab_page), page == 1, Modifier.weight(1f)) { page = 1 }
        }
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(min = dimensionResource(R.dimen.sheet_page_min_height))
                .padding(start = dimensionResource(R.dimen.spacing_lg), end = dimensionResource(R.dimen.spacing_lg), top = dimensionResource(R.dimen.spacing_sm), bottom = dimensionResource(R.dimen.spacing_lg))
        ) {
            if (page == 0) TextPage(libraryConfig, onPreferenceChanged) else PagePage(libraryConfig, readerConfig, onPreferenceChanged, onThemeChosen)
        }
    }
}

@Composable
private fun TextPage(cfg: LibraryConfig, changed: () -> Unit) {
    val context = LocalContext.current
    val names = listOf(R.string.font_choice_default, R.string.font_choice_literata, R.string.font_choice_lora, R.string.font_choice_source_serif, R.string.font_choice_atkinson)
    SheetLabel(stringResource(R.string.sheet_font_label))
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = dimensionResource(R.dimen.spacing_sm)), horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.spacing_sm))) {
        names.forEachIndexed { i, res ->
            val family = remember(i) { FontCatalog.typeface(context, i)?.let { FontFamily(it) } ?: FontFamily.Serif }
            FontChip(stringResource(res), family, cfg.fontChoice.roundToInt() == i) { cfg.updateFontChoice(i.toFloat()); changed() }
        }
    }
    FontSizeStepper(cfg, changed)
    LineSpacingStepper(cfg, changed)
    if (Build.VERSION.SDK_INT >= 26) SwitchRow(stringResource(R.string.setting_justify), cfg.justify) { cfg.updateJustify(it); changed() }
    SwitchRow(stringResource(R.string.setting_hyphenation), cfg.hyphenation) { cfg.updateHyphenation(it); changed() }
}

@Composable
private fun PagePage(cfg: LibraryConfig, readerConfig: ReaderConfig, changed: () -> Unit, onThemeChosen: (Int) -> Unit) {
    ThemeRow(cfg, readerConfig, onThemeChosen)
    SideMarginStepper(cfg, changed)
    VerticalMarginStepper(cfg, changed)
    BrightnessRow(cfg, changed)
    SwitchRow(stringResource(R.string.setting_publisher_styles), cfg.publisherStyles) { cfg.updatePublisherStyles(it); changed() }
}

/** A comic is a picture: direction, fit, light and the colour around the page. Nothing about type. */
@Composable
fun ComicSheet(libraryConfig: LibraryConfig, readerConfig: ReaderConfig, changed: () -> Unit, onThemeChosen: (Int) -> Unit) {
    val colors = LocalAppColors.current
    Column(Modifier.fillMaxWidth().background(colors.bg).padding(dimensionResource(R.dimen.spacing_lg))) {
        Text(stringResource(R.string.comic_settings_title), style = MaterialTheme.typography.headlineSmall, color = colors.onBg)
        SwitchRow(stringResource(R.string.comic_rtl), libraryConfig.comicRtl) { libraryConfig.updateComicRtl(it); changed() }
        SwitchRow(stringResource(R.string.comic_fit_width), libraryConfig.comicFitWidth) { libraryConfig.updateComicFitWidth(it); changed() }
        BrightnessRow(libraryConfig, changed)
        ThemeRow(libraryConfig, readerConfig, onThemeChosen)
    }
}

@Composable
private fun ThemeRow(cfg: LibraryConfig, readerConfig: ReaderConfig, onThemeChosen: (Int) -> Unit) {
    val colors = LocalAppColors.current
    val current = if (readerConfig.readingBackgroundMode >= 0f) readerConfig.readingBackgroundMode.toInt() else cfg.backgroundMode.toInt()
    SheetLabel(stringResource(R.string.sheet_theme_label))
    Row(Modifier.fillMaxWidth().padding(vertical = dimensionResource(R.dimen.spacing_sm)), horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.spacing_md))) {
        listOf(R.string.color_white, R.string.color_cream, R.string.color_black).forEachIndexed { mode, res ->
            val swatch = appColorsFor(mode.toFloat())
            val name = stringResource(res)
            Box(
                Modifier
                    .weight(1f)
                    .height(dimensionResource(R.dimen.sheet_swatch_height))
                    .clip(RoundedCornerShape(dimensionResource(R.dimen.radius_button)))
                    .background(swatch.bg)
                    .border(if (mode == current) 2.dp else 1.dp, if (mode == current) colors.onBg else colors.divider, RoundedCornerShape(dimensionResource(R.dimen.radius_button)))
                    .semantics { contentDescription = name }
                    .clickable(role = Role.Button) { onThemeChosen(mode) },
                contentAlignment = Alignment.Center
            ) {
                Text("Aa", color = swatch.onBg, fontSize = 22.sp, fontFamily = FontFamily.Serif)
                if (mode == current) Text("✓", color = swatch.onBg, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.TopEnd).padding(dimensionResource(R.dimen.spacing_xs)))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BrightnessRow(cfg: LibraryConfig, changed: () -> Unit) {
    val colors = LocalAppColors.current
    val resolver = LocalContext.current.contentResolver
    val systemBrightness = remember { (android.provider.Settings.System.getInt(resolver, android.provider.Settings.System.SCREEN_BRIGHTNESS, 128) / 255f).coerceIn(0.05f, 1f) }
    val shown = if (cfg.brightness >= 0f) cfg.brightness else systemBrightness
    var drag by remember { mutableFloatStateOf(shown) }
    LaunchedEffect(shown) { drag = shown }
    Row(Modifier.fillMaxWidth().heightIn(min = dimensionResource(R.dimen.touch_target_min)), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.brightness_label), color = colors.onBg, modifier = Modifier.width(112.dp))
        Slider(
            value = drag,
            onValueChange = { drag = it },
            onValueChangeFinished = { cfg.updateBrightness(drag); changed() },
            valueRange = 0.05f..1f,
            // A thin line and a round handle, like the reader's seek bar.
            thumb = { Box(Modifier.size(20.dp).clip(CircleShape).background(colors.onBg)) },
            track = {
                Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(colors.progressTrack)) {
                    Box(Modifier.fillMaxWidth((drag - 0.05f) / 0.95f).fillMaxHeight().background(colors.onBg))
                }
            },
            modifier = Modifier.weight(1f).alpha(if (cfg.brightness < 0f) 0.4f else 1f) // the value shown is the system one, not a choice
        )
        Text("${(drag * 100).toInt()}%", color = colors.onBg, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 1, softWrap = false, modifier = Modifier.widthIn(min = 48.dp).alpha(if (cfg.brightness < 0f) 0.4f else 1f))
        Spacer(Modifier.width(dimensionResource(R.dimen.spacing_sm)))
        FontChip(stringResource(R.string.sheet_brightness_system), FontFamily.Default, selected = cfg.brightness < 0f, compact = true) { cfg.updateBrightness(-1f); changed() }
    }
}

@Composable
private fun SheetTab(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = LocalAppColors.current
    Column(
        modifier
            .heightIn(min = dimensionResource(R.dimen.row_min_height))
            .clickable(role = Role.Tab) { onClick() },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(label, style = MaterialTheme.typography.titleMedium, color = if (selected) colors.onBg else colors.onBgMuted)
        Spacer(Modifier.height(dimensionResource(R.dimen.spacing_xs)))
        Box(Modifier.width(32.dp).height(dimensionResource(R.dimen.sheet_tab_underline)).background(if (selected) colors.onBg else colors.bg))
    }
}

@Composable
private fun SheetLabel(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, color = LocalAppColors.current.onBg, modifier = Modifier.padding(top = dimensionResource(R.dimen.spacing_sm), bottom = dimensionResource(R.dimen.spacing_sm)))
}

@Composable
internal fun FontChip(label: String, family: FontFamily, selected: Boolean, compact: Boolean = false, onClick: () -> Unit) {
    val colors = LocalAppColors.current
    Box(
        Modifier
            .heightIn(min = dimensionResource(R.dimen.touch_target_min))
            .clip(CircleShape)
            .background(if (selected) colors.onBg else colors.surface)
            .clickable(role = Role.Button) { onClick() }
            .padding(horizontal = dimensionResource(if (compact) R.dimen.spacing_md else R.dimen.spacing_16)),
        contentAlignment = Alignment.Center
    ) { Text(label, fontFamily = family, fontSize = if (compact) 14.sp else 16.sp, color = if (selected) colors.bg else colors.onBg) }
}

@Composable
internal fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val colors = LocalAppColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = dimensionResource(R.dimen.touch_target_min))
            .clickable(role = Role.Switch) { onChange(!checked) },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = colors.onBg, modifier = Modifier.weight(1f))
        Switch(
            checked = checked, onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = colors.bg, checkedTrackColor = colors.onBg,
                uncheckedThumbColor = colors.onBgMuted, uncheckedTrackColor = colors.divider, uncheckedBorderColor = colors.divider
            )
        )
    }
}

/** Label, value in the middle, [-] and [+] that repeat while held. One relayout per step, no dragging. */
@Composable
internal fun Stepper(label: String, value: String, onMinus: () -> Unit, onPlus: () -> Unit) {
    val colors = LocalAppColors.current
    Row(Modifier.fillMaxWidth().padding(vertical = dimensionResource(R.dimen.spacing_xs)), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = colors.onBg, modifier = Modifier.weight(1f))
        StepButton(stringResource(R.string.symbol_minus), stringResource(R.string.sheet_decrease, label), onMinus)
        Text(value, color = colors.onBg, fontSize = 17.sp, modifier = Modifier.widthIn(min = 72.dp), textAlign = TextAlign.Center, maxLines = 1, softWrap = false)
        StepButton(stringResource(R.string.symbol_plus), stringResource(R.string.sheet_increase, label), onPlus)
    }
}

@Composable
private fun StepButton(symbol: String, description: String, onStep: () -> Unit) {
    val colors = LocalAppColors.current
    val step by rememberUpdatedState(onStep)
    val scope = rememberCoroutineScope()
    Box(
        Modifier
            .size(dimensionResource(R.dimen.touch_target_min))
            .clip(CircleShape)
            .background(colors.surface)
            .semantics { contentDescription = description }
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    step()
                    val job = scope.launch { delay(400); while (true) { step(); delay(120) } }
                    tryAwaitRelease()
                    job.cancel()
                })
            },
        contentAlignment = Alignment.Center
    ) { Text(symbol, color = colors.onBg, fontSize = 24.sp) }
}

// The four steppers are shared by the reader sheet and the Settings screens, so both change the same values the same way.
@Composable
internal fun FontSizeStepper(cfg: LibraryConfig, changed: () -> Unit) = Stepper(stringResource(R.string.dimension_label), "${(cfg.fontSizeScale * 100).roundToInt()}%",
    { cfg.updateFontSize((cfg.fontSizeScale - 0.1f).coerceAtLeast(0.5f)); changed() },
    { cfg.updateFontSize((cfg.fontSizeScale + 0.1f).coerceAtMost(2.5f)); changed() })

@Composable
internal fun LineSpacingStepper(cfg: LibraryConfig, changed: () -> Unit) = Stepper(stringResource(R.string.line_spacing_label), String.format(Locale.getDefault(), "%.1f", cfg.lineSpacing),
    { cfg.updateLineSpacing((cfg.lineSpacing - 0.1f).coerceAtLeast(1.0f)); changed() },
    { cfg.updateLineSpacing((cfg.lineSpacing + 0.1f).coerceAtMost(2.0f)); changed() })

@Composable
internal fun SideMarginStepper(cfg: LibraryConfig, changed: () -> Unit) = Stepper(stringResource(R.string.margins_label), "${(cfg.sideMargin * 100).roundToInt()}%",
    { cfg.updateSideMargin((cfg.sideMargin - 0.02f).coerceAtLeast(0.02f)); changed() },
    { cfg.updateSideMargin((cfg.sideMargin + 0.02f).coerceAtMost(0.18f)); changed() })

@Composable
internal fun VerticalMarginStepper(cfg: LibraryConfig, changed: () -> Unit) = Stepper(stringResource(R.string.setting_vertical_margins), "${(cfg.verticalMargin * 100).roundToInt()}%",
    { cfg.updateVerticalMargin((cfg.verticalMargin - 0.01f).coerceAtLeast(0.01f)); changed() },
    { cfg.updateVerticalMargin((cfg.verticalMargin + 0.01f).coerceAtMost(0.08f)); changed() })
