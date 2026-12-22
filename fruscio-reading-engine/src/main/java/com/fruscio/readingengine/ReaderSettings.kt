package com.fruscio.readingengine

import android.graphics.Typeface
import java.util.Locale

/** Page colors: the same backgrounds as the app shell (see the shell's ui/AppColors.kt), so the page does not show as a band between the bars. */
enum class ReadingTheme(val background: Int, val text: Int) {
    LIGHT(0xFFF8F8F6.toInt(), 0xFF30302E.toInt()),
    SEPIA(0xFFF3EAD3.toInt(), 0xFF382E20.toInt()),
    DARK(0xFF161616.toInt(), 0xFFC8C5BF.toInt()),
}

/**
 * @param fontSizeScale multiplier of a 16dp body, like the app's `font_size_scale` (0.85 by default).
 * @param invertTouches swaps the left and right tap zones.
 * @param volumeKeys turns pages with the volume keys (up = forward).
 * @param typeface body font; null is the system serif. Keep one instance: a new one counts as a change and relays out.
 * @param bold draws all the text bold, whatever the book says.
 * @param lineSpacing line height as a multiple of the font's own (1 = tight, 2 = double).
 * @param sideMargin left and right margin, each as a fraction of the view width (0.1 = 10%).
 * @param verticalMargin top and bottom margin, each as a fraction of the view height (0.02 = 2%).
 * @param publisherStyles apply the book's own CSS (italics, alignment, indents...); off shows plain text and is faster.
 * @param justify spread each line to the full width (Android 8+; ignored below).
 * @param hyphenation break long words at the line end, with the patterns of [locale].
 * @param locale language of the text, for hyphenation; null is the system language.
 * @param tapCenter side of the central block (fraction of the view, both axes) that opens the menu instead of turning the page.
 * @param volumeChapter the volume keys skip a whole chapter instead of a page.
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
    val verticalMargin: Float = 0.02f,
    val publisherStyles: Boolean = true,
    val justify: Boolean = false,
    val hyphenation: Boolean = false,
    val locale: Locale? = null,
    val tapCenter: Float = 0.4f,
    val volumeChapter: Boolean = false,
)
