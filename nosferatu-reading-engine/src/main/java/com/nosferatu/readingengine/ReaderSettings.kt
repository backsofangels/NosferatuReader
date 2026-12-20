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
 * @param lineSpacing line height as a multiple of the font's own (1 = tight, 2 = double).
 * @param sideMargin left and right margin, each as a fraction of the view width (0.1 = 10%).
 * @param publisherStyles apply the book's own CSS (italics, alignment, indents...); off shows plain text and is faster.
 */
data class ReaderSettings(
    val theme: ReadingTheme = ReadingTheme.LIGHT,
    val fontSizeScale: Float = 0.85f,
    val invertTouches: Boolean = false,
    val volumeKeys: Boolean = false,
    val typeface: Typeface? = null,
    val bold: Boolean = false,
    val lineSpacing: Float = 1.5f,
    val sideMargin: Float = 0.1f,
    val publisherStyles: Boolean = true,
)
