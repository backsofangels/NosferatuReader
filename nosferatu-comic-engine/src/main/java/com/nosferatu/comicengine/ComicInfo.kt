package com.nosferatu.comicengine

/** The fields of a `ComicInfo.xml` (ComicRack/Anansi schema) that the library shows. */
data class ComicInfo(val title: String?, val series: String?, val number: String?, val writer: String?) {
    companion object {
        val EMPTY = ComicInfo(null, null, null, null)

        // The file is flat text elements, so a regex is enough and keeps this testable on the JVM.
        fun parse(xml: String): ComicInfo {
            fun tag(name: String) = Regex("<$name>(.*?)</$name>", RegexOption.DOT_MATCHES_ALL).find(xml)?.groupValues?.get(1)
                ?.replace("&lt;", "<")?.replace("&gt;", ">")?.replace("&quot;", "\"")?.replace("&apos;", "'")?.replace("&amp;", "&")
                ?.trim()?.ifEmpty { null }
            return ComicInfo(tag("Title"), tag("Series"), tag("Number"), tag("Writer"))
        }
    }
}
