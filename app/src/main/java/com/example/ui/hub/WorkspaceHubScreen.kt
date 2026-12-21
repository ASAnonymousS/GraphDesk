package com.example.ui.hub

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.NoteAdd
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.model.AppSettings
import com.example.core.model.SyncState
import com.example.data.DiagramRecord
import com.example.data.DriveDiagramFile
import com.example.data.FolderRecord
import com.example.ui.components.DiagramThumbnail
import com.example.ui.theme.DirtyAmber
import com.example.ui.theme.PaperCanvasBg
import com.example.ui.theme.SyncedGreen
import com.example.viewmodel.DriveUiState
import com.example.viewmodel.HubFilter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun WorkspaceHubScreen(
    diagrams: List<DiagramRecord>,
    folders: List<FolderRecord>,
    selectedFolderId: String?,
    settings: AppSettings,
    driveState: DriveUiState,
    filter: HubFilter,
    searchQuery: String,
    isDark: Boolean,
    onFilterChange: (HubFilter) -> Unit,
    onSearchChange: (String) -> Unit,
    onSelectFolder: (String?) -> Unit,
    onCreateFolder: (String) -> Unit,
    onRenameFolder: (String, String) -> Unit,
    onDeleteFolder: (String) -> Unit,
    onMoveDiagramToFolder: (diagramId: String, folderId: String?) -> Unit,
    onNewDiagram: () -> Unit,
    onOpenFile: () -> Unit,
    onOpenDiagram: (DiagramRecord) -> Unit,
    onToggleFavorite: (DiagramRecord) -> Unit,
    onDeleteDiagram: (DiagramRecord) -> Unit,
    onOpenSettings: () -> Unit,
    onToggleTheme: () -> Unit,
    onConnectDrive: () -> Unit,
    onRefreshDrive: () -> Unit,
    onOpenDriveFile: (DriveDiagramFile) -> Unit,
) {
    var createFolderOpen by remember { mutableStateOf(false) }
    var fabMenuOpen by remember { mutableStateOf(false) }
    var renamingFolder by remember { mutableStateOf<FolderRecord?>(null) }
    var folderMenuForId by remember { mutableStateOf<String?>(null) }

    val visibleFilters = remember(settings.driveConnected) {
        if (settings.driveConnected) HubFilter.entries else HubFilter.entries.filterNot { it == HubFilter.DRIVE }
    }

    val showFoldersInGrid = filter == HubFilter.ALL && selectedFolderId == null && searchQuery.isBlank()

    val filteredDiagrams = remember(diagrams, filter, searchQuery, selectedFolderId) {
        val q = searchQuery.trim().lowercase()
        diagrams.filter { rec ->
            val matchesFilter = when (filter) {
                HubFilter.ALL -> !rec.isTemplate
                HubFilter.RECENT -> !rec.isTemplate
                HubFilter.FAVORITES -> !rec.isTemplate && rec.isFavorite
                HubFilter.TEMPLATES -> rec.isTemplate
                HubFilter.DRIVE -> !rec.isTemplate && rec.driveFileId != null
            }
            val matchesFolder = when {
                filter == HubFilter.TEMPLATES -> true
                selectedFolderId != null -> !rec.isTemplate && rec.folderId == selectedFolderId
                filter == HubFilter.ALL && q.isEmpty() -> rec.folderId == null
                else -> true
            }
            val matchesQuery = q.isEmpty() || rec.title.lowercase().contains(q) || rec.category.lowercase().contains(q)
            matchesFilter && matchesFolder && matchesQuery
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.headlineSmall,
                            )
                            Text(
                                text = if (settings.driveConnected) "Linked: ${settings.driveAccountEmail}" else stringResource(R.string.tagline_offline),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = onToggleTheme,
                        modifier = Modifier.testTag("hub_theme_toggle"),
                    ) {
                        Icon(
                            imageVector = if (isDark) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                            contentDescription = "Cycle light, dark, and AMOLED mode",
                        )
                    }
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("hub_settings_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = "Open settings",
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        floatingActionButton = {
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.navigationBarsPadding(),
            ) {
                AnimatedVisibility(
                    visible = fabMenuOpen,
                    enter = slideInVertically { it / 2 } + fadeIn(),
                    exit = slideOutVertically { it / 2 } + fadeOut(),
                ) {
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                shadowElevation = 2.dp,
                            ) {
                                Text(
                                    text = "New Folder",
                                    style = MaterialTheme.typography.labelLarge,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                )
                            }
                            SmallFloatingActionButton(
                                onClick = {
                                    fabMenuOpen = false
                                    createFolderOpen = true
                                },
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(48.dp).testTag("fab_new_folder"),
                            ) {
                                Icon(Icons.Outlined.CreateNewFolder, contentDescription = "New folder")
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                shadowElevation = 2.dp,
                            ) {
                                Text(
                                    text = "New Diagram",
                                    style = MaterialTheme.typography.labelLarge,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                )
                            }
                            SmallFloatingActionButton(
                                onClick = {
                                    fabMenuOpen = false
                                    onNewDiagram()
                                },
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(48.dp).testTag("fab_new_diagram"),
                            ) {
                                Icon(Icons.Rounded.NoteAdd, contentDescription = "New diagram")
                            }
                        }
                    }
                }
                FloatingActionButton(
                    onClick = { fabMenuOpen = !fabMenuOpen },
                    modifier = Modifier.testTag("hub_new_diagram_fab"),
                ) {
                    Icon(
                        imageVector = if (fabMenuOpen) Icons.Rounded.Close else Icons.Rounded.Add,
                        contentDescription = if (fabMenuOpen) "Close create menu" else "Create diagram or folder",
                    )
                }
            }
        },
    ) { innerPadding ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 166.dp),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = innerPadding.calculateTopPadding() + 4.dp,
                bottom = innerPadding.calculateBottomPadding() + 92.dp,
            ),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            // Search & Quick Actions
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchChange,
                        placeholder = { Text(stringResource(R.string.search_diagrams_hint)) },
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { onSearchChange("") }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(28.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("hub_search_input"),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = onOpenFile,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("hub_open_file_button"),
                            shape = RoundedCornerShape(16.dp),
                        ) {
                            Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.action_open_file), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        FilledTonalButton(
                            onClick = if (settings.driveConnected) {
                                {
                                    onFilterChange(HubFilter.DRIVE)
                                    onRefreshDrive()
                                }
                            } else {
                                onConnectDrive
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("hub_drive_button"),
                            shape = RoundedCornerShape(16.dp),
                        ) {
                            Icon(
                                imageVector = if (settings.driveConnected) Icons.Outlined.CloudDone else Icons.Outlined.Cloud,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (settings.driveConnected) "Drive Files" else "Google Acct",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    // Filter chips
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(visibleFilters) { chip ->
                            FilterChip(
                                selected = filter == chip,
                                onClick = {
                                    onFilterChange(chip)
                                    if (chip != HubFilter.ALL) onSelectFolder(null)
                                    if (chip == HubFilter.DRIVE) onRefreshDrive()
                                },
                                label = { Text(chip.label) },
                                modifier = Modifier.testTag("hub_filter_${chip.name.lowercase()}"),
                            )
                        }
                    }
                }
            }

            // Optional Google Drive files browser when user selected Drive chip
            if (filter == HubFilter.DRIVE && settings.driveConnected) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    DriveFilesSection(
                        driveState = driveState,
                        email = settings.driveAccountEmail,
                        onRefresh = onRefreshDrive,
                        onOpenDriveFile = onOpenDriveFile,
                    )
                }
            }

            // Section Header (with Back arrow when inside a folder)
            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val activeFolderName = folders.firstOrNull { it.id == selectedFolderId }?.name
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (selectedFolderId != null) {
                            IconButton(
                                onClick = { onSelectFolder(null) },
                                modifier = Modifier.testTag("folder_back_button"),
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to all folders")
                            }
                        }
                        Text(
                            text = activeFolderName ?: when (filter) {
                                HubFilter.TEMPLATES -> "Starter Templates"
                                HubFilter.FAVORITES -> "Favorites"
                                HubFilter.RECENT -> "Your Diagrams"
                                HubFilter.DRIVE -> "Synced Local Copies"
                                HubFilter.ALL -> "Your Workspace"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    val totalShown = filteredDiagrams.size + (if (showFoldersInGrid) folders.size else 0)
                    Text(
                        text = "$totalShown items",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Render folders as cards directly inside the main grid
            if (showFoldersInGrid && folders.isNotEmpty()) {
                items(folders, key = { "folder_${it.id}" }) { folder ->
                    val count = diagrams.count { !it.isTemplate && it.folderId == folder.id }
                    Box {
                        ElevatedCard(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.elevatedCardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            ),
                            elevation = CardDefaults.elevatedCardElevation(defaultElevation = 1.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .combinedClickable(
                                    onClick = { onSelectFolder(folder.id) },
                                    onLongClick = { folderMenuForId = folder.id },
                                )
                                .testTag("folder_card_${folder.id}"),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(MaterialTheme.colorScheme.secondaryContainer),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Folder,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(30.dp),
                                    )
                                }
                                Column {
                                    Text(
                                        text = folder.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = if (count == 1) "1 diagram" else "$count diagrams",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                        DropdownMenu(
                            expanded = folderMenuForId == folder.id,
                            onDismissRequest = { folderMenuForId = null },
                        ) {
                            DropdownMenuItem(
                                text = { Text("Rename Folder") },
                                leadingIcon = { Icon(Icons.Outlined.Edit, null) },
                                onClick = {
                                    folderMenuForId = null
                                    renamingFolder = folder
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Delete Folder") },
                                leadingIcon = { Icon(Icons.Outlined.DeleteOutline, null) },
                                onClick = {
                                    folderMenuForId = null
                                    onDeleteFolder(folder.id)
                                },
                            )
                        }
                    }
                }
            }

            if (filteredDiagrams.isEmpty() && (!showFoldersInGrid || folders.isEmpty())) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 36.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Rounded.Description,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.outline,
                                modifier = Modifier.size(40.dp),
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = when {
                                    selectedFolderId != null -> "This folder is empty"
                                    filter == HubFilter.ALL -> "Tap + to create a diagram or folder"
                                    else -> "No matching diagrams yet"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else {
                items(filteredDiagrams, key = { it.id }) { record ->
                    DiagramGridCard(
                        record = record,
                        folders = folders,
                        onOpen = { onOpenDiagram(record) },
                        onToggleFavorite = { onToggleFavorite(record) },
                        onMoveToFolder = { fid -> onMoveDiagramToFolder(record.id, fid) },
                        onDelete = { onDeleteDiagram(record) },
                    )
                }
            }
        }
    }

    if (createFolderOpen) {
        FolderNameDialog(
            title = "New Folder",
            initialName = "",
            onConfirm = {
                onCreateFolder(it)
                createFolderOpen = false
            },
            onDismiss = { createFolderOpen = false },
        )
    }

    renamingFolder?.let { f ->
        FolderNameDialog(
            title = "Rename Folder",
            initialName = f.name,
            onConfirm = {
                onRenameFolder(f.id, it)
                renamingFolder = null
            },
            onDismiss = { renamingFolder = null },
        )
    }
}

@Composable
private fun FolderNameDialog(
    title: String,
    initialName: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Folder name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("folder_name_input"),
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name) },
                enabled = name.isNotBlank(),
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun DriveFilesSection(
    driveState: DriveUiState,
    email: String,
    onRefresh: () -> Unit,
    onOpenDriveFile: (DriveDiagramFile) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Google Drive (.drawio)", style = MaterialTheme.typography.titleSmall)
                    Text(email, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = onRefresh, modifier = Modifier.testTag("drive_refresh_button")) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh Drive files")
                }
            }
            when {
                driveState.isLoading -> Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
                    contentAlignment = Alignment.Center,
                ) { CircularProgressIndicator(modifier = Modifier.size(28.dp)) }
                driveState.error != null -> Text(
                    text = driveState.error,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
                driveState.files.isEmpty() -> Text(
                    text = "Linked locally to $email. Your diagrams remain fully saved offline on this device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
                else -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    driveState.files.take(10).forEach { file ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenDriveFile(file) },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Rounded.CloudSync, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(file.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(file.modifiedTime.take(10), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiagramGridCard(
    record: DiagramRecord,
    folders: List<FolderRecord>,
    onOpen: () -> Unit,
    onToggleFavorite: () -> Unit,
    onMoveToFolder: (String?) -> Unit,
    onDelete: () -> Unit,
) {
    var moveMenuOpen by remember { mutableStateOf(false) }
    val dateLabel = remember(record.modifiedAt) {
        SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(record.modifiedAt))
    }
    ElevatedCard(
        onClick = onOpen,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("diagram_card_${record.id}"),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.38f)
                    .padding(8.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(PaperCanvasBg),
            ) {
                DiagramThumbnail(
                    xmlContent = record.autosaveXml,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(6.dp),
                )
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (record.isTemplate) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.94f),
                        ) {
                            Text(
                                text = "Template",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    } else if (record.driveFileId != null) {
                        val badgeColor = when (record.syncState) {
                            SyncState.SYNCED.name -> SyncedGreen
                            SyncState.PENDING_UPLOAD.name -> DirtyAmber
                            else -> MaterialTheme.colorScheme.outline
                        }
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(badgeColor),
                        )
                    }
                }
                if (record.pageCount > 1) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xCC0F172A),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(6.dp),
                    ) {
                        Text(
                            text = "${record.pageCount}p",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 2.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = record.title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (record.isTemplate) record.category else "$dateLabel • ${record.nodeCount} shapes",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier.testTag("fav_${record.id}"),
                ) {
                    Icon(
                        imageVector = if (record.isFavorite) Icons.Rounded.Star else Icons.Outlined.StarBorder,
                        contentDescription = if (record.isFavorite) "Remove favorite" else "Add favorite",
                        tint = if (record.isFavorite) DirtyAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(19.dp),
                    )
                }
                if (!record.isTemplate) {
                    if (folders.isNotEmpty()) {
                        Box {
                            IconButton(
                                onClick = { moveMenuOpen = true },
                                modifier = Modifier.testTag("move_folder_${record.id}"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DriveFileMove,
                                    contentDescription = "Move to folder",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            DropdownMenu(expanded = moveMenuOpen, onDismissRequest = { moveMenuOpen = false }) {
                                DropdownMenuItem(
                                    text = { Text("No Folder (Root)") },
                                    onClick = {
                                        moveMenuOpen = false
                                        onMoveToFolder(null)
                                    },
                                )
                                folders.forEach { folder ->
                                    DropdownMenuItem(
                                        text = { Text(folder.name) },
                                        leadingIcon = { Icon(Icons.Outlined.Folder, null) },
                                        onClick = {
                                            moveMenuOpen = false
                                            onMoveToFolder(folder.id)
                                        },
                                    )
                                }
                            }
                        }
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("delete_${record.id}"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete diagram",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}
