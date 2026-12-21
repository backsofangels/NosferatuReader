package com.nosferatu.comicengine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.util.Log
import android.util.LruCache
import android.view.GestureDetector
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import com.nosferatu.readingengine.PageLogic
import com.nosferatu.readingengine.TapZone
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.min

/**
 * One comic page at a time on a Canvas: no RecyclerView, no ViewPager. Decodes the current page and its two
 * neighbours off the main thread (three bitmaps at most), turns pages by tap, swipe or volume keys, and zooms by pinch.
 */
class ComicView(context: Context) : View(context) {

    interface Listener {
        fun onPageChanged(index: Int, count: Int) {}

        /** Return true to consume the tap. Otherwise side taps turn the page. */
        fun onTap(zone: TapZone): Boolean = false

        /** The first page was drawn for the first time. */
        fun onFirstPageDrawn() {}
    }

    var listener: Listener? = null
    var settings = ComicSettings()
        set(value) {
            field = value
            laidOut = null // fit mode may have changed
            invalidate()
        }

    private var book: ComicBook? = null
    var pageIndex = 0
        private set
    val pageCount get() = book?.pages?.size ?: 0

    private val cache = LruCache<Int, Bitmap>(3)
    private val pending = HashSet<Int>()
    private val decoder = Executors.newSingleThreadExecutor()
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private var firstDrawn = false

    // Where the page is drawn. zoom is relative to the fit scale, [laidOut] is the bitmap they were last set up for.
    private var laidOut: Bitmap? = null
    private var zoom = 1f
    private var ox = 0f
    private var oy = 0f
    private var pendingEnd = false // going back: start at the bottom of the previous page

    fun open(book: ComicBook, startPage: Int) {
        this.book = book
        pageIndex = startPage.coerceIn(0, book.pages.size - 1)
        listener?.onPageChanged(pageIndex, pageCount)
        requestAround()
        invalidate()
    }

    fun goTo(index: Int) = go(index, false)

    private fun go(index: Int, atEnd: Boolean) {
        val n = pageCount
        if (n == 0 || index !in 0 until n || index == pageIndex) return
        pendingEnd = atEnd
        pageIndex = index
        laidOut = null
        listener?.onPageChanged(pageIndex, n)
        requestAround()
        invalidate()
    }

    /** Next or previous page; a page taller than the view first scrolls. */
    fun turn(forward: Boolean) {
        val bmp = cache[pageIndex]
        if (bmp != null && laidOut === bmp && zoom == 1f) {
            val h = bmp.height * scale(bmp)
            if (h > height + 1f) {
                val step = height * 0.9f
                if (forward && oy + h > height + 1f) { oy -= step; fix(bmp); invalidate(); return }
                if (!forward && oy < -1f) { oy += step; fix(bmp); invalidate(); return }
            }
        }
        go(pageIndex + if (forward) 1 else -1, !forward)
    }

    fun handleKeyEvent(event: KeyEvent): Boolean {
        if (!settings.volumeKeys) return false
        val forward = when (event.keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP -> true
            KeyEvent.KEYCODE_VOLUME_DOWN -> false
            else -> return false
        }
        if (event.action == KeyEvent.ACTION_DOWN) turn(forward)
        return true
    }

    // --- decoding -------------------------------------------------------------------------------

    private fun requestAround() {
        for (i in intArrayOf(pageIndex, pageIndex + 1, pageIndex - 1)) request(i)
    }

