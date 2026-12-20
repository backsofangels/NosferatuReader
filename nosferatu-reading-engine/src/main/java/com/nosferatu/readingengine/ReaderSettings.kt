package com.nosferatu.readingengine

import android.graphics.Typeface

/** Page colors, same values as the Readium CSS themes the app uses today. */
enum class ReadingTheme(val background: Int, val text: Int) {
    LIGHT(0xFFFFFFFF.toInt(), 0xFF121212.toInt()),
    SEPIA(0xFFFAF4E8.toInt(), 0xFF121212.toInt()),
    DARK(0xFF000000.toInt(), 0xFFFEFEFE.toInt()),
}

/**
 * @param fontSizeScale multiplier of a 16dp body, like the app's `font_size_scale` (0.85 by default).
 * @param invertTouches swaps the left and right tap zones.
 * @param volumeKeys turns pages with the volume keys (up = forward).
 * @param typeface body font; null is the system serif. Keep one instance: a new one counts as a change and relays out.
 * @param bold draws all the text bold, whatever the book says.
 */
data class ReaderSettings(
    val theme: ReadingTheme = ReadingTheme.LIGHT,
    val fontSizeScale: Float = 0.85f,
    val invertTouches: Boolean = false,
    val volumeKeys: Boolean = false,
    val typeface: Typeface? = null,
    val bold: Boolean = false,
)
