package com.example.core.model

import java.util.UUID

enum class EditorTool {
    SELECT,
    PAN,
    CONNECT,
}

enum class StylusTool(val displayName: String) {
    SELECT("Select"),
    PAN("Pan"),
    CONNECT("Connect"),
}

enum class FontChoice(val drawioName: String, val displayName: String) {
    INTER("Inter", "Inter"),
    JAKARTA("Plus Jakarta Sans", "Plus Jakarta Sans"),
    ROBOTO("Roboto", "Roboto"),
    OPEN_SANS("Open Sans", "Open Sans"),
    LATO("Lato", "Lato"),
    MONTSERRAT("Montserrat", "Montserrat"),
    POPPINS("Poppins", "Poppins"),
    NUNITO("Nunito", "Nunito"),
    WORK_SANS("Work Sans", "Work Sans"),
    DM_SANS("DM Sans", "DM Sans"),
    SPACE_GROTESK("Space Grotesk", "Space Grotesk"),
    OUTFIT("Outfit", "Outfit"),
    OSWALD("Oswald", "Oswald"),
    RALEWAY("Raleway", "Raleway"),
    UBUNTU("Ubuntu", "Ubuntu"),
    MERRIWEATHER("Merriweather", "Merriweather"),
    PLAYFAIR("Playfair Display", "Playfair Display"),
    LORA("Lora", "Lora"),
    LIBRE_BASKERVILLE("Libre Baskerville", "Libre Baskerville"),
    JETBRAINS_MONO("JetBrains Mono", "JetBrains Mono"),
    ROBOTO_MONO("Roboto Mono", "Roboto Mono"),
    FIRA_CODE("Fira Code", "Fira Code"),
    SOURCE_CODE_PRO("Source Code Pro", "Source Code Pro"),
    CAVEAT("Caveat", "Caveat"),
    PACIFICO("Pacifico", "Pacifico");

    companion object {
        fun fromDrawio(value: String?): FontChoice {
            if (value.isNullOrBlank()) return INTER
            return entries.firstOrNull {
                it.drawioName.equals(value, ignoreCase = true) ||
                    it.displayName.equals(value, ignoreCase = true)
            } ?: when {
                value.contains("fira", true) -> FIRA_CODE
                value.contains("source code", true) -> SOURCE_CODE_PRO
                value.contains("roboto mono", true) -> ROBOTO_MONO
                value.contains("mono", true) || value.contains("courier", true) -> JETBRAINS_MONO
                value.contains("playfair", true) -> PLAYFAIR
                value.contains("baskerville", true) -> LIBRE_BASKERVILLE
                value.contains("lora", true) -> LORA
                value.contains("merriweather", true) || value.contains("serif", true) || value.contains("georgia", true) || value.contains("times", true) -> MERRIWEATHER
                value.contains("caveat", true) -> CAVEAT
                value.contains("pacifico", true) -> PACIFICO
                value.contains("jakarta", true) -> JAKARTA
                value.contains("roboto", true) -> ROBOTO
                value.contains("open sans", true) -> OPEN_SANS
                value.contains("lato", true) -> LATO
                value.contains("montserrat", true) -> MONTSERRAT
                value.contains("poppins", true) -> POPPINS
                value.contains("nunito", true) -> NUNITO
                value.contains("work sans", true) -> WORK_SANS
                value.contains("dm sans", true) -> DM_SANS
                value.contains("space grotesk", true) -> SPACE_GROTESK
                value.contains("outfit", true) -> OUTFIT
                value.contains("oswald", true) -> OSWALD
                value.contains("raleway", true) -> RALEWAY
                value.contains("ubuntu", true) -> UBUNTU
                else -> INTER
            }
        }
    }
}

enum class ArrowType(val drawioValue: String, val displayName: String) {
    NONE("none", "None"),
    CLASSIC("classic", "Classic"),
    BLOCK("block", "Block"),
    OPEN("open", "Open"),
    DIAMOND("diamond", "Diamond"),
    OVAL("oval", "Oval"),
    ER_ONE("ERone", "ER One"),
    ER_MANY("ERmany", "ER Many"),
    ER_ZERO_ONE("ERzeroToOne", "ER 0..1"),
    ER_ZERO_MANY("ERzeroToMany", "ER 0..*"),
    ER_ONE_MANY("ERoneToMany", "ER 1..*");

