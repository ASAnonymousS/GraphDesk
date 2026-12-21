package com.example.ui.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ColorLens
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FormatAlignCenter
import androidx.compose.material.icons.rounded.FormatAlignLeft
import androidx.compose.material.icons.rounded.FormatAlignRight
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.VerticalAlignBottom
import androidx.compose.material.icons.rounded.VerticalAlignCenter
import androidx.compose.material.icons.rounded.VerticalAlignTop
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.model.ArrowType
import com.example.core.model.CellStyle
import com.example.core.model.DashStyle
import com.example.core.model.DiagramCell
import com.example.core.model.EdgeCell
import com.example.core.model.EdgeStyle
import com.example.core.model.FontChoice
import com.example.core.model.RouteMode
import com.example.core.model.TextAlignMode
import com.example.core.model.VertexCell
import com.example.core.model.VerticalAlignMode
import com.example.core.shapes.ShapeVectorRenderer
import kotlin.math.roundToInt

private val drawioFillPresets = listOf(
    "#DAE8FC", "#D5E8D4", "#FFF2CC", "#FFE6CC", "#F8CECC", "#E1D5E7",
    "#FFFFFF", "#F1F5F9", "#2563EB", "#1E293B", "none",
)

private val drawioStrokePresets = listOf(
    "auto", "#6C8EBF", "#82B366", "#D6B656", "#D79B00", "#B85450", "#9673A6",
    "#0284C7", "#16A34A", "#475569", "#0F172A", "none",
)

private val drawioTextPresets = listOf(
    "auto", "#0F172A", "#FFFFFF", "#475569", "#2563EB", "#16A34A", "#DC2626", "#D97706", "#7C3AED",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StyleInspectorSheet(
    selectedCells: List<DiagramCell>,
    onUpdateVertexStyle: ((CellStyle) -> CellStyle) -> Unit,
    onUpdateEdgeStyle: ((EdgeStyle) -> EdgeStyle) -> Unit,
    onUpdateLabel: (String, String) -> Unit,
    onSetGeometry: (x: Float?, y: Float?, width: Float?, height: Float?, rotation: Float?) -> Unit,
    onResetEdgeBend: (String) -> Unit = {},
    onResetEdgeLabel: (String) -> Unit = {},
    onBringFront: () -> Unit,
    onSendBack: () -> Unit,
    onToggleLock: () -> Unit = {},
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        StyleInspectorContent(
            selectedCells = selectedCells,
            onUpdateVertexStyle = onUpdateVertexStyle,
            onUpdateEdgeStyle = onUpdateEdgeStyle,
            onUpdateLabel = onUpdateLabel,
            onSetGeometry = onSetGeometry,
            onResetEdgeBend = onResetEdgeBend,
            onResetEdgeLabel = onResetEdgeLabel,
            onBringFront = onBringFront,
            onSendBack = onSendBack,
            onToggleLock = onToggleLock,
            onDuplicate = onDuplicate,
            onDelete = onDelete,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
        )
    }
}

private enum class ColorPickerTarget { NONE, FILL, STROKE, FONT, EDGE_STROKE, EDGE_FONT, EDGE_LABEL_BG }

