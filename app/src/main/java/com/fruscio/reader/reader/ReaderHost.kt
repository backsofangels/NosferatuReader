package com.fruscio.reader.reader

import com.fruscio.reader.library.LibraryConfig
import com.fruscio.reader.library.ReaderConfig

/** What the reader settings sheet needs from the activity that hosts it. */
interface ReaderHost {
    fun provideLibraryConfig(): LibraryConfig
    fun provideReaderConfig(): ReaderConfig
    fun applyReaderPreferences()
}
