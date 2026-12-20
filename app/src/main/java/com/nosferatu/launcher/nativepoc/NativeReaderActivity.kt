package com.nosferatu.launcher.nativepoc

import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Typeface
import android.os.Bundle
import android.os.SystemClock
import android.text.Html
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.Log
import android.view.MotionEvent
import android.view.View
import java.util.zip.ZipFile

/**
 * Throwaway proof of concept: renders one EPUB chapter with Html.fromHtml + StaticLayout on a
 * Canvas, no WebView, to compare the time to first text against the Readium reader.
 *
 * Launch from adb (not wired into the UI):
 *   am start -n com.nosferatu.launcher/.nativepoc.NativeReaderActivity \
 *     --es path /storage/emulated/0/Books/x.epub --es href OEBPS/text/content0004.xhtml [--es bs hq] [--es fast 1]
 */
class NativeReaderActivity : Activity() {

    private val t0 = SystemClock.uptimeMillis()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val path = intent.getStringExtra("path") ?: return finish()
        val href = intent.getStringExtra("href") ?: "OEBPS/text/content0004.xhtml"
        val highQuality = intent.getStringExtra("bs") == "hq"
        val fast = intent.getStringExtra("fast") == "1"

        val view = PageView(this, t0)
        setContentView(view)
        Log.d(TAG, "onCreate done +${SystemClock.uptimeMillis() - t0}ms")

        view.addOnLayoutChangeListener(object : View.OnLayoutChangeListener {
            override fun onLayoutChange(
                v: View, l: Int, t: Int, r: Int, b: Int, ol: Int, ot: Int, or2: Int, ob: Int,
            ) {
                if (r - l <= 0 || b - t <= 0) return
                view.removeOnLayoutChangeListener(this)
                Log.d(TAG, "view laid out ${r - l}x${b - t} +${SystemClock.uptimeMillis() - t0}ms")
                val width = (r - l) - 2 * PAD_X
                val height = (b - t) - 2 * PAD_Y
                Thread { build(path, href, highQuality, fast, width, height, view) }.start()
            }
        })
    }

    private fun build(path: String, href: String, highQuality: Boolean, fast: Boolean, width: Int, height: Int, view: PageView) {
        var t = SystemClock.uptimeMillis()
        val html = ZipFile(path).use { zip ->
            val entry = zip.getEntry(href) ?: error("no entry $href")
            zip.getInputStream(entry).readBytes().toString(Charsets.UTF_8)
        }
        Log.d(TAG, "read ${html.length} chars: ${SystemClock.uptimeMillis() - t}ms")

        if (fast) {
            // First page only: cut the html after the first paragraph past 8000 chars, lay out just that.
            val cut = html.indexOf("</p>", 8000).let { if (it < 0) html.length else it + 4 }
            val head = html.substring(0, cut) + "</body></html>"
            val (layout, pages) = layOut(head, highQuality, width, height, "head")
            view.post { view.setContent(layout, pages, keepPage = false) }
        }
        val (layout, pages) = layOut(html, highQuality, width, height, "full")
        view.post { view.setContent(layout, pages, keepPage = fast) }
    }

    private fun layOut(html: String, highQuality: Boolean, width: Int, height: Int, tag: String): Pair<Layout, List<Int>> {
        var t = SystemClock.uptimeMillis()
        val text = Html.fromHtml(html, Html.FROM_HTML_MODE_COMPACT)
        Log.d(TAG, "parse[$tag] -> ${text.length} chars: ${SystemClock.uptimeMillis() - t}ms")

        // 13.6 css px (85% of 16) at density 1.33125, same as the Readium page on this device.
        val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
            textSize = 18.1f
            typeface = Typeface.SERIF
            color = 0xFF121212.toInt()
        }
        t = SystemClock.uptimeMillis()
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setLineSpacing(0f, 1.49f)
            .setBreakStrategy(if (highQuality) Layout.BREAK_STRATEGY_HIGH_QUALITY else Layout.BREAK_STRATEGY_SIMPLE)
            .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE)
            .build()
        Log.d(TAG, "layout[$tag] ${layout.lineCount} lines: ${SystemClock.uptimeMillis() - t}ms")

        t = SystemClock.uptimeMillis()
        val pages = ArrayList<Int>().apply { add(0) }
        var top = layout.getLineTop(0)
        for (line in 0 until layout.lineCount) {
            if (layout.getLineBottom(line) - top > height) {
                pages.add(line)
                top = layout.getLineTop(line)
            }
        }
        Log.d(TAG, "paginate[$tag] ${pages.size} pages: ${SystemClock.uptimeMillis() - t}ms")
        return layout to pages
    }

    companion object {
        const val TAG = "NATIVE"
        const val PAD_X = 78
        const val PAD_Y = 24
    }
}

private class PageView(context: Context, private val t0: Long) : View(context) {
    private var layout: Layout? = null
    private var pages: List<Int> = emptyList()
    private var page = 0
    private var firstDrawLogged = false
    private var tapAt = 0L

    init { setBackgroundColor(0xFFFFFFFF.toInt()) }

    fun setContent(layout: Layout, pages: List<Int>, keepPage: Boolean) {
        this.layout = layout
        this.pages = pages
        page = if (keepPage) page.coerceAtMost(pages.size - 1) else 0
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val l = layout ?: return
        val top = l.getLineTop(pages[page])
        val bottom = if (page + 1 < pages.size) l.getLineTop(pages[page + 1]) else l.height
        canvas.save()
        canvas.translate(NativeReaderActivity.PAD_X.toFloat(), (NativeReaderActivity.PAD_Y - top).toFloat())
        canvas.clipRect(0, top, l.width, bottom)
        l.draw(canvas)
        canvas.restore()
        if (!firstDrawLogged) {
            firstDrawLogged = true
            Log.d(NativeReaderActivity.TAG, "firstDraw +${SystemClock.uptimeMillis() - t0}ms")
        }
        if (tapAt != 0L) {
            Log.d(NativeReaderActivity.TAG, "page $page drawn ${SystemClock.uptimeMillis() - tapAt}ms after tap")
            tapAt = 0L
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.action == MotionEvent.ACTION_UP && layout != null) {
            val next = when {
                e.x > width * 2 / 3 -> page + 1
                e.x < width / 3 -> page - 1
                else -> page
            }
            if (next in pages.indices && next != page) {
                tapAt = SystemClock.uptimeMillis()
                page = next
                invalidate()
            }
        }
        return true
    }
}
