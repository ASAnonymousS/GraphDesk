package com.example.ui.editor

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.ViewSidebar
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material.icons.rounded.PanTool
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.model.AppSettings
import com.example.core.model.CanvasBgStyle
import com.example.core.model.DiagramCell
import com.example.core.model.DiagramFileFormat
import com.example.core.model.EdgeCell
import com.example.core.model.EditorTool
import com.example.core.model.GridPattern
import com.example.core.model.PointFData
import com.example.core.model.StylusTool
import com.example.core.model.VertexCell
import com.example.core.shapes.ShapeVectorRenderer
import com.example.ui.theme.DirtyAmber
import com.example.ui.theme.SyncedGreen
import com.example.viewmodel.EditorSheet
import com.example.viewmodel.EditorUiState
import com.example.viewmodel.GraphDeskViewModel
import com.example.viewmodel.ParsedCustomLibrary
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun EditorScreen(
    state: EditorUiState,
    settings: AppSettings,
    customLibraries: List<ParsedCustomLibrary>,
    isDark: Boolean,
    vm: GraphDeskViewModel,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onConnectDrive: () -> Unit = {},
    onRequestSaveAs: (compressed: Boolean) -> Unit,
    onRequestExportPng: (scale: Int, transparent: Boolean) -> Unit,
    onRequestExportSvg: (includeBg: Boolean) -> Unit,
    onRequestExportPdf: (allPages: Boolean) -> Unit,
    onRequestExportFormat: (format: DiagramFileFormat) -> Unit,
    onRequestImportLibrary: () -> Unit,
) {
    var lastBackRevealTime by remember { mutableLongStateOf(0L) }
    var showGridStyleDialog by remember { mutableStateOf(false) }
    var unlockCandidate by remember { mutableStateOf<DiagramCell?>(null) }
    val isDarkCanvas = isDark && settings.canvasBgStyle != CanvasBgStyle.PAPER
    val sourceExt = (state.record?.sourceExtension ?: "gdesk").trim().trimStart('.').ifBlank { "gdesk" }

    // Auto-hide top name bar and bottom pages bar after 5 seconds
    LaunchedEffect(state.isFullscreen) {
        if (!state.isFullscreen) {
            delay(5000L)
            vm.setFullscreen(true)
        }
    }

    // Automatic full-screen double-back gesture:
    // 1st Back reveals top bar & page selector; 2nd Back within 5s closes the diagram.
    BackHandler {
        val now = System.currentTimeMillis()
        when {
            state.openSheet != EditorSheet.NONE -> vm.setOpenSheet(EditorSheet.NONE)
            state.editingTableCell != null -> vm.closeTableCellEditor()
            showGridStyleDialog -> showGridStyleDialog = false
            state.isFullscreen -> {
                vm.setFullscreen(false)
                lastBackRevealTime = now
                vm.notifyToast("Press back again within 5s to close diagram")
            }
            now - lastBackRevealTime < 5000L -> onBack()
            else -> {
                lastBackRevealTime = now
                vm.setFullscreen(true)
            }
        }
    }

    val density = LocalDensity.current
    var menuExpanded by remember { mutableStateOf(false) }
    var canvasWidthPx by remember { mutableFloatStateOf(900f) }
    var canvasHeightPx by remember { mutableFloatStateOf(1200f) }
    var leftSidebarWidthDp by remember { mutableFloatStateOf(256f) }
    var rightSidebarWidthDp by remember { mutableFloatStateOf(280f) }
    var pageMenuForId by remember { mutableStateOf<String?>(null) }

    val page = state.document.activePage
    val selectedCells = remember(page.cells, state.selectedCellIds) {
        page.cells.filter { it.id in state.selectedCellIds }
    }
    val lockedCells = remember(page.cells) {
        page.cells.filter { (it is VertexCell && it.locked) || (it is EdgeCell && it.locked) }
    }
    val allSelectedLocked = selectedCells.isNotEmpty() && selectedCells.all {
        (it is VertexCell && it.locked) || (it is EdgeCell && it.locked)
    }

    fun viewportCenterWorld(): PointFData {
        val vp = state.viewport
        return PointFData(
            (canvasWidthPx / 2f - vp.offsetX) / vp.zoom,
            (canvasHeightPx / 2f - vp.offsetY) / vp.zoom,
        )
    }

    val overflowMenu: @Composable (Boolean) -> Unit = { compact ->
        DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
            if (compact) {
                DropdownMenuItem(
                    text = { Text("Shapes Library") },
                    onClick = {
                        menuExpanded = false
                        vm.setOpenSheet(EditorSheet.SHAPES)
                    },
                )
                DropdownMenuItem(
                    text = { Text("Layers") },
                    onClick = {
                        menuExpanded = false
                        vm.setOpenSheet(EditorSheet.LAYERS)
                    },
                )
                HorizontalDivider()
            }
            DropdownMenuItem(
                text = { Text("Save") },
                onClick = {
                    menuExpanded = false
                    vm.saveToLinkedUri { onRequestSaveAs(settings.defaultCompressed) }
                },
            )
            DropdownMenuItem(
                text = { Text("Save As (.$sourceExt)…") },
                onClick = {
                    menuExpanded = false
                    vm.setOpenSheet(EditorSheet.SAVE_AS)
                },
            )
            DropdownMenuItem(
                text = { Text("Export") },
                onClick = {
                    menuExpanded = false
                    vm.setOpenSheet(EditorSheet.EXPORT)
                },
            )
            DropdownMenuItem(
                text = {
                    Text(
                        when {
                            settings.driveConnected && settings.driveAccessToken.isNotBlank() -> "Sync to Google Drive"
                            settings.driveConnected -> "Switch Google Account"
                            else -> "Link Google Account"
                        }
                    )
                },
                onClick = {
                    menuExpanded = false
                    if (settings.driveConnected && settings.driveAccessToken.isNotBlank()) {
                        vm.syncCurrentToDrive()
                    } else {
                        onConnectDrive()
                    }
                },
            )
            HorizontalDivider()
            DropdownMenuItem(
                text = { Text(if (settings.stylusModeEnabled) "Disable S-Pen Mode" else "Enable S-Pen Mode") },
                onClick = {
                    menuExpanded = false
                    vm.setStylusModeEnabled(!settings.stylusModeEnabled)
                },
            )
            DropdownMenuItem(
                text = { Text("Fit to Screen") },
                onClick = {
                    menuExpanded = false
                    vm.fitToScreen(canvasWidthPx, canvasHeightPx)
                },
            )
            DropdownMenuItem(
                text = { Text("Grid Style (${settings.gridPattern.displayName})…") },
                onClick = {
                    menuExpanded = false
                    showGridStyleDialog = true
                },
            )
            DropdownMenuItem(
                text = { Text("View .drawio XML") },
                onClick = {
                    menuExpanded = false
                    vm.setOpenSheet(EditorSheet.XML_SOURCE)
                },
            )
            DropdownMenuItem(
                text = { Text("Settings") },
                onClick = {
                    menuExpanded = false
                    onOpenSettings()
                },
            )
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isExpanded = maxWidth >= 840.dp
        val isCompact = maxWidth < 600.dp

        Column(modifier = Modifier.fillMaxSize()) {
            // 1. Top Bar on the SAME layer above the canvas box so sidebars never overlap the file name
            AnimatedVisibility(
                visible = !state.isFullscreen,
                enter = slideInVertically { -it } + fadeIn(),
                exit = slideOutVertically { -it } + fadeOut(),
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    shadowElevation = 3.dp,
                ) {
                    TopAppBar(
                        windowInsets = WindowInsets(0, 0, 0, 0),
                        modifier = Modifier.statusBarsPadding(),
                        navigationIcon = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = onBack, modifier = Modifier.testTag("editor_back_button")) {
                                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to workspace")
                                }
                                if (!isCompact) {
                                    IconButton(
                                        onClick = {
                                            if (isExpanded) vm.toggleLeftSidebar()
                                            else vm.setOpenSheet(EditorSheet.SHAPES)
                                        },
                                        modifier = Modifier.testTag("editor_toggle_shapes_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.ViewSidebar,
                                            contentDescription = if (state.showLeftSidebar) "Hide shape library" else "Show shape library",
                                            tint = if (state.showLeftSidebar) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.scale(scaleX = -1f, scaleY = 1f),
                                        )
                                    }
                                }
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
                                        softWrap = false,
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
                                    text = page.name,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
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
                            if (!isCompact) {
                                IconButton(
                                    onClick = { vm.setOpenSheet(EditorSheet.LAYERS) },
                                    modifier = Modifier.testTag("editor_layers_button"),
                                ) {
                                    Icon(Icons.Outlined.Layers, contentDescription = "Manage layers")
                                }
                            }
                            Box {
                                IconButton(onClick = { menuExpanded = true }, modifier = Modifier.testTag("editor_menu_button")) {
                                    Icon(Icons.Outlined.MoreVert, contentDescription = "More options")
                                }
                                overflowMenu(isCompact)
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            titleContentColor = MaterialTheme.colorScheme.onSurface,
                            navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
                            actionIconContentColor = MaterialTheme.colorScheme.onSurface,
                        ),
                    )
                }
            }

            // 2. Main Canvas Region (sidebars overlay canvas without shifting it, and never overlap top/bottom bars)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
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
                    onEditTableCell = vm::openTableCellEditor,
                    onInsertTextAt = { pt -> vm.insertTextAt(pt, isDarkCanvas = isDarkCanvas) },
                    onBeginDrag = vm::beginDragSnapshot,
                    onMoveLive = { dx, dy -> vm.moveSelectedLive(dx, dy, computeGuides = true) },
                    onResizeLive = vm::resizeVertexLive,
                    onRotateLive = vm::rotateVertexLive,
                    onUpdate1DEndpointsLive = vm::update1DEndpointsLive,
                    onUpdateBraceApexLive = vm::updateBraceApexLive,
                    onUpdateEdgeWaypointsLive = vm::updateEdgeWaypointsLive,
                    onUpdateEdgeLabelOffsetLive = vm::updateEdgeLabelOffsetLive,
                    onFinishDrag = vm::finishDragCommit,
                    onCreateConnector = { sId, tId, sp, tp, exitA, entryA ->
                        vm.addConnector(sId, tId, sp, tp, exitA, entryA)
                    },
                    onReattachEdge = vm::reattachEdgeEndpoint,
                    onLongPressLockedCell = { cell -> unlockCandidate = cell },
                    modifier = Modifier
                        .fillMaxSize()
                        .onSizeChanged {
                            canvasWidthPx = it.width.toFloat().coerceAtLeast(100f)
                            canvasHeightPx = it.height.toFloat().coerceAtLeast(100f)
                        },
                )

                // Overlay Left Shape Library Sidebar on Tablets
                androidx.compose.animation.AnimatedVisibility(
                    visible = isExpanded && state.showLeftSidebar,
                    enter = slideInHorizontally { -it } + fadeIn(),
                    exit = slideOutHorizontally { -it } + fadeOut(),
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .fillMaxHeight()
                        .then(if (state.isFullscreen) Modifier.statusBarsPadding() else Modifier),
                ) {
                    Row(modifier = Modifier.fillMaxHeight()) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.97f),
                            shadowElevation = 6.dp,
                            modifier = Modifier
                                .width(leftSidebarWidthDp.dp)
                                .fillMaxHeight(),
                        ) {
                            ShapeLibraryPanelContent(
                                pinnedLibraryIds = settings.pinnedLibraryIds,
                                customLibraries = customLibraries,
                                whiteBackground = settings.shapeLibraryWhiteBg,
                                isDark = isDark,
                                onInsertShape = { def -> vm.insertShape(def, viewportCenterWorld(), isDarkCanvas = isDarkCanvas) },
                                onInsertCustomItem = { item -> vm.insertCustomLibraryItem(item, viewportCenterWorld()) },
                                onOpenMoreShapes = { vm.setOpenSheet(EditorSheet.MORE_SHAPES) },
                                onImportCustomLibrary = onRequestImportLibrary,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(top = 8.dp),
                            )
                        }
                        VerticalResizeHandle { deltaPx ->
                            val deltaDp = with(density) { deltaPx.toDp().value }
                            leftSidebarWidthDp = (leftSidebarWidthDp + deltaDp).coerceIn(180f, 440f)
                        }
                    }
                }

                // Overlay Right Style Inspector Sidebar on Tablets
                androidx.compose.animation.AnimatedVisibility(
                    visible = isExpanded && selectedCells.isNotEmpty(),
                    enter = slideInHorizontally { it } + fadeIn(),
                    exit = slideOutHorizontally { it } + fadeOut(),
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .fillMaxHeight()
                        .then(if (state.isFullscreen) Modifier.statusBarsPadding().padding(top = 64.dp) else Modifier),
                ) {
                    Row(modifier = Modifier.fillMaxHeight()) {
                        VerticalResizeHandle { deltaPx ->
                            val deltaDp = with(density) { deltaPx.toDp().value }
                            rightSidebarWidthDp = (rightSidebarWidthDp - deltaDp).coerceIn(220f, 440f)
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.97f),
                            shadowElevation = 6.dp,
                            modifier = Modifier
                                .width(rightSidebarWidthDp.dp)
                                .fillMaxHeight(),
                        ) {
                            StyleInspectorContent(
                                selectedCells = selectedCells,
                                onUpdateVertexStyle = vm::updateSelectedVertexStyle,
                                onUpdateEdgeStyle = vm::updateSelectedEdgeStyle,
                                onUpdateLabel = vm::updateCellLabel,
                                onSetGeometry = vm::setSelectedVertexGeometry,
                                onResetEdgeBend = vm::resetEdgeWaypoints,
                                onResetEdgeLabel = vm::resetEdgeLabelOffset,
                                onBringFront = vm::bringSelectedToFront,
                                onSendBack = vm::sendSelectedToBack,
                                onToggleLock = vm::toggleLockSelected,
                                onDuplicate = vm::duplicateSelected,
                                onDelete = vm::deleteSelected,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(12.dp),
                            )
                        }
                    }
                }

                // Top Floating Row (drawn AFTER sidebars so Hide Sidebar & Layers are always visible in fullscreen)
                Column(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .then(if (state.isFullscreen) Modifier.statusBarsPadding() else Modifier)
                        .padding(top = 10.dp, start = 10.dp, end = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (state.isFullscreen) {
                        val sidebarButtonStartDp by animateDpAsState(
                            targetValue = if (isExpanded && state.showLeftSidebar) (leftSidebarWidthDp + 14f).dp else 0.dp,
                            label = "sidebar_toggle_slide",
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(start = sidebarButtonStartDp),
                            ) {
                                TranslucentCircleButton(
                                    icon = Icons.Outlined.ViewSidebar,
                                    contentDescription = if (state.showLeftSidebar) "Hide shape library" else "Show shape library",
                                    active = isExpanded && state.showLeftSidebar,
                                    flipHorizontal = true,
                                    onClick = {
                                        if (isExpanded) vm.toggleLeftSidebar()
                                        else vm.setOpenSheet(EditorSheet.SHAPES)
                                    },
                                    testTag = "fs_shapes_button",
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                TranslucentCircleButton(
                                    icon = Icons.Outlined.Layers,
                                    contentDescription = "Manage layers",
                                    onClick = { vm.setOpenSheet(EditorSheet.LAYERS) },
                                    testTag = "fs_layers_button",
                                )
                                TranslucentCircleButton(
                                    icon = Icons.AutoMirrored.Rounded.Undo,
                                    contentDescription = "Undo",
                                    enabled = state.canUndo,
                                    onClick = { vm.undo() },
                                )
                                TranslucentCircleButton(
                                    icon = Icons.AutoMirrored.Rounded.Redo,
                                    contentDescription = "Redo",
                                    enabled = state.canRedo,
                                    onClick = { vm.redo() },
                                )
                                Box {
                                    TranslucentCircleButton(
                                        icon = Icons.Outlined.MoreVert,
                                        contentDescription = "More options",
                                        onClick = { menuExpanded = true },
                                    )
                                    overflowMenu(isCompact)
                                }
                            }
                        }
                    }

                    // Primary Tools Capsule + Contextual Selection Actions
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            shape = RoundedCornerShape(28.dp),
                            tonalElevation = 4.dp,
                            shadowElevation = 4.dp,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                if (settings.stylusModeEnabled) {
                                    ToolButton(Icons.Rounded.NearMe, "Pen Select", settings.stylusTool == StylusTool.SELECT) {
                                        vm.setStylusTool(StylusTool.SELECT)
                                    }
                                    ToolButton(Icons.Rounded.PanTool, "Pen Pan", settings.stylusTool == StylusTool.PAN) {
                                        vm.setStylusTool(StylusTool.PAN)
                                    }
                                    ToolButton(Icons.Rounded.Timeline, "Pen Connect", settings.stylusTool == StylusTool.CONNECT) {
                                        vm.setStylusTool(StylusTool.CONNECT)
                                    }
                                } else {
                                    ToolButton(Icons.Rounded.NearMe, "Select", state.activeTool == EditorTool.SELECT) {
                                        vm.setTool(EditorTool.SELECT)
                                    }
                                    ToolButton(Icons.Rounded.PanTool, "Pan", state.activeTool == EditorTool.PAN) {
                                        vm.setTool(EditorTool.PAN)
                                    }
                                    ToolButton(Icons.Rounded.Timeline, "Connect", state.activeTool == EditorTool.CONNECT) {
                                        vm.setTool(EditorTool.CONNECT)
                                    }
                                }
                            }
                        }

                        AnimatedVisibility(
                            visible = selectedCells.isNotEmpty(),
                            enter = slideInVertically { -it } + fadeIn(),
                            exit = slideOutVertically { -it } + fadeOut(),
                        ) {
                            Surface(
                                shape = RoundedCornerShape(24.dp),
                                tonalElevation = 4.dp,
                                shadowElevation = 4.dp,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    IconButton(
                                        onClick = {
                                            val first = selectedCells.firstOrNull() ?: return@IconButton
                                            if (first is VertexCell && ShapeVectorRenderer.isTableShape(first.style.shapeKey)) {
                                                vm.openTableCellEditor(first.id, 0, 0)
                                            } else {
                                                vm.openLabelEditor(first.id)
                                            }
                                        },
                                        modifier = Modifier.testTag("ctx_edit_label"),
                                    ) {
                                        Icon(Icons.Outlined.Edit, contentDescription = "Edit text")
                                    }
                                    if (!isExpanded) {
                                        IconButton(
                                            onClick = { vm.setOpenSheet(EditorSheet.STYLE) },
                                            modifier = Modifier.testTag("ctx_style_inspector"),
                                        ) {
                                            Icon(Icons.Outlined.Palette, contentDescription = "Open style inspector")
                                        }
                                    }
                                    IconButton(
                                        onClick = { vm.toggleLockSelected() },
                                        modifier = Modifier.testTag("ctx_toggle_lock"),
                                    ) {
                                        Icon(
                                            imageVector = if (allSelectedLocked) Icons.Outlined.LockOpen else Icons.Outlined.Lock,
                                            contentDescription = if (allSelectedLocked) "Unlock selected" else "Lock selected",
                                        )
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
                    }
                }

                // Compact phone/portrait Add Shape FAB
                androidx.compose.animation.AnimatedVisibility(
                    visible = !isExpanded && !state.isFullscreen,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 16.dp, bottom = 16.dp),
                ) {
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

            // 3. Bottom Multi-Page Tab Bar on the SAME layer below the canvas box
            AnimatedVisibility(
                visible = !state.isFullscreen,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut(),
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding(),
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
                            Box {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                                    contentColor = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(14.dp))
                                        .combinedClickable(
                                            onClick = {
                                                if (active) vm.openRenamePage(pg.id) else vm.switchPage(pg.id)
                                            },
                                            onLongClick = { pageMenuForId = pg.id },
                                        )
                                        .testTag("page_tab_${pg.id}"),
                                ) {
                                    Text(
                                        text = pg.name,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    )
                                }
                                DropdownMenu(
                                    expanded = pageMenuForId == pg.id,
                                    onDismissRequest = { pageMenuForId = null },
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Rename") },
                                        leadingIcon = { Icon(Icons.Outlined.Edit, null) },
                                        onClick = {
                                            pageMenuForId = null
                                            vm.openRenamePage(pg.id)
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Duplicate") },
                                        leadingIcon = { Icon(Icons.Outlined.ContentCopy, null) },
                                        onClick = {
                                            pageMenuForId = null
                                            vm.switchPage(pg.id)
                                            vm.duplicateActivePage()
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Delete") },
                                        leadingIcon = { Icon(Icons.Outlined.DeleteOutline, null) },
                                        enabled = state.document.pages.size > 1,
                                        onClick = {
                                            pageMenuForId = null
                                            vm.deletePage(pg.id)
                                        },
                                    )
                                }
                            }
                        }
                        item {
                            IconButton(onClick = { vm.addPage() }, modifier = Modifier.testTag("add_page_button")) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = "Add new page",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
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
            whiteBackground = settings.shapeLibraryWhiteBg,
            isDark = isDark,
            onInsertShape = { def ->
                vm.insertShape(def, viewportCenterWorld(), isDarkCanvas = isDarkCanvas)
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
            onSetGeometry = vm::setSelectedVertexGeometry,
            onResetEdgeBend = vm::resetEdgeWaypoints,
            onResetEdgeLabel = vm::resetEdgeLabelOffset,
            onBringFront = vm::bringSelectedToFront,
            onSendBack = vm::sendSelectedToBack,
            onToggleLock = vm::toggleLockSelected,
            onDuplicate = vm::duplicateSelected,
            onDelete = {
                vm.deleteSelected()
                vm.setOpenSheet(EditorSheet.NONE)
            },
            onDismiss = { vm.setOpenSheet(EditorSheet.NONE) },
        )
        EditorSheet.LAYERS -> LayersSheet(
            layers = page.layers,
            lockedCells = lockedCells,
            activeLayerId = state.activeLayerId,
            onSelectActive = vm::setActiveLayer,
            onAddLayer = { vm.addLayer() },
            onToggleVisible = vm::toggleLayerVisibility,
            onToggleLock = vm::toggleLayerLock,
            onReorder = vm::reorderLayer,
            onDelete = vm::deleteLayer,
            onUnlockCell = vm::unlockCell,
            onUnlockAllCells = vm::unlockAllCells,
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
            onSaveFormat = onRequestExportFormat,
            onShareFormat = { fmt -> vm.shareFormat(fmt) },
            onDismiss = { vm.setOpenSheet(EditorSheet.NONE) },
        )
        EditorSheet.SAVE_AS -> SaveAsSheet(
            title = state.document.title,
            sourceExtension = sourceExt,
            defaultCompressed = settings.defaultCompressed,
            driveConnected = settings.driveConnected,
            onSaveLocal = onRequestSaveAs,
            onShareXml = { comp -> vm.shareDrawioXml(comp) },
            onSaveDrive = {
                if (settings.driveConnected && settings.driveAccessToken.isNotBlank()) {
                    vm.syncCurrentToDrive()
                } else {
                    vm.setOpenSheet(EditorSheet.NONE)
                    onConnectDrive()
                }
            },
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

    // Editable 3x3 Table Cell Dialog
    state.editingTableCell?.let { ref ->
        val tableCell = page.cells.filterIsInstance<VertexCell>().firstOrNull { it.id == ref.cellId }
        if (tableCell != null) {
            TableCellEditorDialog(
                initialRow = ref.row,
                initialCol = ref.col,
                rawValue = tableCell.value,
                onSaveCell = { r, c, txt -> vm.updateTableCellText(ref.cellId, r, c, txt) },
                onDismiss = { vm.closeTableCellEditor() },
            )
        }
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

    if (showGridStyleDialog) {
        AlertDialog(
            onDismissRequest = { showGridStyleDialog = false },
            title = { Text("Grid Style") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    GridPattern.entries.forEach { pattern ->
                        val label = when (pattern) {
                            GridPattern.DOTS -> "Dots"
                            GridPattern.LINES -> "Lines"
                            GridPattern.NONE -> "Blank"
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    vm.setGridPattern(pattern)
                                    showGridStyleDialog = false
                                }
                                .padding(horizontal = 4.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = settings.gridPattern == pattern,
                                onClick = {
                                    vm.setGridPattern(pattern)
                                    showGridStyleDialog = false
                                },
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(label, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showGridStyleDialog = false }) { Text("Close") }
            },
        )
    }

    unlockCandidate?.let { lockedCell ->
        AlertDialog(
            onDismissRequest = { unlockCandidate = null },
            title = { Text("Unlock Object?") },
            text = {
                val labelPreview = lockedCell.value.takeIf { it.isNotBlank() }?.let { " (“$it”)" } ?: ""
                Text("This object$labelPreview is locked. Unlock it to move, resize, or edit it?")
            },
            confirmButton = {
                Button(
                    onClick = {
                        vm.unlockCell(lockedCell.id)
                        vm.selectSingle(lockedCell.id)
                        unlockCandidate = null
                    },
                    modifier = Modifier.testTag("confirm_unlock_cell_button"),
                ) {
                    Text("Unlock")
                }
            },
            dismissButton = {
                TextButton(onClick = { unlockCandidate = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun TableCellEditorDialog(
    initialRow: Int,
    initialCol: Int,
    rawValue: String,
    onSaveCell: (row: Int, col: Int, text: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val grid = remember(rawValue) { ShapeVectorRenderer.parseTableCells(rawValue, 3, 3) }
    var selRow by remember { mutableStateOf(initialRow) }
    var selCol by remember { mutableStateOf(initialCol) }
    var draft by remember(selRow, selCol, rawValue) { mutableStateOf(grid[selRow][selCol]) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Table Cell (R${selRow + 1}, C${selCol + 1})") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Interactive 3x3 cell switcher
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (r in 0..2) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            for (c in 0..2) {
                                val selected = r == selRow && c == selCol
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(40.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(
                                            if (selected) MaterialTheme.colorScheme.primaryContainer
                                            else MaterialTheme.colorScheme.surfaceContainerLow
                                        )
                                        .border(
                                            width = if (selected) 2.dp else 1.dp,
                                            color = if (selected) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.outlineVariant,
                                            shape = RoundedCornerShape(8.dp),
                                        )
                                        .clickable {
                                            if (draft != grid[selRow][selCol]) {
                                                onSaveCell(selRow, selCol, draft)
                                            }
                                            selRow = r
                                            selCol = c
                                        }
                                        .padding(horizontal = 6.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = grid[r][c].ifBlank { "R${r + 1}C${c + 1}" },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (grid[r][c].isBlank()) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                        else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    label = { Text("Cell text (Row ${selRow + 1}, Column ${selCol + 1})") },
                    singleLine = false,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth().testTag("table_cell_input"),
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                onSaveCell(selRow, selCol, draft)
                onDismiss()
            }) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}

@Composable
private fun VerticalResizeHandle(onDragDeltaPx: (Float) -> Unit) {
    Box(
        modifier = Modifier
            .width(12.dp)
            .fillMaxHeight()
            .background(MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.90f))
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, dragAmount ->
                    change.consume()
                    onDragDeltaPx(dragAmount)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(36.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(MaterialTheme.colorScheme.outlineVariant),
        )
    }
}

@Composable
private fun TranslucentCircleButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    active: Boolean = false,
    enabled: Boolean = true,
    flipHorizontal: Boolean = false,
    onClick: () -> Unit,
    testTag: String? = null,
) {
    Surface(
        shape = CircleShape,
        color = if (active) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.90f)
        else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f),
        contentColor = when {
            !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
            active -> MaterialTheme.colorScheme.onPrimaryContainer
            else -> MaterialTheme.colorScheme.onSurface
        },
        shadowElevation = 2.dp,
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                modifier = Modifier
                    .size(20.dp)
                    .then(if (flipHorizontal) Modifier.scale(scaleX = -1f, scaleY = 1f) else Modifier),
            )
        }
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
        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.0f),
        contentColor = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .size(48.dp)
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
            .testTag("tool_${label.lowercase().replace(' ', '_')}"),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = label, modifier = Modifier.size(20.dp))
        }
    }
}
