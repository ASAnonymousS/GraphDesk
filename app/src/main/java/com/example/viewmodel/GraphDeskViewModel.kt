package com.example.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.model.AppSettings
import com.example.core.model.CanvasBgStyle
import com.example.core.model.CellStyle
import com.example.core.model.CustomLibraryItem
import com.example.core.model.DiagramCell
import com.example.core.model.DiagramFileFormat
import com.example.core.model.DiagramFormatCodec
import com.example.core.model.DiagramLayer
import com.example.core.model.DiagramPage
import com.example.core.model.EdgeCell
import com.example.core.model.EdgeStyle
import com.example.core.model.EditorTool
import com.example.core.model.GridPattern
import com.example.core.model.MxDocument
import com.example.core.model.MxFileCodec
import com.example.core.model.MxStyleParser
import com.example.core.model.PointFData
import com.example.core.model.StylusTool
import com.example.core.model.SyncState
import com.example.core.model.ThemeMode
import com.example.core.model.VertexCell
import com.example.core.model.newCellId
import com.example.core.shapes.ExportManager
import com.example.core.shapes.ShapeCatalog
import com.example.core.shapes.ShapeDef
import com.example.core.shapes.ShapeVectorRenderer
import com.example.core.shapes.SvgExporter
import com.example.data.DiagramRecord
import com.example.data.DriveDiagramFile
import com.example.data.FolderRecord
import com.example.data.GoogleDriveClient
import com.example.data.GraphDeskDatabase
import com.example.data.GraphDeskRepository
import com.example.data.SettingsStore
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.round

class GraphDeskViewModel(application: Application) : AndroidViewModel(application) {

    private val db = GraphDeskDatabase.getInstance(application)
    private val repository = GraphDeskRepository(application, db)
    val settingsStore = SettingsStore(application)
    private val driveClient = GoogleDriveClient()

    private val _screen = MutableStateFlow(AppScreen.HUB)
    val screen: StateFlow<AppScreen> = _screen.asStateFlow()

    private val _hubFilter = MutableStateFlow(HubFilter.ALL)
    val hubFilter: StateFlow<HubFilter> = _hubFilter.asStateFlow()

    private val _hubSearch = MutableStateFlow("")
    val hubSearch: StateFlow<String> = _hubSearch.asStateFlow()

    private val _editor = MutableStateFlow(EditorUiState())
    val editor: StateFlow<EditorUiState> = _editor.asStateFlow()

    private val _drive = MutableStateFlow(DriveUiState())
    val drive: StateFlow<DriveUiState> = _drive.asStateFlow()

    private val _snackbar = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbar = _snackbar.asSharedFlow()

