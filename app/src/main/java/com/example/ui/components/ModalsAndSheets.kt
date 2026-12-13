package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import coil.compose.rememberAsyncImagePainter
import com.example.data.SavedProjectSummary
import com.example.model.ExportResolution
import com.example.ui.theme.AmberTemplate
import com.example.ui.theme.CoralAccent
import com.example.ui.theme.MintContainer
import com.example.ui.theme.MintPrimary
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioCard
import com.example.ui.theme.StudioElevated
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.ExportUiState
import java.io.File

@Composable
fun TemplatesLibraryDialog(
    savedItems: List<SavedProjectSummary>,
    activeProjectId: String?,
    onDismiss: () -> Unit,
    onOpenItem: (String) -> Unit,
    onNewFromTemplate: (String) -> Unit,
    onCreateBlankVideo: () -> Unit,
    onDuplicateItem: (String) -> Unit,
    onDeleteItem: (String) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioSurface,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("My Videos & Templates", color = TextPrimary)
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, "Close", tint = TextSecondary)
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = {
                        onCreateBlankVideo()
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MintPrimary, contentColor = Color(0xFF04140B)),
                    modifier = Modifier.fillMaxWidth().height(46.dp)
                ) {
                    Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("New Blank Video (Manual Setup)")
                }

                LazyColumn(
                    modifier = Modifier.height(310.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(savedItems, key = { it.id }) { item ->
                        val isCurrent = item.id == activeProjectId
                        Surface(
                            color = if (isCurrent) StudioElevated else StudioCard,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, if (isCurrent) MintPrimary else StudioBorder, RoundedCornerShape(12.dp))
                                .clickable {
                                    onOpenItem(item.id)
                                    onDismiss()
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(width = 40.dp, height = 70.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0xFF091A12))
                                        .border(1.dp, StudioBorder, RoundedCornerShape(8.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (item.thumbnailPath != null && File(item.thumbnailPath).exists()) {
                                        Image(
                                            painter = rememberAsyncImagePainter(File(item.thumbnailPath)),
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.matchParentSize()
                                        )
                                    } else {
                                        Icon(Icons.Rounded.Movie, null, tint = MintPrimary)
                                    }
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Surface(
                                        color = if (item.isTemplate) AmberTemplate.copy(alpha = 0.18f) else MintContainer,
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = if (item.isTemplate) "TEMPLATE" else "VIDEO",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (item.isTemplate) AmberTemplate else MintPrimary,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                        )
                                    }
                                    Spacer(Modifier.height(3.dp))
                                    Text(item.name, style = MaterialTheme.typography.titleSmall, color = TextPrimary, maxLines = 1)
                                    Text(
                                        text = "${item.sceneCount} scenes • ${item.totalDurationMs / 1000}s",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    OutlinedButton(
                                        onClick = {
                                            onNewFromTemplate(item.id)
                                            onDismiss()
                                        },
                                        modifier = Modifier.height(32.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp)
                                    ) {
                                        Icon(Icons.Rounded.AddCircleOutline, null, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Use as New Video", style = MaterialTheme.typography.labelSmall)
                                    }
                                }

                                Column {
                                    IconButton(onClick = { onDuplicateItem(item.id) }, modifier = Modifier.size(36.dp)) {
                                        Icon(Icons.Rounded.ContentCopy, "Duplicate", tint = TextSecondary, modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(onClick = { onDeleteItem(item.id) }, modifier = Modifier.size(36.dp)) {
                                        Icon(Icons.Rounded.DeleteOutline, "Delete", tint = CoralAccent, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        }
    )
}

@Composable
fun ExportMp4Dialog(
    resolution: ExportResolution,
    exportState: ExportUiState,
    onSelectResolution: (ExportResolution) -> Unit,
    onStartExport: () -> Unit,
    onCancelExport: () -> Unit,
    onShareFile: (File) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = {
            if (exportState !is ExportUiState.Running) onDismiss()
        },
        containerColor = StudioSurface,
        title = { Text("Export MP4", color = TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (exportState) {
                    is ExportUiState.Idle -> {
                        Text(
                            text = "Choose output quality (9:16 vertical MP4 with audio):",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            ExportResolution.entries.forEach { res ->
                                FilterChip(
                                    selected = resolution == res,
                                    onClick = { onSelectResolution(res) },
                                    label = { Text(res.label) },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                    is ExportUiState.Running -> {
                        Text(exportState.progress.stage, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                        LinearProgressIndicator(
                            progress = { exportState.progress.fraction.coerceIn(0f, 1f) },
                            color = MintPrimary,
                            trackColor = StudioCard,
                            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))
                        )
                        Text(
                            text = "${(exportState.progress.fraction * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = MintPrimary
                        )
                    }
                    is ExportUiState.Success -> {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.CheckCircle, null, tint = MintPrimary)
                            Text("Video Ready!", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        }
                        Text(
                            text = if (exportState.savedGalleryUri != null) {
                                "Saved to Movies/ReelForge/${exportState.file.name}"
                            } else {
                                "Saved: ${exportState.file.name}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        Button(
                            onClick = { onShareFile(exportState.file) },
                            colors = ButtonDefaults.buttonColors(containerColor = MintPrimary, contentColor = Color(0xFF04140B)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Share, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Share / Save Video")
                        }
                    }
                    is ExportUiState.Error -> {
                        Text("Export Failed", style = MaterialTheme.typography.titleMedium, color = CoralAccent)
                        Text(exportState.message, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                }
            }
        },
        confirmButton = {
            when (exportState) {
                is ExportUiState.Idle -> {
                    Button(
                        onClick = onStartExport,
                        colors = ButtonDefaults.buttonColors(containerColor = MintPrimary, contentColor = Color(0xFF04140B)),
                        modifier = Modifier.testTag("confirm_export_button")
                    ) {
                        Text("Export")
                    }
                }
                is ExportUiState.Running -> {
                    TextButton(onClick = onCancelExport) { Text("Cancel", color = CoralAccent) }
                }
                else -> {
                    TextButton(onClick = onDismiss) { Text("Close") }
                }
            }
        },
        dismissButton = {
            if (exportState is ExportUiState.Idle) {
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}
