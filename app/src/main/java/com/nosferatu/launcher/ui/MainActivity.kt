package com.nosferatu.launcher.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.util.Log
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nosferatu.launcher.NosferatuApp
import com.nosferatu.launcher.data.EbookEntity
import com.nosferatu.launcher.library.LibraryViewModel
import com.nosferatu.launcher.library.LibraryViewModelFactory
import java.io.File
import com.nosferatu.launcher.ui.components.books.BooksFilterBar
import com.nosferatu.launcher.ui.components.books.BooksScreenLibraryList
import com.nosferatu.launcher.ui.components.common.BottomBar
import com.nosferatu.launcher.ui.components.common.CustomStatusBar
import com.nosferatu.launcher.ui.screens.HomeScreen
import androidx.core.net.toUri
import com.nosferatu.launcher.library.LibraryConfig
import com.nosferatu.launcher.library.LibraryFilterTab
import com.nosferatu.launcher.ui.AppColors
import com.nosferatu.launcher.ui.LocalAppColors
import com.nosferatu.launcher.ui.appColorsFor
import com.nosferatu.launcher.ui.screens.settings.SettingsScreen

private const val USE_READIUM_READER = true // false = MuPDF NosferatuDocumentActivity

class MainActivity: AppCompatActivity() {
    private val _tag: String = "MainActivity"
    private val viewModel: LibraryViewModel by viewModels {
        LibraryViewModelFactory((application as NosferatuApp).repository)
    }

    private val storagePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        viewModel.onPermissionResult(isGranted)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        hideSystemUI()


        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val libraryConfig = (application as NosferatuApp).libraryConfig

            LaunchedEffect(Unit) {
                checkAndRequestPermissions()
            }

            val appColors = appColorsFor(libraryConfig.backgroundMode)
            val isDark = libraryConfig.backgroundMode.toInt() == 2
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
            // Build typography dynamically based on libraryConfig.fontChoice
            val baseTypography = Typography()
            val chosenFontFamily = run {
                // Try to resolve font resource named "literata_regular" in res/font at runtime
                val ctx = this@MainActivity
                val resId = ctx.resources.getIdentifier("literata_regular", "font", ctx.packageName)
                if (resId != 0) FontFamily(Font(resId)) else FontFamily.Default
            }

            val typography = if (libraryConfig.fontChoice.toInt() == 1) {
                // copy base typography replacing fontFamily on common styles
                baseTypography.copy(
                    displayLarge = baseTypography.displayLarge.copy(fontFamily = chosenFontFamily),
                    displayMedium = baseTypography.displayMedium.copy(fontFamily = chosenFontFamily),
                    displaySmall = baseTypography.displaySmall.copy(fontFamily = chosenFontFamily),
                    headlineLarge = baseTypography.headlineLarge.copy(fontFamily = chosenFontFamily),
                    headlineMedium = baseTypography.headlineMedium.copy(fontFamily = chosenFontFamily),
                    headlineSmall = baseTypography.headlineSmall.copy(fontFamily = chosenFontFamily),
                    titleLarge = baseTypography.titleLarge.copy(fontFamily = chosenFontFamily),
                    titleMedium = baseTypography.titleMedium.copy(fontFamily = chosenFontFamily),
                    titleSmall = baseTypography.titleSmall.copy(fontFamily = chosenFontFamily),
                    bodyLarge = baseTypography.bodyLarge.copy(fontFamily = chosenFontFamily),
                    bodyMedium = baseTypography.bodyMedium.copy(fontFamily = chosenFontFamily),
                    bodySmall = baseTypography.bodySmall.copy(fontFamily = chosenFontFamily),
                    labelLarge = baseTypography.labelLarge.copy(fontFamily = chosenFontFamily),
                    labelMedium = baseTypography.labelMedium.copy(fontFamily = chosenFontFamily),
                    labelSmall = baseTypography.labelSmall.copy(fontFamily = chosenFontFamily)
                )
            } else baseTypography

