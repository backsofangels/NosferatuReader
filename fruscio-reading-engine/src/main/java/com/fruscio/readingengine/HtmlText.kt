package com.fruscio.readingengine

import android.content.res.Resources
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.os.Build
import android.text.GetChars
import android.text.Html
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.AlignmentSpan
import android.text.style.BulletSpan
import android.text.style.ImageSpan
import android.text.style.ParagraphStyle
import android.text.style.QuoteSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StrikethroughSpan
import android.text.style.StyleSpan
import android.text.style.SubscriptSpan
import android.text.style.SuperscriptSpan
import android.text.style.TypefaceSpan
import android.text.style.URLSpan
import android.text.style.UnderlineSpan
import java.util.IdentityHashMap
import java.util.concurrent.ConcurrentHashMap

/**
 * Turns a chapter cleaned by [HtmlClean] into text, with the result of `Html.fromHtml(html, FROM_HTML_MODE_COMPACT)`.
 * That one goes through all the spans set so far at every tag, so its time grows with the square of the markup; here the
 * spans are collected in lists and handed over once. Only well nested markup is read: at anything else [read] gives up
 * and the chapter goes through `Html.fromHtml`, so there is one definition of how broken markup looks.
 */
internal object HtmlText {
    /** [marker] gets every empty tag Html does not know (see the markers of [HtmlClean]) and the text offset it sits at. */
    fun parse(html: String, image: (String) -> Drawable, marker: (String, Int) -> Unit): Spanned =
        read(html, image, marker) ?: Html.fromHtml(html, Html.FROM_HTML_MODE_COMPACT, { src -> image(src) }) { opening, name, output, _ ->
            if (opening) marker(name, output.length)
        }

    /** Null if the markup is not plain enough; [marker] may have been called by then. */
    fun read(html: String, image: (String) -> Drawable, marker: (String, Int) -> Unit): Spanned? = Reader(html, image, marker).run()

    // What Html (TagSoup) knows about an element. INLINE ones are closed and opened again around a block inside them.
    private enum class Kind { INLINE, LINK, SPAN, BLOCK, ITEM, EMPTY, IGNORED, UNSUPPORTED, UNKNOWN }

    private val kinds = HashMap<String, Kind>().apply {
        fun put(kind: Kind, names: String) = names.split(' ').forEach { put(it, kind) }
        put(Kind.INLINE, "b strong i em cite dfn big small tt u s strike sup sub abbr acronym code kbd q samp")
        put(Kind.LINK, "a")
        put(Kind.SPAN, "span")
        put(Kind.BLOCK, "p div ul ol blockquote h1 h2 h3 h4 h5 h6 center dl pre table")
        put(Kind.ITEM, "li dt dd tbody thead tfoot tr td th")
        put(Kind.EMPTY, "br img hr")
        put(Kind.IGNORED, "html body")
        put(Kind.UNSUPPORTED, "address applet area base basefont bdo bgsound blink button canvas caption col colgroup comment del dir " +
            "fieldset font form frame frameset head iframe input ins isindex label legend link listing map marquee menu meta nobr " +
            "noframes noscript object optgroup option param rb rbc rp rt rtc ruby script select style textarea title var wbr xmp")
    }
    private val BLOCK_HOLDERS = setOf("div", "blockquote", "li", "dd", "td", "th", "center")
    private val NO_TEXT = setOf("ul", "ol", "dl", "table", "tbody", "thead", "tfoot", "tr")
    private val PARENTS = mapOf(
        "li" to setOf("ul", "ol"), "dt" to setOf("dl"), "dd" to setOf("dl"), "tbody" to setOf("table"), "thead" to setOf("table"),
        "tfoot" to setOf("table"), "tr" to setOf("table", "tbody", "thead", "tfoot"), "td" to setOf("tr"), "th" to setOf("tr"),
    )
    private val HEADING_SIZES = floatArrayOf(1.5f, 1.4f, 1.3f, 1.2f, 1.1f, 1f)
    private val textAlign = Regex("(?:\\s+|\\A)text-align\\s*:\\s*(\\S*)\\b") // the pattern Html uses
    private val entities = ConcurrentHashMap<String, String>().apply { put("amp", "&"); put("lt", "<"); put("gt", ">"); put("quot", "\""); put("nbsp", "\u00A0") }

