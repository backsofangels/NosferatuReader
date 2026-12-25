package com.fruscio.reader.reader

import android.os.Bundle
import android.util.Log
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.fruscio.comicengine.ComicBook
import com.fruscio.comicengine.ComicSettings
import com.fruscio.comicengine.ComicView
import com.fruscio.reader.FruscioApp
import com.fruscio.reader.R
import com.fruscio.reader.library.ReaderConfig
import com.fruscio.readingengine.ReadingTheme
import com.fruscio.readingengine.TapZone
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import kotlin.math.roundToInt

/**
 * Reader for comics (CBZ, CBR): fruscio-comic-engine inside the layout of the text reader (menu, seek bar, footer, bookmarks).
 * Positions are saved as locators in the same JSON shape as the text reader (href = the page's name in the archive),
 * so the library's progress bars and "continue reading" work unchanged.
 */
class ComicReaderActivity : AppCompatActivity(), ReaderHost {
    private val app get() = application as FruscioApp
    private val libraryConfig get() = app.libraryConfig
    private val readerConfig by lazy { ReaderConfig(this) }
    private val bookmarkStore by lazy { BookmarkStore(this) }
    private val statusBar by lazy { ReaderStatusBar(this) }

    private lateinit var view: ComicView
    private var book: ComicBook? = null
    private var bookId = -1L
    private var bookKey = ""
    private var lastLocator: JSONObject? = null
    private var themeMode = 0
    private var isMenuVisible = false
    private var isSeeking = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val path = intent.getStringExtra("BOOK_PATH") ?: return finish()
        bookId = intent.getLongExtra("BOOK_ID", -1)
        bookKey = File(path).name
        val lastLocation = savedInstanceState?.getString(STATE_LOCATOR) ?: intent.getStringExtra("LAST_LOCATION_JSON")

