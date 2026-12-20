package com.nosferatu.readingengine

import java.net.URLDecoder

/** Pure helpers for spine positions and hrefs, kept free of Android types so they can be unit tested on the JVM. */
internal object BookMath {

    /** Position in the whole book, 0..1, of [fraction] (0..1) of chapter [index], weighting chapters by [sizes]. */
    fun totalProgression(sizes: LongArray, index: Int, fraction: Float): Double {
        val total = sizes.sum()
        if (total <= 0L || sizes.isEmpty()) return 0.0
        val i = index.coerceIn(0, sizes.lastIndex)
        var before = 0L
        for (k in 0 until i) before += sizes[k]
        return ((before + sizes[i] * fraction.toDouble().coerceIn(0.0, 1.0)) / total).coerceIn(0.0, 1.0)
    }

    /** Inverse of [totalProgression]: the chapter index and the fraction of it that [progression] falls on. */
    fun locate(sizes: LongArray, progression: Double): Pair<Int, Float> {
        val total = sizes.sum()
        if (total <= 0L || sizes.isEmpty()) return 0 to 0f
        val target = progression.coerceIn(0.0, 1.0) * total
        var before = 0L
        for (i in sizes.indices) {
            if (target < before + sizes[i] || i == sizes.lastIndex) {
                return i to ((target - before) / sizes[i]).toFloat().coerceIn(0f, 1f)
            }
            before += sizes[i]
        }
        return 0 to 0f
    }

    /** Joins [href] (as written in a file inside [baseDir]) to [baseDir], resolving "." and "..". */
    fun resolve(baseDir: String, href: String): String {
        val parts = ArrayList<String>()
        for (seg in (if (baseDir.isEmpty()) href else "$baseDir/$href").split('/')) {
            when (seg) {
                "", "." -> {}
                ".." -> if (parts.isNotEmpty()) parts.removeAt(parts.lastIndex)
                else -> parts.add(seg)
            }
        }
        return parts.joinToString("/")
    }

    /**
     * Finds the spine item a link points at: the table of contents stores hrefs relative to the nav file, so
     * "../text/c1.xhtml#x" must match "OEBPS/text/c1.xhtml". [spine] holds [normalize]d hrefs, computed once by
     * the caller (decoding hundreds of them per lookup froze the UI on a Tegra 3). Tries exact, suffix, file name. -1 if none.
     */
    fun indexOfHref(spine: List<String>, href: String): Int {
        val target = normalize(href)
        if (target.isEmpty()) return -1
        spine.indexOf(target).let { if (it >= 0) return it }
        spine.indexOfFirst { it.endsWith("/$target") }.let { if (it >= 0) return it }
        val name = target.substringAfterLast('/')
        return spine.indexOfFirst { it.substringAfterLast('/') == name }
    }

    /** Drops fragment and query, decodes percent escapes, resolves "." and "..". */
    fun normalize(href: String): String {
        val noFragment = href.substringBefore('#').substringBefore('?')
        val decoded = try { URLDecoder.decode(noFragment.replace("+", "%2B"), "UTF-8") } catch (_: Exception) { noFragment }
        return resolve("", decoded)
    }
}
