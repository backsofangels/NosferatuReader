package com.fruscio.reader.repository

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import com.fruscio.reader.data.EbookEntity
import com.fruscio.reader.data.EbookFormat
import com.fruscio.reader.data.TocEntryEntity
import com.fruscio.reader.data.database.AppDatabase
import com.fruscio.reader.library.CoverManager
import com.fruscio.reader.library.LibraryConfig
import com.fruscio.reader.library.LibraryScanner
import com.fruscio.reader.parser.BookParser
import com.fruscio.reader.parser.ParserStrategy
import com.fruscio.reader.parser.RawMetadata
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
class LibraryRepositorySyncTest {
    private lateinit var db: AppDatabase
    private lateinit var tmp: File
    private lateinit var book: File

    @Before
    fun setUp() {
        val context: Context = RuntimeEnvironment.getApplication()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .setJournalMode(RoomDatabase.JournalMode.TRUNCATE)
            .build()
        tmp = Files.createTempDirectory("syncTest").toFile()
        book = File(tmp, "book.epub").apply { writeText("x") }
    }

    @After
    fun tearDown() {
        db.close()
        tmp.deleteRecursively()
    }

    private fun repo(): LibraryRepository {
        val parser = BookParser(mapOf(EbookFormat.EPUB to object : ParserStrategy {
            override suspend fun parse(file: File) = RawMetadata("t", "a", null)
        }))
        val libraryConfig: LibraryConfig = mock()
        whenever(libraryConfig.getRootDirectory()).thenReturn(tmp)
        val coverManager: CoverManager = mock()
        return LibraryRepository(db.bookDao(), LibraryScanner(parser), coverManager, libraryConfig)
    }

    private suspend fun rows(): List<EbookEntity> = db.bookDao().getAllBooksFlow().first()

    @Test
    fun resync_changedFile_keepsOneRowAndProgress() = runBlocking {
        val repo = repo()
        repo.syncLibrary()
        val id = rows().single().id
        db.bookDao().updateReadingProgress(id, "{\"page\":3}", 0.5)

        book.setLastModified(book.lastModified() + 10_000)
        repo.syncLibrary()

        val after = rows()
        assertEquals(1, after.size)
        assertEquals("{\"page\":3}", after.single().lastLocationJson)
        assertEquals(0.5, after.single().progression, 0.0)
    }

    @Test
    fun resync_changedFile_deletesPreviousCover() = runBlocking {
        val coverManager: CoverManager = mock()
        whenever(coverManager.saveCover(any(), anyOrNull())).thenReturn("new.jpg")
        val parser = BookParser(mapOf(EbookFormat.EPUB to object : ParserStrategy {
            override suspend fun parse(file: File) = RawMetadata("t", "a", null)
        }))
        val libraryConfig: LibraryConfig = mock()
        whenever(libraryConfig.getRootDirectory()).thenReturn(tmp)
        val repo = LibraryRepository(db.bookDao(), LibraryScanner(parser), coverManager, libraryConfig)
        db.bookDao().insertBook(EbookEntity(title = "t", author = "a", filePath = book.absolutePath,
            lastModified = book.lastModified() - 1, format = "EPUB", coverPath = "old.jpg"))

        repo.syncLibrary()

        verify(coverManager).deleteCover("old.jpg")
    }

    @Test
    fun sync_removedFile_deletesRowTocAndCover() = runBlocking {
        val dao = db.bookDao()
        val goneDao = File(tmp, "gone.epub").absolutePath
        dao.insertBook(EbookEntity(title = "gone", author = null, filePath = goneDao,
            lastModified = 0, format = "EPUB", coverPath = "gone.jpg"))
        val goneId = rows().single().id
        db.tocDao().replaceForBook(goneId, listOf(TocEntryEntity(bookId = goneId, title = "c", href = null, locatorJson = null)))
        val coverManager: CoverManager = mock()
        val parser = BookParser(mapOf(EbookFormat.EPUB to object : ParserStrategy {
            override suspend fun parse(file: File) = RawMetadata("t", "a", null)
        }))
        val libraryConfig: LibraryConfig = mock()
        whenever(libraryConfig.getRootDirectory()).thenReturn(tmp)
        val repo = LibraryRepository(dao, LibraryScanner(parser), coverManager, libraryConfig, db.tocDao())

        repo.syncLibrary()

        assertTrue(rows().none { it.filePath == goneDao })
        assertTrue(db.tocDao().getForBook(goneId).isEmpty())
        verify(coverManager).deleteCover("gone.jpg")
    }

    @Test
    fun sync_existingDuplicates_mergedKeepingProgressRow() = runBlocking {
        val base = EbookEntity(title = "t", author = "a", filePath = book.absolutePath,
            lastModified = book.lastModified(), format = "EPUB")
        db.bookDao().insertBook(base)
        db.bookDao().insertBook(base.copy(lastLocationJson = "{\"page\":1}", progression = 0.3))

        repo().syncLibrary()

        val after = rows()
        assertEquals(1, after.size)
        assertEquals("{\"page\":1}", after.single().lastLocationJson)
    }

    @Test
    fun deleteBookFile_removesFileAndRow() = runBlocking {
        val repo = repo()
        repo.syncLibrary()

        assertTrue(repo.deleteBookFile(rows().single()))

        assertTrue(!book.exists())
        assertTrue(rows().isEmpty())
    }
}
