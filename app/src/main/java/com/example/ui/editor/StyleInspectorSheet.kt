package com.example.ui.editor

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FormatAlignCenter
import androidx.compose.material.icons.rounded.FormatAlignLeft
import androidx.compose.material.icons.rounded.FormatAlignRight
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatItalic
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.model.ArrowType
import com.example.core.model.CellStyle
import com.example.core.model.DashStyle
import com.example.core.model.DiagramCell
import com.example.core.model.EdgeCell
import com.example.core.model.EdgeStyle
import com.example.core.model.RouteMode
import com.example.core.model.TextAlignMode
import com.example.core.model.VertexCell
import com.example.core.shapes.ShapeVectorRenderer
import kotlin.math.roundToInt

private val drawioFillPresets = listOf(
    "#DAE8FC", "#D5E8D4", "#FFF2CC", "#FFE6CC", "#F8CECC", "#E1D5E7",
    "#E0F2FE", "#DCFCE7", "#FFFFFF", "#F1F5F9", "#2563EB", "#1E293B", "none",
)

private val drawioStrokePresets = listOf(
    "#6C8EBF", "#82B366", "#D6B656", "#D79B00", "#B85450", "#9673A6",
    "#0284C7", "#16A34A", "#2563EB", "#475569", "#0F172A", "none",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StyleInspectorSheet(
    selectedCells: List<DiagramCell>,
    onUpdateVertexStyle: ((CellStyle) -> CellStyle) -> Unit,
    onUpdateEdgeStyle: ((EdgeStyle) -> EdgeStyle) -> Unit,
    onUpdateLabel: (String, String) -> Unit,
    onNudge: (dx: Float, dy: Float, dw: Float, dh: Float) -> Unit,
    onBringFront: () -> Unit,
    onSendBack: () -> Unit,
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
            onNudge = onNudge,
            onBringFront = onBringFront,
            onSendBack = onSendBack,
            onDuplicate = onDuplicate,
            onDelete = onDelete,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
        )
    }
}

