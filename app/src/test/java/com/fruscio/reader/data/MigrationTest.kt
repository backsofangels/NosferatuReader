package com.fruscio.reader.data

import android.database.sqlite.SQLiteDatabase
import com.fruscio.reader.data.database.AppDatabase
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/**
 * A 1.0 database (schema 7) opened by the current app must keep its rows.
 * Fails when the version is bumped without a migration.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class MigrationTest {

    @Test
    fun version7DataSurvivesOpen() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val schema = JSONObject(File("schemas/${AppDatabase::class.java.name}/7.json").readText())
            .getJSONObject("database")

        val file = context.getDatabasePath("fruscio_library.db")
        file.parentFile!!.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(file, null).use { old ->
            val entities = schema.getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val entity = entities.getJSONObject(i)
                val table = entity.getString("tableName")
                fun run(sql: String) = old.execSQL(sql.replace("\${TABLE_NAME}", table))
                run(entity.getString("createSql"))
                val indices = entity.optJSONArray("indices") ?: continue
                for (j in 0 until indices.length()) run(indices.getJSONObject(j).getString("createSql"))
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) old.execSQL(setup.getString(i))
            old.execSQL(
                "INSERT INTO books (title, filePath, lastModified, format, lastLocationJson, progression, tocImported, lastReadAt) " +
                    "VALUES ('Dune', '/tmp/dune.epub', 1, 'EPUB', '{}', 0.5, 0, 2)"
            )
            old.version = 7
        }

        val db = AppDatabase.getDatabase(context)
        val book = db.bookDao().getBookByPath("/tmp/dune.epub")
        db.close()

        assertEquals(0.5, book!!.progression, 0.0001)
        assertEquals("{}", book.lastLocationJson)
    }
}
