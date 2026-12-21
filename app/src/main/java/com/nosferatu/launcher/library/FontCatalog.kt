package com.nosferatu.launcher.library

import android.content.Context
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat

/** The reading fonts by the number saved under `font_choice`: 0 system serif, 1 Literata, then the OFL fonts in assets/fonts. */
object FontCatalog {
    private val assetFiles = mapOf(
        2 to "fonts/Lora.ttf",
        3 to "fonts/SourceSerif4.ttf",
        4 to "fonts/AtkinsonHyperlegible-Regular.ttf",
    )
    private val cache = HashMap<Int, Typeface>()

    /** Null means the system default; a font that fails to load also falls back to it. */
    @Synchronized
    fun typeface(context: Context, choice: Int): Typeface? {
        if (choice == 0) return null
        cache[choice]?.let { return it }
        val loaded = runCatching {
            if (choice == 1) {
                val id = context.resources.getIdentifier("literata_regular", "font", context.packageName)
                if (id != 0) ResourcesCompat.getFont(context, id) else null
            } else assetFiles[choice]?.let { Typeface.createFromAsset(context.assets, it) }
        }.getOrNull()
        return loaded?.also { cache[choice] = it }
    }
}
