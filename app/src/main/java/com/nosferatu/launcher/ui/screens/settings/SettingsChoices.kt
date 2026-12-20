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
    LITERATA(com.nosferatu.launcher.R.string.font_choice_literata, 1.0f);

    companion object {
        fun fromValue(value: Float): FontChoiceOption =
            entries.find { kotlin.math.abs(it.value - value) < 0.01f } ?: DEFAULT
    }
}
