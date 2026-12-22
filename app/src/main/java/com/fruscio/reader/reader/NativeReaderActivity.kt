package com.fruscio.reader.reader

import android.app.AlertDialog
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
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
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.res.ResourcesCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.fruscio.reader.FruscioApp
import com.fruscio.reader.R
import com.fruscio.reader.library.FontCatalog
import com.fruscio.reader.library.LibraryConfig
import com.fruscio.reader.library.ReaderConfig
import com.fruscio.readingengine.ChapterIndex
import com.fruscio.readingengine.EpubBook
import com.fruscio.readingengine.ReaderSettings
import com.fruscio.readingengine.ReaderView
import com.fruscio.readingengine.ReadingTheme
import com.fruscio.readingengine.TapZone
import java.io.File
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import kotlin.math.roundToInt

/**
 * The reader: fruscio-reading-engine (native text layout, no WebView) with the menu, progress bar and bookmarks.
 * Positions are saved as locators in the Readium JSON shape (href + progression + totalProgression), so a position
 * saved by an earlier build still opens. If the engine cannot open the epub it shows a toast and closes.
 */
class NativeReaderActivity : AppCompatActivity(), ReaderHost {
    private val t0 = SystemClock.uptimeMillis()
    private val app get() = application as FruscioApp
    private val libraryConfig get() = app.libraryConfig
    private val readerConfig by lazy { ReaderConfig(this) }
    private val bookmarkStore by lazy { BookmarkStore(this) }
    private val statusBar by lazy { ReaderStatusBar(this) }

    private lateinit var reader: ReaderView
    private var book: EpubBook? = null
    private var chapter = 0
    private var loadJob: Job? = null
    private var bookId = -1L
    private var bookKey = ""
    private var lastLocator: JSONObject? = null
    private class TocItem(val title: String, val index: Int, val fragment: String?)
    private var tocItems: List<TocItem> = emptyList()
    private var pageShown: Pair<Int, Int>? = null
    private var linkReturn: Pair<Int, Float>? = null // chapter and fraction to go back to after following a link
    // Opening in the middle of a chapter parses only the stretch around the position, using this index from an earlier
    // full parse. Saved per book in the cache dir; losing it only makes the next open slower.
    private val indexes = HashMap<Int, ChapterIndex>()
    private var indexFile: File? = null
    private var indexesDirty = false