            MaterialTheme(colorScheme = colorScheme, typography = typography) {
                CompositionLocalProvider(LocalAppColors provides appColors) {
                    Scaffold(
                        modifier = Modifier
                            .fillMaxSize()
                            .systemBarsPadding(),
                        topBar = { CustomStatusBar() },
                        bottomBar = {
                            BottomBar(
                                selectedTab = uiState.screenSelectionTab,
                                onTabSelected = {
                                    tab -> viewModel.selectScreenTab(tab)
                                }
                            )
                        }
                    ) { padding ->
                        Box(modifier = Modifier.padding(padding)) {
                            when (uiState.screenSelectionTab) {
                                ScreenSelectionTab.Home -> HomeScreen(
                                    uiState,
                                    onOpenBook = { openBook(it) },
                                    onSyncClick = { viewModel.scanBooks() }
                                )
                                ScreenSelectionTab.MyBooks -> {
                                    Column {
                                        BooksFilterBar(
                                            uiState = uiState,
                                            filter = uiState.booksFilterTab,
                                            onFilterChange = { newFilter ->
                                                viewModel.onFilterChange(newFilter)
                                            }
                                        )
                                        BooksScreenLibraryList(
                                            uiState,
                                            onOpenBook = { openBook(it) },
                                            onToggleAuthor = { author ->
                                                viewModel.toggleAuthorExpansion(author)
                                            }
                                        )
                                    }
                                }
                                ScreenSelectionTab.More -> SettingsScreen(libraryConfig = libraryConfig)
                            }
                        }
                    }
                } // CompositionLocalProvider
            }
        }
    }

    private fun checkAndRequestPermissions() {
        val isGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            // Android 11+ logic
            Environment.isExternalStorageManager()
        } else {
            // Android 10 and below logic
            checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) ==
                    PackageManager.PERMISSION_GRANTED
        }

        viewModel.onPermissionResult(isGranted)

        if (!isGranted) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                // Send user to the system settings page for your app
                try {
                    val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                        data = "package:${packageName}".toUri()
                    }
                    // Use a new launcher for result (see step 2)
                    manageStorageLauncher.launch(intent)
                } catch (e: Exception) {
                    val intent = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                    manageStorageLauncher.launch(intent)
                }
            } else {
                // Traditional popup
                storagePermissionLauncher.launch(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
        }
    }

    private val manageStorageLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { _ ->
        // When user returns from settings, re-run the check
        val isGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }
        viewModel.onPermissionResult(isGranted)
    }

    private fun hideSystemUI() {
        val windowInsetsController = WindowCompat.getInsetsController(window, window.decorView)

        windowInsetsController.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE

        windowInsetsController.hide(WindowInsetsCompat.Type.statusBars())
    }

    private fun openBook(book: EbookEntity) {
        // MuPDF DocumentActivity expects the document URI as intent data and an
        // optional ReturnToLibraryActivity extra. Construct a file:// URI for the
        // book path and pass the package-scoped ReturnToLibraryActivity flag so
        // the DocumentActivity can return to the library when finished.
        val fileUri = File(book.filePath).toUri()
        Log.d(_tag, "Opening book: ${book.title}, fileUri: $fileUri")
        if (USE_READIUM_READER) {
            // Readium ReaderActivity. Set USE_READIUM_READER = false to return to MuPDF.
            val readium = Intent(this, com.nosferatu.launcher.reader.ReaderActivity::class.java).apply {
                putExtra("BOOK_PATH", book.filePath)
                putExtra("BOOK_ID", book.id)
                putExtra("BOOK_TITLE", book.title)
                putExtra("LAST_LOCATION_JSON", book.lastLocationJson)
            }
            startActivity(readium)
            return
        }
        val intent = Intent(this, com.nosferatu.launcher.reader.NosferatuDocumentActivity::class.java).apply {
            data = fileUri
            // Use the package-scoped key that DocumentActivity reads
            putExtra("${packageName}.ReturnToLibraryActivity", 1)
            // Pass the book ID for position saving
            putExtra("BOOK_ID", book.id)
            addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION)
        }
        startActivity(intent)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }
}