    companion object {
        fun fromDrawio(value: String?): ArrowType {
            if (value.isNullOrBlank()) return NONE
            return entries.firstOrNull { it.drawioValue.equals(value, ignoreCase = true) } ?: CLASSIC
        }
    }
}

enum class RouteMode(val displayName: String) {
    STRAIGHT("Straight"),
    ORTHOGONAL("Elbow"),
    CURVED("Curved"),
}

enum class DashStyle(val displayName: String) {
    SOLID("Solid"),
    DASHED("Dashed"),
    DOTTED("Dotted"),
}

enum class TextAlignMode(val drawioValue: String, val displayName: String) {
    LEFT("left", "Left"),
    CENTER("center", "Center"),
    RIGHT("right", "Right");

    companion object {
        fun fromDrawio(value: String?): TextAlignMode =
            entries.firstOrNull { it.drawioValue.equals(value, ignoreCase = true) } ?: CENTER
    }
}

enum class VerticalAlignMode(val drawioValue: String, val displayName: String) {
    TOP("top", "Top"),
    MIDDLE("middle", "Center"),
    BOTTOM("bottom", "Bottom");

    companion object {
        fun fromDrawio(value: String?): VerticalAlignMode =
            entries.firstOrNull { it.drawioValue.equals(value, ignoreCase = true) } ?: MIDDLE
    }
}

enum class GridPattern(val displayName: String) {
    DOTS("Dots"),
    LINES("Lines"),
    NONE("Blank"),
}

enum class CanvasBgStyle(val displayName: String) {
    ADAPTIVE("Adaptive"),
    PAPER("Paper White"),
    BLUEPRINT("Blueprint"),
}

enum class ThemeMode(val displayName: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark"),
    AMOLED("AMOLED"),
}

enum class SyncState(val label: String) {
    LOCAL_ONLY("Local"),
    SYNCED("Synced"),
    PENDING_UPLOAD("Pending"),
    CONFLICT("Conflict"),
}

data class PointFData(
    val x: Float,
    val y: Float,
)

data class AnchorPort(
    val name: String,
    val fx: Float,
    val fy: Float,
) {
    companion object {
        val TOP = AnchorPort("top", 0.5f, 0f)
        val RIGHT = AnchorPort("right", 1f, 0.5f)
        val BOTTOM = AnchorPort("bottom", 0.5f, 1f)
        val LEFT = AnchorPort("left", 0f, 0.5f)
        val ALL = listOf(TOP, RIGHT, BOTTOM, LEFT)
    }
}

data class CellStyle(
    val shapeKey: String = "rect",
    val fillColor: String = "#DAE8FC",
    val strokeColor: String = "#6C8EBF",
    val strokeWidth: Float = 1.6f,
    val dashStyle: DashStyle = DashStyle.SOLID,
    val opacity: Float = 1f,
    val rounded: Boolean = false,
    val cornerRadius: Float = 12f,
    val shadow: Boolean = false,
    val fontColor: String = "auto",
    val fontSize: Float = 13f,
    val fontFamily: String = "Inter",
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val strikethrough: Boolean = false,
    val align: TextAlignMode = TextAlignMode.CENTER,
    val verticalAlign: VerticalAlignMode = VerticalAlignMode.MIDDLE,
    val isContainer: Boolean = false,
    val imageDataUrl: String? = null,
    val lineP1: PointFData? = null,
    val lineP2: PointFData? = null,
    val braceApex: Float = 0.5f,
    val extraProps: Map<String, String> = emptyMap(),
)

data class EdgeStyle(
    val strokeColor: String = "#475569",
    val strokeWidth: Float = 1.8f,
    val dashStyle: DashStyle = DashStyle.SOLID,
    val routeMode: RouteMode = RouteMode.ORTHOGONAL,
    val startArrow: ArrowType = ArrowType.NONE,
    val endArrow: ArrowType = ArrowType.CLASSIC,
    val fontColor: String = "auto",
    val fontSize: Float = 12f,
    val fontFamily: String = "Inter",
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val strikethrough: Boolean = false,
    val labelBgColor: String = "none",
    val extraProps: Map<String, String> = emptyMap(),
)

