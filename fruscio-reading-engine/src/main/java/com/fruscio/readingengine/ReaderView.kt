package com.fruscio.readingengine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.Typeface
import android.os.Build
import android.os.SystemClock
import android.text.Layout
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.ImageSpan
import android.text.style.URLSpan
import android.util.AttributeSet
import android.util.Log
import android.util.LruCache
import android.util.TypedValue
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * Shows one chapter of HTML as paginated text, drawn with a [StaticLayout] on the view's canvas (no WebView).
 *
 * Call [showHtml] on the main thread. Parsing and layout run on a background thread; the first
 * screen is laid out ahead of the rest of the chapter so it appears quickly. Changing [settings]
 * keeps the reading point: the page that holds the first character of the current page stays visible.
 */
/** Gives the view the bytes of a file a chapter refers to (image, stylesheet); [src] is the path as written in the chapter. */
fun interface ResourceSource {
    fun load(src: String): ByteArray?
}

class ReaderView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    interface Listener {
        /** The first page of a chapter was drawn for the first time. */
        fun onFirstContentDrawn() {}

        fun onPageChanged(page: Int, pageCount: Int) {}

        /** Return true to consume the tap. Otherwise side taps turn the page. */
        fun onTap(zone: TapZone): Boolean = false

        /** A link in the text was tapped; [href] is as written in the chapter. Return true to consume the tap. */
        fun onLinkClicked(href: String): Boolean = false

        /** The whole chapter is laid out (not just its first screen or a window around the start position). */
        fun onChapterLaidOut() {}

        /** A chapter was parsed whole; keep [index] and pass it back to [showHtml] to open it fast in the middle later. */
        fun onChapterIndexed(key: Int, index: ChapterIndex) {}

        /** A page turn was asked past the last ([forward] true) or first page of the chapter. */
        fun onChapterEdge(forward: Boolean) {}