    // Chapters read from the zip lately. The engine keys its parse cache on the String instance, so reuse it.
    private val htmlCache = object : LinkedHashMap<Int, String>(4, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, String>) = size > 3
    }
    private var prefetchedFor = -1
    private var isMenuVisible = false
    private var isSeeking = false

    // Set once the position on screen is trustworthy: the saved one was restored, or the reader moved by itself.
    // Stops a failed restore from overwriting the saved position with the start of the book.
    private var canSave = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val path = intent.getStringExtra("BOOK_PATH") ?: return finish()
        bookId = intent.getLongExtra("BOOK_ID", -1)
        bookKey = File(path).name
        indexFile = File(cacheDir, "nre_index_${"$path|${File(path).length()}|${File(path).lastModified()}".hashCode().toString(16)}_v${ChapterIndex.VERSION}.txt")
        // After a rotation the intent still carries the position from when the book was opened.
        val lastLocation = savedInstanceState?.getString(STATE_LOCATOR) ?: intent.getStringExtra("LAST_LOCATION_JSON")

        // Theme before inflation so the XML attr references resolve. The bars follow the reading theme too.
        themeMode = effectiveMode()
        when (themeMode) {
            1 -> setTheme(R.style.Theme_Fruscio_Cream)
            2 -> setTheme(R.style.Theme_Fruscio_Dark)
            else -> setTheme(R.style.Theme_Fruscio)
        }
        hideSystemUI()
        setContentView(R.layout.activity_reader)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(android.R.id.content)) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        val container = findViewById<FrameLayout>(R.id.reader_container)
        val margin = (48 * resources.displayMetrics.density).toInt()
        container.setPadding(0, margin, 0, margin)
        reader = ReaderView(this).apply {
            settings = readerSettings()
            listener = readerListener
        }
        container.addView(reader, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)

        onBackPressedDispatcher.addCallback(this, backFromLink)
        findViewById<ImageView>(R.id.btn_back).setOnClickListener { onBackPressedDispatcher.onBackPressed() }
        findViewById<ImageView>(R.id.btn_bookmark_toggle).setOnClickListener { toggleBookmark() }
        findViewById<ImageView>(R.id.btn_reader_settings).setOnClickListener {
            ReaderSettingsBottomSheet().show(supportFragmentManager, "ReaderSettings")
        }
        findViewById<View>(R.id.btn_toc).setOnClickListener { openTocPanel() }
        findViewById<View>(R.id.btn_bookmarks).setOnClickListener { openBookmarksPanel() }
        setupSeekBar()
        statusBar.attach(findViewById(R.id.reader_status_bar_container))
        statusBar.showItems(libraryConfig.statusClock, libraryConfig.statusBattery)
        applyWindowSettings()
        findViewById<TextView>(R.id.menu_book_title).text = intent.getStringExtra("BOOK_TITLE")
        findViewById<TextView>(R.id.menu_book_author).text = intent.getStringExtra("BOOK_AUTHOR")

        lifecycleScope.launch {
            try {
                val start = withContext(Dispatchers.IO) {
                    val b = EpubBook.open(path)
                    loadIndexes()
                    val target = lastLocation?.let { locatorTarget(b, it) }
                    val index = target?.first ?: 0
                    Start(b, index, target?.second ?: 0f, b.html(index).also { htmlCache[index] = it }, restoreFailed = lastLocation != null && target == null)
                }
                Log.d(TAG, "opened ${start.book.spine.size} chapters, start chapter ${start.index} at ${(start.fraction * 100).roundToInt()}% +${SystemClock.uptimeMillis() - t0}ms")
                book = start.book
                reader.settings = readerSettings() // now that the book language is known
                canSave = !start.restoreFailed
                if (start.restoreFailed) Log.w(TAG, "saved position not found in the spine, starting at the beginning")
                // The library row (cleaned title, fixed author) is the source; the file's own values only fill a missing one.
                findViewById<TextView>(R.id.menu_book_title).let { v -> if (v.text.isNullOrEmpty()) start.book.title?.let { v.text = it } }
                findViewById<TextView>(R.id.menu_book_author).let { v -> if (v.text.isNullOrEmpty()) start.book.author?.let { v.text = it } }
                chapter = start.index
                reader.showHtml(start.html, start.fraction, { src -> start.book.resource(start.index, src) }, key = start.index, index = indexes[start.index])
                loadToc(start.book)
                // The first page can be on screen before the index is read: report it again to fill the chapter title.
                pageShown?.let { (page, count) -> readerListener.onPageChanged(page, count) }
                if (!libraryConfig.readerHintSeen) {
                    libraryConfig.readerHintSeen = true
                    // At the top: at the bottom it covers the last lines of the page.
                    Toast.makeText(this@NativeReaderActivity, getString(R.string.reader_first_hint), Toast.LENGTH_LONG)
                        .apply { setGravity(android.view.Gravity.TOP or android.view.Gravity.CENTER_HORIZONTAL, 0, 160) }.show()
                }
            } catch (t: Throwable) {
                Log.e(TAG, "native open failed: ${t.message}", t)
                Toast.makeText(this@NativeReaderActivity, getString(R.string.book_open_failed), Toast.LENGTH_LONG).show()
                finish()
            }
        }
    }

    private class Start(val book: EpubBook, val index: Int, val fraction: Float, val html: String, val restoreFailed: Boolean)

    // --- host contract with the settings sheet --------------------------------------------------

    override fun provideLibraryConfig(): LibraryConfig = libraryConfig
    override fun provideReaderConfig(): ReaderConfig = readerConfig
    override fun applyReaderPreferences() {
        // The bars are themed from XML attrs, so a new reading theme needs a fresh inflate (position comes back through STATE_LOCATOR).
        if (effectiveMode() != themeMode) return recreate()
        reader.settings = readerSettings()
        applyWindowSettings()
    }

    private fun applyWindowSettings() {
        val b = libraryConfig.brightness
        window.attributes = window.attributes.apply {
            screenBrightness = if (b < 0f) WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE else b.coerceIn(0.01f, 1f)
        }
        if (libraryConfig.keepScreenOn) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private var themeMode = 0

    private fun effectiveMode() = if (readerConfig.readingBackgroundMode >= 0f) readerConfig.readingBackgroundMode.toInt() else libraryConfig.backgroundMode.toInt()

    private fun readerSettings(): ReaderSettings {
        return ReaderSettings(
            theme = when (effectiveMode()) {
                1 -> ReadingTheme.SEPIA
                2 -> ReadingTheme.DARK
                else -> ReadingTheme.LIGHT
            },
            fontSizeScale = libraryConfig.fontSizeScale,
            invertTouches = libraryConfig.invertTouches,
            volumeKeys = libraryConfig.volumeKeys,
            typeface = FontCatalog.typeface(this, libraryConfig.fontChoice.toInt()),
            bold = libraryConfig.forceBold,
            lineSpacing = libraryConfig.lineSpacing,
            sideMargin = libraryConfig.sideMargin,
            verticalMargin = libraryConfig.verticalMargin,
            publisherStyles = libraryConfig.publisherStyles,
            justify = libraryConfig.justify,
            hyphenation = libraryConfig.hyphenation,
            locale = book?.language?.let { Locale.forLanguageTag(it) },
            tapCenter = libraryConfig.tapCenter,
            volumeChapter = libraryConfig.volumeStep >= 0.5f,
        )
    }

    // --- reader events --------------------------------------------------------------------------

    private val readerListener = object : ReaderView.Listener {
        override fun onFirstContentDrawn() {
            Log.d(TAG, "firstDraw +${SystemClock.uptimeMillis() - t0}ms")
        }

        override fun onTap(zone: TapZone): Boolean {
            if (zone == TapZone.CENTER || isMenuVisible) { toggleMenu(); return true }
            canSave = true
            return false // the view turns the page
        }

        override fun onLinkClicked(href: String) = followLink(href)

        override fun onChapterIndexed(key: Int, index: ChapterIndex) {
            indexes[key] = index
            indexesDirty = true
        }

        override fun onChapterLaidOut() = prefetchNext()

        override fun onChapterEdge(forward: Boolean) {
            val b = book ?: return
            if (loadJob?.isActive == true) return
            val next = chapter + if (forward) 1 else -1
            if (next !in b.spine.indices) return
            canSave = true
            openChapter(next, if (forward) 0f else 1f)
        }

        override fun onChapterSkip(forward: Boolean) {
            val b = book ?: return
            if (loadJob?.isActive == true) return
            val next = chapter + if (forward) 1 else -1
            if (next !in b.spine.indices) return
            canSave = true
            openChapter(next, 0f)
        }

        override fun onPageChanged(page: Int, pageCount: Int) {
            val b = book ?: return
            pageShown = page to pageCount
            val fraction = reader.pageProgress
            val total = b.totalProgression(chapter, fraction)
            Log.d(TAG, "page ${page + 1}/$pageCount of chapter $chapter, progression $fraction")
            lastLocator = JSONObject()
                .put("href", b.spine[chapter].href)
                .put("type", "application/xhtml+xml")
                .also { json -> tocTitle()?.let { json.put("title", it) } }
                .put("locations", JSONObject().put("progression", round6(fraction.toDouble())).put("totalProgression", round6(total)))
            updateUi(total, page + 1, pageCount)
            updateBookmarkIcon()
        }
    }

    private fun openChapter(index: Int, fraction: Float, anchor: String? = null) {
        val b = book ?: return
        loadJob?.cancel()
        loadJob = lifecycleScope.launch {
            val html = try {
                htmlCache[index] ?: withContext(Dispatchers.IO) { b.html(index) }.also { htmlCache[index] = it }
            } catch (t: Throwable) {
                Log.w(TAG, "chapter $index not readable: ${t.message}")
                Toast.makeText(this@NativeReaderActivity, getString(R.string.toc_navigation_failed), Toast.LENGTH_SHORT).show()
                return@launch
            }
            Log.d(TAG, "chapter $index at ${(fraction * 100).roundToInt()}%")
            chapter = index
            reader.showHtml(html, fraction, { src -> b.resource(index, src) }, anchor, index, indexes[index])
        }
    }

    // Once a chapter is on screen, parse the next one in the background so turning to it is instant.
    private fun prefetchNext() {
        val b = book ?: return
        val next = chapter + 1
        if (next !in b.spine.indices || prefetchedFor == chapter) return
        prefetchedFor = chapter
        lifecycleScope.launch {
            val html = try {
                htmlCache[next] ?: withContext(Dispatchers.IO) { b.html(next) }.also { htmlCache[next] = it }
            } catch (_: Throwable) { return@launch }
            if (chapter + 1 == next) reader.prefetch(html, { src -> b.resource(next, src) }, next)
        }
    }

    private fun loadIndexes() {
        val f = indexFile?.takeIf { it.exists() } ?: return
        runCatching {
            f.forEachLine { line ->
                val key = line.substringBefore(' ').toIntOrNull() ?: return@forEachLine
                ChapterIndex.decode(line.substringAfter(' '))?.let { indexes[key] = it }
            }
        }
    }

    private fun saveIndexes() {
        val f = indexFile?.takeIf { indexesDirty } ?: return
        indexesDirty = false
        val text = indexes.entries.joinToString("\n") { "${it.key} ${it.value.encode()}" }
        saveScope.launch { runCatching { f.writeText(text) } }
    }

    private fun goTo(index: Int, fraction: Float, anchor: String? = null) {
        canSave = true
        linkReturn = null
        backFromLink.isEnabled = false
        openChapter(index, fraction, anchor)
    }

    // A link (footnote, cross reference) jumps; Back returns to where it was tapped before leaving the reader.
    private val backFromLink = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            val (index, fraction) = linkReturn ?: return
            linkReturn = null
            isEnabled = false
            canSave = true
            if (index == chapter) reader.goToFraction(fraction) else openChapter(index, fraction)
        }
    }

    private fun followLink(href: String): Boolean {
        val b = book ?: return false
        if (isMenuVisible) return false
        if (EXTERNAL.containsMatchIn(href)) return true // web and mail links: nothing to open
        val (index, fragment) = b.resolveLink(chapter, href) ?: return true
        val from = chapter to reader.pageProgress
        canSave = true
        if (index == chapter) {
            if (fragment == null || !reader.goToAnchor(fragment)) return true
        } else {
            openChapter(index, 0f, fragment)
        }
        linkReturn = from
        backFromLink.isEnabled = true
        return true
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (::reader.isInitialized && reader.handleKeyEvent(event)) { canSave = true; return true }
        return super.dispatchKeyEvent(event)
    }

    // --- title, progress, menu ------------------------------------------------------------------

    private fun updateUi(total: Double, page: Int, pageCount: Int) {
        val percent = (total * 100).roundToInt().coerceIn(0, 100)
        val title = findViewById<TextView>(R.id.menu_book_title).text
        findViewById<TextView>(R.id.immersive_footer_text).text = listOfNotNull(
            title.takeIf { libraryConfig.statusTitle },
            getString(R.string.page_of_chapter, page, pageCount).takeIf { libraryConfig.statusPercent },
            getString(R.string.percent_format, percent).takeIf { libraryConfig.statusPercent },
        ).joinToString(" · ")
        findViewById<ProgressBar>(R.id.immersive_progress_bar).progress = percent
        findViewById<TextView>(R.id.menu_page_text).text = listOfNotNull(tocTitle(), getString(R.string.page_of_chapter, page, pageCount), getString(R.string.percent_format, percent)).joinToString(" · ")
        if (!isSeeking) findViewById<SeekBar>(R.id.menu_seek_bar).progress = percent
    }

    private fun setupSeekBar() {
        val seek = findViewById<SeekBar>(R.id.menu_seek_bar)
        seek.max = 100
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onStartTrackingTouch(seekBar: SeekBar) { isSeeking = true }

            override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                if (fromUser) findViewById<TextView>(R.id.menu_page_text).text = getString(R.string.percent_format, progress)
            }

            override fun onStopTrackingTouch(seekBar: SeekBar) {
                isSeeking = false
                val (index, fraction) = book?.locate(seekBar.progress / 100.0) ?: return
                goTo(index, fraction)
            }
        })
    }

    private fun toggleMenu() {
        isMenuVisible = !isMenuVisible
        val visible = if (isMenuVisible) View.VISIBLE else View.GONE
        findViewById<View>(R.id.menu_top_bar).visibility = visible
        findViewById<View>(R.id.menu_bottom_bar).visibility = visible
        findViewById<View>(R.id.immersive_footer).visibility = if (isMenuVisible) View.INVISIBLE else View.VISIBLE
    }

    private fun hideSystemUI() {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.statusBars())
    }

    // --- table of contents ----------------------------------------------------------------------

    private suspend fun loadToc(b: EpubBook) {
        if (bookId == -1L) return
        val entries = app.repository.getTocEntriesForBook(bookId).sortedBy { it.position }
        tocItems = withContext(Dispatchers.Default) {
            entries.mapNotNull { e ->
                val title = e.title ?: return@mapNotNull null
                val href = e.href ?: return@mapNotNull null
                val index = b.indexOfHref(href)
                if (index < 0) null else TocItem(title, index, href.substringAfter('#', "").ifEmpty { null }?.let { Uri.decode(it) })
            }
        }
        Log.d(TAG, "toc: ${tocItems.size} entries matched")
    }

    // One file can hold several entries: in the current one only those reached so far count.
    private fun currentTocIndex(): Int = tocItems.indexOfLast {
        it.index < chapter || it.index == chapter && (it.fragment == null || reader.hasReached(it.fragment))
    }

    private fun tocTitle(): String? = tocItems.getOrNull(currentTocIndex())?.title

    /** The reader hides the status bar; keep a dialog from bringing it back over the app's own strip. */
    private fun hideStatusBar(d: android.app.Dialog) {
        d.window?.let { WindowCompat.getInsetsController(it, it.decorView).hide(WindowInsetsCompat.Type.statusBars()) }
    }

    private val titleFont by lazy { androidx.core.content.res.ResourcesCompat.getFont(this, R.font.literata_regular) }

    // The framework dialog cannot take a font resource on API 25, so the title is our own view.
    private fun dialogTitle(text: Int) = TextView(this).apply {
        setText(text)
        typeface = titleFont
        textSize = 22f
        val color = android.util.TypedValue().also { theme.resolveAttribute(R.attr.readerTextColor, it, true) }.data
        setTextColor(color)
        val pad = (24 * resources.displayMetrics.density).toInt()
        setPadding(pad, pad, pad, pad / 2)
    }

    private fun openTocPanel() {
        if (tocItems.isEmpty()) {
            Toast.makeText(this, R.string.toc_unavailable, Toast.LENGTH_SHORT).show()
            return
        }
        val current = currentTocIndex().coerceAtLeast(0)
        val textColor = android.util.TypedValue().also { theme.resolveAttribute(R.attr.readerTextColor, it, true) }.data
        // The chapter being read is bold and tinted, so it can be told apart without counting.
        val adapter = object : android.widget.ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, tocItems.map { it.title }) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View =
                super.getView(position, convertView, parent).also {
                    (it as TextView).setTypeface(titleFont, if (position == current) Typeface.BOLD else Typeface.NORMAL)
                    // The row is inflated with the activity context: without this it is black on the dark dialog.
                    it.setTextColor(textColor)
                    it.setBackgroundColor(if (position == current) 0x1F808080 else 0)
                }
        }
        val dialog = AlertDialog.Builder(this)
            .setCustomTitle(dialogTitle(R.string.toc_title))
            .setAdapter(adapter) { _, which -> tocItems[which].let { goTo(it.index, 0f, it.fragment) } }
            .setNegativeButton(R.string.action_cancel, null)
            .create()
        dialog.show()
        hideStatusBar(dialog)
        dialog.listView.setSelection(current)
    }

    // --- bookmarks ------------------------------------------------------------------------------

    // A bookmark stands for a page: it counts as set while its position falls inside the page on screen,
    // so it survives a font size change.
    private fun bookmarksOnPage(): List<Bookmark> {
        val b = book ?: return emptyList()
        val (from, to) = reader.pageRange()
        val href = b.spine[chapter].href
        return bookmarkStore.listBookmarksForBookKey(bookKey).filter { bm ->
            val f = chapterFraction(bm.locatorJson) ?: return@filter false
            bm.href == href && f + EPS >= from && (f + EPS < to || to >= 1f)
        }
    }

    private fun updateBookmarkIcon() {
        val marked = bookmarksOnPage().isNotEmpty()
        Log.d(TAG, "bookmark on page: $marked")
        findViewById<ImageView>(R.id.btn_bookmark_toggle).setImageResource(
            if (marked) R.drawable.ic_bookmark_filled else R.drawable.ic_bookmark_outline,
        )
    }

    private fun toggleBookmark() {
        val locator = lastLocator ?: return Toast.makeText(this, getString(R.string.no_bookmarks), Toast.LENGTH_SHORT).show()
        val existing = bookmarksOnPage()
        if (existing.isNotEmpty()) {
            existing.forEach { bookmarkStore.removeBookmarkForBookKey(bookKey, it.locatorJson) }
            Toast.makeText(this, getString(R.string.bookmark_removed), Toast.LENGTH_SHORT).show()
        } else {
            val locations = locator.getJSONObject("locations")
            bookmarkStore.addBookmarkForBookKey(
                bookKey,
                Bookmark(locator.toString(), locator.getString("href"), locations.getDouble("totalProgression"), locator.optString("title").ifEmpty { null }, System.currentTimeMillis()),
            )
            Toast.makeText(this, getString(R.string.bookmark_added), Toast.LENGTH_SHORT).show()
        }
        updateBookmarkIcon()
    }

    private fun openBookmarksPanel() {
        val list = bookmarkStore.listBookmarksForBookKey(bookKey).sortedBy { it.progression }
        if (list.isEmpty()) {
            AlertDialog.Builder(this)
                .setCustomTitle(dialogTitle(R.string.bookmarks_title))
                .setMessage(R.string.bookmarks_empty_hint)
                .setPositiveButton(R.string.action_ok, null)
                .show().also { hideStatusBar(it) }
            return
        }
        val dateFormat = android.text.format.DateFormat.getMediumDateFormat(this)
        val textColor = android.util.TypedValue().also { theme.resolveAttribute(R.attr.readerTextColor, it, true) }.data
        val adapter = object : android.widget.ArrayAdapter<Bookmark>(this, android.R.layout.simple_list_item_2, android.R.id.text1, list) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val row = super.getView(position, convertView, parent)
                val bm = list[position]
                val title = row.findViewById<TextView>(android.R.id.text1)
                val meta = row.findViewById<TextView>(android.R.id.text2)
                title.text = bm.chapterTitle ?: getString(R.string.bookmark_default_name, position + 1)
                meta.text = getString(R.string.bookmark_row_meta, (bm.progression * 100).let { if (it > 0 && it < 1) "<1%" else "${it.roundToInt()}%" }, dateFormat.format(java.util.Date(bm.createdAt)))
                title.setTextColor(textColor)
                title.typeface = titleFont
                meta.setTextColor(textColor)
                meta.alpha = 0.7f
                return row
            }
        }
        val dialog = AlertDialog.Builder(this)
            .setCustomTitle(dialogTitle(R.string.bookmarks_title))
            .setAdapter(adapter) { _, which ->
                val target = book?.let { locatorTarget(it, list[which].locatorJson) }
                if (target != null) goTo(target.first, target.second)
            }
            .setNegativeButton(R.string.action_cancel, null)
            .create()
        dialog.show()
        hideStatusBar(dialog)
        dialog.listView.setOnItemLongClickListener { _, _, position, _ ->
            AlertDialog.Builder(this)
                .setTitle(R.string.remove_bookmark_title)
                .setPositiveButton(R.string.remove_bookmark) { _, _ ->
                    bookmarkStore.removeBookmarkForBookKey(bookKey, list[position].locatorJson)
                    Toast.makeText(this, getString(R.string.bookmark_removed), Toast.LENGTH_SHORT).show()
                    updateBookmarkIcon()
                    dialog.dismiss()
                    openBookmarksPanel()
                }
                .setNegativeButton(R.string.action_cancel, null)
                .show().also { hideStatusBar(it) }
            true
        }
    }

    // --- locators -------------------------------------------------------------------------------

    private fun chapterFraction(locatorJson: String): Double? = try {
        JSONObject(locatorJson).optJSONObject("locations")?.optDouble("progression")?.takeUnless { it.isNaN() }
    } catch (_: Exception) { null }

    /** Chapter index and fraction a locator (Readium JSON shape) points at, or null if its href is not in the spine. */
    private fun locatorTarget(b: EpubBook, locatorJson: String): Pair<Int, Float>? = try {
        val json = JSONObject(locatorJson)
        val index = b.indexOfHref(json.getString("href"))
        if (index < 0) null else index to (chapterFraction(locatorJson) ?: 0.0).toFloat()
    } catch (_: Exception) { null }

    private fun round6(v: Double) = (v * 1_000_000).roundToInt() / 1_000_000.0

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        lastLocator?.let { outState.putString(STATE_LOCATOR, it.toString()) }
    }

    override fun onStop() {
        saveIndexes()
        lastLocator?.takeIf { canSave && bookId != -1L }?.let {
            Log.d(TAG, "saving position $it")
            val id = bookId
            val json = it.toString()
            val progression = it.getJSONObject("locations").getDouble("totalProgression")
            saveScope.launch { app.repository.updateBookPosition(id, json, progression) }
        }
        super.onStop()
    }

    override fun onDestroy() {
        statusBar.detach()
        book?.close()
        super.onDestroy()
    }

    // Dialogs bring the system bar back, which resizes the page and relays it out.
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemUI()
    }

    private companion object {
        const val TAG = "NATIVE"
        const val STATE_LOCATOR = "locator"
        const val EPS = 1e-6 // locators are rounded to 6 decimals
        val EXTERNAL = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:")

        // The write must outlive the activity: a viewModelScope is cancelled when Back destroys it, and on a slow
        // device that can happen before the row is updated, losing the position.
        val saveScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
