package com.example

import android.accounts.AccountManager
import android.app.Activity
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.model.DiagramFileFormat
import com.example.core.model.DiagramFormatCodec
import com.example.core.model.ThemeMode
import com.example.core.shapes.ExportManager
import com.example.core.shapes.ShapeVectorRenderer
import com.example.ui.editor.ConnectDriveDialog
import com.example.ui.editor.EditorScreen
import com.example.ui.hub.WorkspaceHubScreen
import com.example.ui.settings.SettingsScreen
import com.example.ui.theme.GraphDeskTheme
import com.example.viewmodel.AppScreen
import com.example.viewmodel.GraphDeskViewModel
import kotlinx.coroutines.flow.collectLatest

class MainActivity : ComponentActivity() {

    private val viewModel: GraphDeskViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ShapeVectorRenderer.init(applicationContext)
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val screen by viewModel.screen.collectAsStateWithLifecycle()
            val diagrams by viewModel.diagrams.collectAsStateWithLifecycle()
            val folders by viewModel.folders.collectAsStateWithLifecycle()
            val selectedFolderId by viewModel.selectedFolderId.collectAsStateWithLifecycle()
            val customLibraries by viewModel.customLibraries.collectAsStateWithLifecycle()
            val filter by viewModel.hubFilter.collectAsStateWithLifecycle()
            val search by viewModel.hubSearch.collectAsStateWithLifecycle()
            val editorState by viewModel.editor.collectAsStateWithLifecycle()
            val driveState by viewModel.drive.collectAsStateWithLifecycle()

            val systemDark = isSystemInDarkTheme()
            val isAmoled = settings.themeMode == ThemeMode.AMOLED
            val isDark = when (settings.themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK, ThemeMode.AMOLED -> true
            }

            val snackbarHostState = remember { SnackbarHostState() }
            LaunchedEffect(Unit) {
                viewModel.snackbar.collectLatest { msg ->
                    snackbarHostState.showSnackbar(msg)
                }
            }

