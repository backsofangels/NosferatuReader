package com.fruscio.reader.ui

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.core.view.WindowCompat
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.luminance
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fruscio.reader.FruscioApp
import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import com.fruscio.reader.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.fruscio.reader.data.EbookEntity
import com.fruscio.reader.library.LibraryViewModel
import com.fruscio.reader.library.LibraryViewModelFactory
import com.fruscio.reader.ui.components.books.BooksFilterBar
import com.fruscio.reader.ui.components.books.BooksScreenLibraryList
import com.fruscio.reader.ui.components.common.BottomBar
import com.fruscio.reader.ui.screens.HomeScreen
import androidx.core.net.toUri
import com.fruscio.reader.library.FontCatalog
import com.fruscio.reader.library.LibraryConfig
import com.fruscio.reader.library.LibraryFilterTab
import com.fruscio.reader.ui.AppColors
import com.fruscio.reader.ui.LocalAppColors
import com.fruscio.reader.ui.LockWallpaper
import com.fruscio.reader.ui.appColorsFor
import com.fruscio.reader.ui.screens.settings.SettingsScreen


class MainActivity: AppCompatActivity() {
    private val _tag: String = "MainActivity"
    private val viewModel: LibraryViewModel by viewModels {
        (application as FruscioApp).let { app ->
            LibraryViewModelFactory(app.repository, app.libraryConfig.librarySort) { app.libraryConfig.librarySort = it }
        }
    }

