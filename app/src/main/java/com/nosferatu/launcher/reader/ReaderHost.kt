package com.nosferatu.launcher.reader

import com.nosferatu.launcher.library.LibraryConfig
import com.nosferatu.launcher.library.ReaderConfig

/** What the reader settings sheet needs from the activity that hosts it. */
interface ReaderHost {
    fun provideLibraryConfig(): LibraryConfig
    fun provideReaderConfig(): ReaderConfig
    fun applyReaderPreferences()
}
