package com.fruscio.reader.ui

import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.pow

private const val PETROL = 0xFF17453F.toInt()
private const val PETROL_DARK = 0xFF123631.toInt()
private const val BINS = 24
private const val BIN = 360f / BINS

/**
 * Field colour behind the book being read: the cover's main hue, darkened so white text keeps 7:1.
 * White, black and grey pixels do not count; a cover without enough colour gets the brand petrol.
 */
fun coverFieldColor(pixels: IntArray, dark: Boolean): Int {
    val weight = FloatArray(BINS)
    val hueSum = FloatArray(BINS) // offsets from the bin centre, so red does not average across 0/360
    val satSum = FloatArray(BINS)
    var coloured = 0
    for (p in pixels) {
        val r = (p shr 16 and 0xFF) / 255f
        val g = (p shr 8 and 0xFF) / 255f
        val b = (p and 0xFF) / 255f
        val max = maxOf(r, g, b)
        val min = minOf(r, g, b)
        val l = (max + min) / 2f
        if (l < 0.12f || l > 0.92f) continue
        val s = (max - min) / (1f - abs(2f * l - 1f))
        if (s < 0.2f) continue
        val h = 60f * when (max) {
            r -> ((g - b) / (max - min)).mod(6f)
            g -> (b - r) / (max - min) + 2f
            else -> (r - g) / (max - min) + 4f
        }
        val i = (h / BIN).toInt().mod(BINS)
        weight[i] += s
        hueSum[i] += s * (h - (i + 0.5f) * BIN)
        satSum[i] += s * s
        coloured++
    }
    if (coloured == 0 || coloured < pixels.size * 0.04f) return if (dark) PETROL_DARK else PETROL
    fun score(i: Int) = weight[i] + 0.5f * (weight[(i + 1).mod(BINS)] + weight[(i - 1).mod(BINS)])
    val best = (0 until BINS).filter { weight[it] > 0f }.maxByOrNull { score(it) }!!
    var w = 0f
    var h = 0f
    var s = 0f
    for (d in -1..1) {
        val i = (best + d).mod(BINS)
        w += weight[i]
        h += hueSum[i] + weight[i] * d * BIN
        s += satSum[i]
    }
    val hue = ((best + 0.5f) * BIN + h / w).mod(360f)
    val sat = (s / w).coerceAtMost(0.55f)
    var l = if (dark) 0.17f else 0.22f
    var out = hsl(hue, sat, l)
    while (contrastWithWhite(out) < 7.0 && l > 0.05f) { l -= 0.01f; out = hsl(hue, sat, l) }
    return out
}

private fun hsl(h: Float, s: Float, l: Float): Int {
    val a = s * minOf(l, 1f - l)
    fun channel(n: Int): Int {
        val k = (n + h / 30f).mod(12f)
        return ((l - a * maxOf(-1f, minOf(k - 3f, 9f - k, 1f))) * 255f + 0.5f).toInt()
    }
    return 0xFF000000.toInt() or (channel(0) shl 16) or (channel(8) shl 8) or channel(4)
}

internal fun contrastWithWhite(color: Int): Double {
    fun lin(v: Int) = (v / 255.0).let { if (it <= 0.04045) it / 12.92 else ((it + 0.055) / 1.055).pow(2.4) }
    val lum = 0.2126 * lin(color shr 16 and 0xFF) + 0.7152 * lin(color shr 8 and 0xFF) + 0.0722 * lin(color and 0xFF)
    return 1.05 / (lum + 0.05)
}

// A new cover is a new file name (CoverManager), so the path is a safe key.
private val cache = ConcurrentHashMap<Pair<String, Boolean>, Int>()

internal fun readCoverColor(path: String, dark: Boolean): Int? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    val options = BitmapFactory.Options().apply { inSampleSize = (maxOf(bounds.outWidth, bounds.outHeight) / 64).coerceAtLeast(1) }
    val bitmap = BitmapFactory.decodeFile(path, options) ?: return null
    val pixels = IntArray(bitmap.width * bitmap.height)
    bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
    bitmap.recycle()
    return coverFieldColor(pixels, dark)
}

@Composable
fun rememberCoverFieldColor(path: String?, dark: Boolean): Color {
    val fallback = if (dark) PETROL_DARK else PETROL
    val color by produceState(path?.let { cache[it to dark] } ?: fallback, path, dark) {
        value = if (path == null) fallback else cache[path to dark]
            ?: withContext(Dispatchers.IO) { readCoverColor(path, dark) }?.also { cache[path to dark] = it } ?: fallback
    }
    return Color(color)
}