    private val storagePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        viewModel.onPermissionResult(isGranted)
    }

    // Below Android 11 the app only holds read access until a file has to be deleted.
    private var pendingDelete: EbookEntity? = null
    private val writePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        val book = pendingDelete ?: return@registerForActivityResult
        pendingDelete = null
        if (isGranted) deleteFile(book) else Toast.makeText(this, R.string.book_delete_failed, Toast.LENGTH_LONG).show()
    }

    private fun deleteFile(book: EbookEntity) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R &&
            checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
        ) {
            pendingDelete = book
            writePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            return
        }
        lifecycleScope.launch {
            if (viewModel.deleteBookFile(book)) {
                com.fruscio.reader.reader.BookmarkStore(this@MainActivity).removeAllForBookKey(java.io.File(book.filePath).name)
            } else Toast.makeText(this@MainActivity, R.string.book_delete_failed, Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        hideSystemUI()
        // Before setContent: the first composition already knows the permission, so the library shows without a second pass.
        checkAndRequestPermissions()

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val libraryConfig = (application as FruscioApp).libraryConfig

            // Same book as the top of Home.
            val readingCover = uiState.books.filter { it.progression > 0.0 && it.progression < 0.99 }.maxByOrNull { it.lastReadAt }?.coverPath
            androidx.compose.runtime.LaunchedEffect(libraryConfig.lockCover, readingCover) { syncLockWallpaper(readingCover) }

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
            val chosenTypeface = FontCatalog.typeface(this@MainActivity, libraryConfig.fontChoice.toInt())
            val chosenFontFamily = chosenTypeface?.let { FontFamily(androidx.compose.ui.text.font.Typeface(it)) } ?: FontFamily.Default

            val typography = if (chosenTypeface != null) {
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

            // The system strip follows the app background, with icons dark or light to match.
            androidx.compose.runtime.SideEffect {
                window.statusBarColor = appColors.bg.toArgb()
                WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = appColors.bg.luminance() > 0.5f
            }
            MaterialTheme(colorScheme = colorScheme, typography = typography.withTitleFont()) {
                CompositionLocalProvider(LocalAppColors provides appColors) {
                    val snackbar = remember { androidx.compose.material3.SnackbarHostState() }
                    val uiScope = androidx.compose.runtime.rememberCoroutineScope()
                    var libraryStatus by remember { mutableStateOf(com.fruscio.reader.ui.components.books.StatusFilter.ALL) }
                    val undoLabel = stringResource(R.string.book_undo)
                    val finishedMsg = stringResource(R.string.book_marked_finished)
                    val resetMsg = stringResource(R.string.book_progress_reset)
                    val withUndo = { msg: String, change: () -> Unit, undo: () -> Unit ->
                        change()
                        uiScope.launch {
                            snackbar.currentSnackbarData?.dismiss()
                            if (snackbar.showSnackbar(msg, actionLabel = undoLabel, duration = androidx.compose.material3.SnackbarDuration.Short) == androidx.compose.material3.SnackbarResult.ActionPerformed) undo()
                        }
                    }
                    val changeWithUndo = { book: com.fruscio.reader.data.EbookEntity, msg: String, change: () -> Unit ->
                        withUndo(msg, change) { viewModel.restoreProgress(book) }
                    }
                    val authorMsg = stringResource(R.string.book_author_changed)
                    val selectTab = { tab: ScreenSelectionTab ->
                        snackbar.currentSnackbarData?.dismiss()
                        viewModel.selectScreenTab(tab)
                    }
                    Scaffold(
                        modifier = Modifier
                            .fillMaxSize()
                            .systemBarsPadding(),
                        snackbarHost = {
                            androidx.compose.material3.SnackbarHost(snackbar) {
                                androidx.compose.material3.Snackbar(it, containerColor = appColors.onBg, contentColor = appColors.bg, actionColor = appColors.bg, actionContentColor = appColors.bg)
                            }
                        },
                        bottomBar = { BottomBar(uiState.screenSelectionTab, selectTab) }
                    ) { padding ->
                        Box(modifier = Modifier.padding(padding)) {
                            when (uiState.screenSelectionTab) {
                                ScreenSelectionTab.Home -> HomeScreen(
                                    uiState,
                                    onOpenBook = { openBook(it) },
                                    onSyncClick = { viewModel.scanBooks() },
                                    rootPath = libraryConfig.rootPath,
                                    onGrantPermission = { checkAndRequestPermissions() },
                                    onOpenLibrary = { libraryStatus = it; viewModel.selectScreenTab(ScreenSelectionTab.MyBooks) }
                                )
                                ScreenSelectionTab.MyBooks -> {
                                    val status = libraryStatus
                                    val shown = remember(uiState.books, status) { uiState.books.filter { status.matches(it) } }
                                    Column {
                                        BooksFilterBar(
                                            uiState = uiState,
                                            filter = uiState.booksFilterTab,
                                            onFilterChange = { newFilter ->
                                                viewModel.onFilterChange(newFilter)
                                            },
                                            onSortClick = { viewModel.cycleSort() },
                                            onQueryChange = { viewModel.onQueryChange(it) },
                                            status = status,
                                            onStatusChange = { libraryStatus = it }
                                        )
                                        if (!uiState.hasPermission || (uiState.books.isEmpty() && uiState.query.isBlank())) {
                                            com.fruscio.reader.ui.components.common.LibraryEmptyState(uiState.hasPermission, libraryConfig.rootPath) { checkAndRequestPermissions() }
                                        } else if (shown.isEmpty() && uiState.query.isBlank()) {
                                            androidx.compose.material3.Text(
                                                stringResource(R.string.filter_empty),
                                                modifier = Modifier.padding(16.dp),
                                                color = appColors.onBgMuted
                                            )
                                        } else BooksScreenLibraryList(
                                            uiState.copy(books = shown),
                                            onOpenBook = { openBook(it) },
                                            onToggleAuthor = { author ->
                                                viewModel.toggleAuthorExpansion(author)
                                            },
                                            onMarkFinished = { b -> changeWithUndo(b, finishedMsg) { viewModel.markFinished(b.id) } },
                                            onDeleteFile = { b -> deleteFile(b) },
                                            onResetProgress = { b -> changeWithUndo(b, resetMsg) { viewModel.resetProgress(b.id) } },
                                            onFixAuthor = { b -> b.author?.let { old -> withUndo(authorMsg, { viewModel.setAuthor(b.id, old.firstWordLast()) }) { viewModel.setAuthor(b.id, old) } } }
                                        )
                                    }
                                }
                                ScreenSelectionTab.More -> SettingsScreen(libraryConfig = libraryConfig, onLibraryFolderChanged = { viewModel.scanBooks() }, onExportDatabase = { exportDatabase() }, onWipeLibrary = { confirmWipeLibrary() })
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
        autoScan(isGranted)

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
        autoScan(isGranted)
    }

    private fun autoScan(granted: Boolean) {
        if (granted && (application as FruscioApp).libraryConfig.automaticScan) viewModel.scanBooks()
    }

    // Test aid: forgets every book (positions, bookmarks of the library rows, covers); the epub files stay and the next scan imports them again.
    private fun confirmWipeLibrary() {
        android.app.AlertDialog.Builder(this)
            .setTitle(R.string.wipe_confirm_title)
            .setMessage(R.string.wipe_confirm_message)
            .setPositiveButton(R.string.wipe_confirm_ok) { _, _ -> viewModel.wipeLibrary() }
            .setNegativeButton(R.string.wipe_confirm_cancel, null)
            .show()
    }

    // Copies the library database to Downloads so it can be taken off the device.
    private fun exportDatabase() {
        lifecycleScope.launch {
            val target = withContext(Dispatchers.IO) {
                runCatching {
                    val db = (application as FruscioApp).database
                    db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").close() // fold the WAL into the main file
                    val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS).apply { mkdirs() }
                    val stamp = java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.US).format(java.util.Date())
                    getDatabasePath("fruscio_library.db").copyTo(java.io.File(dir, "fruscio_library_$stamp.db"))
                }
            }
            target.onSuccess { Toast.makeText(this@MainActivity, getString(R.string.export_db_done, it.absolutePath), Toast.LENGTH_LONG).show() }
                .onFailure { Log.e(_tag, "Database export failed", it); Toast.makeText(this@MainActivity, R.string.export_db_failed, Toast.LENGTH_LONG).show() }
        }
    }

    private fun hideSystemUI() {
        val windowInsetsController = WindowCompat.getInsetsController(window, window.decorView)

        windowInsetsController.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE

        windowInsetsController.hide(WindowInsetsCompat.Type.statusBars())
    }

    // Back from the reader or a sheet the system bar is shown again: hide it, or it pushes the cover field down.
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemUI()
    }

    private fun openBook(book: EbookEntity) {
        Log.d(_tag, "Opening book: ${book.title}, path: ${book.filePath}")
        val reader = if (book.format == com.fruscio.reader.data.EbookFormat.CBZ.name) com.fruscio.reader.reader.ComicReaderActivity::class.java else com.fruscio.reader.reader.NativeReaderActivity::class.java
        val intent = Intent(this, reader).apply {
            putExtra("BOOK_PATH", book.filePath)
            putExtra("BOOK_ID", book.id)
            putExtra("BOOK_TITLE", book.displayTitle())
            putExtra("BOOK_AUTHOR", book.author?.displayAuthor())
            // The reader puts it on the lock screen once the book is up, so opening does not wait for it.
            putExtra("BOOK_COVER", book.coverPath)
            putExtra("LAST_LOCATION_JSON", book.lastLocationJson)
        }
        startActivity(intent)
    }

    private fun syncLockWallpaper(coverPath: String?) =
        LockWallpaper.syncInBackground(this, (application as FruscioApp).libraryConfig, coverPath)
}