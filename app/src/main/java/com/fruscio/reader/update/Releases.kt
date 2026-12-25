package com.fruscio.reader.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** New releases on GitHub. Only for a Fruscio on its own: with the launcher installed, updates are its job. */
object Releases {
    private const val LAUNCHER_PACKAGE = "com.fruscio.launcher"
    private const val LATEST = "https://api.github.com/repos/backsofangels/fruscio/releases/latest"
    private const val PAGE = "https://github.com/backsofangels/fruscio/releases"

    fun hasLauncher(context: Context): Boolean =
        runCatching { context.packageManager.getPackageInfo(LAUNCHER_PACKAGE, 0) }.isSuccess

    fun pageIntent() = Intent(Intent.ACTION_VIEW, Uri.parse(PAGE)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Version of the latest release if it is newer than the installed one, else null. Blocking; throws offline. */
    fun newVersion(context: Context): String? {
        val connection = URL(LATEST).openConnection() as HttpURLConnection
        connection.connectTimeout = 10_000
        connection.readTimeout = 30_000
        connection.setRequestProperty("User-Agent", "fruscio")
        val tag = try {
            JSONObject(connection.inputStream.bufferedReader().use { it.readText() }).getString("tag_name")
        } finally {
            connection.disconnect()
        }
        val installed = context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: return null
        return tag.removePrefix("v").takeIf { isNewer(tag, installed) }
    }

    /** Compares the numeric part of two versions ("v1.2.0-alpha-3" counts as 1.2.0). Unreadable is not newer. */
    fun isNewer(remote: String, installed: String): Boolean {
        fun numbers(v: String) = v.removePrefix("v").substringBefore('-').split('.').map { it.toIntOrNull() }
        val a = numbers(remote)
        val b = numbers(installed)
        if (null in a || null in b) return false
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrNull(i) ?: 0
            val y = b.getOrNull(i) ?: 0
            if (x != y) return x > y
        }
        return false
    }
}
