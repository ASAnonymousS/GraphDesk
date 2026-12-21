package com.example.ui.settings

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.model.AppSettings
import com.example.core.model.CanvasBgStyle
import com.example.core.model.GridPattern
import com.example.core.model.StylusTool
import com.example.core.model.ThemeMode
import com.example.viewmodel.GraphDeskViewModel
import com.example.viewmodel.ParsedCustomLibrary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    customLibraries: List<ParsedCustomLibrary>,
    vm: GraphDeskViewModel,
    onBack: () -> Unit,
    onImportLibrary: () -> Unit,
    onConnectDrive: () -> Unit,
) {
    BackHandler { onBack() }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                title = { Text("Settings") },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = innerPadding.calculateTopPadding() + 8.dp,
                bottom = innerPadding.calculateBottomPadding() + 28.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Appearance (includes AMOLED Black / Battery Saver mode)
            item {
                SettingsCard("Appearance & Theme") {
                    Text("Theme Mode", style = MaterialTheme.typography.labelLarge)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(ThemeMode.entries) { mode ->
                            FilterChip(
                                selected = settings.themeMode == mode,
                                onClick = { vm.setThemeMode(mode) },
                                label = { Text(mode.displayName) },
                                modifier = Modifier.testTag("theme_chip_${mode.name.lowercase()}"),
                            )
                        }
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        SettingsSwitchRow(
                            title = "Dynamic Material You colors",
                            subtitle = "Match system wallpaper palette",
                            checked = settings.dynamicColor,
                            onCheckedChange = vm::setDynamicColor,
                        )
                    }
                    SettingsSwitchRow(
                        title = "White background behind library shapes",
                        subtitle = "Off keeps icons transparent so more shapes fit",
                        checked = settings.shapeLibraryWhiteBg,
                        onCheckedChange = vm::setShapeLibraryWhiteBg,
                    )
                }
            }

            // S-Pen & Stylus Input
            item {
                SettingsCard("S-Pen & Stylus") {
                    SettingsSwitchRow(
                        title = "S-Pen / Stylus mode",
                        subtitle = "Finger touch always pans; stylus uses the tool below",
                        checked = settings.stylusModeEnabled,
                        onCheckedChange = vm::setStylusModeEnabled,
                    )
                    if (settings.stylusModeEnabled) {
                        Text("Default Stylus Tool", style = MaterialTheme.typography.labelLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StylusTool.entries.forEach { st ->
                                FilterChip(
                                    selected = settings.stylusTool == st,
                                    onClick = { vm.setStylusTool(st) },
                                    label = { Text(st.displayName) },
                                )
                            }
                        }
                    }
                }
            }

            // Canvas & Grid (Continuous grid spacing slider — no quantization!)
            item {
                SettingsCard("Canvas & Drafting Grid") {
                    Text("Canvas Background", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CanvasBgStyle.entries.forEach { bg ->
                            FilterChip(
                                selected = settings.canvasBgStyle == bg,
                                onClick = { vm.setCanvasBg(bg) },
                                label = { Text(bg.displayName) },
                            )
                        }
                    }
                    Text("Grid Style", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GridPattern.entries.forEach { g ->
                            FilterChip(
                                selected = settings.gridPattern == g,
                                onClick = { vm.setGridPattern(g) },
                                label = { Text(g.displayName) },
                            )
                        }
                    }
                    val formattedGrid = if (settings.gridSize % 1f == 0f) settings.gridSize.toInt().toString() else settings.gridSize.toString()
                    var gridInput by remember(formattedGrid) { mutableStateOf(formattedGrid) }
                    val gridParsed = gridInput.toFloatOrNull()
                    val gridInvalid = gridInput.isNotBlank() && (gridParsed == null || !gridParsed.isFinite() || gridParsed < 1f)
                    OutlinedTextField(
                        value = gridInput,
                        onValueChange = { raw ->
                            if (raw.isEmpty() || raw.matches(Regex("\\d*\\.?\\d*"))) {
                                gridInput = raw
                                raw.toFloatOrNull()?.takeIf { it.isFinite() && it >= 1f }?.let { vm.setGridSize(it) }
                            }
                        },
                        label = { Text("Grid Spacing (px, min 1)") },
                        isError = gridInvalid,
                        supportingText = if (gridInvalid) {
                            { Text("Minimum grid spacing is 1 px") }
                        } else null,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().testTag("settings_grid_spacing_input"),
                    )
                    SettingsSwitchRow(
                        title = "Snap shapes to grid",
                        subtitle = "Preserves exact smart-guide center alignment",
                        checked = settings.snapToGrid,
                        onCheckedChange = vm::setSnapToGrid,
                    )
                    SettingsSwitchRow(
                        title = "Smart alignment guides",
                        subtitle = "Magnetic center guides while dragging",
                        checked = settings.smartGuides,
                        onCheckedChange = vm::setSmartGuides,
                    )
                }
            }

            // Files & Compression
            item {
                SettingsCard(".gdesk / .drawio Files & Export") {
                    SettingsSwitchRow(
                        title = "Compress XML by default",
                        subtitle = "Raw DEFLATE + Base64 (smaller files)",
                        checked = settings.defaultCompressed,
                        onCheckedChange = vm::setDefaultCompressed,
                    )
                    Text("Default PNG Export Scale", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1, 2, 3).forEach { s ->
                            FilterChip(
                                selected = settings.defaultExportScale == s,
                                onClick = { vm.setExportScale(s) },
                                label = { Text("${s}x") },
                            )
                        }
                    }
                }
            }

            // Optional Google Account (native device picker)
            item {
                SettingsCard("Google Account (Optional)") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (settings.driveConnected) Icons.Outlined.CloudDone else Icons.Outlined.Cloud,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (settings.driveConnected) "Google Account Linked" else "Offline-Only Mode",
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                text = if (settings.driveConnected) settings.driveAccountEmail else "Pick a Google account installed on your device",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (settings.driveConnected && settings.driveLastSyncAt > 0L) {
                                val formatted = SimpleDateFormat("MMM d, HH:mm", Locale.getDefault())
                                    .format(Date(settings.driveLastSyncAt))
                                Text(
                                    text = "Last synced: $formatted",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    if (settings.driveConnected) {
                        SettingsSwitchRow(
                            title = "Auto-mark sync on save",
                            subtitle = "Flags edited files as pending upload",
                            checked = settings.driveAutoSync,
                            onCheckedChange = vm::setDriveAutoSync,
                        )
                        OutlinedButton(
                            onClick = { vm.disconnectDrive() },
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("settings_disconnect_drive"),
                        ) {
                            Text("Disconnect & Stay Offline")
                        }
                    } else {
                        Button(
                            onClick = onConnectDrive,
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("settings_connect_drive"),
                        ) {
                            Text("Choose Google Account")
                        }
                    }
                }
            }

            // Custom Shape Libraries & Storage
            item {
                SettingsCard("Custom Shape Libraries & Storage") {
                    Text(
                        text = "${customLibraries.size} custom <mxlibrary> pack(s) imported offline.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(
                        onClick = onImportLibrary,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) {
                        Icon(Icons.Outlined.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Import .xml Shape Library")
                    }
                    HorizontalDivider()
                    OutlinedButton(
                        onClick = { vm.clearExportCache() },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) {
                        Icon(Icons.Outlined.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Clear Temporary Export Cache")
                    }
                }
            }

            item {
                Text(
                    text = "GraphDesk v1.1 • Unlimited zoom • Triple-tap blank canvas to add text.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
