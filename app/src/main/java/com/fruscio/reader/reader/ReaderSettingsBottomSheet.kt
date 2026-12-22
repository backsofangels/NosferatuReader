package com.fruscio.reader.reader

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams
import android.content.DialogInterface
import androidx.core.view.WindowCompat
import androidx.fragment.app.FragmentActivity
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.toArgb
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.fruscio.reader.R
import com.fruscio.reader.library.LibraryConfig
import com.fruscio.reader.library.ReaderConfig
import com.fruscio.reader.ui.AppColors
import com.fruscio.reader.ui.LocalAppColors
import com.fruscio.reader.ui.appColorsFor
import com.fruscio.reader.ui.withTitleFont
import com.fruscio.reader.ui.components.fontsettings.ComicSheet
import com.fruscio.reader.ui.components.fontsettings.ReaderTextSettings

/** The reader's one bottom sheet: settings, index or bookmarks, all in the colours of the reading theme. */
class ReaderSettingsBottomSheet : BottomSheetDialogFragment() {

    private val kind get() = SheetKind.valueOf(arguments?.getString(ARG_KIND) ?: SheetKind.SETTINGS.name)

    private fun mode(): Float {
        val host = activity as? ReaderHost
        val reader = host?.provideReaderConfig()?.readingBackgroundMode ?: -1f
        return if (reader >= 0f) reader else (host?.provideLibraryConfig() ?: LibraryConfig(requireContext())).backgroundMode
    }

    // On the dark page the sheet is lifted to the surface colour, so chips and buttons on it move one step up.
    private fun sheetColors(): AppColors = appColorsFor(mode()).let {
        if (mode().toInt() == 2) it.copy(bg = it.surface, surface = it.divider) else it
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View? {
        val root = inflater.inflate(R.layout.reader_settings_popup, container, false)
        val compose = root.findViewById<ComposeView>(R.id.reader_settings_compose)

        // The index and the bookmarks belong to a book that a restored activity has not loaded yet.
        if (savedInstanceState != null && kind != SheetKind.SETTINGS) dismissAllowingStateLoss()

        // Safe composition strategy
        try { compose.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow) } catch (_: Exception) {}

        compose.setContent {
            val act = activity as? ReaderHost
            val ctx = requireContext()
            val libraryConfig = act?.provideLibraryConfig() ?: LibraryConfig(ctx)
            val readerConfig = act?.provideReaderConfig() ?: ReaderConfig(ctx)

            val appColors = sheetColors()
            val isDark = mode().toInt() == 2
            val colorScheme = if (isDark) {
                darkColorScheme().copy(
                    background = appColors.bg,
                    surface = appColors.surface,
                    onBackground = appColors.onBg,
                    onSurface = appColors.onBg
                )
            } else {
                lightColorScheme(
                    background = appColors.bg,
                    surface = appColors.surface,
                    onBackground = appColors.onBg,
                    onSurface = appColors.onBg
                )
            }

            val baseTypography = Typography().withTitleFont()

            MaterialTheme(colorScheme = colorScheme, typography = baseTypography) {
                CompositionLocalProvider(LocalAppColors provides appColors) {
                    val host = act ?: return@CompositionLocalProvider
                    val themeChosen: (Int) -> Unit = { mode ->
                        readerConfig.updateReadingBackgroundMode(mode.toFloat())
                        host.applyReaderPreferences()
                        dismiss()
                    }
                    when {
                        kind != SheetKind.SETTINGS -> ReaderListSheet(host, kind) { dismiss() }
                        host.isComic -> ComicSheet(libraryConfig, readerConfig, host::applyReaderPreferences, themeChosen)
                        else -> ReaderTextSettings(libraryConfig, readerConfig, host::applyReaderPreferences, themeChosen)
                    }
                }
            }
        }

        return root
    }

    override fun onStart() {
        super.onStart()
        try {
            val dlg = dialog
            val bottomSheet = dlg?.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
            if (bottomSheet != null) {
                val lp = bottomSheet.layoutParams
                lp?.width = LayoutParams.MATCH_PARENT
                lp?.height = LayoutParams.WRAP_CONTENT
                bottomSheet.layoutParams = lp
                bottomSheet.requestLayout()

                val radius = 16 * resources.displayMetrics.density
                bottomSheet.background = android.graphics.drawable.GradientDrawable().apply {
                    setColor(sheetColors().bg.toArgb())
                    setStroke((resources.displayMetrics.density).toInt().coerceAtLeast(1), sheetColors().divider.toArgb())
                    cornerRadii = floatArrayOf(radius, radius, radius, radius, 0f, 0f, 0f, 0f)
                }

                val behavior = BottomSheetBehavior.from(bottomSheet)
                behavior.skipCollapsed = true
                behavior.state = BottomSheetBehavior.STATE_EXPANDED
                // A long list scrolls itself: a drag on it must not pull the sheet down.
                behavior.isDraggable = kind == SheetKind.SETTINGS

                // The settings show their effect on the page live, so it is not dimmed.
                if (kind == SheetKind.SETTINGS) dlg?.window?.setDimAmount(0f)
                // Try to hide system status bar on the dialog's window so it doesn't show when the sheet appears
                try {
                    val dlgWindow = dlg?.window
                    if (dlgWindow != null) {
                        try { WindowCompat.setDecorFitsSystemWindows(dlgWindow, false) } catch (_: Throwable) {}
                        val dlgController = WindowCompat.getInsetsController(dlgWindow, dlgWindow.decorView)
                        dlgController?.let {
                            try { it.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE } catch (_: Throwable) {}
                            try { it.hide(WindowInsetsCompat.Type.statusBars()) } catch (_: Throwable) {}
                        }
                    }
                } catch (_: Exception) {}
            }
        } catch (_: Exception) {}
    }

    override fun onDismiss(dialog: DialogInterface) {
        super.onDismiss(dialog)
        // Ensure the activity re-applies immersive/hide-status behavior when the sheet is dismissed
        try {
            val act = activity ?: return
            val controller = WindowCompat.getInsetsController(act.window, act.window.decorView)
            controller?.let {
                try {
                    it.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    it.hide(WindowInsetsCompat.Type.statusBars())
                } catch (_: Exception) {}
            }
        } catch (_: Exception) {}
    }

    companion object {
        private const val ARG_KIND = "kind"

        fun show(activity: FragmentActivity, kind: SheetKind) {
            if (activity.supportFragmentManager.findFragmentByTag(kind.name) != null) return
            ReaderSettingsBottomSheet()
                .apply { arguments = Bundle().apply { putString(ARG_KIND, kind.name) } }
                .show(activity.supportFragmentManager, kind.name)
        }
    }
}
