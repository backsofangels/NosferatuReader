package com.fruscio.reader.ui

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Point
import android.graphics.RectF
import android.util.Log
import android.view.WindowManager
import com.fruscio.reader.library.LibraryConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

internal enum class LockAction { SET, CLEAR, NONE }

/** [applied] is the cover this app put on the lock screen; null means the wallpaper is not ours to remove. */
internal fun lockAction(enabled: Boolean, applied: String?, wanted: String?): LockAction = when {
    !enabled -> if (applied != null) LockAction.CLEAR else LockAction.NONE
    wanted != null && wanted != applied -> LockAction.SET
    else -> LockAction.NONE
}

/**
 * Where the cover goes, as left, top, right, bottom. Like Kobo it fills the whole screen, stretched
 * so nothing is cut; a shape more than 15% away from the screen's is fitted and centred instead.
 */
internal fun coverBounds(coverWidth: Int, coverHeight: Int, width: Int, height: Int): FloatArray {
    val stretch = (width.toFloat() / height) / (coverWidth.toFloat() / coverHeight)
    if (stretch in 0.85f..1.15f) return floatArrayOf(0f, 0f, width.toFloat(), height.toFloat())
    val scale = minOf(width.toFloat() / coverWidth, height.toFloat() / coverHeight)
    val left = (width - coverWidth * scale) / 2f
    val top = (height - coverHeight * scale) / 2f
    return floatArrayOf(left, top, width - left, height - top)
}

/** Puts the cover of the book being read on the lock screen. */
object LockWallpaper {
    // Raise when render() changes: the wallpaper of the same book is then drawn again.
    private const val LAYOUT = 2

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** [sync] off the main thread, outliving the activity that asks. */
    fun syncInBackground(context: Context, config: LibraryConfig, coverPath: String?) {
        val app = context.applicationContext
        scope.launch { sync(app, config, coverPath) }
    }

    @Synchronized
    private fun sync(context: Context, config: LibraryConfig, coverPath: String?) {
        val manager = WallpaperManager.getInstance(context)
        val wanted = coverPath?.let { "$LAYOUT:$it" }
        runCatching {
            when (lockAction(config.lockCover, config.lockCoverApplied, wanted)) {
                LockAction.SET -> {
                    val bitmap = render(context, coverPath!!) ?: return
                    manager.setBitmap(bitmap, null, false, WallpaperManager.FLAG_LOCK)
                    bitmap.recycle()
                    config.lockCoverApplied = wanted
                }
                // The lock screen goes back to showing the home wallpaper.
                LockAction.CLEAR -> {
                    manager.clear(WallpaperManager.FLAG_LOCK)
                    config.lockCoverApplied = null
                }
                LockAction.NONE -> Unit
            }
        }.onFailure { Log.w("LockWallpaper", "Lock screen wallpaper not updated", it) }
    }

    /** Screen-sized picture of the cover; the field colour shows only around a fitted one. */
    private fun render(context: Context, path: String): Bitmap? {
        val cover = BitmapFactory.decodeFile(path) ?: return null
        // The real panel: resources.displayMetrics leaves out the navigation bar on many devices.
        val size = Point()
        @Suppress("DEPRECATION")
        (context.getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay.getRealSize(size)
        val width = minOf(size.x, size.y)
        val height = maxOf(size.x, size.y)
        val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(readCoverColor(path, false) ?: coverFieldColor(IntArray(0), false))
        val (left, top, right, bottom) = coverBounds(cover.width, cover.height, width, height)
        canvas.drawBitmap(cover, null, RectF(left, top, right, bottom), Paint(Paint.FILTER_BITMAP_FLAG))
        cover.recycle()
        return out
    }
}
