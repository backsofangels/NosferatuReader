package com.fruscio.reader.ui.screens.settings

import android.os.Build

data class SettingItem(
    val key: SettingKey,
    val titleRes: Int,
    val categoryRes: Int
)

val settingsList = listOfNotNull(
    SettingItem(SettingKey.FONT_CHOICE, com.fruscio.reader.R.string.setting_font_choice, com.fruscio.reader.R.string.category_appearance),
    SettingItem(SettingKey.FONT_SIZE, com.fruscio.reader.R.string.setting_font_size, com.fruscio.reader.R.string.category_appearance),
    SettingItem(SettingKey.FORCE_BOLD, com.fruscio.reader.R.string.setting_force_bold, com.fruscio.reader.R.string.category_appearance),
    SettingItem(SettingKey.LINE_SPACING, com.fruscio.reader.R.string.setting_line_spacing, com.fruscio.reader.R.string.category_appearance),
    SettingItem(SettingKey.PUBLISHER_STYLES, com.fruscio.reader.R.string.setting_publisher_styles, com.fruscio.reader.R.string.category_appearance),
    // StaticLayout justifies from Android 8 only, so the row is not offered below.
    SettingItem(SettingKey.JUSTIFY, com.fruscio.reader.R.string.setting_justify, com.fruscio.reader.R.string.category_appearance).takeIf { Build.VERSION.SDK_INT >= Build.VERSION_CODES.O },
    SettingItem(SettingKey.HYPHENATION, com.fruscio.reader.R.string.setting_hyphenation, com.fruscio.reader.R.string.category_appearance),
    SettingItem(SettingKey.BACKGROUND_COLOR, com.fruscio.reader.R.string.setting_background_color, com.fruscio.reader.R.string.category_appearance),
    SettingItem(SettingKey.MARGINS, com.fruscio.reader.R.string.setting_margins, com.fruscio.reader.R.string.category_appearance),
    SettingItem(SettingKey.VERTICAL_MARGINS, com.fruscio.reader.R.string.setting_vertical_margins, com.fruscio.reader.R.string.category_appearance),
    SettingItem(SettingKey.BRIGHTNESS, com.fruscio.reader.R.string.setting_brightness, com.fruscio.reader.R.string.category_appearance),
    SettingItem(SettingKey.KEEP_SCREEN_ON, com.fruscio.reader.R.string.setting_keep_screen_on, com.fruscio.reader.R.string.category_appearance),
    SettingItem(SettingKey.LOCK_COVER, com.fruscio.reader.R.string.setting_lock_cover, com.fruscio.reader.R.string.category_appearance),
    SettingItem(SettingKey.STATUS_CLOCK, com.fruscio.reader.R.string.setting_status_clock, com.fruscio.reader.R.string.category_status_bar),
    SettingItem(SettingKey.STATUS_BATTERY, com.fruscio.reader.R.string.setting_status_battery, com.fruscio.reader.R.string.category_status_bar),
    SettingItem(SettingKey.STATUS_TITLE, com.fruscio.reader.R.string.setting_status_title, com.fruscio.reader.R.string.category_status_bar),
    SettingItem(SettingKey.STATUS_PERCENT, com.fruscio.reader.R.string.setting_status_percent, com.fruscio.reader.R.string.category_status_bar),
    SettingItem(SettingKey.TAP_ZONE, com.fruscio.reader.R.string.setting_tap_zone, com.fruscio.reader.R.string.category_navigation),
    SettingItem(SettingKey.VOLUME_STEP, com.fruscio.reader.R.string.setting_volume_step, com.fruscio.reader.R.string.category_navigation),
    SettingItem(SettingKey.LIBRARY_FOLDER, com.fruscio.reader.R.string.setting_library_folder, com.fruscio.reader.R.string.category_library),
    SettingItem(SettingKey.INVERT_TOUCHES, com.fruscio.reader.R.string.setting_invert_touches, com.fruscio.reader.R.string.category_navigation),
    SettingItem(SettingKey.VOLUME_KEYS, com.fruscio.reader.R.string.setting_volume_keys, com.fruscio.reader.R.string.category_navigation),
    SettingItem(SettingKey.AUTOMATIC_SCAN, com.fruscio.reader.R.string.setting_automatic_scan, com.fruscio.reader.R.string.category_library),
    SettingItem(SettingKey.EXPORT_DATABASE, com.fruscio.reader.R.string.setting_export_database, com.fruscio.reader.R.string.category_library),
    SettingItem(SettingKey.LANGUAGE, com.fruscio.reader.R.string.setting_language, com.fruscio.reader.R.string.setting_language),
    SettingItem(SettingKey.HELP, com.fruscio.reader.R.string.setting_help, com.fruscio.reader.R.string.category_about),
    SettingItem(SettingKey.ABOUT, com.fruscio.reader.R.string.setting_about, com.fruscio.reader.R.string.category_about),
    SettingItem(SettingKey.LICENSES, com.fruscio.reader.R.string.setting_licenses, com.fruscio.reader.R.string.category_about),
    // Hidden when the launcher is installed (SettingsScreen).
    SettingItem(SettingKey.CHECK_UPDATES, com.fruscio.reader.R.string.setting_check_updates, com.fruscio.reader.R.string.category_about),
    // Test aid, debug builds only.
    SettingItem(SettingKey.WIPE_LIBRARY, com.fruscio.reader.R.string.setting_wipe_library, com.fruscio.reader.R.string.category_library).takeIf { com.fruscio.reader.BuildConfig.DEBUG }
)