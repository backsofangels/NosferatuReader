package com.nosferatu.launcher.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface BookDao {
    @Query("SELECT * FROM books ORDER BY lastModified DESC")
    fun getAllBooksFlow(): Flow<List<EbookEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBook(book: EbookEntity): Long

    @Query("UPDATE books SET lastLocationJson = :location, progression = :progression, lastReadAt = CAST(strftime('%s', 'now') AS INTEGER) * 1000 WHERE id = :id")
    suspend fun updateReadingProgress(id: Long, location: String, progression: Double)

    @Query("UPDATE books SET lastLocationJson = NULL, progression = 0.0, lastReadAt = 0 WHERE id = :id")
    suspend fun resetProgress(id: Long)

    @Query("UPDATE books SET lastLocationJson = :location, progression = :progression, lastReadAt = :lastReadAt WHERE id = :id")
    suspend fun restoreProgress(id: Long, location: String?, progression: Double, lastReadAt: Long)

    @Query("UPDATE books SET progression = 1.0, lastReadAt = CAST(strftime('%s', 'now') AS INTEGER) * 1000 WHERE id = :id")
    suspend fun markFinished(id: Long)

    @Query("UPDATE books SET author = :author WHERE id = :id")
    suspend fun setAuthor(id: Long, author: String)

    @Delete
    suspend fun deleteBook(book: EbookEntity)

    @Query("SELECT * FROM books WHERE filePath = :absolutePath")
    suspend fun getBookByPath(absolutePath: String): EbookEntity?

    @Update
    fun updateBook(book: EbookEntity)

    @Query("DELETE FROM books")
    suspend fun deleteBooks()

}