    val settings: StateFlow<AppSettings> = settingsStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    val diagrams: StateFlow<List<DiagramRecord>> = repository.diagramsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val customLibraries: StateFlow<List<ParsedCustomLibrary>> = repository.customLibrariesFlow
        .map { records ->
            records.map { rec ->
                val items = runCatching { MxFileCodec.parseCustomLibrary(rec.rawXml) }.getOrDefault(emptyList())
                ParsedCustomLibrary(id = rec.id, name = rec.name, items = items)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _selectedFolderId = MutableStateFlow<String?>(null)
    val selectedFolderId: StateFlow<String?> = _selectedFolderId.asStateFlow()

    val folders: StateFlow<List<FolderRecord>> = repository.foldersFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val undoStack = ArrayDeque<MxDocument>()
    private val redoStack = ArrayDeque<MxDocument>()
    private var autosaveJob: Job? = null
    private var lastDeletedCells: List<DiagramCell> = emptyList()
    private var snappedGuideX = false
    private var snappedGuideY = false

    init {
        viewModelScope.launch { repository.seedTemplatesIfNeeded() }
    }

    // ---- Navigation & Hub ----

    fun navigateTo(target: AppScreen) {
        _screen.value = target
    }

    fun setHubFilter(filter: HubFilter) {
        _hubFilter.value = filter
    }

    fun setHubSearch(query: String) {
        _hubSearch.value = query
    }

    fun openNewDiagram(title: String = "Untitled Diagram") {
        viewModelScope.launch {
            val (rec, doc) = repository.createBlankDiagram(title)
            loadIntoEditor(rec, doc, markDirty = false)
        }
    }

    fun openDiagramRecord(record: DiagramRecord) {
        viewModelScope.launch {
            if (record.isTemplate) {
                val (copy, doc) = repository.duplicateFromTemplate(record)
                loadIntoEditor(copy, doc, markDirty = false)
                emitToast("Created copy from template")
            } else {
                val doc = runCatching {
                    MxFileCodec.decode(record.autosaveXml, fallbackTitle = record.title)
                }.getOrElse {
                    emitToast("Could not parse diagram XML.")
                    return@launch
                }
                loadIntoEditor(record, doc, markDirty = false)
            }
        }
    }

    fun openSafDocument(uri: Uri) {
        viewModelScope.launch {
            runCatching { repository.openFromSafUri(uri) }
                .onSuccess { (rec, doc) ->
                    loadIntoEditor(rec, doc, markDirty = false)
                    emitToast("Opened ${rec.title}")
                }
                .onFailure {
                    emitToast("Could not open file. Unsupported or corrupted diagram format.")
                }
        }
    }

    fun toggleFavorite(record: DiagramRecord) {
        viewModelScope.launch { repository.toggleFavorite(record) }
    }

    fun deleteDiagram(record: DiagramRecord) {
        viewModelScope.launch {
            repository.deleteRecord(record.id)
            emitToast("Removed ${record.title}")
        }
    }

    private fun loadIntoEditor(record: DiagramRecord, doc: MxDocument, markDirty: Boolean) {
        undoStack.clear()
        redoStack.clear()
        val firstLayer = doc.activePage.layers.firstOrNull()?.id ?: "1"
        _editor.value = EditorUiState(
            record = record,
            document = doc,
            activeLayerId = firstLayer,
            selectedCellIds = emptySet(),
            activeTool = EditorTool.SELECT,
            viewport = CanvasViewport(offsetX = 40f, offsetY = 48f, zoom = 0.95f),
            canUndo = false,
            canRedo = false,
            isDirty = markDirty,
            openSheet = EditorSheet.NONE,
            isFullscreen = true,
            showLeftSidebar = true,
        )
        _screen.value = AppScreen.EDITOR
    }

    // ---- Editor Tools & Sheets ----

    fun setTool(tool: EditorTool) {
        _editor.update { it.copy(activeTool = tool) }
    }

    fun setSelectedFolder(folderId: String?) {
        _selectedFolderId.value = folderId
    }

    fun createFolder(name: String) {
        viewModelScope.launch {
            val f = repository.createFolder(name)
            emitToast("Created folder “${f.name}”")
        }
    }

    fun renameFolder(folderId: String, name: String) {
        viewModelScope.launch { repository.renameFolder(folderId, name) }
    }

    fun deleteFolder(folderId: String) {
        viewModelScope.launch {
            repository.deleteFolder(folderId)
            if (_selectedFolderId.value == folderId) _selectedFolderId.value = null
            emitToast("Removed folder (diagrams moved to All)")
        }
    }

    fun moveDiagramToFolder(diagramId: String, folderId: String?) {
        viewModelScope.launch {
            repository.moveDiagramToFolder(diagramId, folderId)
            emitToast(if (folderId == null) "Moved out of folder" else "Moved to folder")
        }
    }

    fun setFullscreen(fullscreen: Boolean) {
        _editor.update { if (it.isFullscreen == fullscreen) it else it.copy(isFullscreen = fullscreen) }
    }

    fun notifyToast(message: String) {
        emitToast(message)
    }

    fun toggleLeftSidebar() {
        _editor.update { it.copy(showLeftSidebar = !it.showLeftSidebar) }
    }

    fun setOpenSheet(sheet: EditorSheet) {
        _editor.update { it.copy(openSheet = sheet) }
    }

    fun updateViewport(viewport: CanvasViewport) {
        val safeZoom = if (viewport.zoom.isFinite() && viewport.zoom > 0f) viewport.zoom else _editor.value.viewport.zoom
        _editor.update { it.copy(viewport = viewport.copy(zoom = safeZoom)) }
    }

    fun fitToScreen(canvasWidthPx: Float, canvasHeightPx: Float) {
        val page = _editor.value.document.activePage
        val bounds = ShapeVectorRenderer.computePageBounds(page, margin = 48f)
        val zx = canvasWidthPx / bounds.width.coerceAtLeast(1f)
        val zy = canvasHeightPx / bounds.height.coerceAtLeast(1f)
        val rawZoom = minOf(zx, zy)
        val zoom = if (rawZoom.isFinite() && rawZoom > 0f) rawZoom else 1f
        val ox = (canvasWidthPx - bounds.width * zoom) / 2f - bounds.left * zoom
        val oy = (canvasHeightPx - bounds.height * zoom) / 2f - bounds.top * zoom
        _editor.update { it.copy(viewport = CanvasViewport(ox, oy, zoom)) }
    }

    fun selectSingle(cellId: String?) {
        _editor.update {
            it.copy(selectedCellIds = if (cellId == null) emptySet() else setOf(cellId))
        }
    }

    fun setSelection(ids: Set<String>) {
        _editor.update { it.copy(selectedCellIds = ids) }
    }

    fun openLabelEditor(cellId: String?) {
        _editor.update { it.copy(editingLabelCellId = cellId) }
    }

    fun openTableCellEditor(cellId: String, row: Int, col: Int) {
        _editor.update { it.copy(editingTableCell = TableCellRef(cellId, row.coerceIn(0, 2), col.coerceIn(0, 2))) }
    }

    fun closeTableCellEditor() {
        _editor.update { it.copy(editingTableCell = null) }
    }

    fun updateTableCellText(cellId: String, row: Int, col: Int, text: String) {
        commitMutation { doc ->
            doc.updatePage(doc.activePageId) { page ->
                page.copy(
                    cells = page.cells.map { c ->
                        if (c is VertexCell && c.id == cellId) {
                            val grid = ShapeVectorRenderer.parseTableCells(c.value, 3, 3)
                            grid[row.coerceIn(0, 2)][col.coerceIn(0, 2)] = text
                            c.copy(value = ShapeVectorRenderer.serializeTableCells(grid))
                        } else c
                    }
                )
            }
        }
    }

    fun openRenameDocument(open: Boolean) {
        _editor.update { it.copy(renameDocumentDialogOpen = open) }
    }

    fun renameDocument(newTitle: String) {
        val clean = newTitle.trim().ifEmpty { return }
        commitMutation { doc -> doc.copy(title = clean) }
        _editor.update { it.copy(renameDocumentDialogOpen = false) }
    }

    // ---- Undo / Redo & Mutation Pipeline ----

    private fun pushUndoSnapshot() {
        undoStack.addLast(_editor.value.document)
        if (undoStack.size > 50) undoStack.removeFirst()
        redoStack.clear()
    }

    fun commitMutation(recordUndo: Boolean = true, transform: (MxDocument) -> MxDocument) {
        if (recordUndo) pushUndoSnapshot()
        val updated = transform(_editor.value.document)
        _editor.update {
            it.copy(
                document = updated,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                isDirty = true,
            )
        }
        scheduleAutosave()
    }

    fun undo() {
        if (undoStack.isEmpty()) return
        redoStack.addLast(_editor.value.document)
        val prev = undoStack.removeLast()
        _editor.update {
            it.copy(
                document = prev,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                isDirty = true,
                selectedCellIds = emptySet(),
            )
        }
        scheduleAutosave()
    }

    fun redo() {
        if (redoStack.isEmpty()) return
        undoStack.addLast(_editor.value.document)
        val next = redoStack.removeLast()
        _editor.update {
            it.copy(
                document = next,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                isDirty = true,
                selectedCellIds = emptySet(),
            )
        }
        scheduleAutosave()
    }

    private fun scheduleAutosave() {
        autosaveJob?.cancel()
        autosaveJob = viewModelScope.launch {
            delay(500L)
            val state = _editor.value
            val rec = state.record ?: return@launch
            val saved = repository.saveAutosave(
                record = rec,
                document = state.document,
                compressed = settings.value.defaultCompressed,
                markPendingDrive = settings.value.driveAutoSync && rec.driveFileId != null,
            )
            _editor.update { it.copy(record = saved) }
        }
    }

    // ---- Shape & Cell Operations ----

    fun insertShape(shape: ShapeDef, worldCenter: PointFData, isDarkCanvas: Boolean = false) {
        val activeLayer = ensureWritableLayer()
        val x = snapValue(worldCenter.x - shape.defaultWidth / 2f)
        val y = snapValue(worldCenter.y - shape.defaultHeight / 2f)
        val isTextShape = shape.key == "text" || shape.key == "heading"
        val baseStyle = shape.toCellStyle()
        val cell = VertexCell(
            id = newCellId("v"),
            parentId = activeLayer,
            // Shapes stay blank except Text / Heading which use "Text" in opposite contrast color
            value = if (isTextShape) "Text" else "",
            x = x,
            y = y,
            width = shape.defaultWidth,
            height = shape.defaultHeight,
            style = if (isTextShape) {
                baseStyle.copy(fontColor = if (isDarkCanvas) "#FFFFFF" else "#0F172A")
            } else {
                baseStyle
            },
        )
        commitMutation { doc ->
            doc.updatePage(doc.activePageId) { p -> p.copy(cells = p.cells + cell) }
        }
        _editor.update { it.copy(selectedCellIds = setOf(cell.id), activeTool = EditorTool.SELECT) }
    }

    fun insertCustomLibraryItem(item: CustomLibraryItem, worldCenter: PointFData) {
        val activeLayer = ensureWritableLayer()
        val cell = VertexCell(
            id = newCellId("v"),
            parentId = activeLayer,
            value = item.title,
            x = snapValue(worldCenter.x - item.width / 2f),
            y = snapValue(worldCenter.y - item.height / 2f),
            width = item.width,
            height = item.height,
            style = MxStyleParser.toCellStyle(item.style),
        )
        commitMutation { doc ->
            doc.updatePage(doc.activePageId) { p -> p.copy(cells = p.cells + cell) }
        }
        _editor.update { it.copy(selectedCellIds = setOf(cell.id), activeTool = EditorTool.SELECT) }
    }

    fun insertTextAt(worldPos: PointFData, isDarkCanvas: Boolean = false) {
        val textDef = ShapeCatalog.findByKey("text") ?: return
        insertShape(textDef, worldPos, isDarkCanvas = isDarkCanvas)
        val newId = _editor.value.selectedCellIds.firstOrNull()
        if (newId != null) openLabelEditor(newId)
    }

    fun addConnector(
        sourceId: String?,
        targetId: String?,
        sourcePoint: PointFData,
        targetPoint: PointFData,
        exitAnchor: PointFData? = null,
        entryAnchor: PointFData? = null,
    ) {
        val activeLayer = ensureWritableLayer()
        val edge = EdgeCell(
            id = newCellId("e"),
            parentId = activeLayer,
            sourceId = sourceId,
            targetId = targetId,
            sourcePoint = sourcePoint,
            targetPoint = targetPoint,
            exitX = exitAnchor?.x,
            exitY = exitAnchor?.y,
            entryX = entryAnchor?.x,
            entryY = entryAnchor?.y,
            style = EdgeStyle(),
        )
        commitMutation { doc ->
            doc.updatePage(doc.activePageId) { p -> p.copy(cells = p.cells + edge) }
        }
        _editor.update { it.copy(selectedCellIds = setOf(edge.id)) }
    }

    fun updateCellLabel(cellId: String, label: String) {
        commitMutation { doc ->
            doc.updatePage(doc.activePageId) { page ->
                page.copy(
                    cells = page.cells.map { c ->
                        when {
                            c.id == cellId && c is VertexCell -> c.copy(value = label)
                            c.id == cellId && c is EdgeCell -> c.copy(value = label)
                            else -> c
                        }
                    }
                )
            }
        }
        _editor.update { it.copy(editingLabelCellId = null) }
    }

    fun reattachEdgeEndpoint(
        edgeId: String,
        isSourceEnd: Boolean,
        newNodeId: String?,
        point: PointFData,
        anchor: PointFData?,
    ) {
        commitMutation { doc ->
            doc.updatePage(doc.activePageId) { page ->
                page.copy(
                    cells = page.cells.map { c ->
                        if (c is EdgeCell && c.id == edgeId) {
                            if (isSourceEnd) {
                                c.copy(
                                    sourceId = newNodeId,
                                    sourcePoint = point,
                                    exitX = anchor?.x,
                                    exitY = anchor?.y,
                                )
                            } else {
                                c.copy(
                                    targetId = newNodeId,
                                    targetPoint = point,
                                    entryX = anchor?.x,
                                    entryY = anchor?.y,
                                )
                            }
                        } else c
                    }
                )
            }
        }
    }

    fun setSelectedVertexGeometry(
        x: Float? = null,
        y: Float? = null,
        width: Float? = null,
        height: Float? = null,
        rotation: Float? = null,
    ) {
        val selected = _editor.value.selectedCellIds
        if (selected.isEmpty()) return
        commitMutation { doc ->
            doc.updatePage(doc.activePageId) { page ->
                page.copy(
                    cells = page.cells.map { c ->
                        if (c is VertexCell && c.id in selected) {
                            c.copy(
                                x = x ?: c.x,
                                y = y ?: c.y,
                                width = (width ?: c.width).coerceAtLeast(0.1f),
                                height = (height ?: c.height).coerceAtLeast(0.1f),
                                rotation = rotation ?: c.rotation,
                            )
                        } else c
                    }
                )
            }
        }
    }

    fun beginDragSnapshot() {
        snappedGuideX = false
        snappedGuideY = false
        pushUndoSnapshot()
    }

    fun moveSelectedLive(dx: Float, dy: Float, computeGuides: Boolean) {
        val state = _editor.value
        val selected = state.selectedCellIds
        if (selected.isEmpty()) return
        val locked = state.document.activePage.lockedLayerIds()
        val guides = mutableListOf<SmartGuideLine>()
        val otherVertices = state.document.activePage.cells.filterIsInstance<VertexCell>()
            .filter { it.id !in selected && it.parentId !in locked }

        var hitGX = false
        var hitGY = false

        val updatedDoc = state.document.updatePage(state.document.activePageId) { page ->
            page.copy(
                cells = page.cells.map { cell ->
                    if (cell is VertexCell && cell.id in selected && cell.parentId !in locked && !cell.locked) {
                        var nx = cell.x + dx
                        var ny = cell.y + dy
                        if (computeGuides && settings.value.smartGuides && selected.size == 1) {
                            val myCx = nx + cell.width / 2f
                            val myCy = ny + cell.height / 2f
                            otherVertices.forEach { other ->
                                val oCx = other.x + other.width / 2f
                                val oCy = other.y + other.height / 2f
                                if (!hitGX && abs(myCx - oCx) < 8f) {
                                    nx = oCx - cell.width / 2f
                                    guides.add(SmartGuideLine(true, oCx))
                                    hitGX = true
                                }
                                if (!hitGY && abs(myCy - oCy) < 8f) {
                                    ny = oCy - cell.height / 2f
                                    guides.add(SmartGuideLine(false, oCy))
                                    hitGY = true
                                }
                            }
                        }
                        val actualDx = nx - cell.x
                        val actualDy = ny - cell.y
                        val movedStyle = if (cell.style.lineP1 != null && cell.style.lineP2 != null) {
                            val p1 = cell.style.lineP1
                            val p2 = cell.style.lineP2
                            cell.style.copy(
                                lineP1 = PointFData(p1.x + actualDx, p1.y + actualDy),
                                lineP2 = PointFData(p2.x + actualDx, p2.y + actualDy),
                            )
                        } else cell.style
                        cell.copy(x = nx, y = ny, style = movedStyle)
                    } else cell
                }
            )
        }
        snappedGuideX = hitGX
        snappedGuideY = hitGY
        _editor.update { it.copy(document = updatedDoc, smartGuides = guides, isDirty = true) }
    }

    fun finishDragCommit() {
        val state = _editor.value
        val snap = settings.value.snapToGrid
        // Preserve exact smart-guide center alignment; never overwrite center-aligned X/Y by snapping left edge!
        val finalDoc = if (snap) {
            state.document.updatePage(state.document.activePageId) { page ->
                page.copy(
                    cells = page.cells.map { cell ->
                        if (cell is VertexCell && cell.id in state.selectedCellIds && cell.style.lineP1 == null) {
                            cell.copy(
                                x = if (snappedGuideX) cell.x else snapValue(cell.x),
                                y = if (snappedGuideY) cell.y else snapValue(cell.y),
                            )
                        } else cell
                    }
                )
            }
        } else state.document
        snappedGuideX = false
        snappedGuideY = false
        _editor.update {
            it.copy(
                document = finalDoc,
                smartGuides = emptyList(),
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                isDirty = true,
            )
        }
        scheduleAutosave()
    }

    fun resizeVertexLive(cellId: String, newX: Float, newY: Float, newW: Float, newH: Float) {
        val updated = _editor.value.document.updatePage(_editor.value.document.activePageId) { page ->
            page.copy(
                cells = page.cells.map { c ->
                    if (c is VertexCell && c.id == cellId) {
                        c.copy(
                            x = newX,
                            y = newY,
                            width = newW.coerceAtLeast(0.1f),
                            height = newH.coerceAtLeast(0.1f),
                        )
                    } else c
                }
            )
        }
        _editor.update { it.copy(document = updated, isDirty = true) }
    }

    fun rotateVertexLive(cellId: String, rotationDeg: Float) {
        val updated = _editor.value.document.updatePage(_editor.value.document.activePageId) { page ->
            page.copy(
                cells = page.cells.map { c ->
                    if (c is VertexCell && c.id == cellId) {
                        c.copy(rotation = rotationDeg)
                    } else c
                }
            )
        }
        _editor.update { it.copy(document = updated, isDirty = true) }
    }

    fun update1DEndpointsLive(cellId: String, p1: PointFData, p2: PointFData) {
        val minX = minOf(p1.x, p2.x)
        val minY = minOf(p1.y, p2.y)
        val w = abs(p2.x - p1.x).coerceAtLeast(0.1f)
        val h = abs(p2.y - p1.y).coerceAtLeast(0.1f)
        val updated = _editor.value.document.updatePage(_editor.value.document.activePageId) { page ->
            page.copy(
                cells = page.cells.map { c ->
                    if (c is VertexCell && c.id == cellId) {
                        c.copy(
                            x = minX,
                            y = minY,
                            width = w,
                            height = h,
                            rotation = 0f,
                            style = c.style.copy(lineP1 = p1, lineP2 = p2),
                        )
                    } else c
                }
            )
        }
        _editor.update { it.copy(document = updated, isDirty = true) }
    }

    fun updateBraceApexLive(cellId: String, apex: Float) {
        val clamped = apex.coerceIn(0.12f, 0.88f)
        val updated = _editor.value.document.updatePage(_editor.value.document.activePageId) { page ->
            page.copy(
                cells = page.cells.map { c ->
                    if (c is VertexCell && c.id == cellId) {
                        c.copy(style = c.style.copy(braceApex = clamped))
                    } else c
                }
            )
        }
        _editor.update { it.copy(document = updated, isDirty = true) }
    }

    fun updateEdgeWaypointsLive(edgeId: String, waypoints: List<PointFData>) {
        val updated = _editor.value.document.updatePage(_editor.value.document.activePageId) { page ->
            page.copy(
                cells = page.cells.map { c ->
                    if (c is EdgeCell && c.id == edgeId) {
                        c.copy(waypoints = waypoints)
                    } else c
                }
            )
        }
        _editor.update { it.copy(document = updated, isDirty = true) }
    }

    fun resetEdgeWaypoints(edgeId: String) {
        commitMutation { doc ->
            doc.updatePage(doc.activePageId) { page ->
                page.copy(
                    cells = page.cells.map { c ->
                        if (c is EdgeCell && c.id == edgeId) c.copy(waypoints = emptyList()) else c
                    }
                )
            }
        }
    }

    fun updateEdgeLabelOffsetLive(edgeId: String, offsetX: Float, offsetY: Float) {
        val updated = _editor.value.document.updatePage(_editor.value.document.activePageId) { page ->
            page.copy(
                cells = page.cells.map { c ->
                    if (c is EdgeCell && c.id == edgeId) {
                        c.copy(labelOffsetX = offsetX, labelOffsetY = offsetY)
                    } else c
                }
            )
        }
        _editor.update { it.copy(document = updated, isDirty = true) }
    }

    fun resetEdgeLabelOffset(edgeId: String) {
        commitMutation { doc ->
            doc.updatePage(doc.activePageId) { page ->
                page.copy(
                    cells = page.cells.map { c ->
                        if (c is EdgeCell && c.id == edgeId) c.copy(labelOffsetX = 0f, labelOffsetY = 0f) else c
                    }
                )
            }
        }
    }

    fun updateSelectedVertexStyle(transform: (CellStyle) -> CellStyle) {
        val selected = _editor.value.selectedCellIds
        if (selected.isEmpty()) return
        commitMutation { doc ->
            doc.updatePage(doc.activePageId) { page ->
                page.copy(
                    cells = page.cells.map { c ->
                        if (c is VertexCell && c.id in selected) c.copy(style = transform(c.style)) else c
                    }
                )
            }
        }
    }

    fun updateSelectedEdgeStyle(transform: (EdgeStyle) -> EdgeStyle) {
        val selected = _editor.value.selectedCellIds
        if (selected.isEmpty()) return
        commitMutation { doc ->
            doc.updatePage(doc.activePageId) { page ->
                page.copy(
                    cells = page.cells.map { c ->
                        if (c is EdgeCell && c.id in selected) c.copy(style = transform(c.style)) else c
                    }
                )
            }
        }
    }

    fun toggleLockSelected() {
        val selected = _editor.value.selectedCellIds
        if (selected.isEmpty()) return
        val page = _editor.value.document.activePage
        val selectedCells = page.cells.filter { it.id in selected }
        val shouldLock = selectedCells.any { c ->
            when (c) {
                is VertexCell -> !c.locked
                is EdgeCell -> !c.locked
            }
        }
        commitMutation { doc ->
            doc.updatePage(doc.activePageId) { p ->
                p.copy(
                    cells = p.cells.map { c ->
                        when {
                            c.id in selected && c is VertexCell -> c.copy(locked = shouldLock)
                            c.id in selected && c is EdgeCell -> c.copy(locked = shouldLock)
                            else -> c
                        }
                    }
                )
            }
        }
        if (shouldLock) {
            _editor.update { it.copy(selectedCellIds = emptySet()) }
            emitToast("Locked ${selectedCells.size} object(s). Unlock from Layers.")
        } else {
            emitToast("Unlocked ${selectedCells.size} object(s)")
        }
    }

    fun unlockCell(cellId: String) {
        commitMutation { doc ->
            doc.updatePage(doc.activePageId) { p ->
                p.copy(
                    cells = p.cells.map { c ->
                        when {
                            c.id == cellId && c is VertexCell -> c.copy(locked = false)
                            c.id == cellId && c is EdgeCell -> c.copy(locked = false)
                            else -> c
                        }
                    }
                )
            }
        }
    }

    fun unlockAllCells() {
        commitMutation { doc ->
            doc.updatePage(doc.activePageId) { p ->
                p.copy(
                    cells = p.cells.map { c ->
                        when (c) {
                            is VertexCell -> if (c.locked) c.copy(locked = false) else c
                            is EdgeCell -> if (c.locked) c.copy(locked = false) else c
                        }
                    }
                )
            }
        }
        emitToast("Unlocked all objects on page")
    }

    fun duplicateSelected() {
        val selected = _editor.value.selectedCellIds
        if (selected.isEmpty()) return
        val newIds = mutableSetOf<String>()
        commitMutation { doc ->
            doc.updatePage(doc.activePageId) { page ->
                val copies = page.cells.filterIsInstance<VertexCell>()
                    .filter { it.id in selected }
                    .map { v ->
                        val nid = newCellId("v")
                        newIds.add(nid)
                        v.copy(id = nid, x = v.x + 28f, y = v.y + 28f)
                    }
                page.copy(cells = page.cells + copies)
            }
        }
        if (newIds.isNotEmpty()) _editor.update { it.copy(selectedCellIds = newIds) }
    }

    fun deleteSelected() {
        val selected = _editor.value.selectedCellIds
        if (selected.isEmpty()) return
        val page = _editor.value.document.activePage
        val unlockedSelected = page.cells.filter { c ->
            c.id in selected && !when (c) {
                is VertexCell -> c.locked
                is EdgeCell -> c.locked
            }
        }.map { it.id }.toSet()
        if (unlockedSelected.isEmpty()) {
            emitToast("Selected object(s) are locked. Unlock in Layers first.")
            return
        }
        lastDeletedCells = page.cells.filter { c ->
            c.id in unlockedSelected || (c is EdgeCell && (c.sourceId in unlockedSelected || c.targetId in unlockedSelected))
        }
        commitMutation { doc ->
            doc.updatePage(doc.activePageId) { p ->
                p.copy(
                    cells = p.cells.filterNot { c ->
                        c.id in unlockedSelected || (c is EdgeCell && (c.sourceId in unlockedSelected || c.targetId in unlockedSelected))
                    }
                )
            }
        }
        _editor.update { it.copy(selectedCellIds = emptySet()) }
        emitToast("Deleted ${lastDeletedCells.size} item(s). Tap Undo to restore.")
    }

    fun bringSelectedToFront() {
        val selected = _editor.value.selectedCellIds
        if (selected.isEmpty()) return
        commitMutation { doc ->
            doc.updatePage(doc.activePageId) { page ->
                val rest = page.cells.filterNot { it.id in selected }
                val moved = page.cells.filter { it.id in selected }
                page.copy(cells = rest + moved)
            }
        }
    }

    fun sendSelectedToBack() {
        val selected = _editor.value.selectedCellIds
        if (selected.isEmpty()) return
        commitMutation { doc ->
            doc.updatePage(doc.activePageId) { page ->
                val rest = page.cells.filterNot { it.id in selected }
                val moved = page.cells.filter { it.id in selected }
                page.copy(cells = moved + rest)
            }
        }
    }

    // ---- Pages ----

    fun switchPage(pageId: String) {
        val doc = _editor.value.document
        if (doc.pages.none { it.id == pageId }) return
        val nextDoc = doc.copy(activePageId = pageId)
        val firstLayer = nextDoc.activePage.layers.firstOrNull()?.id ?: "1"
        _editor.update { it.copy(document = nextDoc, activeLayerId = firstLayer, selectedCellIds = emptySet()) }
    }

    fun addPage() {
        val num = _editor.value.document.pages.size + 1
        val newPage = DiagramPage(id = newCellId("page"), name = "Page-$num")
        commitMutation { doc -> doc.copy(pages = doc.pages + newPage, activePageId = newPage.id) }
        _editor.update { it.copy(activeLayerId = "1", selectedCellIds = emptySet()) }
    }

    fun duplicateActivePage() {
        val src = _editor.value.document.activePage
        val clone = src.copy(id = newCellId("page"), name = "${src.name} Copy")
        commitMutation { doc -> doc.copy(pages = doc.pages + clone, activePageId = clone.id) }
    }

    fun openRenamePage(pageId: String?) {
        _editor.update { it.copy(renamingPageId = pageId) }
    }

    fun renamePage(pageId: String, newName: String) {
        val clean = newName.trim().ifEmpty { return }
        commitMutation { doc -> doc.updatePage(pageId) { it.copy(name = clean) } }
        _editor.update { it.copy(renamingPageId = null) }
    }

    fun deletePage(pageId: String) {
        val pages = _editor.value.document.pages
        if (pages.size <= 1) {
            emitToast("Cannot delete the only page.")
            return
        }
        val remaining = pages.filterNot { it.id == pageId }
        val nextActive = if (_editor.value.document.activePageId == pageId) remaining.first().id else _editor.value.document.activePageId
        commitMutation { doc -> doc.copy(pages = remaining, activePageId = nextActive) }
        _editor.update { it.copy(selectedCellIds = emptySet()) }
    }

    // ---- Layers ----

    fun setActiveLayer(layerId: String) {
        _editor.update { it.copy(activeLayerId = layerId) }
    }

    fun addLayer(name: String? = null) {
        val count = _editor.value.document.activePage.layers.size + 1
        val layer = DiagramLayer(id = newCellId("layer"), name = name?.ifBlank { null } ?: "Layer $count")
        commitMutation { doc ->
            doc.updatePage(doc.activePageId) { p -> p.copy(layers = p.layers + layer) }
        }
        _editor.update { it.copy(activeLayerId = layer.id) }
    }

    fun toggleLayerVisibility(layerId: String) {
        commitMutation { doc ->
            doc.updatePage(doc.activePageId) { p ->
                p.copy(layers = p.layers.map { if (it.id == layerId) it.copy(visible = !it.visible) else it })
            }
        }
    }

    fun toggleLayerLock(layerId: String) {
        commitMutation { doc ->
            doc.updatePage(doc.activePageId) { p ->
                p.copy(layers = p.layers.map { if (it.id == layerId) it.copy(locked = !it.locked) else it })
            }
        }
    }

    fun deleteLayer(layerId: String) {
        val page = _editor.value.document.activePage
        if (page.layers.size <= 1) {
            emitToast("At least one layer is required.")
            return
        }
        val remaining = page.layers.filterNot { it.id == layerId }
        val fallbackId = remaining.first().id
        commitMutation { doc ->
            doc.updatePage(doc.activePageId) { p ->
                p.copy(
                    layers = remaining,
                    cells = p.cells.filterNot { it.parentId == layerId },
                )
            }
        }
        if (_editor.value.activeLayerId == layerId) _editor.update { it.copy(activeLayerId = fallbackId) }
    }

    fun reorderLayer(layerId: String, moveUp: Boolean) {
        commitMutation { doc ->
            doc.updatePage(doc.activePageId) { p ->
                val list = p.layers.toMutableList()
                val idx = list.indexOfFirst { it.id == layerId }
                if (idx < 0) return@updatePage p
                val target = if (moveUp) idx + 1 else idx - 1
                if (target !in list.indices) return@updatePage p
                val item = list.removeAt(idx)
                list.add(target, item)
                p.copy(layers = list)
            }
        }
    }

    // ---- Save & Export ----

    fun currentXmlSource(compressed: Boolean = false): String =
        MxFileCodec.encode(_editor.value.document, compressed = compressed)

    fun saveToLinkedUri(onNeedsSaveAs: () -> Unit) {
        val rec = _editor.value.record ?: return
        val uriStr = rec.safUri
        if (uriStr.isNullOrBlank()) {
            onNeedsSaveAs()
            return
        }
        viewModelScope.launch {
            runCatching {
                val fmt = DiagramFormatCodec.formatFromExtension(rec.sourceExtension)
                val bytes = DiagramFormatCodec.exportToBytes(
                    _editor.value.document,
                    fmt,
                    compressedXml = settings.value.defaultCompressed,
                )
                repository.writeToSafUri(Uri.parse(uriStr), bytes)
                val updated = repository.saveAutosave(rec, _editor.value.document, settings.value.defaultCompressed)
                _editor.update { it.copy(record = updated, isDirty = false) }
            }.onSuccess {
                emitToast("Saved to ${rec.title}.${rec.sourceExtension}")
            }.onFailure {
                emitToast("Save failed. Try Save As to choose a new location.")
            }
        }
    }

    fun saveAsToUri(uri: Uri, compressed: Boolean, formatOverride: DiagramFileFormat? = null) {
        val rec = _editor.value.record ?: return
        viewModelScope.launch {
            runCatching {
                val fmt = formatOverride ?: DiagramFormatCodec.formatFromExtension(rec.sourceExtension)
                val bytes = DiagramFormatCodec.exportToBytes(
                    _editor.value.document,
                    fmt,
                    compressedXml = compressed,
                )
                repository.writeToSafUri(uri, bytes)
                val xml = MxFileCodec.encode(_editor.value.document, compressed = compressed)
                val updated = rec.copy(
                    safUri = uri.toString(),
                    sourceExtension = fmt.extension,
                    title = _editor.value.document.title,
                    autosaveXml = xml,
                    modifiedAt = System.currentTimeMillis(),
                )
                repository.upsertRecord(updated)
                _editor.update { it.copy(record = updated, isDirty = false, openSheet = EditorSheet.NONE) }
                fmt.extension
            }.onSuccess { ext ->
                emitToast("Saved .$ext file offline")
            }.onFailure {
                emitToast("Failed to write file.")
            }
        }
    }

    fun exportPngToUri(uri: Uri, scale: Int, transparent: Boolean) {
        viewModelScope.launch {
            _editor.update { it.copy(isBusy = true) }
            runCatching {
                val bytes = ExportManager.renderPngBytes(_editor.value.document.activePage, scale, transparent)
                repository.writeToSafUri(uri, bytes)
            }.onSuccess {
                emitToast("Exported PNG image")
                _editor.update { it.copy(openSheet = EditorSheet.NONE) }
            }.onFailure { emitToast("PNG export failed.") }
            _editor.update { it.copy(isBusy = false) }
        }
    }

    fun sharePng(scale: Int, transparent: Boolean) {
        viewModelScope.launch {
            _editor.update { it.copy(isBusy = true) }
            runCatching {
                val bytes = ExportManager.renderPngBytes(_editor.value.document.activePage, scale, transparent)
                val name = "${ExportManager.sanitizeFileName(_editor.value.document.title)}.png"
                ExportManager.shareBytes(getApplication(), name, "image/png", bytes)
            }.onFailure { emitToast("Could not share PNG.") }
            _editor.update { it.copy(isBusy = false) }
        }
    }

    fun exportSvgToUri(uri: Uri, includeBg: Boolean) {
        viewModelScope.launch {
            runCatching {
                val svg = SvgExporter.exportPage(_editor.value.document.activePage, includeBg)
                repository.writeToSafUri(uri, svg.toByteArray(Charsets.UTF_8))
            }.onSuccess {
                emitToast("Exported SVG vector")
                _editor.update { it.copy(openSheet = EditorSheet.NONE) }
            }.onFailure { emitToast("SVG export failed.") }
        }
    }

    fun shareSvg(includeBg: Boolean) {
        viewModelScope.launch {
            runCatching {
                val svg = SvgExporter.exportPage(_editor.value.document.activePage, includeBg)
                val name = "${ExportManager.sanitizeFileName(_editor.value.document.title)}.svg"
                ExportManager.shareBytes(getApplication(), name, "image/svg+xml", svg.toByteArray(Charsets.UTF_8))
            }.onFailure { emitToast("Could not share SVG.") }
        }
    }

    fun exportPdfToUri(uri: Uri, allPages: Boolean) {
        viewModelScope.launch {
            _editor.update { it.copy(isBusy = true) }
            runCatching {
                getApplication<Application>().contentResolver.openOutputStream(uri, "wt")?.use { out ->
                    ExportManager.writePdf(_editor.value.document, allPages, out)
                } ?: error("Output stream unavailable")
            }.onSuccess {
                emitToast("Exported PDF document")
                _editor.update { it.copy(openSheet = EditorSheet.NONE) }
            }.onFailure { emitToast("PDF export failed.") }
            _editor.update { it.copy(isBusy = false) }
        }
    }

    fun shareDrawioXml(compressed: Boolean) {
        viewModelScope.launch {
            val rec = _editor.value.record
            val fmt = DiagramFormatCodec.formatFromExtension(rec?.sourceExtension)
            runCatching {
                val bytes = DiagramFormatCodec.exportToBytes(_editor.value.document, fmt, compressedXml = compressed)
                val name = "${ExportManager.sanitizeFileName(_editor.value.document.title)}.${fmt.extension}"
                ExportManager.shareBytes(getApplication(), name, fmt.mimeType, bytes)
            }.onFailure { emitToast("Could not share .${fmt.extension} file.") }
        }
    }

    fun exportFormatToUri(
        uri: Uri,
        format: DiagramFileFormat,
        compressedXml: Boolean = settings.value.defaultCompressed,
        includeSvgBg: Boolean = true,
    ) {
        viewModelScope.launch {
            _editor.update { it.copy(isBusy = true) }
            runCatching {
                val bytes = DiagramFormatCodec.exportToBytes(_editor.value.document, format, compressedXml, includeSvgBg)
                repository.writeToSafUri(uri, bytes)
            }.onSuccess {
                emitToast("Exported ${format.label}")
                _editor.update { it.copy(openSheet = EditorSheet.NONE) }
            }.onFailure {
                emitToast("Failed to export ${format.label}.")
            }
            _editor.update { it.copy(isBusy = false) }
        }
    }

    fun shareFormat(
        format: DiagramFileFormat,
        compressedXml: Boolean = settings.value.defaultCompressed,
        includeSvgBg: Boolean = true,
    ) {
        viewModelScope.launch {
            _editor.update { it.copy(isBusy = true) }
            runCatching {
                val bytes = DiagramFormatCodec.exportToBytes(_editor.value.document, format, compressedXml, includeSvgBg)
                val name = "${ExportManager.sanitizeFileName(_editor.value.document.title)}.${format.extension}"
                ExportManager.shareBytes(getApplication(), name, format.mimeType, bytes)
            }.onFailure { emitToast("Could not share ${format.label}.") }
            _editor.update { it.copy(isBusy = false) }
        }
    }

    // ---- Custom Shape Libraries ----

    fun importCustomLibrary(uri: Uri) {
        viewModelScope.launch {
            runCatching { repository.importCustomLibraryFromUri(uri) }
                .onSuccess { emitToast("Imported ${it.itemCount} shapes from ${it.name}") }
                .onFailure { emitToast(it.message ?: "Invalid <mxlibrary> XML file.") }
        }
    }

    fun deleteCustomLibrary(id: String) {
        viewModelScope.launch {
            repository.deleteCustomLibrary(id)
            emitToast("Removed custom library")
        }
    }

    // ---- Settings ----

    fun setThemeMode(mode: ThemeMode) { viewModelScope.launch { settingsStore.updateTheme(mode) } }
    fun setDynamicColor(enabled: Boolean) { viewModelScope.launch { settingsStore.updateDynamicColor(enabled) } }
    fun setCanvasBg(style: CanvasBgStyle) { viewModelScope.launch { settingsStore.updateCanvasBg(style) } }
    fun setGridPattern(pattern: GridPattern) { viewModelScope.launch { settingsStore.updateGridPattern(pattern) } }
    fun setGridSize(size: Float) { viewModelScope.launch { settingsStore.updateGridSize(size) } }
    fun setSnapToGrid(enabled: Boolean) { viewModelScope.launch { settingsStore.updateSnap(enabled) } }
    fun setSmartGuides(enabled: Boolean) { viewModelScope.launch { settingsStore.updateSmartGuides(enabled) } }
    fun setDefaultCompressed(enabled: Boolean) { viewModelScope.launch { settingsStore.updateDefaultCompressed(enabled) } }
    fun setExportScale(scale: Int) { viewModelScope.launch { settingsStore.updateExportScale(scale) } }
    fun setShapeLibraryWhiteBg(enabled: Boolean) { viewModelScope.launch { settingsStore.updateShapeLibraryWhiteBg(enabled) } }
    fun setStylusModeEnabled(enabled: Boolean) { viewModelScope.launch { settingsStore.updateStylusMode(enabled) } }
    fun setStylusTool(tool: StylusTool) { viewModelScope.launch { settingsStore.updateStylusTool(tool) } }
    fun togglePinnedLibrary(id: String) { viewModelScope.launch { settingsStore.togglePinnedLibrary(id) } }
    fun clearExportCache() {
        viewModelScope.launch {
            repository.clearLocalCache()
            emitToast("Cleared temporary export cache")
        }
    }

    // ---- Optional Google Account Connection (Native Android Account Picker) ----

    fun showDriveConnectDialog(show: Boolean) {
        _drive.update { it.copy(showConnectDialog = show, error = null) }
    }

    fun connectDriveWithAccount(email: String) {
        val cleanEmail = email.trim()
        if (cleanEmail.isEmpty()) return
        viewModelScope.launch {
            settingsStore.setDriveAccount(cleanEmail)
            _drive.update { it.copy(showConnectDialog = false, error = null) }
            emitToast("Linked Google account: $cleanEmail")
        }
    }

    fun connectDriveWithToken(rawToken: String) {
        val token = rawToken.trim()
        if (token.isEmpty()) {
            _drive.update { it.copy(error = "Select a Google account from your device.") }
            return
        }
        viewModelScope.launch {
            _drive.update { it.copy(isLoading = true, error = null) }
            driveClient.verifyUserEmail(token)
                .onSuccess { email ->
                    settingsStore.setDriveAccount(email, token)
                    _drive.update { it.copy(isLoading = false, showConnectDialog = false, error = null) }
                    emitToast("Connected Google Drive ($email)")
                    refreshDriveFiles(token)
                }
                .onFailure { err ->
                    _drive.update { it.copy(isLoading = false, error = err.message ?: "Connection failed.") }
                }
        }
    }

    fun disconnectDrive() {
        viewModelScope.launch {
            settingsStore.disconnectDrive()
            _drive.value = DriveUiState()
            if (_hubFilter.value == HubFilter.DRIVE) _hubFilter.value = HubFilter.ALL
            emitToast("Disconnected Google Drive — staying local-only")
        }
    }

    fun setDriveAutoSync(enabled: Boolean) {
        viewModelScope.launch { settingsStore.updateDriveAutoSync(enabled) }
    }

    fun refreshDriveFiles(overrideToken: String? = null) {
        val token = overrideToken ?: settings.value.driveAccessToken
        if (token.isBlank()) return
        viewModelScope.launch {
            _drive.update { it.copy(isLoading = true, error = null) }
            driveClient.listDrawioFiles(token)
                .onSuccess { list ->
                    _drive.update { it.copy(files = list, isLoading = false, error = null) }
                }
                .onFailure { err ->
                    _drive.update { it.copy(isLoading = false, error = err.message ?: "Offline or token expired.") }
                }
        }
    }

    fun openFromDrive(file: DriveDiagramFile) {
        val token = settings.value.driveAccessToken
        if (token.isBlank()) return
        viewModelScope.launch {
            _drive.update { it.copy(isLoading = true, error = null) }
            driveClient.downloadFile(token, file.id)
                .onSuccess { xml ->
                    runCatching {
                        val ext = DiagramFormatCodec.extensionOf(file.name)
                        val title = DiagramFormatCodec.stripKnownExtension(file.name)
                        val doc = MxFileCodec.decode(xml, fallbackTitle = title)
                        val existing = repository.findByDriveFileId(file.id)
                        val rec = (existing ?: DiagramRecord(
                            id = newCellId("doc"),
                            title = title,
                            category = "Drive",
                            autosaveXml = xml,
                            sourceExtension = ext,
                        )).copy(
                            title = title,
                            driveFileId = file.id,
                            driveModifiedTime = file.modifiedTime,
                            sourceExtension = ext,
                            syncState = SyncState.SYNCED.name,
                            pageCount = doc.pages.size,
                            nodeCount = doc.pages.sumOf { p -> p.cells.count { it is VertexCell } },
                            modifiedAt = System.currentTimeMillis(),
                            autosaveXml = xml,
                        )
                        repository.upsertRecord(rec)
                        loadIntoEditor(rec, doc, markDirty = false)
                        emitToast("Synced ${file.name} from Drive")
                    }.onFailure {
                        _drive.update { it.copy(error = "File is not a valid .drawio XML document.") }
                    }
                    _drive.update { it.copy(isLoading = false) }
                }
                .onFailure { err ->
                    _drive.update { it.copy(isLoading = false, error = err.message) }
                }
        }
    }

    fun syncCurrentToDrive() {
        val token = settings.value.driveAccessToken
        if (!settings.value.driveConnected || token.isBlank()) {
            showDriveConnectDialog(true)
            return
        }
        val state = _editor.value
        val rec = state.record ?: return
        viewModelScope.launch {
            _editor.update { it.copy(isBusy = true) }
            val xml = MxFileCodec.encode(state.document, compressed = settings.value.defaultCompressed)
            driveClient.createOrUpdateFile(token, rec.driveFileId, state.document.title, xml)
                .onSuccess { uploaded ->
                    val updated = rec.copy(
                        title = state.document.title,
                        driveFileId = uploaded.id,
                        driveModifiedTime = uploaded.modifiedTime,
                        syncState = SyncState.SYNCED.name,
                        modifiedAt = System.currentTimeMillis(),
                        autosaveXml = xml,
                    )
                    repository.upsertRecord(updated)
                    settingsStore.markDriveSyncedNow()
                    _editor.update { it.copy(record = updated, isDirty = false, openSheet = EditorSheet.NONE) }
                    emitToast("Synced to Google Drive")
                }
                .onFailure { err ->
                    emitToast(err.message ?: "Drive sync failed — changes saved locally.")
                }
            _editor.update { it.copy(isBusy = false) }
        }
    }

    private fun ensureWritableLayer(): String {
        val page = _editor.value.document.activePage
        val active = page.layers.firstOrNull { it.id == _editor.value.activeLayerId }
        if (active != null && !active.locked && active.visible) return active.id
        val firstWritable = page.layers.firstOrNull { !it.locked && it.visible }?.id ?: page.layers.first().id
        _editor.update { it.copy(activeLayerId = firstWritable) }
        return firstWritable
    }

    private fun snapValue(v: Float): Float {
        if (!settings.value.snapToGrid) return v
        val gs = settings.value.gridSize.coerceAtLeast(1f)
        return round(v / gs) * gs
    }

    private fun emitToast(message: String) {
        _snackbar.tryEmit(message)
    }
}
