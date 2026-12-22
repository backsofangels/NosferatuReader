package com.fruscio.reader.repository

import org.junit.Test
import org.junit.Assert.*
import org.mockito.kotlin.*
import kotlinx.coroutines.runBlocking
import java.io.File
import java.nio.file.Files
import com.fruscio.reader.data.BookDao
import com.fruscio.reader.data.EbookEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import com.fruscio.reader.library.CoverManager
import com.fruscio.reader.library.LibraryConfig
import com.fruscio.reader.library.LibraryScanner
import com.fruscio.reader.parser.BookParser
import com.fruscio.reader.parser.ParserStrategy
import com.fruscio.reader.parser.RawMetadata
import com.fruscio.reader.data.EbookFormat

class LibraryRepositoryTest {
    @Test
    fun syncLibrary_rootNotExists_doesNothing() {
        runBlocking {
        val bookDao: BookDao = mock()
        val coverManager: CoverManager = mock()
        val libraryConfig: LibraryConfig = mock()
        val parser = BookParser(mapOf(EbookFormat.EPUB to object : ParserStrategy {
            override suspend fun parse(file: File) = RawMetadata("t","a", null)
        }))
        val scanner = LibraryScanner(parser)
        val repo = LibraryRepository(bookDao, scanner, coverManager, libraryConfig)

        val nonExistent = File("no_such_dir_${System.currentTimeMillis()}")
        whenever(libraryConfig.getRootDirectory()).thenReturn(nonExistent)

        repo.syncLibrary()

        verify(bookDao, never()).insertBook(any())
        }
    }

    @Test
    fun syncLibrary_insertsNewBook() {
        runBlocking {
            val bookDao: BookDao = mock()
            val coverManager: CoverManager = mock()
            val libraryConfig: LibraryConfig = mock()
            val tmp = Files.createTempDirectory("repoTest").toFile()
            val f = File(tmp, "book.epub").apply { writeText("x") }

            val parser = BookParser(mapOf(EbookFormat.EPUB to object : ParserStrategy { override suspend fun parse(file: File) = RawMetadata("t","a", null) }))
            val scanner = LibraryScanner(parser)
            val repo = LibraryRepository(bookDao, scanner, coverManager, libraryConfig)

            whenever(libraryConfig.getRootDirectory()).thenReturn(tmp)
            whenever(bookDao.getBookByPath(f.absolutePath)).thenReturn(null)
            whenever(bookDao.getAllBooksFlow()).thenReturn(kotlinx.coroutines.flow.flowOf(emptyList()))
            whenever(coverManager.saveCover(any(), any())).thenReturn("/tmp/cover.jpg")

            repo.syncLibrary()

            verify(bookDao).insertBook(any())
            tmp.deleteRecursively()
        }
    }

    @Test
    fun allBooks_readsOldAuthorPlaceholderAsUnknown() {
        runBlocking {
            val bookDao: BookDao = mock()
            val row = EbookEntity(title = "t", author = "Autore Sconosciuto", filePath = "/b.cbz", lastModified = 1L, format = "CBZ")
            whenever(bookDao.getAllBooksFlow()).thenReturn(flowOf(listOf(row)))
            val repo = LibraryRepository(bookDao, mock(), mock(), mock())

            assertNull(repo.allBooks.first().single().author)
        }
    }
}
