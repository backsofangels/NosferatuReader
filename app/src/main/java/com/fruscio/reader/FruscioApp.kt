/*
 * Copyright (c) 2026 fruscio
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.fruscio.reader

import android.app.Application
import com.fruscio.comicengine.TEMP_DIR
import com.fruscio.reader.data.EbookFormat
import com.fruscio.reader.data.database.AppDatabase
import com.fruscio.reader.library.*
import com.fruscio.reader.parser.BookParser
import com.fruscio.reader.parser.ComicParser
import com.fruscio.reader.parser.EpubParser
import com.fruscio.reader.repository.LibraryRepository
import com.fruscio.reader.update.UpdateJob
import java.io.File


class FruscioApp : Application() {
    val database by lazy { AppDatabase.getDatabase(this) }
    val libraryConfig by lazy { LibraryConfig(this) }
    private val coverManager by lazy { CoverManager(this) }

    override fun onCreate() {
        super.onCreate()
        // CBR pages left behind by a killed process. Here, because no comic can be open yet.
        File(cacheDir, TEMP_DIR).deleteRecursively()
        UpdateJob.schedule(this)
    }

    // Strategies configuration
    private val parser by lazy {
        BookParser(
            strategies = mapOf(
                EbookFormat.EPUB to EpubParser(),
                EbookFormat.CBZ to ComicParser(),
                EbookFormat.CBR to ComicParser()
                //TODO: EbookFormat.PDF to PdfParser(), and other formats
            )
        )
    }

    private val scanner by lazy { LibraryScanner(parser) }

    val repository by lazy {
        LibraryRepository(
            bookDao = database.bookDao(),
            scanner = scanner,
            coverManager = coverManager,
            libraryConfig = libraryConfig,
            tocDao = database.tocDao()
        )
    }
}
