package com.nosferatu.launcher.reader

import org.json.JSONObject
import org.readium.r2.shared.publication.Manifest
import org.readium.r2.shared.publication.encryption.encryption
import java.io.File

/**
 * Cache of the parsed Readium manifest. Reopening an EPUB skips the OPF/nav parse (~2 s on a Tegra 3).
 * Entries are keyed by path and invalidated when size or mtime change.
 * Bump [FORMAT] when upgrading Readium, so old manifests are not reused.
 */
class ManifestCache(private val dir: File) {

    private fun entry(book: File) = File(dir, "${book.absolutePath.hashCode()}.json")

    fun load(book: File): Manifest? = try {
        val json = JSONObject(entry(book).readText())
        if (json.getString("format") == FORMAT &&
            json.getLong("size") == book.length() &&
            json.getLong("mtime") == book.lastModified()
        ) {
            Manifest.fromJSON(json.getJSONObject("manifest"))
        } else {
            null
        }
    } catch (_: Exception) {
        null // missing or corrupt entry: fall back to a full parse
    }

    fun save(book: File, manifest: Manifest) {
        // Obfuscated fonts need Readium's internal deobfuscator, which only the full parse installs.
        if ((manifest.readingOrder + manifest.resources).any { it.properties.encryption != null }) return
        try {
            dir.mkdirs()
            val json = JSONObject()
                .put("format", FORMAT)
                .put("size", book.length())
                .put("mtime", book.lastModified())
                .put("manifest", manifest.toJSON())
            entry(book).writeText(json.toString())
        } catch (_: Exception) {
            // cache is best effort
        }
    }

    private companion object {
        const val FORMAT = "readium-3.1.2"
    }
}
