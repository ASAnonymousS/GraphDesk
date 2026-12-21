package com.example.ui.editor

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Polyline
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.model.DiagramFileFormat
import com.example.ui.theme.MonoFontFamily
import com.example.viewmodel.DriveUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportSheet(
    pageCount: Int,
    defaultScale: Int,
    isBusy: Boolean,
    onSavePng: (scale: Int, transparent: Boolean) -> Unit,
    onSharePng: (scale: Int, transparent: Boolean) -> Unit,
    onSaveSvg: (includeBg: Boolean) -> Unit,
    onShareSvg: (includeBg: Boolean) -> Unit,
    onSavePdf: (allPages: Boolean) -> Unit,
    onSaveFormat: (format: DiagramFileFormat) -> Unit = {},
    onShareFormat: (format: DiagramFileFormat) -> Unit = {},
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var pngScale by remember { mutableIntStateOf(defaultScale) }
    var transparentBg by remember { mutableStateOf(false) }
    var pdfAllPages by remember { mutableStateOf(pageCount > 1) }
    val extraFormats = remember {
        DiagramFileFormat.entries.filter { it != DiagramFileFormat.SVG }
    }
    var selectedFormat by remember { mutableStateOf(DiagramFileFormat.EXCALIDRAW) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Export Diagram", style = MaterialTheme.typography.titleLarge)
                if (isBusy) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            }

            // PNG Section
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Image, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text("PNG Image", style = MaterialTheme.typography.titleMedium)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1, 2, 3).forEach { s ->
                    FilterChip(selected = pngScale == s, onClick = { pngScale = s }, label = { Text("${s}x Scale") })
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Transparent background", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = transparentBg, onCheckedChange = { transparentBg = it })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(onClick = { onSavePng(pngScale, transparentBg) }, modifier = Modifier.weight(1f).height(48.dp)) {
                    Text("Save PNG")
                }
                OutlinedButton(onClick = { onSharePng(pngScale, transparentBg) }, modifier = Modifier.weight(1f).height(48.dp)) {
                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Share")
                }
            }

            HorizontalDivider()

            // SVG Section
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Polyline, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text("SVG Vector", style = MaterialTheme.typography.titleMedium)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                FilledTonalButton(onClick = { onSaveSvg(!transparentBg) }, modifier = Modifier.weight(1f).height(48.dp)) {
                    Text("Save SVG")
                }
                OutlinedButton(onClick = { onShareSvg(!transparentBg) }, modifier = Modifier.weight(1f).height(48.dp)) {
                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Share")
                }
            }

            HorizontalDivider()

            // PDF Section
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.PictureAsPdf, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text("PDF Document", style = MaterialTheme.typography.titleMedium)
            }
            if (pageCount > 1) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Include all $pageCount pages", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = pdfAllPages, onCheckedChange = { pdfAllPages = it })
                }
            }
            Button(
                onClick = { onSavePdf(pdfAllPages) },
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("export_pdf_button"),
            ) {
                Text(if (pdfAllPages && pageCount > 1) "Save Multi-Page PDF" else "Save PDF")
            }

            HorizontalDivider()

            // Additional Diagram Formats Section
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Description, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text("More Formats", style = MaterialTheme.typography.titleMedium)
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(extraFormats, key = { it.id }) { fmt ->
                    FilterChip(
                        selected = selectedFormat == fmt,
                        onClick = { selectedFormat = fmt },
                        label = { Text(".${fmt.extension}") },
                        modifier = Modifier.testTag("export_format_chip_${fmt.id}"),
                    )
                }
            }
            Text(
                text = selectedFormat.label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                FilledTonalButton(
                    onClick = { onSaveFormat(selectedFormat) },
                    modifier = Modifier.weight(1f).height(48.dp).testTag("export_other_save_button"),
                ) {
                    Text("Save .${selectedFormat.extension}")
                }
                OutlinedButton(
                    onClick = { onShareFormat(selectedFormat) },
                    modifier = Modifier.weight(1f).height(48.dp).testTag("export_other_share_button"),
                ) {
                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Share")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SaveAsSheet(
    title: String,
    defaultCompressed: Boolean,
    driveConnected: Boolean,
    onSaveLocal: (compressed: Boolean) -> Unit,
    onShareXml: (compressed: Boolean) -> Unit,
    onSaveDrive: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var compressed by remember { mutableStateOf(defaultCompressed) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Save “$title”", style = MaterialTheme.typography.titleLarge)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Compress XML (draw.io standard)", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        if (compressed) "Raw DEFLATE + Base64 for smaller files" else "Plain readable <mxGraphModel> XML",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = compressed, onCheckedChange = { compressed = it })
            }
            Button(
                onClick = { onSaveLocal(compressed) },
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("save_drawio_local_button"),
            ) {
                Text("Save .drawio to Device")
            }
            OutlinedButton(
                onClick = { onShareXml(compressed) },
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
                Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Share .drawio File")
            }
            FilledTonalButton(
                onClick = onSaveDrive,
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
                Icon(Icons.Outlined.Cloud, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (driveConnected) "Sync to Google Drive" else "Connect Google Drive (Optional)")
            }
        }
    }
}

@Composable
fun XmlSourceDialog(
    xmlContent: String,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(".drawio XML Source") },
        text = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .verticalScroll(rememberScrollState())
                    .horizontalScroll(rememberScrollState())
                    .padding(10.dp),
            ) {
                Text(
                    text = xmlContent,
                    fontFamily = MonoFontFamily,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("GraphDesk XML", xmlContent))
                onDismiss()
            }) {
                Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Copy & Close")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}

@Composable
fun ConnectDriveDialog(
    driveState: DriveUiState,
    linkedEmail: String = "",
    onLaunchAccountPicker: () -> Unit,
    onConnectToken: (String) -> Unit = {},
    onDisconnect: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    var accessToken by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text("Google Drive Sync") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = "GraphDesk works 100% offline. Pick a Google account from your device, or enter an optional OAuth access token to sync files directly with Google Drive.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (linkedEmail.isNotBlank()) {
                    Text(
                        text = "Linked: $linkedEmail",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    OutlinedButton(
                        onClick = onDisconnect,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) {
                        Text("Disconnect Account")
                    }
                }
                Button(
                    onClick = onLaunchAccountPicker,
                    enabled = !driveState.isLoading,
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("drive_connect_confirm_button"),
                ) {
                    Text("Choose Google Account")
                }
                HorizontalDivider()
                Text(
                    text = "Optional: OAuth Access Token",
                    style = MaterialTheme.typography.labelLarge,
                )
                OutlinedTextField(
                    value = accessToken,
                    onValueChange = { accessToken = it },
                    label = { Text("Paste Drive OAuth token") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("drive_token_input"),
                )
                FilledTonalButton(
                    onClick = { onConnectToken(accessToken) },
                    enabled = !driveState.isLoading && accessToken.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("drive_token_connect_button"),
                ) {
                    Text(if (driveState.isLoading) "Connecting…" else "Connect with Token")
                }
                driveState.error?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Stay Offline") }
        },
    )
}
