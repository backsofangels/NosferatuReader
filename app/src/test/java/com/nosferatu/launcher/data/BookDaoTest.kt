package com.nosferatu.launcher.data

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import org.robolectric.RuntimeEnvironment
import com.nosferatu.launcher.data.database.AppDatabase
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BookDaoTest {
    private lateinit var db: AppDatabase
    private lateinit var dao: BookDao

    @Before
    fun setUp() {
        val context = RuntimeEnvironment.getApplication()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .setJournalMode(RoomDatabase.JournalMode.TRUNCATE)
            .build()
        dao = db.bookDao()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun insertAndGetBook() = runBlocking {
        val book = EbookEntity(title = "Test", author = "Author", filePath = "/tmp/book.epub", lastModified = 1L, format = "EPUB")
        dao.insertBook(book)
        val retrieved = dao.getBookByPath("/tmp/book.epub")
        assertNotNull(retrieved)
        assertEquals("Test", retrieved?.title)
    }

    @Test
    fun updateReadingProgress() = runBlocking {
        val book = EbookEntity(title = "Prog", author = null, filePath = "/tmp/prog.epub", lastModified = 2L, format = "EPUB")
        dao.insertBook(book)
        val retrieved = dao.getBookByPath("/tmp/prog.epub")!!
        dao.updateReadingProgress(retrieved.id, "{\"loc\":1}", 0.5)
        val updated = dao.getBookByPath("/tmp/prog.epub")
        assertEquals("{\"loc\":1}", updated?.lastLocationJson)
        assertEquals(0.5, updated?.progression ?: 0.0, 0.0)
    }
}