    private class Unsupported : RuntimeException(null, null, false, false)

    private class Open(val name: String, val kind: Kind, var from: Int, val href: String? = null)

    private class Reader(private val s: String, private val image: (String) -> Drawable, private val marker: (String, Int) -> Unit) {
        private val out = StringBuilder(s.length)
        private val spans = ArrayList<Any>()
        private val starts = ArrayList<Int>()
        private val ends = ArrayList<Int>()
        private val stack = ArrayList<Open>()
        private val aligns = ArrayList<Pair<Int, Layout.Alignment>>()
        private var inBody = false

        fun run(): Spanned? = try {
            read()
            while (stack.isNotEmpty()) close()
            finish()
        } catch (_: Unsupported) { null }

        private fun read() {
            val n = s.length
            var i = if (s.startsWith("\uFEFF")) 1 else 0
            while (i < n) {
                val lt = s.indexOf('<', i).let { if (it < 0) n else it }
                if (lt > i) text(i, lt)
                if (lt == n) return
                val c = s.getOrElse(lt + 1) { ' ' }
                if (c == '!' || c == '?') {
                    if (s.startsWith("<!--", lt)) i = s.indexOf("-->", lt + 4).also { if (it < 0) throw Unsupported() } + 3
                    else {
                        i = s.indexOf('>', lt) + 1
                        if (i == 0 || s.indexOf('[', lt) in lt until i) throw Unsupported() // CDATA, inline DTD
                    }
                    continue
                }
                i = HtmlClean.tagEnd(s, lt)
                if (s[i - 1] != '>') throw Unsupported()
                if (c == '/') end(lt + 2, i) else if (c.isLetter()) start(lt, i) else throw Unsupported()
            }
        }

        private fun name(from: Int, tagEnd: Int): String {
            var e = from
            while (e < tagEnd && !s[e].isWhitespace() && s[e] != '/' && s[e] != '>') e++
            return s.substring(from, e).lowercase()
        }

        private fun start(lt: Int, tagEnd: Int) {
            val name = name(lt + 1, tagEnd)
            val kind = kinds[name] ?: Kind.UNKNOWN
            if (name != "html") inBody = true
            if (kind == Kind.IGNORED) return
            val tag = s.substring(lt, tagEnd)
            val top = stack.lastOrNull()
            when (kind) {
                Kind.UNSUPPORTED -> throw Unsupported()
                Kind.UNKNOWN -> marker(name, out.length)
                Kind.INLINE, Kind.SPAN, Kind.LINK -> {
                    if (top?.name in NO_TEXT || kind == Kind.LINK && stack.any { it.kind == Kind.LINK }) throw Unsupported()
                    if (kind == Kind.SPAN) checkStyle(tag)
                }
                Kind.EMPTY -> when (name) {
                    "hr" -> checkHolder(name)
                    else -> {
                        if (top?.name in NO_TEXT) throw Unsupported()
                        if (name == "br") out.append('\n') else {
                            val src = HtmlClean.attr(tag, "src")?.let { decode(it) } ?: throw Unsupported()
                            out.append('\uFFFC')
                            span(ImageSpan(image(src), src), out.length - 1)
                        }
                    }
                }
                Kind.ITEM -> if (top == null || top.kind != Kind.UNKNOWN && top.name !in PARENTS.getValue(name)) throw Unsupported()
                else -> checkHolder(name)
            }
            if (kind == Kind.EMPTY) return
            if (kind == Kind.BLOCK || kind == Kind.ITEM) split(stack.size) { startBlock(name, tag) }
            stack.add(Open(name, kind, out.length, if (kind == Kind.LINK) HtmlClean.attr(tag, "href")?.let { decode(it) } else null))
            if (tag.endsWith("/>")) close()
        }

        private fun end(from: Int, tagEnd: Int) {
            val name = name(from, tagEnd)
            if (name == "body") {
                while (stack.isNotEmpty()) close()
                inBody = false // what follows is not text of the page
            } else if (stack.lastOrNull()?.name == name) close()
            else if (stack.any { it.name == name }) throw Unsupported()
            // else the end of something that started before a window: nothing to close
        }

