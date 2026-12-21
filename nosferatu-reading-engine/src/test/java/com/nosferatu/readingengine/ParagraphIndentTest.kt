package com.nosferatu.readingengine

import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.style.AlignmentSpan
import android.text.style.LeadingMarginSpan
import android.text.style.RelativeSizeSpan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import android.text.Layout

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class ParagraphIndentTest {
    private fun margins(t: Spannable): List<Int> =
        t.getSpans(0, t.length, LeadingMarginSpan::class.java)
            .sortedBy { t.getSpanStart(it) }
            .map { t.getSpanStart(it) }

    @Test fun indentsEveryPlainParagraph() {
        val out = ParagraphIndent.apply(SpannableStringBuilder("uno due\ntre quattro\n"), 20)
        assertEquals(listOf(0, 8), margins(out))
        assertEquals(20, out.getSpans(0, 1, LeadingMarginSpan::class.java)[0].getLeadingMargin(true))
    }

    /** The shared chapter text may be on screen: the crash seen in ReaderView.onDraw came from changing it in place. */
    @Test fun neverChangesTheTextItIsGiven() {
        val input = SpannableStringBuilder("uno due\ntre quattro\n")
        val out = ParagraphIndent.apply(input, 20)
        assertNotSame(input, out)
        assertEquals(0, input.getSpans(0, input.length, LeadingMarginSpan::class.java).size)
    }

    @Test fun sameMarginReturnsTheSameText() {
        val once = ParagraphIndent.apply(SpannableStringBuilder("uno due\ntre quattro\n"), 20)
        assertSame(once, ParagraphIndent.apply(once, 20))
    }

    @Test fun newMarginReplacesTheOldOneOnACopy() {
        val once = ParagraphIndent.apply(SpannableStringBuilder("uno due\ntre quattro\n"), 20)
        val twice = ParagraphIndent.apply(once, 40)
        assertNotSame(once, twice)
        assertEquals(20, once.getSpans(0, 1, LeadingMarginSpan::class.java)[0].getLeadingMargin(true))
        assertEquals(1, twice.getSpans(0, 1, LeadingMarginSpan::class.java).size)
        assertEquals(40, twice.getSpans(0, 1, LeadingMarginSpan::class.java)[0].getLeadingMargin(true))
    }

    @Test fun leavesAloneWhatTheBookAlreadySetsApart() {
        val text = SpannableStringBuilder("\u2003rientro\n\uFFFC\nx\n\ncentrato\ntitolo\nnormale\n")
        val centred = text.indexOf("centrato")
        text.setSpan(AlignmentSpan.Standard(Layout.Alignment.ALIGN_CENTER), centred, centred + 9, Spannable.SPAN_PARAGRAPH)
        val heading = text.indexOf("titolo")
        text.setSpan(RelativeSizeSpan(1.5f), heading, heading + 6, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        val out = ParagraphIndent.apply(text, 20)
        // Only "normale" qualifies: em-space start, image, one-letter line, empty line, centred and headline paragraphs are skipped.
        assertEquals(listOf(text.indexOf("normale")), margins(out).filter { it == text.indexOf("normale") })
        assertEquals(1, out.getSpans(0, out.length, LeadingMarginSpan::class.java).count { it.getLeadingMargin(true) == 20 })
    }

    @Test fun emptyTextIsFine() {
        assertEquals(0, ParagraphIndent.apply(SpannableStringBuilder(""), 20).length)
    }
}
