package com.nosferatu.comicengine

/** Which archive entries are pages, and in what order. */
object PageNames {
    private val IMAGE = Regex(".*\\.(jpe?g|png|webp)$", RegexOption.IGNORE_CASE)

    /** An image that is not a Mac resource fork or a hidden file. */
    fun isPage(entry: String): Boolean {
        val name = entry.substringAfterLast('/').substringAfterLast('\\')
        return !entry.startsWith("__MACOSX") && !name.startsWith(".") && IMAGE.matches(entry)
    }

    /** "2.jpg" before "10.jpg", case ignored. */
    val naturalOrder = Comparator<String> { a, b ->
        var i = 0
        var j = 0
        while (i < a.length && j < b.length) {
            if (a[i].isDigit() && b[j].isDigit()) {
                var ei = i
                while (ei < a.length && a[ei].isDigit()) ei++
                var ej = j
                while (ej < b.length && b[ej].isDigit()) ej++
                val da = a.substring(i, ei).trimStart('0')
                val db = b.substring(j, ej).trimStart('0')
                // More digits (after leading zeros) is a bigger number; same length compares as text.
                val c = if (da.length != db.length) da.length - db.length else da.compareTo(db)
                if (c != 0) return@Comparator c
                i = ei
                j = ej
            } else {
                val c = a[i].lowercaseChar().compareTo(b[j].lowercaseChar())
                if (c != 0) return@Comparator c
                i++
                j++
            }
        }
        (a.length - i) - (b.length - j)
    }
}
