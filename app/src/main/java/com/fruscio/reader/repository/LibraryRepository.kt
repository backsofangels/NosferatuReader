package com.fruscio.reader.repository

import android.util.Log
import com.fruscio.reader.data.BookDao
import com.fruscio.reader.data.EbookEntity
import com.fruscio.reader.data.TocDao
import com.fruscio.reader.data.TocEntryEntity
import com.fruscio.reader.library.CoverManager
import com.fruscio.reader.library.LibraryConfig
import com.fruscio.reader.library.LibraryScanner
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class LibraryRepository(
    private val bookDao: BookDao,
    private val scanner: LibraryScanner,
    private val coverManager: CoverManager,
    private val libraryConfig: LibraryConfig,
    private val tocDao: TocDao? = null
) {
    // Older scans stored an Italian placeholder as author: read it as unknown, the UI names it in its language.
    val allBooks = bookDao.getAllBooksFlow().map { books ->
        books.map { if (it.author == "Autore Sconosciuto") it.copy(author = null) else it }
    }
    private val _tag = "LibraryRepository"

    suspend fun syncLibrary() = withContext(Dispatchers.IO) {
        val rootDirectory = libraryConfig.getRootDirectory()

        if (!rootDirectory.exists() || !rootDirectory.isDirectory) {
            Log.e(_tag, "Root directory does not exist or is not a directory")
            return@withContext
        }

        val filesOnDisk = scanner.scanDirectory(rootDirectory)

        Log.d(_tag, "Root: ${rootDirectory.absolutePath} - Esiste: ${rootDirectory.exists()} - Leggibile: ${rootDirectory.canRead()}")

        val knownBooks = removeDuplicateBooks().associateBy { it.filePath }

        // Add books/update books
        filesOnDisk.forEach { file ->
            Log.d(_tag, "Processing file: ${file.absolutePath}")

            val knownBook = knownBooks[file.absolutePath]

            // If book already imported and TOC was previously imported and file unchanged, skip work
            if (knownBook != null && knownBook.tocImported && knownBook.lastModified == file.lastModified()) {
                Log.d(_tag, "Skipping file (TOC already imported and unchanged): ${file.absolutePath} (bookId=${knownBook.id})")
                return@forEach
            }

            val metadata = scanner.extractMetadata(file)
            if (metadata == null) {
                Log.w(_tag, "Failed to extract metadata for file: ${file.absolutePath}, skipping")
                return@forEach
            }

            // Read again: the position may have moved since the scan started, and the row is about to be replaced.
            val existingBook = try {
                bookDao.getBookByPath(file.absolutePath)
            } catch (e: Exception) {
                Log.w(_tag, "Failed to read existing book for path ${file.absolutePath}: ${e.message}")
                knownBook
            }

            val coverPath = coverManager.saveCover(metadata.title, metadata.coverImage)

            // Keep the existing row's id and reading position: REPLACE on the same id updates in place
            val entity = metadata.toEntity(
                lastModified = file.lastModified(),
                coverPath = coverPath
            ).copy(
                id = existingBook?.id ?: 0,
                lastLocationJson = existingBook?.lastLocationJson,
                progression = existingBook?.progression ?: 0.0,
                lastReadAt = existingBook?.lastReadAt ?: 0L
            )

            // Insert or replace the book entry
            val stored = try {
                val id = bookDao.insertBook(entity)
                Log.d(_tag, "Inserted/updated book: ${entity.title} path=${entity.filePath}")
                // Old cover is replaced only after the row points at the new one
                coverManager.deleteCover(existingBook?.coverPath?.takeIf { it != coverPath })
                entity.copy(id = id)
            } catch (e: Exception) {
                Log.w(_tag, "Insert/update failed for ${file.absolutePath}: ${e.message}")
                null
            }

            // If a TocDao is available, parse TOC and persist entries for this book (unless flagged)
            if (tocDao != null) {
                try {
                    if (stored == null) {
                        Log.w(_tag, "Unable to determine book id after insert for ${file.absolutePath}, skipping TOC persistence")
                    } else if (stored.tocImported && stored.lastModified == file.lastModified()) {
                        Log.d(_tag, "TOC already imported for bookId=${stored.id}, skipping TOC parsing")
                    } else {
                        Log.d(_tag, "Parsing TOC for file: ${file.absolutePath}")
                        val tocItems = metadata.toc
                        Log.d(_tag, "TocParser returned ${tocItems.size} items for file: ${file.absolutePath}")

                        val entries = tocItems.map { item ->
                            TocEntryEntity(
                                bookId = stored.id,
                                title = item.title,
                                href = item.href,
                                locatorJson = item.locatorJson,
                                position = item.position
                            )
                        }

                        Log.d(_tag, "Persisting ${entries.size} TOC entries for bookId=${stored.id}")
                        tocDao.replaceForBook(stored.id, entries)
                        Log.d(_tag, "Persisted ${entries.size} TOC entries for bookId=${stored.id}")

                        // Mark the book as having had its TOC imported to avoid reprocessing
                        try {
                            val updated = stored.copy(tocImported = true)
                            bookDao.updateBook(updated)
                            Log.d(_tag, "Marked book id=${stored.id} tocImported=true")
                        } catch (e: Exception) {
                            Log.w(_tag, "Unable to update tocImported flag for bookId=${stored.id}: ${e.message}")
                        }
                    }
                } catch (e: Exception) {
                    Log.e(_tag, "Error parsing/persisting TOC for file: ${file.absolutePath}", e)
                }
            }
        }

        val pathsOnDisk = filesOnDisk.map { it.absolutePath }.toSet()
        bookDao.getAllBooksFlow().first().filter { it.filePath !in pathsOnDisk }.forEach { row ->
            tocDao?.deleteForBook(row.id)
            coverManager.deleteCover(row.coverPath)
            bookDao.deleteBook(row)
        }
    }

    /** Deletes the book's file, then its row, TOC and cover. False, and nothing changes, if the file cannot be deleted. */
    suspend fun deleteBookFile(book: EbookEntity): Boolean = withContext(Dispatchers.IO) {
        val file = File(book.filePath)
        if (!file.delete() && file.exists()) {
            Log.w(_tag, "Cannot delete ${book.filePath}")
            return@withContext false
        }
        tocDao?.deleteForBook(book.id)
        coverManager.deleteCover(book.coverPath)
        bookDao.deleteBook(book)
        true
    }

    /** Deletes every book row with its TOC and cover; the files on disk stay. */
    suspend fun wipeLibrary() {
        bookDao.getAllBooksFlow().first().forEach { row ->
            tocDao?.deleteForBook(row.id)
            coverManager.deleteCover(row.coverPath)
            bookDao.deleteBook(row)
        }
    }

    // Older syncs inserted a new row per re-import. Keep one row per path: prefer a row with reading position, then highest progression, then newest id.
    // Returns the rows left.
    private suspend fun removeDuplicateBooks(): List<EbookEntity> {
        val all = bookDao.getAllBooksFlow().first()
        val duplicates = all.groupBy { it.filePath }.filterValues { it.size > 1 }
        val removed = HashSet<Long>()
        duplicates.forEach { (path, rows) ->
            val keep = rows.maxWith(compareBy<EbookEntity>({ it.lastLocationJson != null }, { it.progression }, { it.id }))
            Log.w(_tag, "Merging ${rows.size} rows for $path into id=${keep.id}")
            rows.filter { it.id != keep.id }.forEach { row ->
                tocDao?.deleteForBook(row.id)
                coverManager.deleteCover(row.coverPath?.takeIf { it != keep.coverPath })
                bookDao.deleteBook(row)
                removed.add(row.id)
            }
        }
        return all.filter { it.id !in removed }
    }

    suspend fun updateBookPosition(bookId: Long, location: String, progression: Double) {
        bookDao.updateReadingProgress(bookId, location, progression)
    }

    suspend fun resetProgress(bookId: Long) = bookDao.resetProgress(bookId)

    suspend fun markFinished(bookId: Long) = bookDao.markFinished(bookId)

    suspend fun setAuthor(bookId: Long, author: String) = bookDao.setAuthor(bookId, author)

    suspend fun restoreProgress(book: EbookEntity) = bookDao.restoreProgress(book.id, book.lastLocationJson, book.progression, book.lastReadAt)

    suspend fun deleteBooks() {
        Log.d(_tag, "Deleting all books")
        bookDao.deleteBooks()
    }

    suspend fun getTocEntriesForBook(bookId: Long): List<TocEntryEntity> = withContext(Dispatchers.IO) {
        try {
            val entries = tocDao?.getForBook(bookId) ?: emptyList()
            Log.d(_tag, "Loaded ${entries.size} TOC entries from DB for bookId=$bookId")
            entries
        } catch (e: Exception) {
            Log.w(_tag, "Error loading TOC entries for bookId=$bookId: ${e.message}")
            emptyList()
        }
    }
}