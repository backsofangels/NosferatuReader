package com.fruscio.reader.library

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.os.Environment
import android.util.Log
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import java.io.File
import androidx.core.content.edit
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

class LibraryConfig(private val context: Context) {
    private val TAG = "LibraryConfig"
    private val prefs = context.getSharedPreferences("library_prefs", Context.MODE_PRIVATE)

    companion object {
        private const val KEY_ROOT_PATH = "root_path"
        private const val KEY_BACKGROUND_MODE = "background_mode"
        private const val KEY_FONT_SIZE = "font_size_scale"
        private const val KEY_FONT_CHOICE = "font_choice"
        private const val KEY_FORCE_BOLD = "force_bold"
        private const val KEY_LINE_SPACING = "line_spacing"
        private const val KEY_SIDE_MARGIN = "side_margin"
        private const val KEY_PUBLISHER_STYLES = "publisher_styles"
        private const val KEY_VOLUME_KEYS = "volume_keys"
        private const val KEY_INVERT_TOUCHES = "invert_touches"
        private const val KEY_JUSTIFY = "justify"
        private const val KEY_LIBRARY_SORT = "library_sort"
        private const val KEY_VERTICAL_MARGIN = "vertical_margin"
        private const val KEY_AUTOMATIC_SCAN = "automatic_scan"
        private const val KEY_READER_HINT_SEEN = "reader_hint_seen"
        private const val KEY_HYPHENATION = "hyphenation"
        private const val KEY_BRIGHTNESS = "brightness"
        private const val KEY_KEEP_SCREEN_ON = "keep_screen_on"
        private const val KEY_STATUS_CLOCK = "status_clock"
        private const val KEY_STATUS_BATTERY = "status_battery"
        private const val KEY_STATUS_TITLE = "status_title"
        private const val KEY_STATUS_PERCENT = "status_percent"
        private const val KEY_TAP_CENTER = "tap_center"
        private const val KEY_VOLUME_STEP = "volume_step"
        private const val KEY_LOCK_COVER = "lock_cover"
        private const val KEY_LOCK_COVER_APPLIED = "lock_cover_applied"
        private const val KEY_COMIC_RTL = "comic_rtl"
        private const val KEY_COMIC_FIT_WIDTH = "comic_fit_width"
        // Avoid accessing Android Environment at class initialization time so JVM unit tests
        // can instantiate/mocking this class without triggering Android API calls.
        private val DEFAULT_PATH: String
            get() = try {
                Environment.getExternalStorageDirectory().absolutePath
            } catch (t: Throwable) {
                // Fallback to user home on non-Android environments (tests)
                System.getProperty("user.home") ?: "/"
            }
        // 🔴 OPTIMIZATION: Reduced from 1.1f to 0.85f for low-memory devices
        // Smaller font = smaller rendering viewport = fewer tiles = less memory
        private const val DEFAULT_FONT_SIZE = 0.85f
        private const val DEFAULT_BACKGROUND_MODE = 0.0f // 0 = bianco, 1 = panna, 2 = nero
        private const val DEFAULT_LINE_SPACING = 1.5f // multiplo dell'interlinea del font, 1.0..2.0
        private const val DEFAULT_SIDE_MARGIN = 0.1f // margine sinistro e destro, frazione della larghezza, 0.02..0.18
    }

    var rootPath: String
        get() {
            val path = prefs.getString(KEY_ROOT_PATH, DEFAULT_PATH) ?: DEFAULT_PATH
            Log.d(TAG, "Getting root path: $path")
            return path
        }
        set(value) {
            Log.d(TAG, "Setting root path to: $value")
            prefs.edit { putString(KEY_ROOT_PATH, value) }
        }

    fun getRootDirectory(): File {
        val dir = File(rootPath)
        Log.d(TAG, "Root directory: ${dir.absolutePath} (exists: ${dir.exists()})")
        return dir
    }

    var fontSizeScale by mutableFloatStateOf(
        prefs.getFloat(KEY_FONT_SIZE, DEFAULT_FONT_SIZE)
    )
        private set

    var fontChoice by mutableFloatStateOf(
        prefs.getFloat(KEY_FONT_CHOICE, 0.0f)
    )
        private set

    fun updateFontChoice(newValue: Float) {
        fontChoice = newValue
        prefs.edit().putFloat(KEY_FONT_CHOICE, newValue).apply()
    }

    fun updateFontSize(newValue: Float) {
        fontSizeScale = newValue
        prefs.edit().putFloat(KEY_FONT_SIZE, newValue).apply()
        Log.d(TAG, "Font size scale aggiornato e salvato: $newValue")
    }