@Composable
fun StyleInspectorContent(
    selectedCells: List<DiagramCell>,
    onUpdateVertexStyle: ((CellStyle) -> CellStyle) -> Unit,
    onUpdateEdgeStyle: ((EdgeStyle) -> EdgeStyle) -> Unit,
    onUpdateLabel: (String, String) -> Unit,
    onSetGeometry: (x: Float?, y: Float?, width: Float?, height: Float?, rotation: Float?) -> Unit,
    onResetEdgeBend: (String) -> Unit = {},
    onResetEdgeLabel: (String) -> Unit = {},
    onBringFront: () -> Unit,
    onSendBack: () -> Unit,
    onToggleLock: () -> Unit = {},
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val firstVertex = selectedCells.filterIsInstance<VertexCell>().firstOrNull()
    val firstEdge = selectedCells.filterIsInstance<EdgeCell>().firstOrNull()
    if (firstVertex == null && firstEdge == null) {
        Column(modifier.padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "Select a shape or connector to inspect styles",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    var colorPickerTarget by remember { mutableStateOf(ColorPickerTarget.NONE) }

    // Decoupled dedicated Connector/Line Inspector when only an edge is selected
    if (firstVertex == null && firstEdge != null) {
        ConnectorInspectorBody(
            edge = firstEdge,
            onUpdateEdgeStyle = onUpdateEdgeStyle,
            onUpdateLabel = onUpdateLabel,
            onOpenLineColorPicker = { colorPickerTarget = ColorPickerTarget.EDGE_STROKE },
            onOpenFontColorPicker = { colorPickerTarget = ColorPickerTarget.EDGE_FONT },
            onOpenLabelBgPicker = { colorPickerTarget = ColorPickerTarget.EDGE_LABEL_BG },
            onResetBend = { onResetEdgeBend(firstEdge.id) },
            onResetLabel = { onResetEdgeLabel(firstEdge.id) },
            onBringFront = onBringFront,
            onSendBack = onSendBack,
            onToggleLock = onToggleLock,
            onDelete = onDelete,
            modifier = modifier,
        )
    } else if (firstVertex != null) {
        var activeTab by remember { mutableIntStateOf(0) }
        val tabs = listOf("Style", "Text", "Arrange")

        Column(modifier = modifier.verticalScroll(rememberScrollState())) {
            Text(
                text = if (selectedCells.size > 1) "${selectedCells.size} Selected" else "Shape Inspector",
                style = MaterialTheme.typography.titleLarge,
            )
            Spacer(Modifier.height(8.dp))

            TabRow(selectedTabIndex = activeTab) {
                tabs.forEachIndexed { idx, title ->
                    Tab(
                        selected = activeTab == idx,
                        onClick = { activeTab = idx },
                        text = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    )
                }
            }
            Spacer(Modifier.height(14.dp))

            when (activeTab) {
                0 -> { // Style
                    val s = firstVertex.style
                    if (!ShapeVectorRenderer.is1DShape(s.shapeKey)) {
                        ColorSwatchRow(
                            title = "Fill Color",
                            presets = drawioFillPresets,
                            currentHex = s.fillColor,
                            onSelect = { hex -> onUpdateVertexStyle { it.copy(fillColor = hex) } },
                            onOpenSpectrum = { colorPickerTarget = ColorPickerTarget.FILL },
                        )
                        Spacer(Modifier.height(12.dp))
                    }
                    ColorSwatchRow(
                        title = "Border Color",
                        presets = drawioStrokePresets,
                        currentHex = s.strokeColor,
                        onSelect = { hex -> onUpdateVertexStyle { it.copy(strokeColor = hex) } },
                        onOpenSpectrum = { colorPickerTarget = ColorPickerTarget.STROKE },
                    )
                    Spacer(Modifier.height(12.dp))
                    Text("Border Width: ${String.format("%.1f", s.strokeWidth)} px", style = MaterialTheme.typography.labelLarge)
                    Slider(
                        value = s.strokeWidth,
                        onValueChange = { v -> onUpdateVertexStyle { it.copy(strokeWidth = v) } },
                        valueRange = 0.5f..10f,
                    )
                    Text("Opacity: ${(s.opacity * 100).roundToInt()}%", style = MaterialTheme.typography.labelLarge)
                    Slider(
                        value = s.opacity,
                        onValueChange = { v -> onUpdateVertexStyle { it.copy(opacity = v) } },
                        valueRange = 0.1f..1f,
                    )
                    Text("Dash Pattern", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        DashStyle.entries.forEach { d ->
                            FilterChip(
                                selected = s.dashStyle == d,
                                onClick = { onUpdateVertexStyle { it.copy(dashStyle = d) } },
                                label = { Text(d.displayName, maxLines = 1) },
                            )
                        }
                    }
                    if (!ShapeVectorRenderer.is1DShape(s.shapeKey)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Rounded corners", style = MaterialTheme.typography.bodyMedium)
                            Switch(
                                checked = s.rounded,
                                onCheckedChange = { r ->
                                    onUpdateVertexStyle { it.copy(rounded = r, cornerRadius = if (r && it.cornerRadius <= 0f) 15f else it.cornerRadius) }
                                },
                            )
                        }
                        if (s.rounded || s.shapeKey.contains("round")) {
                            Text("Corner Roundness: ${s.cornerRadius.roundToInt()}%", style = MaterialTheme.typography.labelLarge)
                            Slider(
                                value = s.cornerRadius.coerceIn(0f, 50f),
                                onValueChange = { r -> onUpdateVertexStyle { it.copy(rounded = r > 0f, cornerRadius = r) } },
                                valueRange = 0f..50f,
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Drop shadow", style = MaterialTheme.typography.bodyMedium)
                            Switch(checked = s.shadow, onCheckedChange = { sh -> onUpdateVertexStyle { it.copy(shadow = sh) } })
                        }
                    }
                }
                1 -> { // Text
                    val s = firstVertex.style
                    var draftText by remember(firstVertex.id, firstVertex.value) { mutableStateOf(firstVertex.value) }
                    OutlinedTextField(
                        value = draftText,
                        onValueChange = {
                            draftText = it
                            onUpdateLabel(firstVertex.id, it)
                        },
                        label = {
                            Text(
                                if (ShapeVectorRenderer.isTableShape(s.shapeKey)) "Table data (double-tap cell on canvas)"
                                else "Label (--- for divider)"
                            )
                        },
                        minLines = 2,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth().testTag("inspector_label_input"),
                    )
                    Spacer(Modifier.height(10.dp))
                    Text("Font Size: ${s.fontSize.toInt()} sp", style = MaterialTheme.typography.labelLarge)
                    Slider(
                        value = s.fontSize,
                        onValueChange = { fs -> onUpdateVertexStyle { it.copy(fontSize = fs) } },
                        valueRange = 8f..48f,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        FormatToggleChip("B", s.bold, FontWeight.Bold, FontStyle.Normal, TextDecoration.None, "Bold") {
                            onUpdateVertexStyle { it.copy(bold = !it.bold) }
                        }
                        FormatToggleChip("I", s.italic, FontWeight.Normal, FontStyle.Italic, TextDecoration.None, "Italic") {
                            onUpdateVertexStyle { it.copy(italic = !it.italic) }
                        }
                        FormatToggleChip("U", s.underline, FontWeight.Normal, FontStyle.Normal, TextDecoration.Underline, "Underline") {
                            onUpdateVertexStyle { it.copy(underline = !it.underline) }
                        }
                        FormatToggleChip("S", s.strikethrough, FontWeight.Normal, FontStyle.Normal, TextDecoration.LineThrough, "Strikethrough") {
                            onUpdateVertexStyle { it.copy(strikethrough = !it.strikethrough) }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Horizontal Alignment", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextAlignMode.entries.forEach { align ->
                            IconButton(
                                onClick = { onUpdateVertexStyle { it.copy(align = align) } },
                                modifier = Modifier.testTag("align_h_${align.drawioValue}"),
                            ) {
                                Icon(
                                    imageVector = when (align) {
                                        TextAlignMode.LEFT -> Icons.Rounded.FormatAlignLeft
                                        TextAlignMode.CENTER -> Icons.Rounded.FormatAlignCenter
                                        TextAlignMode.RIGHT -> Icons.Rounded.FormatAlignRight
                                    },
                                    contentDescription = align.displayName,
                                    tint = if (s.align == align) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text("Vertical Alignment", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        VerticalAlignMode.entries.forEach { vAlign ->
                            IconButton(
                                onClick = { onUpdateVertexStyle { it.copy(verticalAlign = vAlign) } },
                                modifier = Modifier.testTag("align_v_${vAlign.drawioValue}"),
                            ) {
                                Icon(
                                    imageVector = when (vAlign) {
                                        VerticalAlignMode.TOP -> Icons.Rounded.VerticalAlignTop
                                        VerticalAlignMode.MIDDLE -> Icons.Rounded.VerticalAlignCenter
                                        VerticalAlignMode.BOTTOM -> Icons.Rounded.VerticalAlignBottom
                                    },
                                    contentDescription = vAlign.displayName,
                                    tint = if (s.verticalAlign == vAlign) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    FontDropdownSelector(
                        selectedFontFamily = s.fontFamily,
                        onSelectFont = { fc -> onUpdateVertexStyle { it.copy(fontFamily = fc.drawioName) } },
                        testTag = "vertex_font_dropdown",
                    )
                    Spacer(Modifier.height(10.dp))
                    ColorSwatchRow(
                        title = "Text Color",
                        presets = drawioTextPresets,
                        currentHex = s.fontColor,
                        onSelect = { hex -> onUpdateVertexStyle { it.copy(fontColor = hex) } },
                        onOpenSpectrum = { colorPickerTarget = ColorPickerTarget.FONT },
                    )
                }
                2 -> { // Arrange (Numeric pixel coordinates & dimensions)
                    var xTxt by remember(firstVertex.id, firstVertex.x) { mutableStateOf(firstVertex.x.roundToInt().toString()) }
                    var yTxt by remember(firstVertex.id, firstVertex.y) { mutableStateOf(firstVertex.y.roundToInt().toString()) }
                    var wTxt by remember(firstVertex.id, firstVertex.width) { mutableStateOf(firstVertex.width.roundToInt().toString()) }
                    var hTxt by remember(firstVertex.id, firstVertex.height) { mutableStateOf(firstVertex.height.roundToInt().toString()) }
                    var rotTxt by remember(firstVertex.id, firstVertex.rotation) { mutableStateOf(firstVertex.rotation.roundToInt().toString()) }

                    Text("Position (px)", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        PixelNumberField("X", xTxt, Modifier.weight(1f)) {
                            xTxt = it
                            it.toFloatOrNull()?.let { v -> onSetGeometry(v, null, null, null, null) }
                        }
                        PixelNumberField("Y", yTxt, Modifier.weight(1f)) {
                            yTxt = it
                            it.toFloatOrNull()?.let { v -> onSetGeometry(null, v, null, null, null) }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("Size (px)", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        PixelNumberField("Width", wTxt, Modifier.weight(1f)) {
                            wTxt = it
                            it.toFloatOrNull()?.takeIf { v -> v.isFinite() && v > 0f }?.let { v -> onSetGeometry(null, null, v, null, null) }
                        }
                        PixelNumberField("Height", hTxt, Modifier.weight(1f)) {
                            hTxt = it
                            it.toFloatOrNull()?.takeIf { v -> v.isFinite() && v > 0f }?.let { v -> onSetGeometry(null, null, null, v, null) }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    PixelNumberField("Rotation (°)", rotTxt, Modifier.fillMaxWidth()) {
                        rotTxt = it
                        it.toFloatOrNull()?.let { v -> onSetGeometry(null, null, null, null, v) }
                    }
                    Spacer(Modifier.height(14.dp))
                    HorizontalDivider()
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        FilledTonalButton(
                            onClick = onBringFront,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            ),
                            modifier = Modifier.weight(1f).height(48.dp),
                        ) {
                            Icon(Icons.Rounded.ArrowUpward, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Front")
                        }
                        FilledTonalButton(
                            onClick = onSendBack,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            ),
                            modifier = Modifier.weight(1f).height(48.dp),
                        ) {
                            Icon(Icons.Rounded.ArrowDownward, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Back")
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onToggleLock,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("inspector_lock_button"),
                    ) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Lock Object")
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = onDuplicate,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
                            modifier = Modifier.weight(1f).height(48.dp),
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Copy")
                        }
                        OutlinedButton(
                            onClick = onDelete,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.weight(1f).height(48.dp),
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Delete")
                        }
                    }
                }
            }
        }
    }

    // Full draw.io RGB / HSV color spectrum picker dialog
    when (colorPickerTarget) {
        ColorPickerTarget.FILL -> firstVertex?.let { v ->
            ColorPickerDialog(
                title = "Fill Color",
                initialHex = v.style.fillColor,
                allowNone = true,
                onSelect = { hex ->
                    onUpdateVertexStyle { it.copy(fillColor = hex) }
                    colorPickerTarget = ColorPickerTarget.NONE
                },
                onDismiss = { colorPickerTarget = ColorPickerTarget.NONE },
            )
        }
        ColorPickerTarget.STROKE -> firstVertex?.let { v ->
            ColorPickerDialog(
                title = "Border Color",
                initialHex = if (v.style.strokeColor.equals("auto", true)) "#475569" else v.style.strokeColor,
                allowNone = true,
                onSelect = { hex ->
                    onUpdateVertexStyle { it.copy(strokeColor = hex) }
                    colorPickerTarget = ColorPickerTarget.NONE
                },
                onDismiss = { colorPickerTarget = ColorPickerTarget.NONE },
            )
        }
        ColorPickerTarget.FONT -> firstVertex?.let { v ->
            ColorPickerDialog(
                title = "Text Color",
                initialHex = if (v.style.fontColor.equals("auto", true)) "#1E293B" else v.style.fontColor,
                allowNone = false,
                onSelect = { hex ->
                    onUpdateVertexStyle { it.copy(fontColor = hex) }
                    colorPickerTarget = ColorPickerTarget.NONE
                },
                onDismiss = { colorPickerTarget = ColorPickerTarget.NONE },
            )
        }
        ColorPickerTarget.EDGE_STROKE -> firstEdge?.let { e ->
            ColorPickerDialog(
                title = "Line Color",
                initialHex = e.style.strokeColor,
                allowNone = false,
                onSelect = { hex ->
                    onUpdateEdgeStyle { it.copy(strokeColor = hex) }
                    colorPickerTarget = ColorPickerTarget.NONE
                },
                onDismiss = { colorPickerTarget = ColorPickerTarget.NONE },
            )
        }
        ColorPickerTarget.EDGE_FONT -> firstEdge?.let { e ->
            ColorPickerDialog(
                title = "Label Text Color",
                initialHex = if (e.style.fontColor.equals("auto", true)) "#1E293B" else e.style.fontColor,
                allowNone = false,
                onSelect = { hex ->
                    onUpdateEdgeStyle { it.copy(fontColor = hex) }
                    colorPickerTarget = ColorPickerTarget.NONE
                },
                onDismiss = { colorPickerTarget = ColorPickerTarget.NONE },
            )
        }
        ColorPickerTarget.EDGE_LABEL_BG -> firstEdge?.let { e ->
            ColorPickerDialog(
                title = "Label Background",
                initialHex = if (e.style.labelBgColor.equals("none", true)) "#FFFFFF" else e.style.labelBgColor,
                allowNone = true,
                onSelect = { hex ->
                    onUpdateEdgeStyle { it.copy(labelBgColor = hex) }
                    colorPickerTarget = ColorPickerTarget.NONE
                },
                onDismiss = { colorPickerTarget = ColorPickerTarget.NONE },
            )
        }
        ColorPickerTarget.NONE -> Unit
    }
}

@Composable
private fun ConnectorInspectorBody(
    edge: EdgeCell,
    onUpdateEdgeStyle: ((EdgeStyle) -> EdgeStyle) -> Unit,
    onUpdateLabel: (String, String) -> Unit,
    onOpenLineColorPicker: () -> Unit,
    onOpenFontColorPicker: () -> Unit,
    onOpenLabelBgPicker: () -> Unit,
    onResetBend: () -> Unit,
    onResetLabel: () -> Unit,
    onBringFront: () -> Unit,
    onSendBack: () -> Unit,
    onToggleLock: () -> Unit = {},
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val es = edge.style
    var activeTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Line", "Label")
    var draftLabel by remember(edge.id, edge.value) { mutableStateOf(edge.value) }

    Column(modifier = modifier.verticalScroll(rememberScrollState())) {
        Text("Connector", style = MaterialTheme.typography.titleLarge)
        Text(
            "Drag endpoints to reattach, or drag midpoint handles to bend.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))

        TabRow(selectedTabIndex = activeTab) {
            tabs.forEachIndexed { idx, title ->
                Tab(
                    selected = activeTab == idx,
                    onClick = { activeTab = idx },
                    text = { Text(title, maxLines = 1) },
                )
            }
        }
        Spacer(Modifier.height(12.dp))

        when (activeTab) {
            0 -> {
                ColorSwatchRow(
                    title = "Line Color",
                    presets = drawioStrokePresets.filterNot { it == "none" || it == "auto" },
                    currentHex = es.strokeColor,
                    onSelect = { hex -> onUpdateEdgeStyle { it.copy(strokeColor = hex) } },
                    onOpenSpectrum = onOpenLineColorPicker,
                )
                Spacer(Modifier.height(12.dp))
                Text("Line Width: ${String.format("%.1f", es.strokeWidth)} px", style = MaterialTheme.typography.labelLarge)
                Slider(
                    value = es.strokeWidth,
                    onValueChange = { w -> onUpdateEdgeStyle { it.copy(strokeWidth = w) } },
                    valueRange = 0.5f..10f,
                )
                Text("Routing Style", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(RouteMode.entries) { rm ->
                        FilterChip(
                            selected = es.routeMode == rm,
                            onClick = { onUpdateEdgeStyle { it.copy(routeMode = rm) } },
                            label = { Text(rm.displayName, maxLines = 1) },
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text("End Arrowhead", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(4.dp))
                ArrowSymbolRow(
                    selected = es.endArrow,
                    isStart = false,
                    onSelect = { at -> onUpdateEdgeStyle { it.copy(endArrow = at) } },
                )
                Spacer(Modifier.height(10.dp))
                Text("Start Arrowhead", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(4.dp))
                ArrowSymbolRow(
                    selected = es.startArrow,
                    isStart = true,
                    onSelect = { at -> onUpdateEdgeStyle { it.copy(startArrow = at) } },
                )
                Spacer(Modifier.height(10.dp))
                Text("Dash Pattern", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DashStyle.entries.forEach { d ->
                        FilterChip(
                            selected = es.dashStyle == d,
                            onClick = { onUpdateEdgeStyle { it.copy(dashStyle = d) } },
                            label = { Text(d.displayName, maxLines = 1) },
                        )
                    }
                }
                if (edge.waypoints.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = onResetBend, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Reset Curve / Elbow Bend")
                    }
                }
            }
            1 -> {
                OutlinedTextField(
                    value = draftLabel,
                    onValueChange = {
                        draftLabel = it
                        onUpdateLabel(edge.id, it)
                    },
                    label = { Text("Connector Label (drag on canvas to move)") },
                    minLines = 1,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth().testTag("edge_label_input"),
                )
                Spacer(Modifier.height(10.dp))
                Text("Font Size: ${es.fontSize.toInt()} sp", style = MaterialTheme.typography.labelLarge)
                Slider(
                    value = es.fontSize,
                    onValueChange = { fs -> onUpdateEdgeStyle { it.copy(fontSize = fs) } },
                    valueRange = 8f..40f,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FormatToggleChip("B", es.bold, FontWeight.Bold, FontStyle.Normal, TextDecoration.None, "Edge Bold") {
                        onUpdateEdgeStyle { it.copy(bold = !it.bold) }
                    }
                    FormatToggleChip("I", es.italic, FontWeight.Normal, FontStyle.Italic, TextDecoration.None, "Edge Italic") {
                        onUpdateEdgeStyle { it.copy(italic = !it.italic) }
                    }
                    FormatToggleChip("U", es.underline, FontWeight.Normal, FontStyle.Normal, TextDecoration.Underline, "Edge Underline") {
                        onUpdateEdgeStyle { it.copy(underline = !it.underline) }
                    }
                    FormatToggleChip("S", es.strikethrough, FontWeight.Normal, FontStyle.Normal, TextDecoration.LineThrough, "Edge Strikethrough") {
                        onUpdateEdgeStyle { it.copy(strikethrough = !it.strikethrough) }
                    }
                }
                Spacer(Modifier.height(10.dp))
                FontDropdownSelector(
                    selectedFontFamily = es.fontFamily,
                    onSelectFont = { fc -> onUpdateEdgeStyle { it.copy(fontFamily = fc.drawioName) } },
                    testTag = "edge_font_dropdown",
                )
                Spacer(Modifier.height(10.dp))
                ColorSwatchRow(
                    title = "Text Color",
                    presets = drawioTextPresets,
                    currentHex = es.fontColor,
                    onSelect = { hex -> onUpdateEdgeStyle { it.copy(fontColor = hex) } },
                    onOpenSpectrum = onOpenFontColorPicker,
                )
                Spacer(Modifier.height(10.dp))
                ColorSwatchRow(
                    title = "Label Background",
                    presets = listOf("none", "#FFFFFF", "#F8FAFC", "#0F172A", "#DAE8FC", "#FFF2CC"),
                    currentHex = es.labelBgColor,
                    onSelect = { hex -> onUpdateEdgeStyle { it.copy(labelBgColor = hex) } },
                    onOpenSpectrum = onOpenLabelBgPicker,
                )
                if (edge.labelOffsetX != 0f || edge.labelOffsetY != 0f) {
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(onClick = onResetLabel, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Center Label on Line")
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        HorizontalDivider()
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            FilledTonalButton(
                onClick = onBringFront,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                ),
                modifier = Modifier.weight(1f).height(48.dp),
            ) {
                Text("Front")
            }
            FilledTonalButton(
                onClick = onSendBack,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                ),
                modifier = Modifier.weight(1f).height(48.dp),
            ) {
                Text("Back")
            }
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = onToggleLock,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
            modifier = Modifier.fillMaxWidth().height(48.dp),
        ) {
            Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Lock Connector")
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = onDelete,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
            modifier = Modifier.fillMaxWidth().height(48.dp),
        ) {
            Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Delete Line")
        }
    }
}

@Composable
private fun ArrowSymbolRow(
    selected: ArrowType,
    isStart: Boolean,
    onSelect: (ArrowType) -> Unit,
) {
    val density = LocalDensity.current
    val fgColor = MaterialTheme.colorScheme.onSurface
    val primaryColor = MaterialTheme.colorScheme.primary
    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(ArrowType.entries) { at ->
            val isSelected = selected == at
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                border = androidx.compose.foundation.BorderStroke(
                    width = if (isSelected) 1.8.dp else 1.dp,
                    color = if (isSelected) primaryColor else MaterialTheme.colorScheme.outlineVariant,
                ),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .width(56.dp)
                    .height(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onSelect(at) }
                    .semantics { contentDescription = "${if (isStart) "Start" else "End"} arrowhead ${at.displayName}" }
                    .testTag("arrow_${if (isStart) "start" else "end"}_${at.name.lowercase()}"),
            ) {
                Canvas(modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 10.dp)) {
                    val scale = density.density.coerceAtLeast(1f)
                    val wLogical = size.width / scale
                    val hLogical = size.height / scale
                    val tintArgb = (if (isSelected) primaryColor else fgColor).toArgb()
                    drawIntoCanvas { c ->
                        val nc = c.nativeCanvas
                        nc.save()
                        nc.scale(scale, scale)
                        ShapeVectorRenderer.drawArrowHeadPreview(nc, wLogical, hLogical, at, tintArgb, isStart)
                        nc.restore()
                    }
                }
            }
        }
    }
}

@Composable
private fun FormatToggleChip(
    symbol: String,
    selected: Boolean,
    weight: FontWeight,
    fontStyle: FontStyle,
    decoration: TextDecoration,
    contentDescription: String,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag("fmt_${contentDescription.lowercase().replace(' ', '_')}"),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = symbol,
                fontWeight = weight,
                fontStyle = fontStyle,
                textDecoration = decoration,
                style = MaterialTheme.typography.titleMedium,
            )
        }
    }
}

@Composable
private fun FontDropdownSelector(
    selectedFontFamily: String,
    onSelectFont: (FontChoice) -> Unit,
    testTag: String,
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedChoice = FontChoice.fromDrawio(selectedFontFamily)
    val selectedFont = remember(selectedChoice) {
        FontFamily(Font(ShapeVectorRenderer.fontResId(selectedChoice)))
    }
    Box(modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = selectedChoice.displayName,
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label = { Text("Font") },
            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = selectedFont),
            trailingIcon = {
                Icon(
                    imageVector = Icons.Rounded.ArrowDropDown,
                    contentDescription = "Select font family",
                )
            },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(testTag),
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .clip(RoundedCornerShape(14.dp))
                .clickable { expanded = true },
        )
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.heightIn(max = 320.dp),
        ) {
            FontChoice.entries.forEach { fc ->
                val isSelected = fc == selectedChoice
                val itemFont = remember(fc) {
                    FontFamily(Font(ShapeVectorRenderer.fontResId(fc)))
                }
                DropdownMenuItem(
                    text = {
                        Text(
                            text = fc.displayName,
                            fontFamily = itemFont,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        )
                    },
                    onClick = {
                        expanded = false
                        onSelectFont(fc)
                    },
                )
            }
        }
    }
}

@Composable
private fun PixelNumberField(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    onValueChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { s -> if (s.isEmpty() || s == "-" || s.matches(Regex("-?\\d*\\.?\\d*"))) onValueChange(s) },
        label = { Text(label, maxLines = 1) },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier,
    )
}

@Composable
private fun ColorSwatchRow(
    title: String,
    presets: List<String>,
    currentHex: String,
    onSelect: (String) -> Unit,
    onOpenSpectrum: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, style = MaterialTheme.typography.labelLarge)
            Text(
                text = when {
                    currentHex.equals("none", true) -> "None"
                    currentHex.equals("auto", true) -> "Auto"
                    else -> currentHex.uppercase()
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            item {
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.secondaryContainer)
                        .border(1.2.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                        .clickable(onClick = onOpenSpectrum)
                        .testTag("color_spectrum_${title.lowercase().replace(' ', '_')}"),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ColorLens,
                        contentDescription = "Open full RGB color spectrum for $title",
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }
            items(presets) { hex ->
                val isSelected = currentHex.equals(hex, ignoreCase = true)
                val parsed = when {
                    hex == "none" -> Color.Transparent
                    hex == "auto" -> MaterialTheme.colorScheme.surfaceContainerHighest
                    else -> Color(ShapeVectorRenderer.parseColorSafe(hex))
                }
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(parsed)
                        .border(
                            width = if (isSelected) 3.dp else 1.2.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                            shape = CircleShape,
                        )
                        .clickable { onSelect(hex) },
                    contentAlignment = Alignment.Center,
                ) {
                    if (hex == "none") {
                        Text("∅", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else if (hex == "auto") {
                        Text("A", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }
    }
}