            // Native Android Google Account Picker (shows accounts installed on the device)
            val googleAccountPickerLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.StartActivityForResult(),
            ) { result ->
                if (result.resultCode == Activity.RESULT_OK) {
                    val accountName = result.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME)
                    if (!accountName.isNullOrBlank()) {
                        viewModel.connectDriveWithAccount(accountName)
                    }
                }
            }

            fun launchGoogleAccountPicker() {
                val intent = AccountManager.newChooseAccountIntent(
                    null,
                    null,
                    arrayOf("com.google"),
                    null,
                    null,
                    null,
                    null,
                )
                googleAccountPickerLauncher.launch(intent)
            }

            // Pending export options for SAF CreateDocument callbacks
            var pendingSaveCompressed by remember { mutableStateOf(false) }
            var pendingSaveFormat by remember { mutableStateOf(DiagramFileFormat.GDESK) }
            var pendingPngScale by remember { mutableIntStateOf(2) }
            var pendingPngTransparent by remember { mutableStateOf(false) }
            var pendingSvgIncludeBg by remember { mutableStateOf(true) }
            var pendingPdfAllPages by remember { mutableStateOf(true) }
            var pendingExportFormat by remember { mutableStateOf(DiagramFileFormat.EXCALIDRAW) }

            val openDrawioLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument(),
            ) { uri ->
                if (uri != null) viewModel.openSafDocument(uri)
            }

            val importLibraryLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument(),
            ) { uri ->
                if (uri != null) viewModel.importCustomLibrary(uri)
            }

            val saveDrawioLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("*/*"),
            ) { uri ->
                if (uri != null) viewModel.saveAsToUri(uri, pendingSaveCompressed, pendingSaveFormat)
            }

            val exportPngLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("image/png"),
            ) { uri ->
                if (uri != null) viewModel.exportPngToUri(uri, pendingPngScale, pendingPngTransparent)
            }

            val exportSvgLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("image/svg+xml"),
            ) { uri ->
                if (uri != null) viewModel.exportSvgToUri(uri, pendingSvgIncludeBg)
            }

            val exportPdfLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("application/pdf"),
            ) { uri ->
                if (uri != null) viewModel.exportPdfToUri(uri, pendingPdfAllPages)
            }

            val exportFormatLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("*/*"),
            ) { uri ->
                if (uri != null) {
                    viewModel.exportFormatToUri(uri, pendingExportFormat, pendingSaveCompressed, pendingSvgIncludeBg)
                }
            }

            GraphDeskTheme(
                darkTheme = isDark,
                amoled = isAmoled,
                dynamicColor = settings.dynamicColor,
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    when (screen) {
                        AppScreen.HUB -> WorkspaceHubScreen(
                            diagrams = diagrams,
                            folders = folders,
                            selectedFolderId = selectedFolderId,
                            settings = settings,
                            driveState = driveState,
                            filter = filter,
                            searchQuery = search,
                            isDark = isDark,
                            onFilterChange = viewModel::setHubFilter,
                            onSearchChange = viewModel::setHubSearch,
                            onSelectFolder = viewModel::setSelectedFolder,
                            onCreateFolder = viewModel::createFolder,
                            onRenameFolder = viewModel::renameFolder,
                            onDeleteFolder = viewModel::deleteFolder,
                            onMoveDiagramToFolder = viewModel::moveDiagramToFolder,
                            onNewDiagram = { viewModel.openNewDiagram() },
                            onOpenFile = {
                                openDrawioLauncher.launch(arrayOf("*/*"))
                            },
                            onOpenDiagram = viewModel::openDiagramRecord,
                            onToggleFavorite = viewModel::toggleFavorite,
                            onDeleteDiagram = viewModel::deleteDiagram,
                            onOpenSettings = { viewModel.navigateTo(AppScreen.SETTINGS) },
                            onToggleTheme = {
                                val next = when (settings.themeMode) {
                                    ThemeMode.LIGHT -> ThemeMode.DARK
                                    ThemeMode.DARK -> ThemeMode.AMOLED
                                    ThemeMode.AMOLED -> ThemeMode.LIGHT
                                    ThemeMode.SYSTEM -> if (systemDark) ThemeMode.LIGHT else ThemeMode.DARK
                                }
                                viewModel.setThemeMode(next)
                            },
                            onConnectDrive = { launchGoogleAccountPicker() },
                            onRefreshDrive = { viewModel.refreshDriveFiles() },
                            onOpenDriveFile = viewModel::openFromDrive,
                        )
                        AppScreen.EDITOR -> EditorScreen(
                            state = editorState,
                            settings = settings,
                            customLibraries = customLibraries,
                            isDark = isDark,
                            vm = viewModel,
                            onBack = { viewModel.navigateTo(AppScreen.HUB) },
                            onOpenSettings = { viewModel.navigateTo(AppScreen.SETTINGS) },
                            onConnectDrive = { launchGoogleAccountPicker() },
                            onRequestSaveAs = { compressed ->
                                val fmt = DiagramFormatCodec.formatFromExtension(editorState.record?.sourceExtension)
                                pendingSaveFormat = fmt
                                pendingSaveCompressed = compressed
                                val base = ExportManager.sanitizeFileName(editorState.document.title)
                                saveDrawioLauncher.launch("$base.${fmt.extension}")
                            },
                            onRequestExportPng = { scale, tr ->
                                pendingPngScale = scale
                                pendingPngTransparent = tr
                                val base = ExportManager.sanitizeFileName(editorState.document.title)
                                exportPngLauncher.launch("$base.png")
                            },
                            onRequestExportSvg = { bg ->
                                pendingSvgIncludeBg = bg
                                val base = ExportManager.sanitizeFileName(editorState.document.title)
                                exportSvgLauncher.launch("$base.svg")
                            },
                            onRequestExportPdf = { all ->
                                pendingPdfAllPages = all
                                val base = ExportManager.sanitizeFileName(editorState.document.title)
                                exportPdfLauncher.launch("$base.pdf")
                            },
                            onRequestExportFormat = { fmt ->
                                pendingExportFormat = fmt
                                val base = ExportManager.sanitizeFileName(editorState.document.title)
                                exportFormatLauncher.launch("$base.${fmt.extension}")
                            },
                            onRequestImportLibrary = {
                                importLibraryLauncher.launch(arrayOf("*/*"))
                            },
                        )
                        AppScreen.SETTINGS -> SettingsScreen(
                            settings = settings,
                            customLibraries = customLibraries,
                            vm = viewModel,
                            onBack = {
                                viewModel.navigateTo(if (editorState.record != null) AppScreen.EDITOR else AppScreen.HUB)
                            },
                            onImportLibrary = { importLibraryLauncher.launch(arrayOf("*/*")) },
                            onConnectDrive = { launchGoogleAccountPicker() },
                        )
                    }

                    if (driveState.showConnectDialog) {
                        ConnectDriveDialog(
                            driveState = driveState,
                            linkedEmail = settings.driveAccountEmail,
                            onLaunchAccountPicker = {
                                viewModel.showDriveConnectDialog(false)
                                launchGoogleAccountPicker()
                            },
                            onDisconnect = {
                                viewModel.disconnectDrive()
                                viewModel.showDriveConnectDialog(false)
                            },
                            onDismiss = { viewModel.showDriveConnectDialog(false) },
                        )
                    }

                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 16.dp),
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW) {
            intent.data?.let { uri -> viewModel.openSafDocument(uri) }
        }
    }
}
