package com.example.viewmodel

import com.example.core.model.CustomLibraryItem
import com.example.core.model.EditorTool
import com.example.core.model.MxDocument
import com.example.data.DiagramRecord
import com.example.data.DriveDiagramFile

enum class AppScreen {
    HUB,
    EDITOR,
    SETTINGS,
}

enum class HubFilter(val label: String) {
    ALL("All"),
    RECENT("Recent"),
    FAVORITES("Favorites"),
    TEMPLATES("Templates"),
    DRIVE("Google Drive"),
}

enum class EditorSheet {
    NONE,
    SHAPES,
    MORE_SHAPES,
    STYLE,
    LAYERS,
    EXPORT,
    SAVE_AS,
    XML_SOURCE,
    DRIVE_SYNC,
}

data class CanvasViewport(
    val offsetX: Float = 24f,
    val offsetY: Float = 40f,
    val zoom: Float = 1f,
)

data class SmartGuideLine(
    val isVertical: Boolean,
    val position: Float,
)

data class PendingConflict(
    val record: DiagramRecord,
    val driveFileId: String,
    val driveXml: String,
    val driveModifiedTime: String,
)

data class TableCellRef(
    val cellId: String,
    val row: Int,
    val col: Int,
)

data class EditorUiState(
    val record: DiagramRecord? = null,
    val document: MxDocument = MxDocument(),
    val activeLayerId: String = "1",
    val selectedCellIds: Set<String> = emptySet(),
    val activeTool: EditorTool = EditorTool.SELECT,
    val viewport: CanvasViewport = CanvasViewport(),
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val isDirty: Boolean = false,
    val openSheet: EditorSheet = EditorSheet.NONE,
    val editingLabelCellId: String? = null,
    val editingTableCell: TableCellRef? = null,
    val renamingPageId: String? = null,
    val renameDocumentDialogOpen: Boolean = false,
    val smartGuides: List<SmartGuideLine> = emptyList(),
    val isFullscreen: Boolean = true,
    val showLeftSidebar: Boolean = true,
    val statusBanner: String? = null,
    val isBusy: Boolean = false,
)

data class DriveUiState(
    val files: List<DriveDiagramFile> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
    val showConnectDialog: Boolean = false,
    val pendingConflict: PendingConflict? = null,
)

data class ParsedCustomLibrary(
    val id: String,
    val name: String,
    val items: List<CustomLibraryItem>,
)
