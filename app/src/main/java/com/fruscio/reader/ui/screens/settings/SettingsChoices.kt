package com.fruscio.reader.ui.screens.settings

import androidx.appcompat.app.AppCompatDelegate

enum class FontSizeOption(val labelRes: Int, val value: Float) {
    SMALL(com.fruscio.reader.R.string.font_size_small, 0.8f),
    MEDIUM(com.fruscio.reader.R.string.font_size_medium, 1.1f),
    BIG(com.fruscio.reader.R.string.font_size_large, 1.5f);

    companion object {
        fun fromValue(value: Float): FontSizeOption =
            entries.find { it.value == value } ?: MEDIUM
    }
}

/** Preset of the line spacing slider in the reader; a custom value from the slider selects the nearest one. */
enum class LineSpacingOption(val labelRes: Int, val value: Float) {
    COMPACT(com.fruscio.reader.R.string.line_spacing_compact, 1.3f),
    NORMAL(com.fruscio.reader.R.string.line_spacing_normal, 1.5f),
    AIRY(com.fruscio.reader.R.string.line_spacing_airy, 1.8f);
}

/** Preset of the margins slider in the reader (fraction of the width, each side); a custom value selects the nearest. */
enum class MarginOption(val labelRes: Int, val value: Float) {
    NARROW(com.fruscio.reader.R.string.margins_narrow, 0.05f),
    NORMAL(com.fruscio.reader.R.string.margins_normal, 0.10f),
    WIDE(com.fruscio.reader.R.string.margins_wide, 0.15f);
}

enum class VerticalMarginOption(val labelRes: Int, val value: Float) {
    NARROW(com.fruscio.reader.R.string.margins_narrow, 0.01f),
    NORMAL(com.fruscio.reader.R.string.margins_normal, 0.02f),
    WIDE(com.fruscio.reader.R.string.margins_wide, 0.05f);
}

/** App language; the empty tag follows the device. AppCompat keeps the choice, not LibraryConfig. */
enum class LanguageOption(val labelRes: Int, val tag: String) {
    SYSTEM(com.fruscio.reader.R.string.language_system, ""),
    ITALIAN(com.fruscio.reader.R.string.language_italian, "it"),
    ENGLISH(com.fruscio.reader.R.string.language_english, "en"),
    SPANISH(com.fruscio.reader.R.string.language_spanish, "es"),
    FRENCH(com.fruscio.reader.R.string.language_french, "fr"),
    GERMAN(com.fruscio.reader.R.string.language_german, "de"),
    PORTUGUESE(com.fruscio.reader.R.string.language_portuguese, "pt");

    companion object {
        fun current(): LanguageOption {
            val language = AppCompatDelegate.getApplicationLocales().get(0)?.language
            return entries.find { it.tag == language } ?: SYSTEM
        }
    }
}

enum class BackgroundColorOption(val labelRes: Int, val value: Float) {
    WHITE(com.fruscio.reader.R.string.color_white, 0.0f),
    CREAM(com.fruscio.reader.R.string.color_cream, 1.0f),
    BLACK(com.fruscio.reader.R.string.color_black, 2.0f);

    companion object {
        fun fromValue(value: Float): BackgroundColorOption =
            entries.find { kotlin.math.abs(it.value - value) < 0.01f } ?: WHITE
    }
}

enum class FontChoiceOption(val labelRes: Int, val value: Float) {
    DEFAULT(com.fruscio.reader.R.string.font_choice_default, 0.0f),
    LITERATA(com.fruscio.reader.R.string.font_choice_literata, 1.0f),
    LORA(com.fruscio.reader.R.string.font_choice_lora, 2.0f),
    SOURCE_SERIF(com.fruscio.reader.R.string.font_choice_source_serif, 3.0f),
    ATKINSON(com.fruscio.reader.R.string.font_choice_atkinson, 4.0f);

    companion object {
        fun fromValue(value: Float): FontChoiceOption =
            entries.find { kotlin.math.abs(it.value - value) < 0.01f } ?: DEFAULT
    }
}

/** Presets of the reader brightness; a custom value from the slider in the reader selects the nearest. */
enum class BrightnessOption(val labelRes: Int, val value: Float) {
    SYSTEM(com.fruscio.reader.R.string.brightness_system, -1f),
    LOW(com.fruscio.reader.R.string.brightness_low, 0.15f),
    MEDIUM(com.fruscio.reader.R.string.brightness_medium, 0.4f),
    HIGH(com.fruscio.reader.R.string.brightness_high, 0.7f),
    MAX(com.fruscio.reader.R.string.brightness_max, 1f);
}

/** Size of the central block of the page that opens the menu (the rest of the page turns it). */
enum class TapZoneOption(val labelRes: Int, val value: Float) {
    SMALL(com.fruscio.reader.R.string.tap_zone_small, 0.2f),
    NORMAL(com.fruscio.reader.R.string.tap_zone_normal, 0.4f),
    LARGE(com.fruscio.reader.R.string.tap_zone_large, 0.6f);
}

enum class VolumeStepOption(val labelRes: Int, val value: Float) {
    PAGE(com.fruscio.reader.R.string.volume_step_page, 0f),
    CHAPTER(com.fruscio.reader.R.string.volume_step_chapter, 1f);
}
