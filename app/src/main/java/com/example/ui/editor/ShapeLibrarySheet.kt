package com.example.ui.editor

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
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
    onInsertShape: (ShapeDef) -> Unit,
    onInsertCustomItem: (CustomLibraryItem) -> Unit,
    onOpenMoreShapes: () -> Unit,
    onImportCustomLibrary: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var query by remember { mutableStateOf("") }
    var activeLibId by remember { mutableStateOf("ALL_PINNED") }

    val pinnedLibraries = remember(pinnedLibraryIds) {
        ShapeCatalog.libraries.filter { it.id in pinnedLibraryIds }
    }
    val customItems = remember(customLibraries, activeLibId) {
        if (activeLibId.startsWith("custom_")) {
            val id = activeLibId.removePrefix("custom_")
            customLibraries.firstOrNull { it.id == id }?.items.orEmpty()
        } else {
            emptyList()
        }
    }
    val displayedShapes = remember(query, activeLibId, pinnedLibraryIds) {
        when {
            query.isNotBlank() -> ShapeCatalog.search(query, onlyPinnedIds = null)
            activeLibId == "ALL_PINNED" -> ShapeCatalog.search("", onlyPinnedIds = pinnedLibraryIds)
            activeLibId.startsWith("custom_") -> emptyList()
            else -> ShapeCatalog.libraries.firstOrNull { it.id == activeLibId }?.shapes.orEmpty()
        }
    }

    Column(
        modifier = modifier.padding(horizontal = 16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Shape Library", style = MaterialTheme.typography.titleLarge)
            Text(
                text = "${ShapeCatalog.allShapes.size} built-in",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(10.dp))

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text(stringResource(R.string.search_shapes_hint)) },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear shape search")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("shape_search_input"),
        )
        Spacer(Modifier.height(10.dp))

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                FilterChip(
                    selected = activeLibId == "ALL_PINNED" && query.isEmpty(),
                    onClick = { activeLibId = "ALL_PINNED"; query = "" },
                    label = { Text("Pinned") },
                )
            }
            items(pinnedLibraries, key = { it.id }) { lib ->
                FilterChip(
                    selected = activeLibId == lib.id && query.isEmpty(),
                    onClick = { activeLibId = lib.id; query = "" },
                    label = { Text(lib.shortName) },
                    modifier = Modifier.testTag("shape_tab_${lib.id}"),
                )
            }
            items(customLibraries, key = { it.id }) { cLib ->
                FilterChip(
                    selected = activeLibId == "custom_${cLib.id}" && query.isEmpty(),
                    onClick = { activeLibId = "custom_${cLib.id}"; query = "" },
                    label = { Text(cLib.name) },
                )
            }
        }
        Spacer(Modifier.height(10.dp))

        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 86.dp),
            contentPadding = PaddingValues(bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .heightIn(min = 220.dp, max = 350.dp),
        ) {
            if (activeLibId.startsWith("custom_") && query.isEmpty()) {
                items(customItems) { item ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onInsertCustomItem(item) },
                    ) {
                        Column(
                            modifier = Modifier.padding(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(PaperCanvasBg),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(item.title.take(2).uppercase(), style = MaterialTheme.typography.titleSmall)
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(item.title, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            } else {
                items(displayedShapes, key = { it.key }) { def ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onInsertShape(def) }
                            .testTag("shape_item_${def.key}"),
                    ) {
                        Column(
                            modifier = Modifier.padding(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(PaperCanvasBg)
                                    .padding(4.dp),
                            ) {
                                ShapePreviewIcon(def, modifier = Modifier.fillMaxWidth().height(40.dp))
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = def.label,
                                style = MaterialTheme.typography.labelSmall,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilledTonalButton(
                onClick = onOpenMoreShapes,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("more_shapes_button"),
            ) {
                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.action_more_shapes), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            OutlinedButton(
                onClick = onImportCustomLibrary,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("import_library_button"),
            ) {
                Icon(Icons.Outlined.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Import .xml", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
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
