/*
 * Copyright (c) 2026 nosferatu-launcher
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as
 * published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */

package com.nosferatu.launcher

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.os.Looper
import android.webkit.WebView
import com.nosferatu.launcher.data.EbookFormat
import com.nosferatu.launcher.data.database.AppDatabase
import com.nosferatu.launcher.library.*
import com.nosferatu.launcher.parser.BookParser
import com.nosferatu.launcher.parser.EpubParser
import com.nosferatu.launcher.repository.LibraryRepository
import org.readium.r2.navigator.BuildConfig


class NosferatuApp : Application() {
    private val database by lazy { AppDatabase.getDatabase(this) }
    val libraryConfig by lazy { LibraryConfig(this) }
    private val coverManager by lazy { CoverManager(this) }

    // Strategies configuration
    private val parser by lazy {
        BookParser(
            strategies = mapOf(
                EbookFormat.EPUB to EpubParser()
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

    override fun onCreate() {
        super.onCreate()
        // Touching WebView loads Chromium (~300 ms on the Nexus 7): do it once the first activity has drawn, not on the launch path.
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityResumed(activity: Activity) {
                unregisterActivityLifecycleCallbacks(this)
                activity.window.decorView.post {
                    Looper.myQueue().addIdleHandler {
                        WebView.setWebContentsDebuggingEnabled(true)
                        false
                    }
                }
            }
            override fun onActivityCreated(a: Activity, b: Bundle?) {}
            override fun onActivityStarted(a: Activity) {}
            override fun onActivityPaused(a: Activity) {}
            override fun onActivityStopped(a: Activity) {}
            override fun onActivitySaveInstanceState(a: Activity, b: Bundle) {}
            override fun onActivityDestroyed(a: Activity) {}
        })
    }
}