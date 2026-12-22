package com.fruscio.reader.reader

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams
import android.content.DialogInterface
import androidx.core.view.WindowCompat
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
import com.fruscio.reader.ui.LocalAppColors
import com.fruscio.reader.ui.appColorsFor
import com.fruscio.reader.ui.withTitleFont
import com.fruscio.reader.ui.components.fontsettings.ReaderTextSettings

class ReaderSettingsBottomSheet : BottomSheetDialogFragment() {

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View? {
        val root = inflater.inflate(R.layout.reader_settings_popup, container, false)
        val compose = root.findViewById<ComposeView>(R.id.reader_settings_compose)

        // Safe composition strategy
        try { compose.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow) } catch (_: Exception) {}

        compose.setContent {
            val act = activity as? ReaderHost
            val ctx = requireContext()
            val libraryConfig = act?.provideLibraryConfig() ?: LibraryConfig(ctx)
            val readerConfig = act?.provideReaderConfig() ?: ReaderConfig(ctx)

            val selectionBgMode = if (readerConfig.readingBackgroundMode >= 0f) readerConfig.readingBackgroundMode.toInt() else libraryConfig.backgroundMode.toInt()
            val appColors = appColorsFor(selectionBgMode.toFloat())
            val isDark = selectionBgMode == 2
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
                    ReaderTextSettings(
                        libraryConfig = libraryConfig,
                        readerConfig = readerConfig,
                        onPreferenceChanged = { (activity as? ReaderHost)?.applyReaderPreferences() },
                        onThemeChosen = { mode ->
                            readerConfig.updateReadingBackgroundMode(mode.toFloat())
                            (activity as? ReaderHost)?.applyReaderPreferences()
                            dismiss()
                        }
                    )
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

                // Apply theme background
                try {
                    val libraryConfig = (activity as? ReaderHost)?.provideLibraryConfig() ?: LibraryConfig(requireContext())
                    val rc = (activity as? ReaderHost)?.provideReaderConfig()
                    val mode = if (rc != null && rc.readingBackgroundMode >= 0f) rc.readingBackgroundMode else libraryConfig.backgroundMode
                    val radius = 12 * resources.displayMetrics.density
                    bottomSheet.background = android.graphics.drawable.GradientDrawable().apply {
                        setColor(appColorsFor(mode).bg.toArgb())
                        cornerRadii = floatArrayOf(radius, radius, radius, radius, 0f, 0f, 0f, 0f)
                    }
                } catch (_: Exception) {}

                try {
                    val behavior = BottomSheetBehavior.from(bottomSheet)
                    try { behavior.isFitToContents = true } catch (_: Throwable) {}
                    try { behavior.isHideable = true } catch (_: Throwable) {}
                    try { behavior.skipCollapsed = false } catch (_: Throwable) {}

                    bottomSheet.post {
                        try {
                            val contentH = if (bottomSheet.height > 0) bottomSheet.height else bottomSheet.measuredHeight
                            if (contentH > 0) {
                                try { behavior.peekHeight = contentH } catch (_: Throwable) {}
                            }
                            try { behavior.state = BottomSheetBehavior.STATE_COLLAPSED } catch (_: Throwable) {}
                        } catch (_: Throwable) {}
                    }
                } catch (_: Exception) {}
                dlg?.window?.setDimAmount(0f)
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
}