sealed interface DiagramCell {
    val id: String
    val parentId: String
    val value: String
}

data class VertexCell(
    override val id: String = newCellId(),
    override val parentId: String = "1",
    override val value: String = "",
    val x: Float = 100f,
    val y: Float = 100f,
    val width: Float = 130f,
    val height: Float = 64f,
    val rotation: Float = 0f,
    val style: CellStyle = CellStyle(),
    val locked: Boolean = false,
    val userObjectTag: String? = null,
    val userAttributes: Map<String, String> = emptyMap(),
) : DiagramCell

data class EdgeCell(
    override val id: String = newCellId(),
    override val parentId: String = "1",
    override val value: String = "",
    val sourceId: String? = null,
    val targetId: String? = null,
    val sourcePoint: PointFData = PointFData(100f, 100f),
    val targetPoint: PointFData = PointFData(260f, 180f),
    val exitX: Float? = null,
    val exitY: Float? = null,
    val entryX: Float? = null,
    val entryY: Float? = null,
    val waypoints: List<PointFData> = emptyList(),
    val labelOffsetX: Float = 0f,
    val labelOffsetY: Float = 0f,
    val style: EdgeStyle = EdgeStyle(),
    val locked: Boolean = false,
) : DiagramCell

data class DiagramLayer(
    val id: String,
    val name: String,
    val visible: Boolean = true,
    val locked: Boolean = false,
)

data class DiagramPage(
    val id: String = newCellId("page"),
    val name: String = "Page-1",
    val gridEnabled: Boolean = true,
    val gridSize: Float = 20f,
    val pageWidth: Float = 1100f,
    val pageHeight: Float = 850f,
    val backgroundHex: String? = null,
    val layers: List<DiagramLayer> = listOf(DiagramLayer(id = "1", name = "Background")),
    val cells: List<DiagramCell> = emptyList(),
    val extraModelAttrs: Map<String, String> = emptyMap(),
) {
    fun visibleLayerIds(): Set<String> = layers.filter { it.visible }.map { it.id }.toSet()
    fun lockedLayerIds(): Set<String> = layers.filter { it.locked }.map { it.id }.toSet()
}

data class MxDocument(
    val title: String = "Untitled Diagram",
    val host: String = "GraphDesk Android",
    val version: String = "24.7.0",
    val compressed: Boolean = false,
    val modifiedIso: String = "",
    val pages: List<DiagramPage> = listOf(DiagramPage()),
    val activePageId: String = pages.firstOrNull()?.id ?: "page-1",
) {
    val activePage: DiagramPage
        get() = pages.firstOrNull { it.id == activePageId } ?: pages.first()

    fun updatePage(pageId: String, transform: (DiagramPage) -> DiagramPage): MxDocument {
        return copy(pages = pages.map { if (it.id == pageId) transform(it) else it })
    }
}

data class BoundsF(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    val width: Float get() = (right - left).coerceAtLeast(1f)
    val height: Float get() = (bottom - top).coerceAtLeast(1f)
    val centerX: Float get() = (left + right) / 2f
    val centerY: Float get() = (top + bottom) / 2f
}

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val canvasBgStyle: CanvasBgStyle = CanvasBgStyle.ADAPTIVE,
    val gridPattern: GridPattern = GridPattern.DOTS,
    val gridSize: Float = 20f,
    val snapToGrid: Boolean = true,
    val smartGuides: Boolean = true,
    val defaultCompressed: Boolean = false,
    val defaultExportScale: Int = 2,
    val shapeLibraryWhiteBg: Boolean = false,
    val stylusModeEnabled: Boolean = false,
    val stylusTool: StylusTool = StylusTool.SELECT,
    val pinnedLibraryIds: Set<String> = setOf(
        "general",
        "flowchart",
        "basic",
        "arrows",
        "uml",
        "network",
        "cloud",
        "mindmap",
        "wireframes",
    ),
    val driveConnected: Boolean = false,
    val driveAccountEmail: String = "",
    val driveAccessToken: String = "",
    val driveAutoSync: Boolean = false,
    val driveLastSyncAt: Long = 0L,
)

fun newCellId(prefix: String = "c"): String {
    val short = UUID.randomUUID().toString().replace("-", "").take(10)
    return "${prefix}_$short"
}
