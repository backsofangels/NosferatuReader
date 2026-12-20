package com.nosferatu.readingengine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CssTest {
    private fun index(css: String) = Css.Index(Css.parse(css))

    @Test fun parsesSimpleSelectorsAndSkipsTheRest() {
        val rules = Css.parse("/* c */ p, .a, p.b, #x {color:red} div p {x:y} a:hover {x:y} @import url(a.css); @media print { p {x:y} } h1 {font-weight:bold}")
        assertEquals(listOf("p", null, "p", null, "h1"), rules.map { it.tag })
        assertEquals(listOf(listOf(), listOf("a"), listOf("b"), listOf(), listOf()), rules.map { it.classes })
        assertEquals("x", rules[3].id)
    }

    @Test fun cascadeOrdersBySpecificityThenSource() {
        val idx = index("p {text-align:left} .c {text-align:center} p {text-align:right} #i {text-align:end}")
        assertEquals("center", idx.resolve("p", listOf("c"), null, null)["text-align"])
        assertEquals("end", idx.resolve("p", listOf("c"), "i", null)["text-align"])
        assertEquals("right", idx.resolve("p", emptyList(), null, null)["text-align"])
    }

    @Test fun inlineWinsAndMultiClassNeedsAll() {
        val idx = index(".a.b {font-style:italic} .a {font-weight:bold}")
        assertEquals(mapOf("font-weight" to "bold"), idx.resolve("p", listOf("a"), null, null))
        assertEquals("italic", idx.resolve("p", listOf("a", "b"), null, null)["font-style"])
        assertEquals("normal", idx.resolve("p", listOf("a"), null, mapOf("font-weight" to "normal"))["font-weight"])
    }

    @Test fun rulesUnderBodyNeedThatBody() {
        val idx = index("body#chapter .indent {text-indent:1em} body#other .indent {text-indent:2em} body p {font-style:italic}")
        val chapter = Css.Body("chapter", emptyList())
        assertEquals("1em", idx.resolve("p", listOf("indent"), null, null, chapter)["text-indent"])
        assertEquals("italic", idx.resolve("p", emptyList(), null, null, chapter)["font-style"])
        assertNull(idx.resolve("p", listOf("indent"), null, null, Css.Body(null, emptyList()))["text-indent"])
        assertNull(idx.resolve("p", listOf("indent"), null, null, null)["text-indent"])
    }

    @Test fun declarationsStripImportantAndLowercase() {
        assertEquals(mapOf("font-style" to "italic", "x" to "1"), Css.declarations("Font-Style: Italic !important; x:1;;bad"))
    }

    @Test fun emConversion() {
        assertEquals(1.5f, Css.em("1.5em")!!, 0f)
        assertEquals(1f, Css.em("16px")!!, 0f)
        assertEquals(1f, Css.em("12pt")!!, 0f)
        assertNull(Css.em("50%"))
    }
}
