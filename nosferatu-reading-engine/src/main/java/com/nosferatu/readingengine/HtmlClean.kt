package com.nosferatu.readingengine

/**
 * Makes chapter XHTML palatable to [android.text.Html], which knows no CSS and drops `id` attributes:
 *  - drops the head (its title and CSS would be printed as text), style and script blocks;
 *  - turns an SVG cover (`<svg><image xlink:href=..>`, how Calibre and many stores wrap covers) into `<img>`;
 *  - applies a CSS subset by rewriting elements into tags Html knows: italic, bold, underline, strike, larger or
 *    smaller text, superscript, subscript, alignment, `text-indent` (as em spaces), `display:none` (element removed);
 *  - puts a marker tag `<nraN/>` after each element with an id, so the reader can learn where it ended up in the text;
 *  - puts a marker `<nrmN/>` inside a paragraph start every [MARK_GAP] characters, with its offset in the output in
 *    [Prepared.marks]: where the reader can start parsing without the stretch before it (see [ChapterIndex]).
 * Pure, so it is unit tested on the JVM.
 */
internal object HtmlClean {
    class Prepared(val html: String, val ids: List<String>, val marks: IntArray = IntArray(0))

    const val MARK_GAP = 3000

    private val opts = setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    private val styleBlock = Regex("<style\\b[^>]*>(.*?)</style\\s*>", opts)
    private val styleScript = Regex("<(style|script)\\b[^>]*>.*?</\\1\\s*>", opts)
    private val linkTag = Regex("<link\\b[^>]*>", RegexOption.IGNORE_CASE)
    private val svg = Regex("<svg\\b.*?</svg\\s*>", opts)
    private val imageHref = Regex("<image\\b[^>]*?href\\s*=\\s*[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
    private val whitespace = Regex("\\s+")

    private val VOID = setOf("br", "hr", "img", "meta", "link", "input", "col", "area", "base", "wbr")
    private val BLOCKS = setOf("p", "div", "blockquote", "li", "h1", "h2", "h3", "h4", "h5", "h6")
    private val INDENTED = setOf("p", "div", "blockquote")

    /**
     * [resources] loads a file by path relative to the chapter (linked stylesheets). With [styles] false the book's CSS
     * (stylesheets, classes and `style` attributes) is ignored, which skips reading and parsing it; ids still get markers.
     */
    fun prepare(html: String, styles: Boolean = true, resources: ((String) -> ByteArray?)? = null): Prepared {
        val css = StringBuilder()
        if (styles) {
            val headStart = html.indexOf("<head", ignoreCase = true)
            val headEnd = if (headStart >= 0) html.indexOf("</head>", headStart, ignoreCase = true) else -1
            if (resources != null && headEnd >= 0) {
                for (m in linkTag.findAll(html.substring(headStart, headEnd))) {
                    val tag = m.value
                    if (attr(tag, "rel")?.contains("stylesheet", ignoreCase = true) != true) continue
                    attr(tag, "href")?.let { resources(it) }?.let { css.append(it.toString(Charsets.UTF_8)).append('\n') }
                }
            }
            if (html.contains("<style", ignoreCase = true)) styleBlock.findAll(html).forEach { css.append(it.groupValues[1]).append('\n') }
        }
        val rules = if (css.isEmpty()) Css.Index.EMPTY else Css.Index(Css.parse(css.toString()))
        return rewrite(strip(html), rules, styles)
    }

    private fun strip(html: String): String {
        var s = html
        val headStart = s.indexOf("<head", ignoreCase = true)
        if (headStart >= 0) {
            val headEnd = s.indexOf("</head>", headStart, ignoreCase = true)
            if (headEnd >= 0) s = s.removeRange(headStart, headEnd + "</head>".length)
        }
        if (s.contains("<style", ignoreCase = true) || s.contains("<script", ignoreCase = true)) s = styleScript.replace(s, "")
        if (s.contains("<svg", ignoreCase = true)) {
            s = svg.replace(s) { m -> imageHref.find(m.value)?.let { "<img src=\"${it.groupValues[1]}\"/>" } ?: "" }
        }
        return s
    }

    /** An element whose start tag was changed: what to write before its content, and after it. */
    private class Open(val name: String, val closes: String, val drop: Boolean) {
        var nested = 0 // same-name elements opened inside and not yet closed
    }

    private class Effect {
        var hidden = false
        var italic = false
        var bold = false
        var underline = false
        var strike = false
        var sup = false
        var sub = false
        var size = 0 // +1 larger, -1 smaller
        var align: String? = null // value for style="text-align:"
        var indent = 0 // em spaces
    }

    private fun rewrite(s: String, rules: Css.Index, styles: Boolean): Prepared {
        if (rules.isEmpty && !s.contains("id=") && !s.contains("name=") && (!styles || !s.contains("style="))) return markOnly(s)
        val out = StringBuilder(s.length + 256)
        val marks = ArrayList<Int>()
        var lastMark = 0
        val ids = ArrayList<String>()
        val stack = ArrayList<Open>()
        var body: Css.Body? = null
        val n = s.length
        var i = 0
        while (i < n) {
            val top = stack.lastOrNull()
            val dropping = top?.drop == true
            val lt = s.indexOf('<', i)
            if (lt < 0) { if (!dropping) out.append(s, i, n); break }
            if (!dropping) out.append(s, i, lt)
            val c1 = if (lt + 1 < n) s[lt + 1] else ' '
            if (c1 == '!' || c1 == '?') { // comment, doctype, xml declaration
                val close = if (s.startsWith("<!--", lt)) s.indexOf("-->", lt + 4).let { if (it < 0) n else it + 3 }
                else s.indexOf('>', lt).let { if (it < 0) n else it + 1 }
                if (!dropping) out.append(s, lt, close)
                i = close
                continue
            }
            val end = tagEnd(s, lt)
            val tag = s.substring(lt, end)
            val closing = c1 == '/'
            val nameStart = lt + if (closing) 2 else 1
            var ne = nameStart
            while (ne < end && (s[ne].isLetterOrDigit() || s[ne] == ':' || s[ne] == '-' || s[ne] == '_')) ne++
            val name = s.substring(nameStart, ne).lowercase()
            i = end

            if (closing) {
                if (name == "body") { // a chapter cut short for the first page: close what was opened
                    for (k in stack.indices.reversed()) if (!stack[k].drop) out.append(stack[k].closes)
                    stack.clear()
                    out.append(tag)
                } else if (top != null && top.name == name) {
                    if (top.nested > 0) { top.nested--; if (!dropping) out.append(tag) }
                    else { if (!dropping) out.append(top.closes).append(tag); stack.removeAt(stack.lastIndex) }
                } else if (!dropping) out.append(tag)
                continue
            }

            val selfClose = tag.endsWith("/>") || name in VOID
            if (dropping) { if (!selfClose && top!!.name == name) top.nested++; continue }
            // A paragraph start with no wrapper from this pass open, far enough from the last mark.
            val markable = !selfClose && name in BLOCKS && stack.isEmpty() && out.length - lastMark >= MARK_GAP
            val tagAt = out.length
            fun mark() { if (markable) { out.append("<nrm").append(marks.size).append("/>"); marks.add(tagAt); lastMark = tagAt } }
            val classes = if (!styles) emptyList() else attr(tag, "class")?.trim()?.split(whitespace)?.filter { it.isNotEmpty() } ?: emptyList()
            val id = attr(tag, "id") ?: if (name == "a") attr(tag, "name") else null
            val inline = if (!styles) null else attr(tag, "style")?.let { Css.declarations(it) }
            if (classes.isEmpty() && id == null && inline == null && rules.isEmpty) {
                out.append(tag)
                mark()
                if (!selfClose && top?.name == name) top.nested++
                continue
            }
            if (name == "body") body = Css.Body(id, classes)
            val fx = effect(name, rules.resolve(name, classes, id, inline, body), s, end)
            if (fx.hidden) {
                if (!selfClose) stack.add(Open(name, "", true))
                continue
            }
            out.append(if (fx.align != null && name in BLOCKS) withAlign(tag, fx.align!!) else tag)
            mark()
            if (id != null) { out.append("<nra").append(ids.size).append("/>"); ids.add(id) }
            val opens = StringBuilder()
            val closes = StringBuilder()
            fun wrap(open: String, close: String) { opens.append(open); closes.insert(0, close) }
            if (!selfClose) {
                if (fx.indent > 0) opens.append("&#8195;".repeat(fx.indent))
                if (fx.italic) wrap("<i>", "</i>")
                if (fx.bold) wrap("<b>", "</b>")
                if (fx.underline) wrap("<u>", "</u>")
                if (fx.strike) wrap("<s>", "</s>")
                if (fx.sup) wrap("<sup>", "</sup>")
                if (fx.sub) wrap("<sub>", "</sub>")
                if (fx.size > 0) wrap("<big>", "</big>") else if (fx.size < 0) wrap("<small>", "</small>")
            }
            if (opens.isEmpty()) {
                if (!selfClose && top?.name == name) top.nested++
            } else {
                out.append(opens)
                stack.add(Open(name, closes.toString(), false))
            }
        }
        return Prepared(out.toString(), ids, marks.toIntArray())
    }

    /** For a chapter with nothing to rewrite: only the paragraph marks. */
    private fun markOnly(s: String): Prepared {
        val marks = ArrayList<Int>()
        var out: StringBuilder? = null
        var copied = 0
        var pos = MARK_GAP
        while (true) {
            val i = s.indexOf("<p", pos)
            if (i < 0) break
            val c = if (i + 2 < s.length) s[i + 2] else ' '
            if (c != '>' && !c.isWhitespace()) { pos = i + 2; continue }
            val end = tagEnd(s, i)
            val o = out ?: StringBuilder(s.length + 256).also { out = it }
            o.append(s, copied, end)
            marks.add(o.length - (end - i))
            o.append("<nrm").append(marks.size - 1).append("/>")
            copied = end
            pos = end + MARK_GAP
        }
        val o = out ?: return Prepared(s, emptyList())
        o.append(s, copied, s.length)
        return Prepared(o.toString(), emptyList(), marks.toIntArray())
    }

    private fun effect(name: String, p: Map<String, String>, s: String, tagEnd: Int): Effect {
        val fx = Effect()
        if (p.isEmpty()) return fx
        fx.hidden = p["display"] == "none"
        val style = p["font-style"]
        fx.italic = style == "italic" || style == "oblique"
        val weight = p["font-weight"]
        fx.bold = weight == "bold" || weight == "bolder" || (weight?.toIntOrNull() ?: 0) >= 600
        val deco = p["text-decoration"] ?: p["text-decoration-line"]
        fx.underline = deco?.contains("underline") == true && name != "a"
        fx.strike = deco?.contains("line-through") == true
        val va = p["vertical-align"]
        fx.sup = va == "super"
        fx.sub = va == "sub"
        val heading = name.length == 2 && name[0] == 'h' && name[1].isDigit()
        if (!heading && name != "sup" && name != "sub") {
            val size = p["font-size"]
            fx.size = when {
                size == null -> 0
                size == "larger" || size == "large" || size == "x-large" || size == "xx-large" -> 1
                size == "smaller" || size == "small" || size == "x-small" || size == "xx-small" -> -1
                size.endsWith("%") -> size.removeSuffix("%").trim().toFloatOrNull()?.let { if (it >= 115f) 1 else if (it <= 90f) -1 else 0 } ?: 0
                else -> Css.em(size)?.let { if (it >= 1.15f) 1 else if (it <= 0.9f) -1 else 0 } ?: 0
            }
        }
        fx.align = when (p["text-align"]) { "center" -> "center"; "right", "end" -> "end"; "left", "start" -> "start"; else -> null }
        if (name in INDENTED && fx.align != "center" && fx.align != "end") {
            val em = p["text-indent"]?.let { Css.em(it) } ?: 0f
            if (em > 0.3f && !startsWithNonText(s, tagEnd)) fx.indent = Math.round(em).coerceIn(1, 4)
        }
        return fx
    }

    /** True when the element opens with an image or is empty, where an indent would only push the image down a line. */
    private fun startsWithNonText(s: String, from: Int): Boolean {
        var k = from
        while (k < s.length && s[k].isWhitespace()) k++
        return s.startsWith("<img", k, ignoreCase = true) || s.startsWith("<svg", k, ignoreCase = true) || s.startsWith("</", k)
    }

    private fun withAlign(tag: String, align: String): String {
        for (q in charArrayOf('"', '\'')) {
            val at = tag.indexOf("style=$q")
            if (at >= 0) return tag.substring(0, at + 7) + "text-align:$align;" + tag.substring(at + 7)
        }
        val insertAt = if (tag.endsWith("/>")) tag.length - 2 else tag.length - 1
        return tag.substring(0, insertAt) + " style=\"text-align:$align\"" + tag.substring(insertAt)
    }

    /** Index just past the `>` that ends the tag starting at [lt], skipping any `>` inside a quoted attribute value. */
    private fun tagEnd(s: String, lt: Int): Int {
        var quote = 0.toChar()
        for (k in lt + 1 until s.length) {
            val c = s[k]
            if (quote != 0.toChar()) { if (c == quote) quote = 0.toChar() }
            else if (c == '"' || c == '\'') quote = c
            else if (c == '>') return k + 1
        }
        return s.length
    }

    /** Value of attribute [name] in the start tag [tag], or null. */
    fun attr(tag: String, name: String): String? {
        var from = 0
        while (true) {
            val k = tag.indexOf(name, from)
            if (k < 0) return null
            from = k + name.length
            if (k == 0 || !tag[k - 1].isWhitespace()) continue
            var p = from
            while (p < tag.length && tag[p].isWhitespace()) p++
            if (p >= tag.length || tag[p] != '=') continue
            p++
            while (p < tag.length && tag[p].isWhitespace()) p++
            if (p >= tag.length) return null
            val q = tag[p]
            if (q == '"' || q == '\'') {
                val e = tag.indexOf(q, p + 1)
                return if (e < 0) null else tag.substring(p + 1, e)
            }
            var e = p
            while (e < tag.length && !tag[e].isWhitespace() && tag[e] != '>' && tag[e] != '/') e++
            return tag.substring(p, e)
        }
    }
}