        /** The volume keys asked to skip to the next ([forward] true) or previous chapter, from its start. */
        fun onChapterSkip(forward: Boolean) {}
    }

    var listener: Listener? = null

    /** Lay out only the start of the chapter before the whole chapter, to show the first page sooner. */
    var fastFirstPage = true

    var settings: ReaderSettings = ReaderSettings()
        set(value) {
            val old = field
            field = value
            if (value.theme != old.theme) {
                layout?.paint?.apply { color = value.theme.text; linkColor = value.theme.text }
                invalidate()
            }
            if (value.fontSizeScale != old.fontSizeScale || value.typeface !== old.typeface || value.bold != old.bold ||
                value.lineSpacing != old.lineSpacing || value.sideMargin != old.sideMargin || value.verticalMargin != old.verticalMargin ||
                value.publisherStyles != old.publisherStyles || value.justify != old.justify ||
                value.hyphenation != old.hyphenation || (value.hyphenation && value.locale != old.locale)) startPass()
        }

    /**
     * [base] is the chapter text offset of the layout's first character (not 0 for a window), [textLen] the length of the
     * whole chapter text as far as known. [cutStart]: the layout starts after the chapter start, [cutEnd]: it ends before the end.
     */
    private class Built(
        val layout: Layout, val pageStarts: List<Int>, val pageOffsets: List<Int>, val anchors: Map<String, Int>,
        val base: Int, val textLen: Int, val cutStart: Boolean, val cutEnd: Boolean, val pageHeight: Int,
        val exact: Boolean, // offsets and length are those of the whole chapter text, not estimates
    )

    // Main thread only.
    private var layout: Layout? = null
    private var pageStarts: List<Int> = emptyList()
    private var pageOffsets: List<Int> = emptyList()
    private var page = 0
    private var html: String? = null
    private var images: ResourceSource? = null
    private var pendingAnchor: String? = null // element id to start at, resolved like pendingFraction
    private var anchors: Map<String, Int> = emptyMap() // element id -> text offset, of the chapter on screen
    private var anchor = 0 // chapter text offset of the reading point: first character of the page last turned to
    private var base = 0 // chapter text offset of the layout's first character
    private var textLen = 0 // length of the whole chapter text, as far as known
    private var cutStart = false
    private var cutEnd = false
    private var exact = false
    private var key = -1
    private var chapterIndex: ChapterIndex? = null
    private var firstDrawReported = false
    private var pendingFraction = -1f // start fraction not yet turned into a text offset, which needs the parsed text

    // Shared with the background thread.
    @Volatile private var generation = 0
    // The cache key includes the box the images were scaled to, which depends on the view size and the line spacing.
    private class Parsed(
        val src: String, val textWidth: Int, val pageHeight: Int, val spacing: Float, val styles: Boolean,
        val text: Spanned, val anchors: Map<String, Int>,
    ) {
        // Only images are scaled to the box. A chapter without any can be laid out again at another size without a new
        // parse; with images the width and spacing must match and the page must not be shorter (they would not fit it).
        private val sized = text.getSpans(0, text.length, ImageSpan::class.java).isNotEmpty()
        fun fits(src: String, w: Int, h: Int, spacing: Float, styles: Boolean) =
            this.src === src && this.styles == styles && (!sized || (textWidth == w && h >= pageHeight && this.spacing == spacing))
    }
    // Background threads: the last few chapters parsed whole (most recent last, guarded by itself) and the last one cleaned.
    private val cache = ArrayList<Parsed>()
    private class Prep(val src: String, val styles: Boolean, val prepared: HtmlClean.Prepared)
    @Volatile private var lastPrep: Prep? = null

    // A whole chapter takes seconds and cannot be interrupted, so what goes on screen first has a thread of its own.
    private val quick = worker("reading-engine-first")
    private val executor = worker("reading-engine")
    private val imageLoader = worker("reading-engine-images")

    /** Bitmaps of the images on the pages near the one on screen; [onSizeChanged] sets the room, in bytes. */
    private val bitmaps = object : LruCache<String, Bitmap>(1) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    private val loading = HashSet<String>() // main thread only

    private fun worker(name: String) = ThreadPoolExecutor(
        1, 1, 1, TimeUnit.SECONDS, LinkedBlockingQueue(),
    ) { r -> Thread(r, name).apply { isDaemon = true } }
        .apply { allowCoreThreadTimeOut(true) }

    /**
     * Where the reading point is in the current chapter, 0..1. It is the start of the page last turned to and stays
     * put when a relayout (font size, system bar) moves the page boundaries, so saving it does not drift backwards.
     */
    val pageProgress: Float get() {
        if (layout == null || textLen == 0) return 0f
        return (anchor.toFloat() / textLen).coerceIn(0f, 1f)
    }

    /** Start and end of the page on screen as fractions (0..1) of the chapter text. */
    fun pageRange(): Pair<Float, Float> {
        val l = layout ?: return 0f to 0f
        if (textLen == 0 || pageOffsets.isEmpty()) return 0f to 1f
        val end = base + if (page + 1 < pageOffsets.size) pageOffsets[page + 1] else l.text.length
        return (pageOffsets[page] + base).toFloat() / textLen to end.toFloat() / textLen
    }

    /**
     * Shows [html] starting at [startFraction] (0..1) of the chapter text; 1 opens on the last page.
     * Fraction 0 on a long chapter shows the first page sooner. With [startAnchor] (an element id) it starts at that
     * element instead, if the chapter has it.
     */
    fun showHtml(
        html: String, startFraction: Float = 0f, resources: ResourceSource? = null, startAnchor: String? = null,
        key: Int = -1, index: ChapterIndex? = null,
    ) {
        this.html = html
        this.key = key
        this.chapterIndex = index
        this.images = resources
        this.pendingAnchor = startAnchor
        this.anchor = 0
        this.pendingFraction = startFraction.coerceIn(0f, 1f)
        layout = null
        base = 0
        textLen = 0
        cutStart = false
        cutEnd = false
        exact = false
        pageStarts = emptyList()
        pageOffsets = emptyList()
        page = 0
        firstDrawReported = false
        startPass()
    }

    /**
     * Parses [html] in the background so a later [showHtml] of the same String instance skips the parse.
     */
    fun prefetch(html: String, resources: ResourceSource?, key: Int) {
        if (width <= 0 || height <= 0 || html.length > PREFETCH_MAX_CHARS) return
        val textWidth = width - 2 * padX(width, settings.sideMargin)
        val pageHeight = height - 2 * padY()
        val spacing = settings.lineSpacing
        val styles = settings.publisherStyles
        executor.execute {
            if (cacheGet(html, textWidth, pageHeight, spacing, styles) == null) parseWhole(html, resources, key, textWidth, pageHeight, spacing, styles)
        }
    }

    fun nextPage(): Boolean {
        if (layout == null) return false
        if (page + 1 >= pageStarts.size) {
            if (!cutEnd) listener?.onChapterEdge(true) // else the rest of the chapter is still being laid out
            return false
        }
        page++
        turned()
        return true
    }

    fun prevPage(): Boolean {
        if (layout == null) return false
        if (page == 0) {
            if (!cutStart) listener?.onChapterEdge(false)
            return false
        }
        page--
        turned()
        return true
    }

    /** Moves to the element with this id in the chapter on screen. False if the chapter has no such element. */
    fun goToAnchor(id: String): Boolean {
        val offset = anchors[id] ?: return false
        val l = layout ?: return false
        if (offset < 0 || offset > l.text.length) return false // outside the part on screen
        moveTo(offset)
        return true
    }

    /** True if the element with this id is on the page on screen or before it. */
    fun hasReached(id: String): Boolean = PageLogic.reached(anchors[id], pageOffsets, page, cutEnd && !cutStart)

    /** Moves to [fraction] (0..1) of the chapter on screen. */
    fun goToFraction(fraction: Float) {
        if (layout == null) return
        val offset = Math.round(fraction.coerceIn(0f, 1f) * textLen) - base
        if (offset >= 0) moveTo(offset)
    }

    /** [offset] is in the layout's own coordinates, i.e. chapter offset minus [base]. */
    private fun moveTo(offset: Int) {
        page = PageLogic.pageForOffset(pageOffsets, offset)
        turned()
    }

    /** Volume keys turn pages (or skip chapters) when [ReaderSettings.volumeKeys] is on. Call from the host's key dispatch. */
    fun handleKeyEvent(event: KeyEvent): Boolean {
        if (!settings.volumeKeys) return false
        val forward = when (event.keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP -> true
            KeyEvent.KEYCODE_VOLUME_DOWN -> false
            else -> return false
        }
        if (event.action == KeyEvent.ACTION_DOWN) {
            if (settings.volumeChapter) listener?.onChapterSkip(forward) else if (forward) nextPage() else prevPage()
        }
        return true
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        // Four pages full of images at two bytes a pixel. One page never needs more than half, so it cannot push itself out.
        bitmaps.resize((w * h * 8).coerceAtLeast(1))
        startPass()
    }

    /** The book was closed: drops what is queued and the steps still to do; the one running cannot be interrupted. */
    override fun onDetachedFromWindow() {
        generation++
        for (w in listOf(quick, executor, imageLoader)) w.queue.clear()
        bitmaps.evictAll()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(settings.theme.background)
        val l = layout ?: return
        val top = l.getLineTop(pageStarts[page])
        val bottom = if (page + 1 < pageStarts.size) l.getLineTop(pageStarts[page + 1]) else l.height
        canvas.save()
        canvas.translate(sidePad(l).toFloat(), (padY() - top).toFloat()) // from the layout, which may predate a margin change
        canvas.clipRect(0, top, l.width, bottom)
        l.draw(canvas)
        canvas.restore()
        if (!firstDrawReported) {
            firstDrawReported = true
            listener?.onFirstContentDrawn()
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.action == MotionEvent.ACTION_UP) {
            linkAt(e.x, e.y)?.let { href -> if (listener?.onLinkClicked(href) == true) return true }
            val zone = PageLogic.tapZone(e.x, e.y, width, height, settings.invertTouches, settings.tapCenter)
            if (listener?.onTap(zone) != true) {
                when (zone) {
                    TapZone.FORWARD -> nextPage()
                    TapZone.BACKWARD -> prevPage()
                    TapZone.CENTER -> {}
                }
            }
        }
        return true
    }

    /** The href of the link under a touch, trying a little to each side because footnote marks are tiny. */
    private fun linkAt(x: Float, y: Float): String? {
        val l = layout ?: return null
        val text = l.text as? Spanned ?: return null
        val top = l.getLineTop(pageStarts[page])
        val ly = (y - padY() + top).toInt()
        if (ly < 0 || ly > l.height) return null
        val line = l.getLineForVertical(ly)
        val slop = dp(LINK_SLOP_DP.toFloat())
        for (dx in intArrayOf(0, -slop, slop)) {
            val lx = x - sidePad(l) + dx
            if (lx < l.getLineLeft(line) || lx > l.getLineRight(line)) continue
            val off = l.getOffsetForHorizontal(line, lx)
            val span = text.getSpans(off, off + 1, URLSpan::class.java)
                .firstOrNull { text.getSpanStart(it) <= off && off < text.getSpanEnd(it) }
            if (span != null) return span.url
        }
        return null
    }

    private fun turned() {
        anchor = pageOffsets[page] + base
        pageChanged()
    }

    private fun pageChanged() {
        invalidate()
        val next = page + 1
        if (next < pageOffsets.size) layout?.let { imagesOn(it.text, pageOffsets, next).forEach(::request) }
        listener?.onPageChanged(page, pageStarts.size)
    }

    private fun padX(viewWidth: Int, margin: Float) = (viewWidth * margin).toInt()
    private fun sidePad(l: Layout) = (width - l.width) / 2
    private fun padY() = (height * settings.verticalMargin).toInt()
    private fun dp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics).toInt()

    private fun startPass() {
        val src = html ?: return
        val w = width
        val h = height
        if (w <= 0 || h <= 0) return
        val gen = ++generation
        val s = settings
        val textWidth = w - 2 * padX(w, s.sideMargin)
        val pageHeight = h - 2 * padY()
        val sizePx = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP, 16f * s.fontSizeScale, resources.displayMetrics,
        )
        val p = Pass(
            gen, src, images, s, sizePx, textWidth, pageHeight, key, layout == null, pendingFraction, pendingAnchor, chapterIndex,
            if (exact && pendingFraction < 0f) anchor else -1,
        )
        quick.execute { runPass(p) }
    }

    /** Everything a background pass needs, read on the main thread. [first]: nothing of the chapter is on screen yet. */
    private class Pass(
        val gen: Int, val src: String, val imgs: ResourceSource?, val s: ReaderSettings, val sizePx: Float,
        val textWidth: Int, val pageHeight: Int, val key: Int, val first: Boolean,
        val fraction: Float, val anchorId: String?, val index: ChapterIndex?,
        val anchor: Int, // the reading point of a chapter already on screen, when known exactly; else -1
    )

    /** Puts a first screen up if the chapter is long, then leaves the whole chapter to [executor]. Runs on [quick]. */
    private fun runPass(p: Pass) {
        if (p.gen != generation) return // superseded, e.g. a font size slider dragged faster than we lay out
        val whole = cacheGet(p.src, p.textWidth, p.pageHeight, p.s.lineSpacing, p.s.publisherStyles)
        var delay = 0L
        if (whole != null && whole.text.length >= MIN_ESTIMATE_CHARS) {
            if (p.anchor >= 0) {
                // A settings change. The whole chapter waits a moment, so that a second tap on the same button does not
                // leave behind a layout of it that would be thrown away.
                showPart(p, whole, p.anchor)
                delay = RELAYOUT_DELAY_MS
            } else if (p.first) {
                val at = p.anchorId?.let { whole.anchors[it] }
                if (at == null && p.fraction >= 1f) showPart(p, whole, whole.text.length - WINDOW_CHARS, last = true)
                else showPart(p, whole, at ?: Math.round(p.fraction * whole.text.length))
            }
        } else if (whole == null && p.first && fastFirstPage) {
            if (p.fraction == 0f && p.anchorId == null) showHead(p) else showWindow(p)
        }
        if (p.gen != generation) return
        // A short chapter is quick to do whole, and must not queue behind a long one either.
        if (p.first && (whole?.text?.length ?: p.src.length) < MIN_ESTIMATE_CHARS) return showWhole(p, whole)
        val rest = Runnable { executor.execute { showWhole(p, whole) } }
        if (delay > 0) postDelayed({ if (p.gen == generation) rest.run() }, delay) else rest.run()
    }

    private fun showWhole(p: Pass, parsed: Parsed?) {
        if (p.gen != generation) return
        // Parsed by a prefetch in the meantime, perhaps.
        val whole = parsed ?: cacheGet(p.src, p.textWidth, p.pageHeight, p.s.lineSpacing, p.s.publisherStyles)
            ?: parseWhole(p.src, p.imgs, p.key, p.textWidth, p.pageHeight, p.s.lineSpacing, p.s.publisherStyles)
        if (p.gen != generation) return
        publish(p, build(whole.text, whole.anchors, p.s, p.sizePx, p.textWidth, p.pageHeight, "full", 0, whole.text.length, false, false, -1))
    }

    /** Hands [built] to the main thread; the images of the page it opens on are decoded first, so they do not pop in. */
    private fun publish(p: Pass, built: Built) {
        if (p.first) {
            val page = PageLogic.pageForOffset(built.pageOffsets, startOffset(built, p.fraction, p.anchorId))
            imagesOn(built.layout.text, built.pageOffsets, page).forEach { it.load() }
        }
        post { if (p.gen == generation) show(built) }
    }

    /** Where in the text of [b] the reader starts, given what [showHtml] was asked for. */
    private fun startOffset(b: Built, fraction: Float, id: String?): Int =
        if (!b.cutStart) id?.let { b.anchors[it] } ?: Math.round(fraction * b.layout.text.length)
        else if (id == null && fraction >= 1f) b.pageOffsets.last() // the end of the chapter
        else b.pageOffsets[0] // a window's first page starts at the reading point

    /** The paragraphs from the reading point on, cut from the parsed chapter, with a page starting at its line. With [last] those to the end. */
    private fun showPart(p: Pass, whole: Parsed, anchor: Int, last: Boolean = false) {
        val at = anchor.coerceIn(0, whole.text.length - 1)
        val r = PageLogic.paragraphsAround(whole.text, at, if (last) whole.text.length - at else WINDOW_CHARS)
        val built = build(
            whole.text.subSequence(r.first, r.last + 1) as Spanned, whole.anchors.mapValues { it.value - r.first }, p.s,
            p.sizePx, p.textWidth, p.pageHeight, "part", r.first, whole.text.length,
            r.first > 0 || (at > 0 && !last), r.last + 1 < whole.text.length, if (last) -1 else at - r.first, exact = true,
        )
        publish(p, built)
    }

    /** The first ~8000 characters of a chapter opened at its start, laid out ahead of the rest. */
    private fun showHead(p: Pass) {
        val cut = p.src.indexOf("</p>", HEAD_CHARS).let { if (it < 0) p.src.length else it + 4 }
        if (cut >= p.src.length) return
        val prepared = HtmlClean.prepare(p.src.substring(0, cut) + "</body></html>", p.s.publisherStyles) { href -> p.imgs?.load(href) }
        val parsed = parse(prepared, "head", p.imgs, p.key, p.textWidth, p.pageHeight, p.s.lineSpacing)
        if (p.anchorId != null && p.anchorId !in parsed.anchors) return // it is further on
        publish(p, build(parsed.text, parsed.anchors, p.s, p.sizePx, p.textWidth, p.pageHeight, "head", 0, parsed.text.length, false, true, -1))
    }

    /**
     * A stretch of the chapter around the position asked for, shown ahead of the whole chapter. With a [ChapterIndex] from
     * an earlier full parse its first page starts exactly there. Without one it starts at the paragraph found at the same
     * fraction of the source, and offsets and length are estimates. An element id is looked up in the source, and
     * fraction 1 takes the end of the chapter. In all cases [show] finds the page shown in the full text and keeps it as a
     * page start, so the swap is unseen.
     */
    private fun showWindow(p: Pass) {
        val idx = p.index?.takeIf { it.styles == p.s.publisherStyles }
        val idAt = p.anchorId?.let { HtmlClean.elementWithId(p.src, it) } ?: -1
        val toEnd = p.anchorId == null && p.fraction >= 1f
        // Small chapters are quick to lay out whole.
        if (p.src.length < MIN_ESTIMATE_CHARS && (idx == null || p.anchorId != null || toEnd)) return
        if (p.anchorId != null && idAt < 0) return // no such element: the whole chapter settles where to open
        val latest = if (toEnd) p.src.length - WINDOW_CHARS else idAt // where the stretch must have started, when that is known in the source
        val target = if (idx != null) Math.round(p.fraction * idx.textLength) else 0
        val k = if (idx == null) -1 else if (latest >= 0) idx.markForHtml(latest) else idx.markFor(target)
        val from = when {
            idx != null -> if (k >= 0) idx.htmlOffsets[k] else -1
            latest >= 0 -> HtmlClean.paragraphBefore(p.src, latest)
            else -> HtmlClean.paragraphNear(p.src, p.fraction)
        }
        if (from < 0) {
            if (idAt in 0 until HEAD_CHARS) showHead(p)
            return
        }
        val t = SystemClock.uptimeMillis()
        val chars = if (toEnd) p.src.length else if (idAt >= 0) idAt - from + WINDOW_CHARS else WINDOW_CHARS
        val w = HtmlClean.prepareWindow(p.src, from, chars, p.s.publisherStyles) { href -> p.imgs?.load(href) } ?: return
        Log.d(TAG, "prepare[window] ${w.prepared.html.length} chars: ${SystemClock.uptimeMillis() - t}ms")
        val parsed = parse(w.prepared, "window", p.imgs, p.key, p.textWidth, p.pageHeight, p.s.lineSpacing)
        val inWindow = when {
            toEnd -> -1
            p.anchorId != null -> parsed.anchors[p.anchorId] ?: return
            idx != null -> target - idx.textOffsets[k]
            else -> 0
        }
        if (parsed.text.isEmpty() || inWindow >= parsed.text.length) return
        val length = idx?.textLength ?: (p.src.length.toLong() * parsed.text.length / w.prepared.html.length).toInt()
        val base = if (idx != null) idx.textOffsets[k]
        else if (w.atEnd) (length - parsed.text.length).coerceAtLeast(0)
        else (from.toLong() * length / p.src.length).toInt()
        val built = build(
            parsed.text, parsed.anchors, p.s, p.sizePx, p.textWidth, p.pageHeight, "window",
            base, length, true, !w.atEnd, inWindow,
        )
        publish(p, built)
    }

    private fun prepare(src: String, imgs: ResourceSource?, styles: Boolean): HtmlClean.Prepared {
        lastPrep?.takeIf { it.src === src && it.styles == styles }?.let { return it.prepared }
        val t = SystemClock.uptimeMillis()
        val prepared = HtmlClean.prepare(src, styles) { href -> imgs?.load(href) }
        Log.d(TAG, "prepare ${src.length} chars (styles $styles): ${SystemClock.uptimeMillis() - t}ms, ${prepared.marks.size} marks")
        lastPrep = Prep(src, styles, prepared)
        return prepared
    }

    private fun cacheGet(src: String, w: Int, h: Int, spacing: Float, styles: Boolean): Parsed? =
        synchronized(cache) { cache.firstOrNull { it.fits(src, w, h, spacing, styles) }?.also { cache.remove(it); cache.add(it) } }

    /** Parses a whole chapter, keeps it, and reports its [ChapterIndex]. */
    private fun parseWhole(src: String, imgs: ResourceSource?, key: Int, textWidth: Int, pageHeight: Int, spacing: Float, styles: Boolean): Parsed {
        val prepared = prepare(src, imgs, styles)
        val r = parse(prepared, "full", imgs, key, textWidth, pageHeight, spacing)
        val seen = r.markText.indices.filter { r.markText[it] >= 0 }
        val index = ChapterIndex(r.text.length, IntArray(seen.size) { r.markText[seen[it]] }, IntArray(seen.size) { prepared.marks[seen[it]] }, styles)
        val whole = Parsed(src, textWidth, pageHeight, spacing, styles, r.text, r.anchors)
        synchronized(cache) {
            cache.removeAll { it.src === src && it.styles == styles }
            cache.add(whole)
            while (cache.size > CACHE_SIZE) cache.removeAt(0)
        }
        post { listener?.onChapterIndexed(key, index) }
        return whole
    }

    private class Parse(val text: Spanned, val anchors: Map<String, Int>, val markText: IntArray)

    /** Turns `prepared.html` into text, noting where its ids and paragraph marks ended up. */
    private fun parse(
        prepared: HtmlClean.Prepared, tag: String, imgs: ResourceSource?, key: Int, textWidth: Int, pageHeight: Int, spacing: Float,
    ): Parse {
        val t = SystemClock.uptimeMillis()
        // The line spacing multiplier also stretches a line that holds an image, so leave room for it.
        val maxH = (pageHeight / spacing).toInt() - 4
        val anchors = HashMap<String, Int>()
        val markText = IntArray(prepared.marks.size) { -1 }
        // HtmlClean puts a <nraN/> marker after each element with an id and a <nrmN/> one in some paragraphs;
        // at that tag the output length is where the id or the paragraph sits in the text.
        val html = prepared.html
        val text = HtmlText.parse(html, { src -> imageBox(imgs, key, src, textWidth, maxH) }) { name, at ->
            val n = if (name.length >= 4 && name.startsWith("nr")) name.substring(3).toIntOrNull() else null
            if (n == null) return@parse
            if (name[2] == 'a') prepared.ids.getOrNull(n)?.let { anchors[it] = at }
            else if (name[2] == 'm' && n < markText.size) markText[n] = at
        }
        Log.d(TAG, "parse[$tag] ${textWidth}x$pageHeight ${html.length} html -> ${text.length} chars: ${SystemClock.uptimeMillis() - t}ms, ${anchors.size} anchors")
        return Parse(text, anchors, markText)
    }

    /** The room an image takes, scaled to fit the page; it is decoded later. Big ones fill the line and are centred; icons keep their size. */
    private fun imageBox(imgs: ResourceSource?, chapter: Int, src: String, textWidth: Int, maxH: Int): Drawable {
        val none = ColorDrawable(0).apply { setBounds(0, 0, 1, 1) }
        val bytes = imgs?.load(src) ?: return none
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val w = bounds.outWidth
        val h = bounds.outHeight
        if (w <= 0 || h <= 0 || textWidth <= 0 || maxH <= 0) return none
        val fit = minOf(textWidth.toFloat() / w, maxH.toFloat() / h)
        val scale = if (w >= BIG_IMAGE_PX) fit else minOf(fit, 1f)
        val outW = (w * scale).toInt().coerceAtLeast(1)
        val outH = (h * scale).toInt().coerceAtLeast(1)
        return PageImage(imgs, "$chapter|$src|$outW", src, if (outW >= textWidth * 0.6f) textWidth else outW, outW, outH)
    }

    private fun imagesOn(text: CharSequence, offsets: List<Int>, page: Int): List<PageImage> {
        val end = if (page + 1 < offsets.size) offsets[page + 1] else text.length
        return (text as? Spanned)?.getSpans(offsets[page], end, ImageSpan::class.java)?.mapNotNull { it.drawable as? PageImage } ?: emptyList()
    }

    /** Decodes [image] in the background, then draws the page again. Main thread. */
    private fun request(image: PageImage) {
        if (image.failed || bitmaps[image.key] != null || !loading.add(image.key)) return
        imageLoader.execute {
            image.load()
            post { loading.remove(image.key); invalidate() }
        }
    }

    /**
     * An image of the chapter. It holds no bitmap: those are in [bitmaps], for the pages around the one on screen, so a
     * chapter full of pictures does not fill the memory of a small tablet.
     */
    private inner class PageImage(
        private val imgs: ResourceSource, val key: String, private val src: String, boxW: Int, private val w: Int, private val h: Int,
    ) : Drawable() {
        @Volatile var failed = false
            private set
        private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        private val dst = RectF((boxW - w) / 2f, 0f, (boxW + w) / 2f, h.toFloat())
        init { setBounds(0, 0, boxW, h) }

        /** Decodes the image unless it is there already. Not on the main thread. */
        fun load() {
            if (failed || bitmaps[key] != null) return
            val bmp = try { decode() } catch (e: OutOfMemoryError) { Log.w(TAG, "image $src: ${e.message}"); null }
            if (bmp == null) failed = true else bitmaps.put(key, bmp)
        }

        private fun decode(): Bitmap? {
            val bytes = imgs.load(src) ?: return null
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            var sample = 1
            while (opts.outWidth / (sample * 2) >= w && opts.outHeight / (sample * 2) >= h) sample *= 2
            Log.d(TAG, "image $src ${opts.outWidth}x${opts.outHeight} -> ${w}x$h (sample $sample)")
            opts.inJustDecodeBounds = false
            opts.inSampleSize = sample
            opts.inPreferredConfig = Bitmap.Config.RGB_565
            val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return null
            return if (raw.width > w) Bitmap.createScaledBitmap(raw, w, h, true) else raw
        }

        override fun draw(canvas: Canvas) {
            val bmp = bitmaps[key] ?: return request(this)
            canvas.drawBitmap(bmp, null, RectF(dst).apply { offset(bounds.left.toFloat(), bounds.top.toFloat()) }, paint)
        }
        override fun setAlpha(alpha: Int) { paint.alpha = alpha }
        override fun setColorFilter(filter: ColorFilter?) { paint.colorFilter = filter }
        @Suppress("OVERRIDE_DEPRECATION")
        override fun getOpacity() = PixelFormat.TRANSLUCENT
    }

    private fun build(
        text: Spanned, anchors: Map<String, Int>, s: ReaderSettings, sizePx: Float, textWidth: Int, pageHeight: Int, tag: String,
        base: Int, textLen: Int, cutStart: Boolean, cutEnd: Boolean, firstOffset: Int,
        exact: Boolean = !cutStart && !cutEnd,
    ): Built {
        val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
            textSize = sizePx
            typeface = (s.typeface ?: Typeface.SERIF).let { if (s.bold) Typeface.create(it, Typeface.BOLD) else it }
            color = s.theme.text
            linkColor = s.theme.text // 0 by default, which draws links transparent
            if (s.locale != null) textLocale = s.locale
        }
        val laidOut: Spanned = (text as? android.text.Spannable)?.let { ParagraphIndent.apply(it, (sizePx * 1.2f).toInt()) } ?: text
        var t = SystemClock.uptimeMillis()
        val builder = StaticLayout.Builder.obtain(laidOut, 0, laidOut.length, paint, textWidth)
            .setLineSpacing(0f, s.lineSpacing)
            .setBreakStrategy(Layout.BREAK_STRATEGY_SIMPLE)
            .setHyphenationFrequency(if (s.hyphenation) Layout.HYPHENATION_FREQUENCY_NORMAL else Layout.HYPHENATION_FREQUENCY_NONE)
        // shortcut: below Android 8 there is no justification in StaticLayout; the setting does nothing there.
        if (s.justify && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) builder.setJustificationMode(Layout.JUSTIFICATION_MODE_INTER_WORD)
        val layout = builder.build()
        Log.d(TAG, "layout[$tag] ${layout.lineCount} lines: ${SystemClock.uptimeMillis() - t}ms")

        t = SystemClock.uptimeMillis()
        // A window's first page starts at the line that holds the reading point.
        val firstLine = if (firstOffset >= 0) layout.getLineForOffset(firstOffset) else 0
        val starts = PageLogic.paginate(layout.lineCount, layout::getLineTop, layout::getLineBottom, pageHeight, firstLine)
        val offsets = starts.map { layout.getLineStart(it) }
        Log.d(TAG, "paginate[$tag] ${starts.size} pages: ${SystemClock.uptimeMillis() - t}ms")
        return Built(layout, starts, offsets, anchors, base, textLen, cutStart, cutEnd, pageHeight, exact)
    }

    private fun show(built: Built) {
        // The reading point is the anchor, not the old page start, so repeated relayouts do not drift.
        val resolved = pendingFraction >= 0f
        val whole = !built.cutStart && !built.cutEnd
        val fromWindow = !resolved && whole && cutStart // the whole chapter is replacing a window
        var starts = built.pageStarts
        var offsets = built.pageOffsets
        if (resolved) {
            anchor = built.base + startOffset(built, pendingFraction, pendingAnchor)
            pendingFraction = -1f
            pendingAnchor = null
        } else if (fromWindow) {
            // Find the page on screen in the whole text (the window's offsets may be estimates) and start a page there.
            val shown = layout!!.text
            val at = pageOffsets[page]
            val part = shown.subSequence(at, minOf(at + FIND_CHARS, shown.length)).toString()
            val into = anchor - base - at // 0 unless the reading point is inside the page's first line
            // A window that reaches the chapter's end is placed from there, which is exact even when its offsets are not.
            val near = if (cutEnd) anchor - into else built.textLen - (shown.length - at)
            val found = PageLogic.nearestIndexOf(built.layout.text.toString(), part, near)
            if (found >= 0) {
                anchor = found + into
                val l = built.layout
                val line = l.getLineForOffset(found)
                // Near the end the reader came from the next chapter, perhaps, and goes on backwards.
                starts = if (cutEnd) PageLogic.paginateWithBreak(l.lineCount, l::getLineTop, l::getLineBottom, built.pageHeight, line)
                else PageLogic.paginateBackFrom(l.lineCount, l::getLineTop, l::getLineBottom, built.pageHeight, line)
                offsets = starts.map { l.getLineStart(it) }
            } else {
                anchor = Math.round(anchor.toFloat() / textLen * built.textLen)
            }
        }
        anchors = built.anchors
        layout = built.layout
        base = built.base
        textLen = built.textLen
        cutStart = built.cutStart
        cutEnd = built.cutEnd
        exact = built.exact
        pageStarts = starts
        pageOffsets = offsets
        built.layout.paint.apply { color = settings.theme.text; linkColor = settings.theme.text }
        page = PageLogic.pageForOffset(offsets, anchor - base)
        // e.g. fraction 1 (last page) must report where that page starts
        if (resolved) anchor = offsets[page] + base
        pageChanged()
        if (whole) listener?.onChapterLaidOut()
    }

    companion object {
        const val TAG = "NATIVE"
        private const val HEAD_CHARS = 8000
        private const val WINDOW_CHARS = 12000
        private const val MIN_ESTIMATE_CHARS = 4 * WINDOW_CHARS
        private const val FIND_CHARS = 300
        private const val RELAYOUT_DELAY_MS = 600L
        private const val CACHE_SIZE = 3
        private const val PREFETCH_MAX_CHARS = 400_000
        private const val BIG_IMAGE_PX = 150
        private const val LINK_SLOP_DP = 10
    }
}
