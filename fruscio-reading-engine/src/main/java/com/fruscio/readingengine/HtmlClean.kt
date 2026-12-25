package com.fruscio.readingengine

/**
 * Makes chapter XHTML palatable to [android.text.Html], which knows no CSS and drops `id` attributes:
 *  - drops the head (its title and CSS would be printed as text), style and script blocks;
 *  - turns an SVG cover (`<svg><image xlink:href=..>`, how Calibre and many stores wrap covers) into `<img>`;
 *  - applies a CSS subset by rewriting elements into tags Html knows: italic, bold, underline, strike, larger or
 *    smaller text, superscript, subscript, alignment, `text-indent` (as em spaces), `display:none` (element removed);
 *  - puts a marker tag `<nraN/>` after each element with an id, so the reader can learn where it ended up in the text;
 *  - puts a marker `<nrmN/>` inside a paragraph start every [MARK_GAP] characters, with the offset of that paragraph
 *    in the source in [Prepared.marks]: where [prepareWindow] can start without the stretch before it.
 * Pure, so it is unit tested on the JVM.
 */
internal object HtmlClean {
    class Prepared(val html: String, val ids: List<String>, val marks: IntArray = IntArray(0))

    /** A prepared stretch of a chapter; [atEnd] if it reaches the chapter's end. */
    class Window(val prepared: Prepared, val atEnd: Boolean)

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
        val stripped = strip(html)
        val p = rewrite(stripped, rules(html, styles, resources), styles)
        val head = headRange(html)?.let { it.last + 1 - it.first } ?: 0
        // shortcut: a style, script or svg block in the body gets no marks (no fast open mid-chapter), since
        // [prepareWindow] does not strip; map the offsets through [strip] if such books turn out to be slow.
        val marks = if (stripped.length == html.length - head) IntArray(p.marks.size) { p.marks[it] + head } else IntArray(0)
        return Prepared(p.html, p.ids, marks)
    }

    /**
     * Like [prepare] for about [chars] characters from [from] (one of [Prepared.marks]) to the end of a paragraph, without
     * going through the rest of the chapter. Null if [from] is not a tag of its body.
     */
    fun prepareWindow(html: String, from: Int, chars: Int, styles: Boolean = true, resources: ((String) -> ByteArray?)? = null): Window? {
        val headEnd = headRange(html)?.let { it.last + 1 } ?: 0
        if (from < headEnd || from >= html.length || html[from] != '<') return null
        val to = html.indexOf("</p>", minOf(from + chars, html.length)).let { if (it < 0) html.length else it + 4 }
        // The real <body> tag goes first: selectors like `body#x .cls` need it.
        val b = html.indexOf("<body", headEnd, ignoreCase = true)
        val body = if (b in 0 until from) html.substring(b, tagEnd(html, b)) else ""
        val doc = body + html.substring(from, to) + if (to < html.length) "</body></html>" else ""
        return Window(rewrite(doc, rules(html.substring(0, headEnd), styles, resources), styles), to >= html.length)
    }

    /**
     * Where the last `<p>` at or before [fraction] of the body starts: a guess of where to cut a window when there is no
     * [ChapterIndex] yet. -1 if there is none, or the body has a block [prepareWindow] would not strip.
     */
    fun paragraphNear(html: String, fraction: Float): Int {
        val headEnd = headRange(html)?.let { it.last + 1 } ?: 0
        return paragraphBefore(html, headEnd + (fraction * (html.length - headEnd)).toInt())
    }

    /** Where the last `<p>` at or before the offset [at] starts; -1 as in [paragraphNear]. */
    fun paragraphBefore(html: String, at: Int): Int {
        val headEnd = headRange(html)?.let { it.last + 1 } ?: 0
        if (listOf("<style", "<script", "<svg").any { html.indexOf(it, headEnd, ignoreCase = true) >= 0 }) return -1
        var i = at
        while (true) {
            i = html.lastIndexOf("<p", i)
            if (i < headEnd) return -1
            val c = html.getOrElse(i + 2) { ' ' }
            if (c == '>' || c.isWhitespace()) return i
            i--
        }
    }

    /** Where the tag of the element with this id (or `<a name>`) starts in the body, or -1. */
    fun elementWithId(html: String, id: String): Int {
        if (id.isEmpty()) return -1
        var i = headRange(html)?.let { it.last + 1 } ?: 0
        while (true) {
            i = html.indexOf(id, i)
            if (i < 0) return -1
            val lt = html.lastIndexOf('<', i)
            if (lt >= 0) {
                val tag = html.substring(lt, tagEnd(html, lt))
                if (attr(tag, "id") == id || tag.startsWith("<a") && attr(tag, "name") == id) return lt
            }
            i += id.length
        }
    }

    private fun rules(html: String, styles: Boolean, resources: ((String) -> ByteArray?)?): Css.Index {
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
        return if (css.isEmpty()) Css.Index.EMPTY else Css.Index(Css.parse(css.toString()))
    }

    private fun headRange(html: String): IntRange? {
        val start = html.indexOf("<head", ignoreCase = true)
        val end = if (start >= 0) html.indexOf("</head>", start, ignoreCase = true) else -1
        return if (end >= 0) start until end + "</head>".length else null
    }

    private fun strip(html: String): String {
        var s = headRange(html)?.let { html.removeRange(it) } ?: html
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
            fun mark() { if (markable) { out.append("<nrm").append(marks.size).append("/>"); marks.add(lt); lastMark = tagAt } }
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
            marks.add(i)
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
            // The blank matters: Html reads the value up to the next one, and does not know "center;margin:0".
            if (at >= 0) return tag.substring(0, at + 7) + "text-align:$align; " + tag.substring(at + 7)
        }
        val insertAt = if (tag.endsWith("/>")) tag.length - 2 else tag.length - 1
        return tag.substring(0, insertAt) + " style=\"text-align:$align\"" + tag.substring(insertAt)
    }

    /** Index just past the `>` that ends the tag starting at [lt], skipping any `>` inside a quoted attribute value. */
    fun tagEnd(s: String, lt: Int): Int {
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
