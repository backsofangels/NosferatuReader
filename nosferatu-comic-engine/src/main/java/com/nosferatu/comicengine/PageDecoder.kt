package com.nosferatu.comicengine

import android.graphics.Bitmap
import android.graphics.BitmapFactory

internal object PageDecoder {
    // A scan can be 5000 px wide; 8 MP in RGB_565 is 16 MB, enough for a 1 GB tablet to hold three pages.
    private const val MAX_PIXELS = 8_000_000L

    /** Page [index] sampled down to about [targetWidth] px wide (never below it), or null if it cannot be decoded. */
    fun decode(book: ComicBook, index: Int, targetWidth: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        book.openPage(index).use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= targetWidth) sample *= 2
        while ((bounds.outWidth / sample).toLong() * (bounds.outHeight / sample) > MAX_PIXELS) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample; inPreferredConfig = Bitmap.Config.RGB_565 }
        return book.openPage(index).use { BitmapFactory.decodeStream(it, null, opts) }
    }
}
