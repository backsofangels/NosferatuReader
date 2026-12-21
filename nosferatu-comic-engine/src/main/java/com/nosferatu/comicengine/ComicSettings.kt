package com.nosferatu.comicengine

/**
 * @param background color behind the page (the reading theme's background).
 * @param rtl manga order: the left half of the screen goes forward, and a swipe to the right does.
 * @param fitWidth scale the page to the view width (a tall page then scrolls); off fits the whole page.
 * @param invertTouches swaps the left and right tap zones.
 * @param volumeKeys turns pages with the volume keys (up = forward).
 * @param tapCenter side of the central block (fraction of the view, both axes) that opens the menu instead of turning the page.
 */
data class ComicSettings(
    val background: Int = 0xFF222222.toInt(),
    val rtl: Boolean = false,
    val fitWidth: Boolean = false,
    val invertTouches: Boolean = false,
    val volumeKeys: Boolean = false,
    val tapCenter: Float = 0.4f,
)
