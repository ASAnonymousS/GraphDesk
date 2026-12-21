package com.example.ui.editor

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.model.CustomLibraryItem
import com.example.core.shapes.ShapeCatalog
import com.example.core.shapes.ShapeDef
import com.example.ui.components.ShapePreviewIcon
import com.example.ui.theme.PaperCanvasBg
import com.example.viewmodel.ParsedCustomLibrary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShapeLibrarySheet(
    pinnedLibraryIds: Set<String>,
    customLibraries: List<ParsedCustomLibrary>,
    whiteBackground: Boolean,
    isDark: Boolean = false,
    onInsertShape: (ShapeDef) -> Unit,
    onInsertCustomItem: (CustomLibraryItem) -> Unit,
    onOpenMoreShapes: () -> Unit,
    onImportCustomLibrary: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        ShapeLibraryPanelContent(
            pinnedLibraryIds = pinnedLibraryIds,
            customLibraries = customLibraries,
            whiteBackground = whiteBackground,
            isDark = isDark,
            onInsertShape = onInsertShape,
            onInsertCustomItem = onInsertCustomItem,
            onOpenMoreShapes = onOpenMoreShapes,
            onImportCustomLibrary = onImportCustomLibrary,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp),
        )
    }
}

@Composable
fun ShapeLibraryPanelContent(
    pinnedLibraryIds: Set<String>,
    customLibraries: List<ParsedCustomLibrary>,
    whiteBackground: Boolean = false,
    isDark: Boolean = false,
    onInsertShape: (ShapeDef) -> Unit,
    onInsertCustomItem: (CustomLibraryItem) -> Unit,
    onOpenMoreShapes: () -> Unit,
    onImportCustomLibrary: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var query by remember { mutableStateOf("") }
    // Foldable draw.io-style accordion: first pinned library starts expanded
    var expandedIds by remember(pinnedLibraryIds) {
        mutableStateOf(
            setOfNotNull(
                ShapeCatalog.libraries.firstOrNull { it.id in pinnedLibraryIds }?.id
                    ?: ShapeCatalog.libraries.firstOrNull()?.id,
            ),
        )
    }
    var barsVisible by remember { mutableStateOf(true) }
    val listState = rememberLazyListState()

    val scrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < -10f && barsVisible && query.isEmpty()) {
                    barsVisible = false
                } else if (available.y > 10f && !barsVisible) {
                    barsVisible = true
                }
                return Offset.Zero
            }
        }
    }

    val pinnedLibraries = remember(pinnedLibraryIds) {
        ShapeCatalog.libraries.filter { it.id in pinnedLibraryIds }
    }
    val searchMatches = remember(query) {
        if (query.isNotBlank()) ShapeCatalog.search(query, onlyPinnedIds = null) else emptyList()
    }

    Column(
        modifier = modifier
            .padding(horizontal = 10.dp)
            .nestedScroll(scrollConnection),
    ) {
        // Collapsible Search Bar (browser-like hide on scroll down, show on scroll up)
        AnimatedVisibility(
            visible = barsVisible || query.isNotEmpty(),
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(stringResource(R.string.search_shapes_hint), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear shape search", modifier = Modifier.size(18.dp))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(26.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("shape_search_input"),
                )
                Spacer(Modifier.height(6.dp))
            }
        }

        // Vertically stacked foldable accordion categories (draw.io layout)
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            if (query.isNotBlank()) {
                val rows = searchMatches.chunked(4)
                if (rows.isEmpty()) {
                    item {
                        Text(
                            "No shapes match “$query”",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                } else {
                    items(rows) { rowShapes ->
                        ShapeGridRow(rowShapes, whiteBackground, isDark, onInsertShape)
                    }
                }
            } else {
                pinnedLibraries.forEach { lib ->
                    val expanded = lib.id in expandedIds
                    item(key = "hdr_${lib.id}") {
                        AccordionHeader(
                            title = lib.name,
                            count = lib.shapes.size,
                            expanded = expanded,
                            onClick = {
                                expandedIds = if (expanded) expandedIds - lib.id else expandedIds + lib.id
                            },
                            testTag = "shape_cat_${lib.id}",
                        )
                    }
                    if (expanded) {
                        val rows = lib.shapes.chunked(4)
                        items(rows.size, key = { idx -> "${lib.id}_row_$idx" }) { idx ->
                            ShapeGridRow(rows[idx], whiteBackground, isDark, onInsertShape)
                        }
                    }
                }
                customLibraries.forEach { cLib ->
                    val keyId = "custom_${cLib.id}"
                    val expanded = keyId in expandedIds
                    item(key = "hdr_$keyId") {
                        AccordionHeader(
                            title = cLib.name,
                            count = cLib.items.size,
                            expanded = expanded,
                            onClick = {
                                expandedIds = if (expanded) expandedIds - keyId else expandedIds + keyId
                            },
                            testTag = "shape_cat_$keyId",
                        )
                    }
                    if (expanded) {
                        val rows = cLib.items.chunked(4)
                        items(rows.size, key = { idx -> "${keyId}_row_$idx" }) { idx ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                rows[idx].forEach { item ->
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (whiteBackground) PaperCanvasBg else Color.Transparent)
                                            .clickable { onInsertCustomItem(item) },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = item.title.take(3).uppercase(),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (whiteBackground) Color(0xFF0F172A) else MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                }
                                repeat(4 - rows[idx].size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }
        }

        // Collapsible Bottom Action Bar (+ More Shapes & Import .xml)
        AnimatedVisibility(
            visible = barsVisible || query.isNotEmpty(),
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Column {
                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FilledTonalButton(
                        onClick = onOpenMoreShapes,
                        shape = RoundedCornerShape(24.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("more_shapes_button"),
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Shapes", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = onImportCustomLibrary,
                        shape = RoundedCornerShape(24.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("import_library_button"),
                    ) {
                        Icon(Icons.Outlined.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Import", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun AccordionHeader(
    title: String,
    count: Int,
    expanded: Boolean,
    onClick: () -> Unit,
    testTag: String,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (expanded) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 42.dp)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (expanded) Icons.Rounded.ExpandMore else Icons.Rounded.ChevronRight,
                contentDescription = if (expanded) "Collapse $title" else "Expand $title",
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ShapeGridRow(
    shapes: List<ShapeDef>,
    whiteBackground: Boolean,
    isDark: Boolean,
    onInsertShape: (ShapeDef) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        shapes.forEach { def ->
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (whiteBackground) PaperCanvasBg else Color.Transparent)
                    .clickable { onInsertShape(def) }
                    .padding(3.dp)
                    .testTag("shape_item_${def.key}"),
                contentAlignment = Alignment.Center,
            ) {
                ShapePreviewIcon(
                    shapeDef = def,
                    darkCanvas = isDark && !whiteBackground,
                    modifier = Modifier.fillMaxWidth().height(40.dp),
                )
            }
        }
        repeat(4 - shapes.size) { Spacer(Modifier.weight(1f)) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoreShapesSheet(
    pinnedLibraryIds: Set<String>,
    customLibraries: List<ParsedCustomLibrary>,
    onToggleLibrary: (String) -> Unit,
    onDeleteCustomLibrary: (String) -> Unit,
    onImportCustomLibrary: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("More Shapes (16 Libraries)", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Toggle categories shown in your Shape Drawer",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = onDismiss) { Text("Done") }
            }
            Spacer(Modifier.height(8.dp))

            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(ShapeCatalog.libraries, key = { it.id }) { lib ->
                    val checked = lib.id in pinnedLibraryIds
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (checked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                        else MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onToggleLibrary(lib.id) },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = checked, onCheckedChange = { onToggleLibrary(lib.id) })
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(lib.name, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "${lib.shapes.size} shapes • ${lib.description}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
                if (customLibraries.isNotEmpty()) {
                    item {
                        Text(
                            "Imported Custom Libraries",
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                        )
                    }
                    items(customLibraries, key = { it.id }) { cLib ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(cLib.name, style = MaterialTheme.typography.titleSmall)
                                    Text("${cLib.items.size} custom shapes", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                IconButton(onClick = { onDeleteCustomLibrary(cLib.id) }) {
                                    Icon(Icons.Outlined.Delete, contentDescription = "Delete custom library")
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            FilledTonalButton(
                onClick = onImportCustomLibrary,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 20.dp)
                    .height(48.dp),
            ) {
                Icon(Icons.Outlined.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.action_import_library))
            }
        }
    }
}