        /** Html colours and strikes text by its `style` attribute; too rare in books to be done twice. */
        private fun checkStyle(tag: String) {
            val style = HtmlClean.attr(tag, "style") ?: return
            if (style.contains("color") || style.contains("background") || style.contains("text-decoration")) throw Unsupported()
        }

        /** A block goes in its nearest ancestor that takes blocks; where Html would close something first, give up. */
        private fun checkHolder(name: String) {
            val holder = stack.lastOrNull { it.kind != Kind.INLINE } ?: return
            if (holder.kind != Kind.UNKNOWN && holder.name !in BLOCK_HOLDERS && !(name == "table" && holder.name == "p")) throw Unsupported()
        }

        /** Runs [edge], the start or end of the block at [depth], between the end and the new start of the spans open around it. */
        private fun split(depth: Int, edge: () -> Unit) {
            var from = depth
            while (from > 0 && stack[from - 1].kind != Kind.UNKNOWN) from--
            for (k in depth - 1 downTo from) if (stack[k].kind == Kind.INLINE) closeInline(stack[k])
            edge()
            for (k in from until depth) if (stack[k].kind == Kind.INLINE) stack[k].from = out.length
        }

        private fun startBlock(name: String, tag: String) {
            if (!breaksLine(name)) return
            newline()
            if (name == "p" || name == "li") checkStyle(tag)
            val style = if (tag.contains("text-align")) HtmlClean.attr(tag, "style")?.let { decode(it) } ?: return else return
            when (textAlign.find(style)?.groupValues?.get(1)?.lowercase()) {
                "start" -> aligns.add(out.length to Layout.Alignment.ALIGN_NORMAL)
                "center" -> aligns.add(out.length to Layout.Alignment.ALIGN_CENTER)
                "end" -> aligns.add(out.length to Layout.Alignment.ALIGN_OPPOSITE)
            }
        }

        private fun breaksLine(name: String) = name == "p" || name == "div" || name == "ul" || name == "li" || name == "blockquote" || heading(name) >= 0
        private fun heading(name: String) = if (name.length == 2 && name[0] == 'h' && name[1] in '1'..'6') name[1] - '1' else -1
        private fun newline() { if (out.isNotEmpty() && out.last() != '\n') out.append('\n') }

        private fun close() {
            val e = stack.last()
            when (e.kind) {
                Kind.INLINE -> closeInline(e)
                Kind.LINK -> e.href?.let { span(URLSpan(it), e.from) }
                Kind.BLOCK, Kind.ITEM -> split(stack.size - 1) {
                    val h = heading(e.name)
                    if (h >= 0) { span(RelativeSizeSpan(HEADING_SIZES[h]), e.from); span(bold(), e.from) }
                    if (breaksLine(e.name)) {
                        newline()
                        // Html gives a finished block the last alignment still open, be it its own or that of a block around it.
                        if (aligns.isNotEmpty()) aligns.removeAt(aligns.lastIndex).let { (from, a) -> span(AlignmentSpan.Standard(a), from) }
                    }
                    if (e.name == "li") span(BulletSpan(), e.from) else if (e.name == "blockquote") span(QuoteSpan(), e.from)
                }
                else -> {}
            }
            stack.removeAt(stack.lastIndex)
        }

        private fun closeInline(e: Open) {
            if (e.from == out.length) return
            span(
                when (e.name) {
                    "b", "strong" -> bold()
                    "i", "em", "cite", "dfn" -> StyleSpan(Typeface.ITALIC)
                    "big" -> RelativeSizeSpan(1.25f)
                    "small" -> RelativeSizeSpan(0.8f)
                    "tt" -> TypefaceSpan("monospace")
                    "u" -> UnderlineSpan()
                    "s", "strike" -> StrikethroughSpan()
                    "sup" -> SuperscriptSpan()
                    "sub" -> SubscriptSpan()
                    else -> return
                },
                e.from,
            )
        }

        private fun bold() =
            if (Build.VERSION.SDK_INT < 31) StyleSpan(Typeface.BOLD)
            else StyleSpan(Typeface.BOLD, Resources.getSystem().configuration.fontWeightAdjustment) // the system's "bold text"

