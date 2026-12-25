package com.fruscio.comicengine

import com.github.junrar.Archive
import com.github.junrar.ArchiveOptions
import com.github.junrar.rarfile.FileHeader
import java.io.Closeable
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import java.util.zip.ZipFile

/** The container of a comic: entry names and their bytes. */
internal interface ComicArchive : Closeable {
    val names: List<String>
    fun open(name: String): InputStream

    companion object {
        /** By content, not extension: plenty of `.cbr` files are zips and the other way round. */
        fun of(path: String): ComicArchive {
            val head = ByteArray(4)
            FileInputStream(path).use { it.read(head) }
            return if (String(head, Charsets.ISO_8859_1) == "Rar!") RarArchive(File(path)) else ZipArchive(ZipFile(path))
        }
    }
}

private class ZipArchive(private val zip: ZipFile) : ComicArchive {
    private val entries = zip.entries().asSequence().filter { !it.isDirectory }.associateBy { it.name }
    override val names = entries.keys.toList()
    override fun open(name: String): InputStream = zip.getInputStream(entries.getValue(name))
    override fun close() = zip.close()
}

/**
 * RAR 4 and 5. An entry is extracted to a file the first time it is asked for. A solid archive can only be read in
 * order, so the entries before the wanted one are extracted (and kept) too.
 */
private class RarArchive(file: File) : ComicArchive {
    // A dictionary bigger than this does not fit the heap of a small tablet; WinRAR's default is 32 MB.
    private val rar = rarCall { Archive(file, ArchiveOptions.builder().maxDictionarySize(64L shl 20).build()) }
    private val headers: List<FileHeader>
    private val index: Map<String, Int>
    private val solid: Boolean
    private val dir = File(System.getProperty("java.io.tmpdir"), "$TEMP_DIR/${UUID.randomUUID()}")
    private var extractedInOrder = 0
    @Volatile private var closed = false

    init {
        try {
            if (rarCall { rar.isPasswordProtected }) throw IOException("password protected: ${file.path}")
            headers = rar.fileHeaders.filter { !it.isDirectory }
            index = headers.indices.associateBy { headers[it].fileName.replace('\\', '/') }
            solid = headers.any { it.isSolid }
        } catch (t: Throwable) {
            rar.close()
            throw t
        }
    }

    override val names get() = index.keys.toList()

    @Synchronized
    override fun open(name: String): InputStream {
        val wanted = index.getValue(name)
        val out = File(dir, wanted.toString())
        if (!out.exists()) {
            if (solid) {
                if (wanted < extractedInOrder) extractedInOrder = 0 // its file is gone: start over
                while (extractedInOrder <= wanted) {
                    extract(extractedInOrder)
                    extractedInOrder++
                }
            } else {
                extract(wanted)
            }
        }
        return FileInputStream(out)
    }

    private fun extract(i: Int) {
        if (closed) throw IOException("closed")
        dir.mkdirs()
        val part = File(dir, "$i.part")
        part.outputStream().use { o: OutputStream -> rarCall { rar.extractFile(headers[i], o) } }
        if (!part.renameTo(File(dir, i.toString()))) throw IOException("cannot write ${part.path}")
    }

    override fun close() {
        closed = true // stops a long solid extraction, so the lock below is not held for long
        synchronized(this) {
            rar.close()
            dir.deleteRecursively()
        }
    }

    // The scanner only catches Exception: an Error here (huge dictionary, missing API) must fail this book, not the scan.
    private fun <T> rarCall(block: () -> T): T = try {
        block()
    } catch (e: Error) {
        throw IOException("cannot read this archive: $e", e)
    }
}

/** Folder under java.io.tmpdir (the app cache) for extracted pages; the app clears it at start, after a kill. */
const val TEMP_DIR = "comic_pages"
