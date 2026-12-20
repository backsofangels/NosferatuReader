package com.nosferatu.readingengine

/**
 * A small CSS reader: only what [HtmlClean] can turn into something [android.text.Html] understands.
 * Selectors are a tag, classes and an id in any combination (`p`, `.it`, `p.note`, `#x`), optionally under a `body`
 * (`body#chapter .indent`, how many publishers scope a whole book's styles). Anything else (other descendant or child
 * selectors, attribute and pseudo selectors, at-rules) is skipped.
 */
internal object Css {
    /** What a rule requires of the `<body>` element it sits under; null when it does not mention one. */
    class Body(val id: String?, val classes: List<String>)

    class Rule(val tag: String?, val classes: List<String>, val id: String?, val order: Int, val props: Map<String, String>, val body: Body? = null) {
        val specificity = (if (id != null) 100 else 0) + classes.size * 10 + (if (tag != null) 1 else 0) +
            (if (body != null) (if (body.id != null) 100 else 0) + body.classes.size * 10 + 1 else 0)
        /** The one key a lookup finds this rule under: id first, then first class, then tag. */
        val key = when {
            id != null -> "#$id"
            classes.isNotEmpty() -> ".${classes[0]}"
            else -> tag ?: "*"
        }
    }

    /** Rules indexed for lookup; resolving an element costs a few hash reads, not a scan of the sheet. */
    class Index(rules: List<Rule>) {
        private val byKey = HashMap<String, MutableList<Rule>>().also { m -> rules.forEach { m.getOrPut(it.key) { ArrayList() }.add(it) } }
        val isEmpty = rules.isEmpty()

        fun resolve(tag: String, classes: List<String>, id: String?, inline: Map<String, String>?, body: Body? = null): Map<String, String> {
            val hits = ArrayList<Rule>()
            fun collect(key: String) = byKey[key]?.forEach { r ->
                if ((r.tag == null || r.tag == tag) && (r.id == null || r.id == id) && classes.containsAll(r.classes) && underBody(r.body, body)) hits.add(r)
            }
            collect("*")
            collect(tag)
            classes.forEach { collect(".$it") }
            if (id != null) collect("#$id")
            if (hits.isEmpty() && inline == null) return emptyMap()
            hits.sortWith(compareBy({ it.specificity }, { it.order }))
            val props = HashMap<String, String>()
            hits.forEach { props.putAll(it.props) }
            if (inline != null) props.putAll(inline)
            return props
        }

        private fun underBody(need: Body?, have: Body?) =
            need == null || (have != null && (need.id == null || need.id == have.id) && have.classes.containsAll(need.classes))

        companion object { val EMPTY = Index(emptyList()) }
    }

    private val comments = Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL)
    private val selector = Regex("^(\\*|[a-zA-Z][a-zA-Z0-9]*)?((?:[.#][\\w-]+)*)$")
    private val bodySelector = Regex("^(body|html)((?:[.#][\\w-]+)*)$", RegexOption.IGNORE_CASE)
    private val whitespace = Regex("\\s+")
    private val part = Regex("([.#])([\\w-]+)")

    fun parse(css: String): List<Rule> {
        val text = comments.replace(css, "")
        val rules = ArrayList<Rule>()
        var i = 0
        while (i < text.length) {
            while (i < text.length && text[i].isWhitespace()) i++
            if (i >= text.length) break
            val open = text.indexOf('{', i)
            if (text[i] == '@') {
                val semi = text.indexOf(';', i)
                if (semi >= 0 && (open < 0 || semi < open)) { i = semi + 1; continue } // @import, @charset
                if (open < 0) break
                i = skipBlock(text, open) // @media, @font-face, @page: not read
                continue
            }
            if (open < 0) break
            val close = text.indexOf('}', open)
            if (close < 0) break
            val props = declarations(text.substring(open + 1, close))
            text.substring(i, open).split(',').forEach { raw ->
                val words = raw.trim().split(whitespace)
                var body: Body? = null
                var sel = raw.trim()
                if (words.size == 2) {
                    val b = bodySelector.matchEntire(words[0]) ?: return@forEach
                    val bp = part.findAll(b.groupValues[2]).toList()
                    body = Body(bp.firstOrNull { it.groupValues[1] == "#" }?.groupValues?.get(2), bp.filter { it.groupValues[1] == "." }.map { it.groupValues[2] })
                    sel = words[1]
                }
                val m = selector.matchEntire(sel) ?: return@forEach
                val tag = m.groupValues[1].lowercase().takeIf { it.isNotEmpty() && it != "*" }
                val parts = part.findAll(m.groupValues[2]).toList()
                val id = parts.firstOrNull { it.groupValues[1] == "#" }?.groupValues?.get(2)
                val classes = parts.filter { it.groupValues[1] == "." }.map { it.groupValues[2] }
                if (tag != null || id != null || classes.isNotEmpty()) rules.add(Rule(tag, classes, id, rules.size, props, body))
            }
            i = close + 1
        }
        return rules
    }

    fun declarations(s: String): Map<String, String> {
        val out = HashMap<String, String>()
        for (d in s.split(';')) {
            val c = d.indexOf(':')
            if (c <= 0) continue
            out[d.substring(0, c).trim().lowercase()] = d.substring(c + 1).replace("!important", "", ignoreCase = true).trim().lowercase()
        }
        return out
    }

    /** Index just past the block that opens at [open], counting nested braces. */
    private fun skipBlock(text: String, open: Int): Int {
        var depth = 0
        for (k in open until text.length) {
            if (text[k] == '{') depth++
            else if (text[k] == '}' && --depth == 0) return k + 1
        }
        return text.length
    }

    /** The length of a CSS value in em, treating 16px and 12pt as 1em; null for anything else (percent, auto, ...). */
    fun em(value: String): Float? {
        val v = value.trim()
        return when {
            v.endsWith("em") || v.endsWith("rem") -> v.removeSuffix("rem").removeSuffix("em").trim().toFloatOrNull()
            v.endsWith("px") -> v.removeSuffix("px").trim().toFloatOrNull()?.div(16f)
            v.endsWith("pt") -> v.removeSuffix("pt").trim().toFloatOrNull()?.div(12f)
            else -> null
        }
    }
}
