package com.nosferatu.launcher.ui.screens.settings

enum class FontSizeOption(val labelRes: Int, val value: Float) {
    SMALL(com.nosferatu.launcher.R.string.font_size_small, 0.8f),
    MEDIUM(com.nosferatu.launcher.R.string.font_size_medium, 1.1f),
    BIG(com.nosferatu.launcher.R.string.font_size_large, 1.5f);

    companion object {
        fun fromValue(value: Float): FontSizeOption =
            entries.find { it.value == value } ?: MEDIUM
    }
}

/** Preset of the line spacing slider in the reader; a custom value from the slider selects the nearest one. */
enum class LineSpacingOption(val labelRes: Int, val value: Float) {
    COMPACT(com.nosferatu.launcher.R.string.line_spacing_compact, 1.3f),
    NORMAL(com.nosferatu.launcher.R.string.line_spacing_normal, 1.5f),
    AIRY(com.nosferatu.launcher.R.string.line_spacing_airy, 1.8f);
}

/** Preset of the margins slider in the reader (fraction of the width, each side); a custom value selects the nearest. */
enum class MarginOption(val labelRes: Int, val value: Float) {
    NARROW(com.nosferatu.launcher.R.string.margins_narrow, 0.05f),
    NORMAL(com.nosferatu.launcher.R.string.margins_normal, 0.10f),
    WIDE(com.nosferatu.launcher.R.string.margins_wide, 0.15f);
}

enum class VerticalMarginOption(val labelRes: Int, val value: Float) {
    NARROW(com.nosferatu.launcher.R.string.margins_narrow, 0.01f),
    NORMAL(com.nosferatu.launcher.R.string.margins_normal, 0.02f),
    WIDE(com.nosferatu.launcher.R.string.margins_wide, 0.05f);
}

enum class BackgroundColorOption(val labelRes: Int, val value: Float) {
    WHITE(com.nosferatu.launcher.R.string.color_white, 0.0f),
    CREAM(com.nosferatu.launcher.R.string.color_cream, 1.0f),
    BLACK(com.nosferatu.launcher.R.string.color_black, 2.0f);

    companion object {
        fun fromValue(value: Float): BackgroundColorOption =
            entries.find { kotlin.math.abs(it.value - value) < 0.01f } ?: WHITE
    }
}

enum class FontChoiceOption(val labelRes: Int, val value: Float) {
    DEFAULT(com.nosferatu.launcher.R.string.font_choice_default, 0.0f),
    LITERATA(com.nosferatu.launcher.R.string.font_choice_literata, 1.0f),
    LORA(com.nosferatu.launcher.R.string.font_choice_lora, 2.0f),
    SOURCE_SERIF(com.nosferatu.launcher.R.string.font_choice_source_serif, 3.0f),
    ATKINSON(com.nosferatu.launcher.R.string.font_choice_atkinson, 4.0f);

    companion object {
        fun fromValue(value: Float): FontChoiceOption =
            entries.find { kotlin.math.abs(it.value - value) < 0.01f } ?: DEFAULT
    }
}

/** Presets of the reader brightness; a custom value from the slider in the reader selects the nearest. */
enum class BrightnessOption(val labelRes: Int, val value: Float) {
    SYSTEM(com.nosferatu.launcher.R.string.brightness_system, -1f),
    LOW(com.nosferatu.launcher.R.string.brightness_low, 0.15f),
    MEDIUM(com.nosferatu.launcher.R.string.brightness_medium, 0.4f),
    HIGH(com.nosferatu.launcher.R.string.brightness_high, 0.7f),
    MAX(com.nosferatu.launcher.R.string.brightness_max, 1f);
}

/** Size of the central block of the page that opens the menu (the rest of the page turns it). */
enum class TapZoneOption(val labelRes: Int, val value: Float) {
    SMALL(com.nosferatu.launcher.R.string.tap_zone_small, 0.2f),
    NORMAL(com.nosferatu.launcher.R.string.tap_zone_normal, 0.4f),
    LARGE(com.nosferatu.launcher.R.string.tap_zone_large, 0.6f);
}

enum class VolumeStepOption(val labelRes: Int, val value: Float) {
    PAGE(com.nosferatu.launcher.R.string.volume_step_page, 0f),
    CHAPTER(com.nosferatu.launcher.R.string.volume_step_chapter, 1f);
}