    private fun request(i: Int) {
        val b = book ?: return
        if (i !in 0 until b.pages.size || width == 0 || cache[i] != null || !pending.add(i)) return
        val target = width
        decoder.execute {
            // Skip a page the reader has already moved away from.
            val t = System.nanoTime()
            val bmp = if (abs(i - pageIndex) > 1) null else try {
                PageDecoder.decode(b, i, target).also { r -> Log.d(TAG, "page $i decoded ${r?.width}x${r?.height} in ${(System.nanoTime() - t) / 1_000_000}ms") }
            } catch (t: Throwable) {
                Log.w(TAG, "page $i failed: ${t.message}")
                null
            }
            post {
                pending.remove(i)
                if (bmp != null && book === b) {
                    cache.put(i, bmp)
                    if (i == pageIndex) invalidate()
                }
            }
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        cache.evictAll()
        laidOut = null
        if (book != null) requestAround()
    }

    override fun onDetachedFromWindow() {
        decoder.shutdownNow()
        cache.evictAll()
        super.onDetachedFromWindow()
    }

    // --- drawing --------------------------------------------------------------------------------

    private fun scale(b: Bitmap): Float {
        val fit = if (settings.fitWidth) width / b.width.toFloat() else min(width / b.width.toFloat(), height / b.height.toFloat())
        return fit * zoom
    }

    /** Keeps the page on screen: centered when smaller than the view, otherwise no gap at the edges. */
    private fun fix(b: Bitmap) {
        val w = b.width * scale(b)
        val h = b.height * scale(b)
        ox = if (w <= width) (width - w) / 2 else ox.coerceIn(width - w, 0f)
        oy = if (h <= height) (height - h) / 2 else oy.coerceIn(height - h, 0f)
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(settings.background)
        val bmp = cache[pageIndex] ?: return
        if (bmp !== laidOut) {
            laidOut = bmp
            zoom = 1f
            ox = 0f
            oy = if (pendingEnd) -Float.MAX_VALUE else 0f
            pendingEnd = false
            fix(bmp)
        }
        val s = scale(bmp)
        canvas.save()
        canvas.translate(ox, oy)
        canvas.scale(s, s)
        canvas.drawBitmap(bmp, 0f, 0f, paint)
        canvas.restore()
        if (!firstDrawn) {
            firstDrawn = true
            listener?.onFirstPageDrawn()
        }
    }

    // --- touch ----------------------------------------------------------------------------------

    private val scaleDetector = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(d: ScaleGestureDetector): Boolean {
            val bmp = cache[pageIndex]?.takeIf { it === laidOut } ?: return true
            val newZoom = (zoom * d.scaleFactor).coerceIn(1f, 4f)
            val k = newZoom / zoom
            ox = d.focusX - (d.focusX - ox) * k
            oy = d.focusY - (d.focusY - oy) * k
            zoom = newZoom
            fix(bmp)
            invalidate()
            return true
        }
    })

    private val gestures = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent) = true

        override fun onScroll(e1: MotionEvent?, e2: MotionEvent, dx: Float, dy: Float): Boolean {
            val bmp = cache[pageIndex]?.takeIf { it === laidOut } ?: return false
            ox -= dx
            oy -= dy
            fix(bmp)
            invalidate()
            return true
        }

        override fun onFling(e1: MotionEvent?, e2: MotionEvent, vx: Float, vy: Float): Boolean {
            if (zoom != 1f || abs(vx) < 800f || abs(vx) < abs(vy) * 1.5f) return false
            val forward = (vx < 0) != settings.rtl
            go(pageIndex + if (forward) 1 else -1, !forward)
            return true
        }

        // Acts on the finger lifting, with no wait for a second tap: a page turn must not lag on a slow tablet.
        override fun onSingleTapUp(e: MotionEvent): Boolean {
            if (zoom != 1f) { laidOut = null; invalidate(); return true } // a tap while zoomed goes back to the fit view
            val zone = PageLogic.tapZone(e.x, e.y, width, height, settings.invertTouches != settings.rtl, settings.tapCenter)
            if (listener?.onTap(zone) == true) return true
            if (zone != TapZone.CENTER) turn(zone == TapZone.FORWARD)
            return true
        }
    })

    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaleDetector.onTouchEvent(event)
        if (!scaleDetector.isInProgress) gestures.onTouchEvent(event)
        return true
    }

    private companion object { const val TAG = "COMIC" }
}