        private fun span(what: Any, from: Int) {
            if (from == out.length) return
            spans.add(what); starts.add(from); ends.add(out.length)
        }

        private fun text(from: Int, to: Int) {
            if (!inBody || stack.lastOrNull()?.name in NO_TEXT) {
                for (k in from until to) if (!s[k].isWhitespace()) throw Unsupported()
                return
            }
            var k = from
            while (k < to) {
                val c = s[k++]
                when {
                    c == ' ' || c == '\n' || c == '\r' -> space()
                    c == '&' -> {
                        var e = k
                        while (e < to && (s[e].isLetterOrDigit() || e == k && s[e] == '#')) e++
                        val value = entity(s.substring(k, e))
                        if (value == null) out.append('&') else {
                            if (value == " ") space() else out.append(value)
                            k = if (e < s.length && s[e] == ';') e + 1 else e
                        }
                    }
                    c < ' ' && c != '\t' -> {}
                    c in '\u0080'..'\u009F' -> throw Unsupported()
                    else -> out.append(c)
                }
            }
        }

        private fun space() { if (out.isNotEmpty() && out.last() != ' ' && out.last() != '\n') out.append(' ') }

        /** The character `&ref;` stands for, or null if there is none. */
        private fun entity(ref: String): String? {
            if (ref.isEmpty()) return null
            if (ref[0] == '#') {
                val code = (if (ref.startsWith("#x", ignoreCase = true)) ref.drop(2).toIntOrNull(16) else ref.drop(1).toIntOrNull()) ?: throw Unsupported()
                if (code < 0x20 || code in 0x80..0x9F || code in 0xD800..0xDFFF || code > 0x10FFFF) throw Unsupported()
                return String(Character.toChars(code))
            }
            val known = entities.getOrPut(ref) { Html.fromHtml("&$ref;", Html.FROM_HTML_MODE_COMPACT).toString() }
            return known.takeIf { it != "&$ref;" }
        }

        private fun decode(value: String): String = entityRef.replace(value) { entity(it.groupValues[1]) ?: it.value }

        private fun finish(): Spanned {
            val flags = IntArray(spans.size) { Spanned.SPAN_EXCLUSIVE_EXCLUSIVE }
            for (k in spans.indices) if (spans[k] is ParagraphStyle) {
                // As Html does: a blank last line is not part of the paragraph.
                if (ends[k] >= 2 && out[ends[k] - 1] == '\n' && out[ends[k] - 2] == '\n') ends[k]--
                flags[k] = Spanned.SPAN_PARAGRAPH
            }
            return SpannableStringBuilder(Collected(out, spans, starts, ends, flags))
        }
    }

    private val entityRef = Regex("&(#?[A-Za-z0-9]+);")

    /** Text and spans as collected; a SpannableStringBuilder copies them in one go instead of sorting after each. */
    private class Collected(
        private val text: StringBuilder, spans: List<Any>, private val starts: List<Int>, private val ends: List<Int>, private val flags: IntArray,
    ) : Spanned, GetChars, CharSequence by text {
        private val index = IdentityHashMap<Any, Int>()
        private val kept = spans.filterIndexed { k, what -> (ends[k] > starts[k]).also { if (it) index[what] = k } }

        override fun getChars(start: Int, end: Int, dest: CharArray, destoff: Int) { text.getChars(start, end, dest, destoff) }

        @Suppress("UNCHECKED_CAST")
        override fun <T : Any> getSpans(start: Int, end: Int, type: Class<T>): Array<T> {
            val found = kept.filter { type.isInstance(it) }
            return (found as java.util.List<T>).toArray(java.lang.reflect.Array.newInstance(type, found.size) as Array<T>)
        }
        override fun getSpanStart(tag: Any) = index[tag]?.let { starts[it] } ?: -1
        override fun getSpanEnd(tag: Any) = index[tag]?.let { ends[it] } ?: -1
        override fun getSpanFlags(tag: Any) = index[tag]?.let { flags[it] } ?: 0
        override fun nextSpanTransition(start: Int, limit: Int, type: Class<*>) = limit // not asked by the copy
    }
}
