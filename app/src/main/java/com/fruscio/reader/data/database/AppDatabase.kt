package com.fruscio.reader.data.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.fruscio.reader.data.BookDao
import com.fruscio.reader.data.EbookEntity
import com.fruscio.reader.data.TocDao
import com.fruscio.reader.data.TocEntryEntity

// 7 is the 1.0 baseline. Never wipe: every version bump needs a migration (MigrationTest fails without one).
@Database(entities = [EbookEntity::class, TocEntryEntity::class], version = 7, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun bookDao(): BookDao
    abstract fun tocDao(): TocDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "fruscio_library.db"
                )
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}