package com.fruscio.readingengine

import android.graphics.drawable.ColorDrawable
import android.text.Html
import android.text.Spanned
import android.text.style.AlignmentSpan
import android.text.style.ImageSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.text.style.URLSpan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** [HtmlText] must give what `Html.fromHtml` gives: positions and saved chapter indexes count characters of that text. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 33])
class HtmlTextTest {
    private fun describe(t: Spanned): List<String> = t.getSpans(0, t.length, Any::class.java)
        .filter { it.javaClass.simpleName != "Href" } // a mark Html forgets on links without href
        .map { s ->
            val what = when (s) {
                is StyleSpan -> "style ${s.style}"
                is RelativeSizeSpan -> "size ${s.sizeChange}"
                is AlignmentSpan -> "align ${s.alignment}"
                is URLSpan -> "url ${s.url}"
                is ImageSpan -> "image ${s.source}"
                else -> s.javaClass.simpleName
            }
            "%05d-%05d %s %x".format(t.getSpanStart(s), t.getSpanEnd(s), what, t.getSpanFlags(s))
        }.sorted()

    private fun check(body: String) {
        val marks = ArrayList<String>()
        val expectedMarks = ArrayList<String>()
        val ours = HtmlText.read(body, { ColorDrawable(0) }) { n, at -> if (n.startsWith("nr")) marks.add("$n@$at") }
        assertNotNull("not read: $body", ours)
        val html = Html.fromHtml(body, Html.FROM_HTML_MODE_COMPACT, { ColorDrawable(0) }) { opening, n, out, _ ->
            if (opening && n.startsWith("nr")) expectedMarks.add("$n@${out.length}")
        }
        assertEquals(body, html.toString(), ours.toString())
        assertEquals(body, describe(html), describe(ours!!))
        assertEquals(body, expectedMarks, marks)
    }

    @Test fun givesTheSameTextAndSpansAsHtml() {
        listOf(
            "<html>\n\t<body>\n<p>uno  due\n tre</p>\n\n<p>quattro</p>\n</body>\n\t</html>\n",
            "<body><h1>T</h1><h3 style=\"text-align:center\">t</h3><p>a <b>b <i>c</i></b> <em>d</em><strong>e</strong></p></body>",
            "<body><div><i><p>uno</p><p>due <b>tre</b></p> coda</i> fuori</div></body>",
            "<body><div style=\"text-align:end\"><p>a</p><p>b</p></div><p>c</p></body>",
            "<body><ul>\n<li>a</li>\n<li><b>b</b><p>c</p></li></ul><ol><li>d</li></ol><p>e</p></body>",
            "<body><blockquote><p>a</p><p>b</p></blockquote><p>c<br/>d<br/></p><hr/><p>e</p></body>",
            "<body><p>a<nra0/> <a href=\"x.html?a=1&amp;b=2#n\"><sup>1</sup></a><a id=\"k\"></a><span class=\"s\">s</span></p><p><nrm0/>b</p></body>",
            "<body><p>&amp; &lt;&gt; &nbsp; &#8195;x &#xE9; &eacute; &hellip; &nonesiste; AT&T &</p></body>",
            "<body><p><img src=\"../i/a%20b.jpg\" alt=\"x\"/></p><div><img src=\"b.png\"></div></body>",
            "<body><big><small>x</small></big> <u>u</u><s>s</s><tt>t</tt><sub>2</sub></body>",
            "<body><section><h2>a</h2><figure><p>b</p></figure></section><table>\n<tr> <td>1</td> <td>2</td></tr></table><p>z</p></body>",
            "<body></div><p>finestra</p></section><p>aperto <i>qui</body></html>",
            "<body><p></p><p> </p><p>a</p><div></div></body>",
            "",
        ).forEach { check(it) }
    }

    @Test fun leavesTheRestToHtml() {
        val none = { _: String, _: Int -> }
        for (odd in listOf(
            "<body><p>a<div>b</div></p></body>", "<body><b><i>a</b></i></body>", "<body><li>a</li></body>",
            "<body><p style=\"color:red\">a</p></body>", "<body><font color=\"red\">a</font></body>", "<body><p>a < b</p></body>",
            "<body><p>&#150;</p></body>", "<body><![CDATA[a]]></body>",
        )) assertNull(odd, HtmlText.read(odd, { ColorDrawable(0) }, none))
        assertEquals("a\nb\n", HtmlText.parse("<body><p>a<div>b</div></p></body>", { ColorDrawable(0) }, none).toString())
    }
}