        themeMode = if (readerConfig.readingBackgroundMode >= 0f) readerConfig.readingBackgroundMode.toInt() else libraryConfig.backgroundMode.toInt()
        when (themeMode) {
            1 -> setTheme(R.style.Theme_Fruscio_Cream)
            2 -> setTheme(R.style.Theme_Fruscio_Dark)
            else -> setTheme(R.style.Theme_Fruscio)
        }
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.statusBars())
        }
        setContentView(R.layout.activity_reader)
        // No room for the status bar: it is hidden here, and a sheet that shows it for a moment would otherwise
        // shrink the page and lay the whole chapter out again, twice.
        WindowCompat.setDecorFitsSystemWindows(window, false)
        @Suppress("DEPRECATION") // without this the bar's background shows as a dark strip while a sheet is open
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(android.R.id.content)) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.navigationBars() or WindowInsetsCompat.Type.displayCutout())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        val container = findViewById<FrameLayout>(R.id.reader_container)
        val margin = (48 * resources.displayMetrics.density).toInt() // room for the footer, like the text reader
        container.setPadding(0, margin, 0, margin)
        view = ComicView(this).apply { settings = comicSettings(); listener = comicListener }
        container.addView(view, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)

        findViewById<ImageView>(R.id.btn_back).setOnClickListener { onBackPressedDispatcher.onBackPressed() }
        findViewById<ImageView>(R.id.btn_bookmark_toggle).setOnClickListener { toggleBookmark() }
        findViewById<TextView>(R.id.btn_reader_settings).apply {
            setText(R.string.comic_settings_title)
            setOnClickListener { ReaderSettingsBottomSheet.show(this@ComicReaderActivity, SheetKind.SETTINGS) }
        }
        findViewById<View>(R.id.btn_toc).visibility = View.GONE // a comic has no index
        findViewById<View>(R.id.btn_bookmarks).setOnClickListener { openBookmarksPanel() }
        setupSeekBar()
        statusBar.attach(findViewById(R.id.reader_status_bar_container))
        statusBar.showItems(libraryConfig.statusClock, libraryConfig.statusBattery)
        applyWindowSettings()
        findViewById<TextView>(R.id.menu_book_title).text = intent.getStringExtra("BOOK_TITLE")
        findViewById<TextView>(R.id.menu_book_author).text = intent.getStringExtra("BOOK_AUTHOR")

        lifecycleScope.launch {
            try {
                val opened = withContext(Dispatchers.IO) { ComicBook.open(path) }
                book = opened
                view.open(opened, lastLocation?.let { startPage(opened, it) } ?: 0)
            } catch (t: Throwable) {
                Log.e(TAG, "comic open failed: ${t.message}", t)
                Toast.makeText(this@ComicReaderActivity, getString(R.string.book_open_failed), Toast.LENGTH_LONG).show()
                finish()
            }
        }
    }

    private fun comicSettings() = ComicSettings(
        background = when (themeMode) { 1 -> ReadingTheme.SEPIA.background; 2 -> ReadingTheme.DARK.background; else -> ReadingTheme.LIGHT.background },
        rtl = libraryConfig.comicRtl,
        fitWidth = libraryConfig.comicFitWidth,
        invertTouches = libraryConfig.invertTouches,
        volumeKeys = libraryConfig.volumeKeys,
        tapCenter = libraryConfig.tapCenter,
    )

    private fun applyWindowSettings() {
        val b = libraryConfig.brightness
        window.attributes = window.attributes.apply {
            screenBrightness = if (b < 0f) WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE else b.coerceIn(0.01f, 1f)
        }
        if (libraryConfig.keepScreenOn) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    // --- host contract with the sheets ------------------------------------------------------------

    override val isComic = true
    override fun provideLibraryConfig() = libraryConfig
    override fun provideReaderConfig() = readerConfig

    override fun applyReaderPreferences() {
        val mode = if (readerConfig.readingBackgroundMode >= 0f) readerConfig.readingBackgroundMode.toInt() else libraryConfig.backgroundMode.toInt()
        if (mode != themeMode) return recreate() // the bars are themed from XML attrs; the page comes back through STATE_LOCATOR
        view.settings = comicSettings()
        applyWindowSettings()
    }

    private fun bookmarks() = bookmarkStore.listBookmarksForBookKey(bookKey).sortedBy { it.progression }

    override fun sheetEntries(kind: SheetKind) = bookmarkEntries(this, bookmarks())

    override fun openEntry(kind: SheetKind, position: Int) {
        val name = bookmarks().getOrNull(position)?.href ?: return
        book?.indexOfPage(name)?.takeIf { it >= 0 }?.let { view.goTo(it) }
    }

    override fun removeBookmark(position: Int) {
        bookmarks().getOrNull(position)?.let { bookmarkStore.removeBookmarkForBookKey(bookKey, it.locatorJson) }
        updateBookmarkIcon()
    }

    // --- pages and position ---------------------------------------------------------------------

    private val comicListener = object : ComicView.Listener {
        override fun onTap(zone: TapZone): Boolean {
            if (zone == TapZone.CENTER || isMenuVisible) { toggleMenu(); return true }
            return false
        }

        override fun onPageChanged(index: Int, count: Int) {
            com.fruscio.reader.ui.LockWallpaper.syncInBackground(this@ComicReaderActivity, libraryConfig, intent.getStringExtra("BOOK_COVER"))
            val b = book ?: return
            val total = if (count > 1) index / (count - 1).toDouble() else 0.0
            lastLocator = JSONObject()
                .put("href", b.pages[index])
                .put("type", "image/*")
                .put("locations", JSONObject().put("progression", 0.0).put("position", index + 1).put("totalProgression", (total * 1_000_000).roundToInt() / 1_000_000.0))
            updateUi(total, index, count)
            updateBookmarkIcon()
        }
    }

    /** The page a saved locator points at: by name, else by the fraction of the book. */
    private fun startPage(b: ComicBook, locatorJson: String): Int = try {
        val json = JSONObject(locatorJson)
        val byName = b.indexOfPage(json.getString("href"))
        if (byName >= 0) byName
        else (json.getJSONObject("locations").getDouble("totalProgression") * (b.pages.size - 1)).roundToInt()
    } catch (_: Exception) { 0 }

    // Fills the menu; while it is hidden this waits (see NativeReaderActivity).
    private var updateMenu: (() -> Unit)? = null

    private fun updateUi(total: Double, index: Int, count: Int) {
        val percent = (total * 100).roundToInt().coerceIn(0, 100)
        val pageText = getString(R.string.page_of_chapter, index + 1, count)
        val title = findViewById<TextView>(R.id.menu_book_title).text
        findViewById<TextView>(R.id.immersive_footer_chapter).text = if (libraryConfig.statusTitle) title else ""
        findViewById<TextView>(R.id.immersive_footer_text).text = listOfNotNull(
            pageText.takeIf { libraryConfig.statusPercent },
            getString(R.string.percent_format, percent).takeIf { libraryConfig.statusPercent },
        ).joinToString(" · ")
        findViewById<ProgressBar>(R.id.immersive_progress_bar).progress = percent
        updateMenu = {
            findViewById<TextView>(R.id.menu_page_text).text = "$pageText · ${getString(R.string.percent_format, percent)}"
            findViewById<SeekBar>(R.id.menu_seek_bar).apply {
                max = (count - 1).coerceAtLeast(1)
                if (!isSeeking) progress = index
            }
        }
        if (isMenuVisible) updateMenu?.invoke()
    }

    private fun setupSeekBar() {
        findViewById<SeekBar>(R.id.menu_seek_bar).setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onStartTrackingTouch(seekBar: SeekBar) { isSeeking = true }

            override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                if (fromUser) findViewById<TextView>(R.id.menu_page_text).text = getString(R.string.page_of_chapter, progress + 1, view.pageCount)
            }

            override fun onStopTrackingTouch(seekBar: SeekBar) {
                isSeeking = false
                view.goTo(seekBar.progress)
            }
        })
    }

    private fun toggleMenu() {
        isMenuVisible = !isMenuVisible
        if (isMenuVisible) updateMenu?.invoke()
        val visible = if (isMenuVisible) View.VISIBLE else View.GONE
        findViewById<View>(R.id.menu_top_bar).visibility = visible
        findViewById<View>(R.id.menu_bottom_bar).visibility = visible
        findViewById<View>(R.id.immersive_footer).visibility = if (isMenuVisible) View.INVISIBLE else View.VISIBLE
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean =
        (::view.isInitialized && view.handleKeyEvent(event)) || super.dispatchKeyEvent(event)

    // --- bookmarks: one per page ----------------------------------------------------------------

    private fun bookmarksOnPage(): List<Bookmark> {
        val name = book?.pages?.getOrNull(view.pageIndex) ?: return emptyList()
        return bookmarkStore.listBookmarksForBookKey(bookKey).filter { it.href == name }
    }

    private fun updateBookmarkIcon() {
        val marked = bookmarksOnPage().isNotEmpty()
        findViewById<ImageView>(R.id.btn_bookmark_toggle).setImageResource(
            if (marked) R.drawable.ic_bookmark_filled else R.drawable.ic_bookmark_outline,
        )
        findViewById<View>(R.id.bookmark_ribbon).visibility = if (marked) View.VISIBLE else View.GONE
    }

    private fun toggleBookmark() {
        val locator = lastLocator ?: return
        val existing = bookmarksOnPage()
        if (existing.isNotEmpty()) {
            existing.forEach { bookmarkStore.removeBookmarkForBookKey(bookKey, it.locatorJson) }
            Toast.makeText(this, getString(R.string.bookmark_removed), Toast.LENGTH_SHORT).show()
        } else {
            val title = getString(R.string.comic_page_title, view.pageIndex + 1)
            bookmarkStore.addBookmarkForBookKey(
                bookKey,
                Bookmark(locator.toString(), locator.getString("href"), locator.getJSONObject("locations").getDouble("totalProgression"), title, System.currentTimeMillis()),
            )
            Toast.makeText(this, getString(R.string.bookmark_added), Toast.LENGTH_SHORT).show()
        }
        updateBookmarkIcon()
    }

    private fun openBookmarksPanel() = ReaderSettingsBottomSheet.show(this, SheetKind.BOOKMARKS)

    // --- lifecycle ------------------------------------------------------------------------------

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        lastLocator?.let { outState.putString(STATE_LOCATOR, it.toString()) }
    }

    override fun onStop() {
        lastLocator?.takeIf { bookId != -1L }?.let {
            val id = bookId
            val json = it.toString()
            val progression = it.getJSONObject("locations").getDouble("totalProgression")
            saveScope.launch { app.repository.updateBookPosition(id, json, progression) }
        }
        super.onStop()
    }

    override fun onDestroy() {
        statusBar.detach()
        // Off the main thread: a CBR waits for the page being extracted and deletes its files.
        book?.let { kotlin.concurrent.thread { it.close() } }
        super.onDestroy()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) WindowCompat.getInsetsController(window, window.decorView).hide(WindowInsetsCompat.Type.statusBars())
    }

    private companion object {
        const val TAG = "COMIC"
        const val STATE_LOCATOR = "locator"

        // The write must outlive the activity (see NativeReaderActivity).
        val saveScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
