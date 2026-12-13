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

    @Query("UPDATE books SET lastLocationJson = :location, progression = :progression WHERE id = :id")
    suspend fun updateReadingProgress(id: Long, location: String, progression: Double)

    @Delete
    suspend fun deleteBook(book: EbookEntity)

    @Query("SELECT * FROM books WHERE filePath = :absolutePath")
    suspend fun getBookByPath(absolutePath: String): EbookEntity?

    @Update
    fun updateBook(book: EbookEntity)

    @Query("DELETE FROM books")
    suspend fun deleteBooks()

}
