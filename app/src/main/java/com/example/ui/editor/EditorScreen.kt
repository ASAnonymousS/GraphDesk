package com.example.ui.editor

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FitScreen
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.SaveAs
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material.icons.rounded.PanTool
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.model.AppSettings
import com.example.core.model.CustomLibraryItem
import com.example.core.model.EditorTool
import com.example.core.model.GridPattern
import com.example.core.model.PointFData
import com.example.core.shapes.ShapeDef
import com.example.ui.theme.DirtyAmber
import com.example.ui.theme.SyncedGreen
import com.example.viewmodel.EditorSheet
import com.example.viewmodel.EditorUiState
import com.example.viewmodel.GraphDeskViewModel
import com.example.viewmodel.ParsedCustomLibrary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(
    state: EditorUiState,
    settings: AppSettings,
    customLibraries: List<ParsedCustomLibrary>,
    isDark: Boolean,
    vm: GraphDeskViewModel,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onRequestSaveAs: (compressed: Boolean) -> Unit,
    onRequestExportPng: (scale: Int, transparent: Boolean) -> Unit,
    onRequestExportSvg: (includeBg: Boolean) -> Unit,
    onRequestExportPdf: (allPages: Boolean) -> Unit,
    onRequestImportLibrary: () -> Unit,
) {
    BackHandler {
        if (state.openSheet != EditorSheet.NONE) {
            vm.setOpenSheet(EditorSheet.NONE)
        } else {
            onBack()
        }
    }

    var menuExpanded by remember { mutableStateOf(false) }
    var canvasWidthPx by remember { mutableFloatStateOf(900f) }
    var canvasHeightPx by remember { mutableFloatStateOf(1200f) }

    val page = state.document.activePage
    val selectedCells = remember(page.cells, state.selectedCellIds) {
        page.cells.filter { it.id in state.selectedCellIds }
    }

    fun viewportCenterWorld(): PointFData {
        val vp = state.viewport
        return PointFData(
            (canvasWidthPx / 2f - vp.offsetX) / vp.zoom,
            (canvasHeightPx / 2f - vp.offsetY) / vp.zoom,
        )
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("editor_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to workspace")
                    }
                },
                title = {
                    Column(
                        modifier = Modifier
                            .clickable { vm.openRenameDocument(true) }
                            .padding(end = 4.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = state.document.title,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            Spacer(Modifier.width(6.dp))
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(if (state.isDirty) DirtyAmber else SyncedGreen),
                            )
                        }
                        Text(
                            text = "${(state.viewport.zoom * 100).toInt()}% • ${page.name}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = { vm.undo() },
                        enabled = state.canUndo,
                        modifier = Modifier.testTag("editor_undo_button"),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Undo")
                    }
                    IconButton(
                        onClick = { vm.redo() },
                        enabled = state.canRedo,
                        modifier = Modifier.testTag("editor_redo_button"),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Redo, contentDescription = "Redo")
                    }
                    IconButton(
                        onClick = { vm.setOpenSheet(EditorSheet.LAYERS) },
                        modifier = Modifier.testTag("editor_layers_button"),
                    ) {
                        Icon(Icons.Outlined.Layers, contentDescription = "Manage layers")
                    }
                    Box {
                        IconButton(onClick = { menuExpanded = true }, modifier = Modifier.testTag("editor_menu_button")) {
                            Icon(Icons.Outlined.MoreVert, contentDescription = "More options")
                        }
                        DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                            DropdownMenuItem(
                                text = { Text("Save") },
                                leadingIcon = { Icon(Icons.Outlined.Save, null) },
                                onClick = {
                                    menuExpanded = false
                                    vm.saveToLinkedUri { vm.setOpenSheet(EditorSheet.SAVE_AS) }
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Save As (.drawio)…") },
                                leadingIcon = { Icon(Icons.Outlined.SaveAs, null) },
                                onClick = {
                                    menuExpanded = false
                                    vm.setOpenSheet(EditorSheet.SAVE_AS)
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Export PNG / SVG / PDF") },
                                leadingIcon = { Icon(Icons.Outlined.Download, null) },
                                onClick = {
                                    menuExpanded = false
                                    vm.setOpenSheet(EditorSheet.EXPORT)
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(if (settings.driveConnected) "Sync to Google Drive" else "Connect Google Drive") },
                                leadingIcon = { Icon(Icons.Outlined.CloudUpload, null) },
                                onClick = {
                                    menuExpanded = false
                                    vm.syncCurrentToDrive()
                                },
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("Fit to Screen") },
                                leadingIcon = { Icon(Icons.Outlined.FitScreen, null) },
                                onClick = {
                                    menuExpanded = false
                                    vm.fitToScreen(canvasWidthPx, canvasHeightPx)
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Cycle Grid (${settings.gridPattern.displayName})") },
                                leadingIcon = { Icon(Icons.Outlined.GridOn, null) },
                                onClick = {
                                    menuExpanded = false
                                    val next = when (settings.gridPattern) {
                                        GridPattern.DOTS -> GridPattern.LINES
                                        GridPattern.LINES -> GridPattern.NONE
                                        GridPattern.NONE -> GridPattern.DOTS
                                    }
                                    vm.setGridPattern(next)
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("View .drawio XML") },
                                leadingIcon = { Icon(Icons.Outlined.Code, null) },
                                onClick = {
                                    menuExpanded = false
                                    vm.setOpenSheet(EditorSheet.XML_SOURCE)
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Settings") },
                                leadingIcon = { Icon(Icons.Outlined.Settings, null) },
                                onClick = {
                                    menuExpanded = false
                                    onOpenSettings()
                                },
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                ),
            )
        },
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding()),
        ) {
            val isExpanded = maxWidth >= 840.dp

            Row(modifier = Modifier.fillMaxSize()) {
                // Docked Shape Library rail on tablets/foldables
                if (isExpanded) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        modifier = Modifier
                            .width(292.dp)
                            .fillMaxHeight(),
                    ) {
                        ShapeLibraryPanelContent(
                            pinnedLibraryIds = settings.pinnedLibraryIds,
                            customLibraries = customLibraries,
                            onInsertShape = { def -> vm.insertShape(def, viewportCenterWorld()) },
                            onInsertCustomItem = { item -> vm.insertCustomLibraryItem(item, viewportCenterWorld()) },
                            onOpenMoreShapes = { vm.setOpenSheet(EditorSheet.MORE_SHAPES) },
                            onImportCustomLibrary = onRequestImportLibrary,
                            modifier = Modifier.fillMaxSize().padding(top = 12.dp),
                        )
                    }
                    VerticalDivider()
                }

                // Main Canvas Area
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                ) {
                    DiagramCanvasView(
                        page = page,
                        selectedCellIds = state.selectedCellIds,
                        activeTool = state.activeTool,
                        viewport = state.viewport,
                        settings = settings,
                        smartGuides = state.smartGuides,
                        isDark = isDark,
                        onViewportChange = vm::updateViewport,
                        onSelectSingle = vm::selectSingle,
                        onSelectMultiple = vm::setSelection,
                        onEditLabel = vm::openLabelEditor,
                        onInsertTextAt = vm::insertTextAt,
                        onBeginDrag = vm::beginDragSnapshot,
                        onMoveLive = { dx, dy -> vm.moveSelectedLive(dx, dy, computeGuides = true) },
                        onResizeLive = vm::resizeVertexLive,
                        onFinishDrag = vm::finishDragCommit,
                        onCreateConnector = { sId, tId, sp, tp, exitA, entryA ->
                            vm.addConnector(sId, tId, sp, tp, exitA, entryA)
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .onSizeChanged {
                                canvasWidthPx = it.width.toFloat().coerceAtLeast(100f)
                                canvasHeightPx = it.height.toFloat().coerceAtLeast(100f)
                            },
                    )

                    // Contextual selection bar at top of canvas
                    androidx.compose.animation.AnimatedVisibility(
                        visible = selectedCells.isNotEmpty(),
                        enter = slideInVertically { -it } + fadeIn(),
                        exit = slideOutVertically { -it } + fadeOut(),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 10.dp),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            tonalElevation = 4.dp,
                            shadowElevation = 4.dp,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                IconButton(
                                    onClick = { selectedCells.firstOrNull()?.let { vm.openLabelEditor(it.id) } },
                                    modifier = Modifier.testTag("ctx_edit_label"),
                                ) {
                                    Icon(Icons.Outlined.Edit, contentDescription = "Edit text")
                                }
                                IconButton(
                                    onClick = { vm.setOpenSheet(EditorSheet.STYLE) },
                                    modifier = Modifier.testTag("ctx_style_inspector"),
                                ) {
                                    Icon(Icons.Outlined.Palette, contentDescription = "Open style inspector")
                                }
                                IconButton(
                                    onClick = { vm.duplicateSelected() },
                                    modifier = Modifier.testTag("ctx_duplicate"),
                                ) {
                                    Icon(Icons.Outlined.ContentCopy, contentDescription = "Duplicate selected")
                                }
                                IconButton(
                                    onClick = { vm.deleteSelected() },
                                    modifier = Modifier.testTag("ctx_delete"),
                                ) {
                                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete selected", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }

                    // Bottom floating tool capsule + multi-page tabs strip
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .navigationBarsPadding(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(
                                shape = RoundedCornerShape(28.dp),
                                tonalElevation = 5.dp,
                                shadowElevation = 6.dp,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    ToolButton(Icons.Rounded.NearMe, "Select", state.activeTool == EditorTool.SELECT) {
                                        vm.setTool(EditorTool.SELECT)
                                    }
                                    ToolButton(Icons.Rounded.PanTool, "Pan", state.activeTool == EditorTool.PAN) {
                                        vm.setTool(EditorTool.PAN)
                                    }
                                    ToolButton(Icons.Rounded.Timeline, "Connect", state.activeTool == EditorTool.CONNECT) {
                                        vm.setTool(EditorTool.CONNECT)
                                    }
                                    ToolButton(Icons.Rounded.TextFields, "Text", state.activeTool == EditorTool.TEXT) {
                                        vm.setTool(EditorTool.TEXT)
                                    }
                                }
                            }

                            if (!isExpanded) {
                                Spacer(Modifier.width(12.dp))
                                FloatingActionButton(
                                    onClick = { vm.setOpenSheet(EditorSheet.SHAPES) },
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.testTag("open_shapes_fab"),
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = "Add shape from library")
                                }
                            }
                        }

                        // Multi-Page Tab Bar
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.96f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            LazyRow(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                items(state.document.pages, key = { it.id }) { pg ->
                                    val active = pg.id == state.document.activePageId
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                                        modifier = Modifier
                                            .clickable {
                                                if (active) vm.openRenamePage(pg.id) else vm.switchPage(pg.id)
                                            }
                                            .testTag("page_tab_${pg.id}"),
                                    ) {
                                        Text(
                                            text = pg.name,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                        )
                                    }
                                }
                                item {
                                    IconButton(onClick = { vm.addPage() }, modifier = Modifier.testTag("add_page_button")) {
                                        Icon(Icons.Rounded.Add, contentDescription = "Add new page", modifier = Modifier.size(20.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                // Docked Style Inspector on tablets when an item is selected
                if (isExpanded && selectedCells.isNotEmpty()) {
                    VerticalDivider()
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        modifier = Modifier
                            .width(288.dp)
                            .fillMaxHeight(),
                    ) {
                        StyleInspectorContent(
                            selectedCells = selectedCells,
                            onUpdateVertexStyle = vm::updateSelectedVertexStyle,
                            onUpdateEdgeStyle = vm::updateSelectedEdgeStyle,
                            onUpdateLabel = vm::updateCellLabel,
                            onNudge = vm::nudgeSelected,
                            onBringFront = vm::bringSelectedToFront,
                            onSendBack = vm::sendSelectedToBack,
                            onDuplicate = vm::duplicateSelected,
                            onDelete = vm::deleteSelected,
                            modifier = Modifier.fillMaxSize().padding(14.dp),
                        )
                    }
                }
            }
        }
    }

    // ---- Modal Sheets & Dialogs ----
    when (state.openSheet) {
        EditorSheet.SHAPES -> ShapeLibrarySheet(
            pinnedLibraryIds = settings.pinnedLibraryIds,
            customLibraries = customLibraries,
            onInsertShape = { def ->
                vm.insertShape(def, viewportCenterWorld())
                vm.setOpenSheet(EditorSheet.NONE)
            },
            onInsertCustomItem = { item ->
                vm.insertCustomLibraryItem(item, viewportCenterWorld())
                vm.setOpenSheet(EditorSheet.NONE)
            },
            onOpenMoreShapes = { vm.setOpenSheet(EditorSheet.MORE_SHAPES) },
            onImportCustomLibrary = onRequestImportLibrary,
            onDismiss = { vm.setOpenSheet(EditorSheet.NONE) },
        )
        EditorSheet.MORE_SHAPES -> MoreShapesSheet(
            pinnedLibraryIds = settings.pinnedLibraryIds,
            customLibraries = customLibraries,
            onToggleLibrary = vm::togglePinnedLibrary,
            onDeleteCustomLibrary = vm::deleteCustomLibrary,
            onImportCustomLibrary = onRequestImportLibrary,
            onDismiss = { vm.setOpenSheet(EditorSheet.SHAPES) },
        )
        EditorSheet.STYLE -> StyleInspectorSheet(
            selectedCells = selectedCells,
            onUpdateVertexStyle = vm::updateSelectedVertexStyle,
            onUpdateEdgeStyle = vm::updateSelectedEdgeStyle,
            onUpdateLabel = vm::updateCellLabel,
            onNudge = vm::nudgeSelected,
            onBringFront = vm::bringSelectedToFront,
            onSendBack = vm::sendSelectedToBack,
            onDuplicate = vm::duplicateSelected,
            onDelete = {
                vm.deleteSelected()
                vm.setOpenSheet(EditorSheet.NONE)
            },
            onDismiss = { vm.setOpenSheet(EditorSheet.NONE) },
        )
        EditorSheet.LAYERS -> LayersSheet(
            layers = page.layers,
            activeLayerId = state.activeLayerId,
            onSelectActive = vm::setActiveLayer,
            onAddLayer = { vm.addLayer() },
            onToggleVisible = vm::toggleLayerVisibility,
            onToggleLock = vm::toggleLayerLock,
            onReorder = vm::reorderLayer,
            onDelete = vm::deleteLayer,
            onDismiss = { vm.setOpenSheet(EditorSheet.NONE) },
        )
        EditorSheet.EXPORT -> ExportSheet(
            pageCount = state.document.pages.size,
            defaultScale = settings.defaultExportScale,
            isBusy = state.isBusy,
            onSavePng = onRequestExportPng,
            onSharePng = { scale, tr -> vm.sharePng(scale, tr) },
            onSaveSvg = onRequestExportSvg,
            onShareSvg = { bg -> vm.shareSvg(bg) },
            onSavePdf = onRequestExportPdf,
            onDismiss = { vm.setOpenSheet(EditorSheet.NONE) },
        )
        EditorSheet.SAVE_AS -> SaveAsSheet(
            title = state.document.title,
            defaultCompressed = settings.defaultCompressed,
            driveConnected = settings.driveConnected,
            onSaveLocal = onRequestSaveAs,
            onShareXml = { comp -> vm.shareDrawioXml(comp) },
            onSaveDrive = { vm.syncCurrentToDrive() },
            onDismiss = { vm.setOpenSheet(EditorSheet.NONE) },
        )
        EditorSheet.XML_SOURCE -> XmlSourceDialog(
            xmlContent = remember(state.document) { vm.currentXmlSource(compressed = false) },
            onDismiss = { vm.setOpenSheet(EditorSheet.NONE) },
        )
        else -> Unit
    }

    state.editingLabelCellId?.let { id ->
        val current = page.cells.firstOrNull { it.id == id }
        SimpleTextInputDialog(
            title = "Edit Label",
            initialValue = current?.value.orEmpty(),
            label = "Text (use --- for UML/ER divider)",
            multiline = true,
            onConfirm = { vm.updateCellLabel(id, it) },
            onDismiss = { vm.openLabelEditor(null) },
        )
    }

    state.renamingPageId?.let { pid ->
        val pg = state.document.pages.firstOrNull { it.id == pid }
        if (pg != null) {
            SimpleTextInputDialog(
                title = "Rename Page",
                initialValue = pg.name,
                label = "Page name",
                onConfirm = { vm.renamePage(pid, it) },
                onDismiss = { vm.openRenamePage(null) },
            )
        }
    }

    if (state.renameDocumentDialogOpen) {
        SimpleTextInputDialog(
            title = "Rename Diagram",
            initialValue = state.document.title,
            label = "Diagram title",
            onConfirm = { vm.renameDocument(it) },
            onDismiss = { vm.openRenameDocument(false) },
        )
    }
}

@Composable
private fun ToolButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .size(48.dp)
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
            .testTag("tool_${label.lowercase()}"),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = label, modifier = Modifier.size(21.dp))
        }
    }
}
