package com.fruscio.reader.ui

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color

data class AppColors(
    val bg: Color,
    val surface: Color,
    val onBg: Color,
    val onBgMuted: Color,
    val onBgFaint: Color,
    val divider: Color,
    val accent: Color,
    val progressTrack: Color
    ,
    // subtle background used to indicate a selected row in lists
    val selectedRowBackground: Color
)

/** Default light palette for composition-local fallback. */
val LocalAppColors = compositionLocalOf { appColorsFor(0f) }

private fun palette(bg: Long, surface: Long, onBg: Long, muted: Long, divider: Long, progress: Long, selected: Color) = AppColors(
    bg = Color(bg), surface = Color(surface), onBg = Color(onBg), onBgMuted = Color(muted), onBgFaint = Color(muted),
    divider = Color(divider), accent = Color(progress), progressTrack = Color(divider), selectedRowBackground = selected
)

/** The same page colours are in `ReadingTheme` (reading engine) and in `colors.xml` (reader views): change them together. */
fun appColorsFor(mode: Float): AppColors = when (mode.toInt()) {
    1 -> palette(0xFFF3EAD3, 0xFFEBE0C4, 0xFF382E20, 0xFF6B5B41, 0xFFDDCFAE, 0xFF855A00, Color.Black.copy(alpha = 0.05f))
    2 -> palette(0xFF161616, 0xFF202020, 0xFFC8C5BF, 0xFF928F89, 0xFF2E2D2B, 0xFFD3A84A, Color.White.copy(alpha = 0.06f))
    else -> palette(0xFFF8F8F6, 0xFFEEEEEB, 0xFF30302E, 0xFF5F5F5C, 0xFFE2E2DE, 0xFF8A6100, Color.Black.copy(alpha = 0.04f))
}

fun bgColorFor(mode: Float): Color = appColorsFor(mode).bg

fun contentColorFor(mode: Float): Color = appColorsFor(mode).onBg