    var lineSpacing by mutableFloatStateOf(prefs.getFloat(KEY_LINE_SPACING, DEFAULT_LINE_SPACING))
        private set

    fun updateLineSpacing(newValue: Float) {
        lineSpacing = newValue
        prefs.edit().putFloat(KEY_LINE_SPACING, newValue).apply()
        Log.d(TAG, "Line spacing aggiornato e salvato: $newValue")
    }

    var sideMargin by mutableFloatStateOf(prefs.getFloat(KEY_SIDE_MARGIN, DEFAULT_SIDE_MARGIN))
        private set

    fun updateSideMargin(newValue: Float) {
        sideMargin = newValue
        prefs.edit().putFloat(KEY_SIDE_MARGIN, newValue).apply()
        Log.d(TAG, "Side margin aggiornato e salvato: $newValue")
    }

    var publisherStyles by mutableStateOf(prefs.getBoolean(KEY_PUBLISHER_STYLES, true))
        private set

    fun updatePublisherStyles(newValue: Boolean) {
        publisherStyles = newValue
        prefs.edit().putBoolean(KEY_PUBLISHER_STYLES, newValue).apply()
        Log.d(TAG, "Publisher styles aggiornato e salvato: $newValue")
    }

    var backgroundMode by mutableFloatStateOf(prefs.getFloat(KEY_BACKGROUND_MODE, DEFAULT_BACKGROUND_MODE))
        private set

    fun updateBackgroundMode(newValue: Float) {
        backgroundMode = newValue
        prefs.edit().putFloat(KEY_BACKGROUND_MODE, newValue).apply()
        Log.d(TAG, "Background mode aggiornato e salvato: $newValue")
    }

    var forceBold by mutableStateOf(prefs.getBoolean(KEY_FORCE_BOLD, false))
        private set

    fun updateForceBold(newValue: Boolean) {
        forceBold = newValue
        prefs.edit().putBoolean(KEY_FORCE_BOLD, newValue).apply()
        Log.d(TAG, "Force bold aggiornato e salvato: $newValue")
    }

    var volumeKeys by mutableStateOf(prefs.getBoolean(KEY_VOLUME_KEYS, false))
        private set

    fun updateVolumeKeys(newValue: Boolean) {
        volumeKeys = newValue
        prefs.edit().putBoolean(KEY_VOLUME_KEYS, newValue).apply()
        Log.d(TAG, "Volume keys aggiornato e salvato: $newValue")
    }

    var invertTouches by mutableStateOf(prefs.getBoolean(KEY_INVERT_TOUCHES, false))
        private set

    fun updateInvertTouches(newValue: Boolean) {
        invertTouches = newValue
        prefs.edit().putBoolean(KEY_INVERT_TOUCHES, newValue).apply()
        Log.d(TAG, "Invert touches aggiornato e salvato: $newValue")
    }

    var justify by mutableStateOf(prefs.getBoolean(KEY_JUSTIFY, false))
        private set

    fun updateJustify(newValue: Boolean) {
        justify = newValue
        prefs.edit { putBoolean(KEY_JUSTIFY, newValue) }
    }

    var hyphenation by mutableStateOf(prefs.getBoolean(KEY_HYPHENATION, false))
        private set

    fun updateHyphenation(newValue: Boolean) {
        hyphenation = newValue
        prefs.edit { putBoolean(KEY_HYPHENATION, newValue) }
    }

    /** Screen brightness of the reader, 0.01..1; negative leaves the system's. */
    var brightness by mutableFloatStateOf(prefs.getFloat(KEY_BRIGHTNESS, -1f))
        private set

    fun updateBrightness(newValue: Float) {
        brightness = newValue
        prefs.edit { putFloat(KEY_BRIGHTNESS, newValue) }
    }

    var keepScreenOn by mutableStateOf(prefs.getBoolean(KEY_KEEP_SCREEN_ON, false))
        private set

    fun updateKeepScreenOn(newValue: Boolean) {
        keepScreenOn = newValue
        prefs.edit { putBoolean(KEY_KEEP_SCREEN_ON, newValue) }
    }

    /** Lock screen shows the cover of the book being read. Off by default: it replaces the user's wallpaper. */
    var lockCover by mutableStateOf(prefs.getBoolean(KEY_LOCK_COVER, false))
        private set

    fun updateLockCover(newValue: Boolean) {
        lockCover = newValue
        prefs.edit { putBoolean(KEY_LOCK_COVER, newValue) }
    }