@Composable
fun StyleInspectorContent(
    selectedCells: List<DiagramCell>,
    onUpdateVertexStyle: ((CellStyle) -> CellStyle) -> Unit,
    onUpdateEdgeStyle: ((EdgeStyle) -> EdgeStyle) -> Unit,
    onUpdateLabel: (String, String) -> Unit,
    onNudge: (dx: Float, dy: Float, dw: Float, dh: Float) -> Unit,
    onBringFront: () -> Unit,
    onSendBack: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val firstVertex = selectedCells.filterIsInstance<VertexCell>().firstOrNull()
    val firstEdge = selectedCells.filterIsInstance<EdgeCell>().firstOrNull()
    if (firstVertex == null && firstEdge == null) {
        Column(modifier.padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Select a shape or connector to inspect styles", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }

    var activeTab by remember(firstEdge != null && firstVertex == null) {
        mutableIntStateOf(if (firstVertex == null && firstEdge != null) 2 else 0)
    }
    val tabs = listOf("Style", "Text", "Line", "Arrange")

    Column(modifier = modifier.verticalScroll(rememberScrollState())) {
        Text(
            text = if (selectedCells.size > 1) "${selectedCells.size} Selected" else if (firstVertex != null) "Shape Inspector" else "Connector Inspector",
            style = MaterialTheme.typography.titleLarge,
        )
        Spacer(Modifier.height(8.dp))

        TabRow(selectedTabIndex = activeTab) {
            tabs.forEachIndexed { idx, title ->
                Tab(selected = activeTab == idx, onClick = { activeTab = idx }, text = { Text(title, maxLines = 1) })
            }
        }
        Spacer(Modifier.height(14.dp))

        when (activeTab) {
            0 -> { // Style (Fill & Stroke)
                if (firstVertex != null) {
                    val s = firstVertex.style
                    ColorSwatchRow("Fill Color", drawioFillPresets, s.fillColor) { hex ->
                        onUpdateVertexStyle { it.copy(fillColor = hex) }
                    }
                    Spacer(Modifier.height(12.dp))
                    ColorSwatchRow("Border Color", drawioStrokePresets, s.strokeColor) { hex ->
                        onUpdateVertexStyle { it.copy(strokeColor = hex) }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text("Border Width: ${String.format("%.1f", s.strokeWidth)} px", style = MaterialTheme.typography.labelLarge)
                    Slider(
                        value = s.strokeWidth,
                        onValueChange = { v -> onUpdateVertexStyle { it.copy(strokeWidth = v) } },
                        valueRange = 0.5f..8f,
                    )
                    Text("Opacity: ${(s.opacity * 100).roundToInt()}%", style = MaterialTheme.typography.labelLarge)
                    Slider(
                        value = s.opacity,
                        onValueChange = { v -> onUpdateVertexStyle { it.copy(opacity = v) } },
                        valueRange = 0.15f..1f,
                    )
                    Text("Dash Pattern", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DashStyle.entries.forEach { d ->
                            FilterChip(
                                selected = s.dashStyle == d,
                                onClick = { onUpdateVertexStyle { it.copy(dashStyle = d) } },
                                label = { Text(d.displayName) },
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Rounded corners", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = s.rounded, onCheckedChange = { r -> onUpdateVertexStyle { it.copy(rounded = r) } })
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Drop shadow", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = s.shadow, onCheckedChange = { sh -> onUpdateVertexStyle { it.copy(shadow = sh) } })
                    }
                } else {
                    Text("Select a shape to edit fill & border properties.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            1 -> { // Text
                val targetCell = firstVertex ?: firstEdge
                if (targetCell != null) {
                    var draftText by remember(targetCell.id, targetCell.value) { mutableStateOf(targetCell.value) }
                    OutlinedTextField(
                        value = draftText,
                        onValueChange = {
                            draftText = it
                            onUpdateLabel(targetCell.id, it)
                        },
                        label = { Text("Label (use --- for UML/ER divider)") },
                        minLines = 2,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth().testTag("inspector_label_input"),
                    )
                    Spacer(Modifier.height(10.dp))
                    if (firstVertex != null) {
                        val s = firstVertex.style
                        Text("Font Size: ${s.fontSize.toInt()} sp", style = MaterialTheme.typography.labelLarge)
                        Slider(
                            value = s.fontSize,
                            onValueChange = { fs -> onUpdateVertexStyle { it.copy(fontSize = fs) } },
                            valueRange = 9f..36f,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = s.bold,
                                onClick = { onUpdateVertexStyle { it.copy(bold = !it.bold) } },
                                label = { Text("Bold") },
                                leadingIcon = { Icon(Icons.Rounded.FormatBold, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            )
                            FilterChip(
                                selected = s.italic,
                                onClick = { onUpdateVertexStyle { it.copy(italic = !it.italic) } },
                                label = { Text("Italic") },
                                leadingIcon = { Icon(Icons.Rounded.FormatItalic, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextAlignMode.entries.forEach { align ->
                                IconButton(
                                    onClick = { onUpdateVertexStyle { it.copy(align = align) } },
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
                        ColorSwatchRow("Text Color", drawioStrokePresets, s.fontColor) { hex ->
                            onUpdateVertexStyle { it.copy(fontColor = hex) }
                        }
                    }
                }
            }
            2 -> { // Connector / Line
                if (firstEdge != null) {
                    val es = firstEdge.style
                    ColorSwatchRow("Line Color", drawioStrokePresets, es.strokeColor) { hex ->
                        onUpdateEdgeStyle { it.copy(strokeColor = hex) }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("Routing Style", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        RouteMode.entries.forEach { rm ->
                            FilterChip(
                                selected = es.routeMode == rm,
                                onClick = { onUpdateEdgeStyle { it.copy(routeMode = rm) } },
                                label = { Text(rm.displayName) },
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("End Arrowhead", style = MaterialTheme.typography.labelLarge)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(ArrowType.entries) { at ->
                            FilterChip(
                                selected = es.endArrow == at,
                                onClick = { onUpdateEdgeStyle { it.copy(endArrow = at) } },
                                label = { Text(at.displayName) },
                            )
                        }
                    }
                    Text("Start Arrowhead", style = MaterialTheme.typography.labelLarge)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(ArrowType.entries) { at ->
                            FilterChip(
                                selected = es.startArrow == at,
                                onClick = { onUpdateEdgeStyle { it.copy(startArrow = at) } },
                                label = { Text(at.displayName) },
                            )
                        }
                    }
                    Text("Dash Pattern", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DashStyle.entries.forEach { d ->
                            FilterChip(
                                selected = es.dashStyle == d,
                                onClick = { onUpdateEdgeStyle { it.copy(dashStyle = d) } },
                                label = { Text(d.displayName) },
                            )
                        }
                    }
                } else {
                    Text("Select a connector line to configure routing & arrowheads.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            3 -> { // Arrange
                if (firstVertex != null) {
                    Text(
                        "X: ${firstVertex.x.toInt()}  •  Y: ${firstVertex.y.toInt()}  •  W: ${firstVertex.width.toInt()}  •  H: ${firstVertex.height.toInt()}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = { onNudge(-10f, 0f, 0f, 0f) }, modifier = Modifier.weight(1f).height(48.dp)) { Text("← X") }
                        OutlinedButton(onClick = { onNudge(10f, 0f, 0f, 0f) }, modifier = Modifier.weight(1f).height(48.dp)) { Text("X →") }
                        OutlinedButton(onClick = { onNudge(0f, -10f, 0f, 0f) }, modifier = Modifier.weight(1f).height(48.dp)) { Text("↑ Y") }
                        OutlinedButton(onClick = { onNudge(0f, 10f, 0f, 0f) }, modifier = Modifier.weight(1f).height(48.dp)) { Text("Y ↓") }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = { onNudge(0f, 0f, -16f, 0f) }, modifier = Modifier.weight(1f).height(48.dp)) { Text("-W") }
                        OutlinedButton(onClick = { onNudge(0f, 0f, 16f, 0f) }, modifier = Modifier.weight(1f).height(48.dp)) { Text("+W") }
                        OutlinedButton(onClick = { onNudge(0f, 0f, 0f, -12f) }, modifier = Modifier.weight(1f).height(48.dp)) { Text("-H") }
                        OutlinedButton(onClick = { onNudge(0f, 0f, 0f, 12f) }, modifier = Modifier.weight(1f).height(48.dp)) { Text("+H") }
                    }
                    Spacer(Modifier.height(12.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    FilledTonalButton(onClick = onBringFront, modifier = Modifier.weight(1f).height(48.dp)) {
                        Icon(Icons.Rounded.ArrowUpward, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Front")
                    }
                    FilledTonalButton(onClick = onSendBack, modifier = Modifier.weight(1f).height(48.dp)) {
                        Icon(Icons.Rounded.ArrowDownward, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Back")
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = onDuplicate, modifier = Modifier.weight(1f).height(48.dp)) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Duplicate")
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

@Composable
private fun ColorSwatchRow(
    title: String,
    presets: List<String>,
    currentHex: String,
    onSelect: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.labelLarge)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(presets) { hex ->
                val isSelected = currentHex.equals(hex, ignoreCase = true)
                val parsed = if (hex == "none") Color.Transparent else Color(ShapeVectorRenderer.parseColorSafe(hex))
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
                    }
                }
            }
        }
    }
}
