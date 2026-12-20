package com.example.ui.hub

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import com.example.core.model.ThemeMode
import com.example.data.DiagramRecord
import com.example.data.DriveDiagramFile
import com.example.ui.components.DiagramThumbnail
import com.example.ui.theme.DirtyAmber
import com.example.ui.theme.PaperCanvasBg
import com.example.ui.theme.SyncedGreen
import com.example.viewmodel.DriveUiState
import com.example.viewmodel.HubFilter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkspaceHubScreen(
    diagrams: List<DiagramRecord>,
    settings: AppSettings,
    driveState: DriveUiState,
    filter: HubFilter,
    searchQuery: String,
    isDark: Boolean,
    onFilterChange: (HubFilter) -> Unit,
    onSearchChange: (String) -> Unit,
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
    val visibleFilters = remember(settings.driveConnected) {
        if (settings.driveConnected) HubFilter.entries else HubFilter.entries.filterNot { it == HubFilter.DRIVE }
    }

    val filteredDiagrams = remember(diagrams, filter, searchQuery) {
        val q = searchQuery.trim().lowercase()
        diagrams.filter { rec ->
            val matchesFilter = when (filter) {
                HubFilter.ALL -> true
                HubFilter.RECENT -> !rec.isTemplate
                HubFilter.FAVORITES -> rec.isFavorite
                HubFilter.TEMPLATES -> rec.isTemplate
                HubFilter.DRIVE -> rec.driveFileId != null
            }
            val matchesQuery = q.isEmpty() || rec.title.lowercase().contains(q) || rec.category.lowercase().contains(q)
            matchesFilter && matchesQuery
        }
    }

    val userDiagramsCount = remember(diagrams) { diagrams.count { !it.isTemplate } }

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
                                text = if (settings.driveConnected) "Offline + Drive ready" else stringResource(R.string.tagline_offline),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                            contentDescription = "Toggle light or dark mode",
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
            ExtendedFloatingActionButton(
                onClick = onNewDiagram,
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = { Text(stringResource(R.string.action_new_diagram)) },
                modifier = Modifier
                    .navigationBarsPadding()
                    .testTag("hub_new_diagram_fab"),
            )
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
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
                                text = if (settings.driveConnected) "Drive Files" else "Drive Sync",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(visibleFilters) { chip ->
                            FilterChip(
                                selected = filter == chip,
                                onClick = {
                                    onFilterChange(chip)
                                    if (chip == HubFilter.DRIVE) onRefreshDrive()
                                },
                                label = { Text(chip.label) },
                                modifier = Modifier.testTag("hub_filter_${chip.name.lowercase()}"),
                            )
                        }
                    }
                }
            }

            // Friendly illustrated hero banner when user hasn't created any offline diagrams yet
            if (userDiagramsCount == 0 && filter != HubFilter.TEMPLATES && filter != HubFilter.DRIVE && searchQuery.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    OutlinedCard(
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column {
                            Image(
                                painter = painterResource(id = R.drawable.img_empty_workspace_1797779708935),
                                contentDescription = "Offline drafting workspace preview illustration",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(142.dp),
                            )
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    text = stringResource(R.string.empty_workspace_title),
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = stringResource(R.string.empty_workspace_subtitle),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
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

            // Diagrams & Templates section header
            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = when (filter) {
                            HubFilter.TEMPLATES -> "Starter Templates"
                            HubFilter.FAVORITES -> "Favorites"
                            HubFilter.RECENT -> "Your Diagrams"
                            HubFilter.DRIVE -> "Synced Local Copies"
                            HubFilter.ALL -> "Diagrams & Templates"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "${filteredDiagrams.size} items",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (filteredDiagrams.isEmpty()) {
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
                                text = "No matching diagrams yet",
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
                        onOpen = { onOpenDiagram(record) },
                        onToggleFavorite = { onToggleFavorite(record) },
                        onDelete = { onDeleteDiagram(record) },
                    )
                }
            }
        }
    }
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
                    text = "No .drawio or .xml files found yet. Save any diagram to Google Drive from the editor.",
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
    onOpen: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDelete: () -> Unit,
) {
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
                // Badge pill (Template / Page count / Sync)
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
                    .padding(start = 12.dp, end = 4.dp, bottom = 6.dp),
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