    /** Cover last put on the lock screen, null if the app did not set it. */
    var lockCoverApplied: String?
        get() = prefs.getString(KEY_LOCK_COVER_APPLIED, null)
        set(value) = prefs.edit { putString(KEY_LOCK_COVER_APPLIED, value) }

    var statusClock by mutableStateOf(prefs.getBoolean(KEY_STATUS_CLOCK, true))
        private set

    fun updateStatusClock(newValue: Boolean) {
        statusClock = newValue
        prefs.edit { putBoolean(KEY_STATUS_CLOCK, newValue) }
    }

    var statusBattery by mutableStateOf(prefs.getBoolean(KEY_STATUS_BATTERY, true))
        private set

    fun updateStatusBattery(newValue: Boolean) {
        statusBattery = newValue
        prefs.edit { putBoolean(KEY_STATUS_BATTERY, newValue) }
    }

    var statusTitle by mutableStateOf(prefs.getBoolean(KEY_STATUS_TITLE, true))
        private set

    fun updateStatusTitle(newValue: Boolean) {
        statusTitle = newValue
        prefs.edit { putBoolean(KEY_STATUS_TITLE, newValue) }
    }

    var statusPercent by mutableStateOf(prefs.getBoolean(KEY_STATUS_PERCENT, true))
        private set

    fun updateStatusPercent(newValue: Boolean) {
        statusPercent = newValue
        prefs.edit { putBoolean(KEY_STATUS_PERCENT, newValue) }
    }

    /** Side of the central block that opens the reader menu, as a fraction of the screen (0.4 = 30%..70%). */
    var tapCenter by mutableFloatStateOf(prefs.getFloat(KEY_TAP_CENTER, 0.4f))
        private set

    fun updateTapCenter(newValue: Float) {
        tapCenter = newValue
        prefs.edit { putFloat(KEY_TAP_CENTER, newValue) }
    }

    /** Comics: manga order (left half goes forward). */
    var comicRtl by mutableStateOf(prefs.getBoolean(KEY_COMIC_RTL, false))
        private set

    fun updateComicRtl(newValue: Boolean) {
        comicRtl = newValue
        prefs.edit { putBoolean(KEY_COMIC_RTL, newValue) }
    }

    /** Comics: scale the page to the screen width (a tall page scrolls) instead of fitting the whole page. */
    var comicFitWidth by mutableStateOf(prefs.getBoolean(KEY_COMIC_FIT_WIDTH, false))
        private set

    fun updateComicFitWidth(newValue: Boolean) {
        comicFitWidth = newValue
        prefs.edit { putBoolean(KEY_COMIC_FIT_WIDTH, newValue) }
    }

    /** What the volume keys skip: 0 a page, 1 a chapter. */
    var volumeStep by mutableFloatStateOf(prefs.getFloat(KEY_VOLUME_STEP, 0f))
        private set

    fun updateVolumeStep(newValue: Float) {
        volumeStep = newValue
        prefs.edit { putFloat(KEY_VOLUME_STEP, newValue) }
    }

    /** Top and bottom margin, each as a fraction of the page height (0.02 = 2%), 0.01..0.08. */
    var verticalMargin by mutableFloatStateOf(prefs.getFloat(KEY_VERTICAL_MARGIN, 0.02f))
        private set

    fun updateVerticalMargin(newValue: Float) {
        verticalMargin = newValue
        prefs.edit { putFloat(KEY_VERTICAL_MARGIN, newValue) }
    }

    /** The first-open hint of the reader (tap zones) was shown once. */
    var readerHintSeen: Boolean
        get() = prefs.getBoolean(KEY_READER_HINT_SEEN, false)
        set(value) = prefs.edit { putBoolean(KEY_READER_HINT_SEEN, value) }

    /** Scan the library folder every time the app starts. */
    var automaticScan by mutableStateOf(prefs.getBoolean(KEY_AUTOMATIC_SCAN, true))
        private set

    fun updateAutomaticScan(newValue: Boolean) {
        automaticScan = newValue
        prefs.edit { putBoolean(KEY_AUTOMATIC_SCAN, newValue) }
    }

    /** Order of the book list, the ordinal of [LibrarySort]. */
    var librarySort: LibrarySort
        get() = LibrarySort.entries.getOrElse(prefs.getInt(KEY_LIBRARY_SORT, 0)) { LibrarySort.RECENT }
        set(value) { prefs.edit { putInt(KEY_LIBRARY_SORT, value.ordinal) } }
}
