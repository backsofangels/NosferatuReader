package com.nosferatu.launcher.ui.screens.settings

import android.os.Build

data class SettingItem(
    val key: SettingKey,
    val titleRes: Int,
    val categoryRes: Int
)

val settingsList = listOfNotNull(
    SettingItem(SettingKey.FONT_CHOICE, com.nosferatu.launcher.R.string.setting_font_choice, com.nosferatu.launcher.R.string.category_appearance),
    SettingItem(SettingKey.FONT_SIZE, com.nosferatu.launcher.R.string.setting_font_size, com.nosferatu.launcher.R.string.category_appearance),
    SettingItem(SettingKey.FORCE_BOLD, com.nosferatu.launcher.R.string.setting_force_bold, com.nosferatu.launcher.R.string.category_appearance),
    SettingItem(SettingKey.LINE_SPACING, com.nosferatu.launcher.R.string.setting_line_spacing, com.nosferatu.launcher.R.string.category_appearance),
    SettingItem(SettingKey.PUBLISHER_STYLES, com.nosferatu.launcher.R.string.setting_publisher_styles, com.nosferatu.launcher.R.string.category_appearance),
    // StaticLayout justifies from Android 8 only, so the row is not offered below.
    SettingItem(SettingKey.JUSTIFY, com.nosferatu.launcher.R.string.setting_justify, com.nosferatu.launcher.R.string.category_appearance).takeIf { Build.VERSION.SDK_INT >= Build.VERSION_CODES.O },
    SettingItem(SettingKey.HYPHENATION, com.nosferatu.launcher.R.string.setting_hyphenation, com.nosferatu.launcher.R.string.category_appearance),
    SettingItem(SettingKey.BACKGROUND_COLOR, com.nosferatu.launcher.R.string.setting_background_color, com.nosferatu.launcher.R.string.category_appearance),
    SettingItem(SettingKey.MARGINS, com.nosferatu.launcher.R.string.setting_margins, com.nosferatu.launcher.R.string.category_appearance),
    SettingItem(SettingKey.VERTICAL_MARGINS, com.nosferatu.launcher.R.string.setting_vertical_margins, com.nosferatu.launcher.R.string.category_appearance),
    SettingItem(SettingKey.BRIGHTNESS, com.nosferatu.launcher.R.string.setting_brightness, com.nosferatu.launcher.R.string.category_appearance),
    SettingItem(SettingKey.KEEP_SCREEN_ON, com.nosferatu.launcher.R.string.setting_keep_screen_on, com.nosferatu.launcher.R.string.category_appearance),
    SettingItem(SettingKey.STATUS_CLOCK, com.nosferatu.launcher.R.string.setting_status_clock, com.nosferatu.launcher.R.string.category_status_bar),
    SettingItem(SettingKey.STATUS_BATTERY, com.nosferatu.launcher.R.string.setting_status_battery, com.nosferatu.launcher.R.string.category_status_bar),
    SettingItem(SettingKey.STATUS_TITLE, com.nosferatu.launcher.R.string.setting_status_title, com.nosferatu.launcher.R.string.category_status_bar),
    SettingItem(SettingKey.STATUS_PERCENT, com.nosferatu.launcher.R.string.setting_status_percent, com.nosferatu.launcher.R.string.category_status_bar),
    SettingItem(SettingKey.TAP_ZONE, com.nosferatu.launcher.R.string.setting_tap_zone, com.nosferatu.launcher.R.string.category_navigation),
    SettingItem(SettingKey.VOLUME_STEP, com.nosferatu.launcher.R.string.setting_volume_step, com.nosferatu.launcher.R.string.category_navigation),
    SettingItem(SettingKey.LIBRARY_FOLDER, com.nosferatu.launcher.R.string.setting_library_folder, com.nosferatu.launcher.R.string.category_library),
    SettingItem(SettingKey.INVERT_TOUCHES, com.nosferatu.launcher.R.string.setting_invert_touches, com.nosferatu.launcher.R.string.category_navigation),
    SettingItem(SettingKey.VOLUME_KEYS, com.nosferatu.launcher.R.string.setting_volume_keys, com.nosferatu.launcher.R.string.category_navigation),
    SettingItem(SettingKey.AUTOMATIC_SCAN, com.nosferatu.launcher.R.string.setting_automatic_scan, com.nosferatu.launcher.R.string.category_library),
    SettingItem(SettingKey.EXPORT_DATABASE, com.nosferatu.launcher.R.string.setting_export_database, com.nosferatu.launcher.R.string.category_library),
    SettingItem(SettingKey.HELP, com.nosferatu.launcher.R.string.setting_help, com.nosferatu.launcher.R.string.category_about),
    SettingItem(SettingKey.ABOUT, com.nosferatu.launcher.R.string.setting_about, com.nosferatu.launcher.R.string.category_about),
    SettingItem(SettingKey.LICENSES, com.nosferatu.launcher.R.string.setting_licenses, com.nosferatu.launcher.R.string.category_about),
    // Test aid, debug builds only.
    SettingItem(SettingKey.WIPE_LIBRARY, com.nosferatu.launcher.R.string.setting_wipe_library, com.nosferatu.launcher.R.string.category_library).takeIf { com.nosferatu.launcher.BuildConfig.DEBUG }
)