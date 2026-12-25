package com.fruscio.readingengine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HtmlCleanTest {
    private fun prep(html: String, css: String? = null) =
        HtmlClean.prepare(html) { css?.toByteArray() }

    @Test fun dropsHeadTitleAndStyle() {
        val out = prep("<html><head><title>Cover</title><style>body{margin:0}</style></head><body><p>Hi</p></body></html>").html
        assertEquals("<html><body><p>Hi</p></body></html>", out)
    }

    @Test fun withoutStylesTheBooksCssIsIgnoredButIdsAreKept() {
        val html = "<head><style>.it{font-style:italic}</style></head><body><p class=\"it\" style=\"text-align:center\" id=\"a\">x</p></body>"
        val out = HtmlClean.prepare(html, styles = false)
        assertFalse(out.html.contains("<i>"))
        assertFalse(out.html.contains("text-align:center;"))
        assertEquals(listOf("a"), out.ids)
        assertTrue(out.html.contains("<nra0/>"))
    }

    @Test fun dropsStyleAndScriptInBody() {
        assertEquals("<body><p>a</p></body>", prep("<body><style>p{}</style><p>a</p><script>x()</script></body>").html)
    }

    @Test fun svgCoverBecomesImg() {
        val out = prep("<body><div><svg xmlns=\"x\" viewBox=\"0 0 1 1\"><image width=\"200\" xlink:href=\"cover1.jpeg\"/></svg></div></body>").html
        assertEquals("<body><div><img src=\"cover1.jpeg\"/></div></body>", out)
    }

    @Test fun svgWithoutImageIsRemoved() {
        assertFalse(prep("<body><svg><path d=\"M0\"/></svg>x</body>").html.contains("svg"))
    }

    @Test fun classRuleBecomesItalicAndBold() {
        val html = "<html><head><style>.it{font-style:italic} .b{font-weight:700}</style></head><body><p class=\"it b\">x</p></body></html>"
        assertEquals("<html><body><p class=\"it b\"><i><b>x</b></i></p></body></html>", prep(html).html)
    }

    @Test fun inlineStyleBeatsClass() {
        val out = prep("<head><style>.c{text-align:left}</style></head><body><p class=\"c\" style=\"text-align:center\">x</p></body>").html
        assertEquals("<body><p class=\"c\" style=\"text-align:center; text-align:center\">x</p></body>", out)
    }

    @Test fun alignIsWrittenIntoTheStartTag() {
        val out = prep("<head><style>p.c{text-align:center}</style></head><body><p class=\"c\">x</p><span class=\"c\">y</span></body>").html
        assertEquals("<body><p class=\"c\" style=\"text-align:center\">x</p><span class=\"c\">y</span></body>", out)
    }

    @Test fun indentBecomesEmSpacesExceptBeforeAnImage() {
        val css = "p{text-indent:1em}"
        assertEquals("<body><p>&#8195;x</p></body>", prep("<head><style>$css</style></head><body><p>x</p></body>").html)
        assertEquals("<body><p><img src=\"a.png\"/></p></body>", prep("<head><style>$css</style></head><body><p><img src=\"a.png\"/></p></body>").html)
    }

    @Test fun hiddenElementIsRemovedWithItsContent() {
        val out = prep("<head><style>.h{display:none}</style></head><body><div class=\"h\"><div>in</div>gone</div><p>kept</p></body>").html
        assertEquals("<body><p>kept</p></body>", out)
    }

    @Test fun nestedSameNameElementsCloseInTheRightPlace() {
        val out = prep("<head><style>.it{font-style:italic}</style></head><body><div class=\"it\"><div>a</div>b</div>c</body>").html
        assertEquals("<body><div class=\"it\"><i><div>a</div>b</i></div>c</body>", out)
    }

    @Test fun linkedStylesheetIsLoaded() {
        val out = prep("<head><link rel=\"stylesheet\" href=\"s.css\"/></head><body><p class=\"it\">x</p></body>", ".it{font-style:italic}").html
        assertEquals("<body><p class=\"it\"><i>x</i></p></body>", out)
    }

    @Test fun idsGetMarkers() {
        val p = prep("<body><h1 id=\"top\">T</h1><a name=\"n1\"/><p id='p2'>x</p></body>")
        assertEquals(listOf("top", "n1", "p2"), p.ids)
        assertEquals("<body><h1 id=\"top\"><nra0/>T</h1><a name=\"n1\"/><nra1/><p id='p2'><nra2/>x</p></body>", p.html)
    }

    @Test fun chapterCutShortClosesWhatItOpened() {
        val out = prep("<head><style>.it{font-style:italic}</style></head><body><div class=\"it\"><p>a</p></body></html>").html
        assertEquals("<body><div class=\"it\"><i><p>a</p></i></body></html>", out)
    }

    @Test fun bodyScopedRuleUsesTheRealBody() {
        val css = "<style>body#c .it{font-style:italic}</style>"
        assertEquals("<body id=\"c\"><nra0/><p class=\"it\"><i>x</i></p></body>", prep("<head>$css</head><body id=\"c\"><p class=\"it\">x</p></body>").html)
        assertEquals("<body id=\"d\"><nra0/><p class=\"it\">x</p></body>", prep("<head>$css</head><body id=\"d\"><p class=\"it\">x</p></body>").html)
    }

    private val para = "<p>" + "x".repeat(400) + "</p>"

    @Test fun plainChapterGetsMarksAtParagraphStartsWithTheirOffsets() {
        val html = "<body>" + para.repeat(20) + "</body>"
        val p = prep(html)
        assertTrue(p.marks.size >= 2)
        for ((n, at) in p.marks.withIndex()) {
            assertTrue(html.startsWith("<p>", at))
            assertTrue(p.html.contains("<p><nrm$n/>"))
            if (n > 0) assertTrue(at - p.marks[n - 1] >= HtmlClean.MARK_GAP)
        }
        assertEquals(html.length + p.marks.size * "<nrm0/>".length, p.html.length) // markers are the only change
    }

    @Test fun rewrittenChapterGetsMarksOnlyOutsideWrappers() {
        val css = "<style>.it{font-style:italic}</style>"
        val body = para.repeat(10) + "<div class=\"it\">" + para.repeat(10) + "</div>" + para.repeat(10)
        val p = prep("<head>$css</head><body>$body</body>")
        assertTrue(p.marks.isNotEmpty())
        val source = "<head>$css</head><body>$body</body>"
        val wrapperStart = source.indexOf("<div class=\"it\">")
        val wrapperEnd = source.indexOf("</div>")
        for (at in p.marks) assertTrue(at < wrapperStart || at > wrapperEnd)
        for ((n, at) in p.marks.withIndex()) { assertTrue(source.startsWith("<p>", at)); assertTrue(p.html.contains("<nrm$n/>")) }
    }

    @Test fun windowIsTheSameStretchAsInTheWholeChapter() {
        val html = "<head><style>body#d .it{font-style:italic}</style></head><body id=\"d\">" +
            "<p class=\"it\">${"y".repeat(400)}</p>".repeat(30) + "</body>"
        val whole = prep(html)
        val w = HtmlClean.prepareWindow(html, whole.marks[0], 1000)!!
        assertFalse(w.atEnd)
        val text = w.prepared.html.removePrefix("<body id=\"d\"><nra0/>").removeSuffix("</body></html>")
        assertTrue(text.startsWith("<p class=\"it\"><i>"))
        assertTrue(whole.html.replace(Regex("<nrm\\d+/>"), "").contains(text.replace(Regex("<nrm\\d+/>"), "")))
        assertTrue(HtmlClean.prepareWindow(html, whole.marks.last(), 1_000_000)!!.atEnd)
    }

    @Test fun aBlockStrippedFromTheBodyMeansNoMarks() {
        assertEquals(0, prep("<body>" + para.repeat(10) + "<script>a</script>" + para.repeat(10) + "</body>").marks.size)
    }

    @Test fun shortChapterHasNoMarks() {
        assertEquals(0, prep("<body>" + para + "</body>").marks.size)
    }

    @Test fun plainChapterIsUntouched() {
        val html = "<body><p>a &amp; b</p><!-- c --><br/></body>"
        assertEquals(html, prep(html).html)
    }

    @Test fun elementWithIdFindsTheTagInTheBody() {
        val html = "<head><meta id=\"n1\"/></head><body><p>n1 <a href=\"#n1\">x</a></p><h2 class=\"c\" id='n1'>T</h2><a name=\"n2\"/><p id=\"n10\">y</p></body>"
        assertEquals(html.indexOf("<h2"), HtmlClean.elementWithId(html, "n1"))
        assertEquals(html.indexOf("<a name"), HtmlClean.elementWithId(html, "n2"))
        assertEquals(-1, HtmlClean.elementWithId(html, "n3"))
        assertEquals(html.indexOf("<p>n1"), HtmlClean.paragraphBefore(html, HtmlClean.elementWithId(html, "n1")))
    }

    @Test
    fun paragraphNearSkipsPreAndTheHeadAndRefusesStrippedBodies() {
        val html = "<html><head><p></head><body><p>one</p><pre>code code code</pre></body></html>"
        assertEquals(html.indexOf("<p>one"), HtmlClean.paragraphNear(html, 0.9f))
        assertEquals(-1, HtmlClean.paragraphNear(html, 0f))
        assertEquals(-1, HtmlClean.paragraphNear("<body><p>a</p><svg></svg></body>", 0.5f))
    }
}
