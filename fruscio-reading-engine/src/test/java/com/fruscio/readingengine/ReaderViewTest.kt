package com.fruscio.readingengine

import android.app.Activity
import android.os.Looper
import android.view.View
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Opening a long chapter at its end or at an element shows a stretch first and keeps the place when the whole chapter is ready. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class ReaderViewTest {
    private lateinit var view: ReaderView
    private val edges = ArrayList<Boolean>()
    private val pages = ArrayList<Pair<Int, Int>>()
    private var whole = 0

    private val html = "<html><head></head><body>" + (0 until 2000).joinToString("") {
        (if (it % 500 == 499) "<h2 id=\"c$it\">Titolo $it</h2>" else "") + "<p>Paragrafo numero $it del capitolo lungo.</p>"
    } + "</body></html>"

    @Before fun setUp() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        view = ReaderView(activity)
        activity.setContentView(view)
        view.listener = object : ReaderView.Listener {
            override fun onPageChanged(page: Int, pageCount: Int) { pages.add(page to pageCount) }
            override fun onChapterEdge(forward: Boolean) { edges.add(forward) }
            override fun onChapterLaidOut() { whole++ }
        }
        view.measure(View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(800, View.MeasureSpec.EXACTLY))
        view.layout(0, 0, 600, 800)
    }

    private fun waitUntil(what: String, done: () -> Boolean) {
        val limit = System.currentTimeMillis() + 10_000
        while (!done()) {
            assertTrue("timed out: $what", System.currentTimeMillis() < limit)
            Thread.sleep(5)
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test fun theEndOfALongChapterComesBeforeTheWhole() {
        view.showHtml(html, 1f)
        waitUntil("whole chapter") { whole == 1 }
        assertTrue("a part was shown first: $pages", pages.size >= 2)
        for ((page, count) in pages) assertEquals(count - 1, page)
        assertTrue(pages.last().second > pages.first().second)
        val start = view.pageProgress
        assertTrue(start > 0.98f)
        view.nextPage()
        assertEquals(listOf(true), edges)
        assertTrue(view.prevPage())
        assertTrue(view.pageProgress < start)
        // The page before is a full one, like those before it (the lines are not all as long).
        val full = view.pageRange().let { it.second - it.first }
        assertTrue(view.prevPage())
        assertEquals(view.pageRange().let { it.second - it.first }, full, full * 0.2f)
    }

    @Test fun theEndOfAChapterAlreadyParsedToo() {
        view.showHtml(html, 0f)
        waitUntil("whole chapter") { whole == 1 }
        pages.clear()
        view.showHtml(html, 1f)
        waitUntil("whole chapter again") { whole == 2 }
        assertTrue(pages.size >= 2)
        for ((page, count) in pages) assertEquals(count - 1, page)
    }

    @Test fun anElementFarInTheChapterOpensOnItsPage() {
        for (id in listOf("c999", "c1999")) {
            whole = 0
            pages.clear()
            view.showHtml(html.replace("lungo", "lungo $id"), 0f, startAnchor = id)
            waitUntil("whole chapter") { whole == 1 }
            assertTrue("a part was shown first: $pages", pages.size >= 2)
            val at = view.pageProgress
            assertTrue(view.goToAnchor(id))
            assertEquals(at, view.pageProgress, 0f)
        }
    }

    @Test fun backFromTheStartOfAParsedChapterDoesNotWaitForTheWhole() {
        view.showHtml(html, 0f)
        waitUntil("whole chapter") { whole == 1 }
        pages.clear()
        view.showHtml(html, 0f)
        waitUntil("first page") { pages.isNotEmpty() }
        assertFalse(view.prevPage())
        assertEquals(listOf(false), edges)
    }

    @Test fun nothingIsShownAfterTheViewIsGone() {
        view.showHtml(html, 0.5f)
        (view.parent as android.view.ViewGroup).removeView(view)
        val seen = pages.size
        Thread.sleep(300)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(seen, pages.size)
        assertEquals(0, whole)
    }
}
