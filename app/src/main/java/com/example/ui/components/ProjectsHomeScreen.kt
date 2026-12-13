package com.example.ui.components

import android.graphics.BitmapFactory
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.SavedProjectSummary
import com.example.ui.theme.AmberTemplate
import com.example.ui.theme.CapCutCyan
import com.example.ui.theme.CoralAccent
import com.example.ui.theme.MintContainer
import com.example.ui.theme.MintPrimary
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioCard
import com.example.ui.theme.StudioElevated
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

private enum class HomeFilter(val label: String) {
    ALL("All"),
    PROJECTS("Projects"),
    TEMPLATES("Templates")
}

@Composable
fun ProjectsHomeScreen(
    savedItems: List<SavedProjectSummary>,
    activeProjectId: String?,
    onCreateNewProject: () -> Unit,
    onOpenInEditor: (String) -> Unit,
    onOpenInAdminPanel: (String) -> Unit,
    onUseTemplate: (String) -> Unit,
    onDuplicateItem: (String) -> Unit,
    onDeleteItem: (String) -> Unit
) {
    var selectedFilter by remember { mutableStateOf(HomeFilter.ALL) }
    var pendingDeleteItem by remember { mutableStateOf<SavedProjectSummary?>(null) }

    val filteredItems = remember(savedItems, selectedFilter) {
        when (selectedFilter) {
            HomeFilter.ALL -> savedItems
            HomeFilter.PROJECTS -> savedItems.filter { !it.isTemplate }
            HomeFilter.TEMPLATES -> savedItems.filter { it.isTemplate }
        }
    }

    Scaffold(
        containerColor = StudioObsidian,
        contentWindowInsets = WindowInsets.safeDrawing
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Top Studio Header
            Surface(
                color = StudioSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, StudioBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "ReelForge Studio",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary
                        )
                        Text(
                            text = "Projects & Reusable Templates (${savedItems.size})",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }

                    Button(
                        onClick = onCreateNewProject,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CapCutCyan,
                            contentColor = Color(0xFF041414)
                        ),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("home_new_project_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "New Project",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
            }

            // Filter Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                HomeFilter.entries.forEach { filter ->
                    val count = when (filter) {
                        HomeFilter.ALL -> savedItems.size
                        HomeFilter.PROJECTS -> savedItems.count { !it.isTemplate }
                        HomeFilter.TEMPLATES -> savedItems.count { it.isTemplate }
                    }
                    FilterChip(
                        selected = selectedFilter == filter,
                        onClick = { selectedFilter = filter },
                        label = { Text("${filter.label} ($count)") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CapCutCyan.copy(alpha = 0.2f),
                            selectedLabelColor = CapCutCyan,
                            containerColor = StudioCard,
                            labelColor = TextSecondary
                        ),
                        modifier = Modifier.testTag("home_filter_${filter.name.lowercase()}")
                    )
                }
            }

            if (filteredItems.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MovieCreation,
                            contentDescription = null,
                            tint = TextMuted,
                            modifier = Modifier.size(48.dp)
                        )
                        Text(
                            text = "No projects in this view yet",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = "Tap + New Project to start editing in CapCut timeline or clone a template.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 310.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(filteredItems, key = { it.id }) { item ->
                        ProjectHomeCard(
                            item = item,
                            isCurrent = item.id == activeProjectId,
                            onOpenEditor = { onOpenInEditor(item.id) },
                            onOpenAdmin = { onOpenInAdminPanel(item.id) },
                            onUseTemplate = { onUseTemplate(item.id) },
                            onDuplicate = { onDuplicateItem(item.id) },
                            onRequestDelete = { pendingDeleteItem = item }
                        )
                    }
                }
            }
        }
    }

    val deleteTarget = pendingDeleteItem
    if (deleteTarget != null) {
        AlertDialog(
            onDismissRequest = { pendingDeleteItem = null },
            containerColor = StudioSurface,
            title = { Text("Delete \"${deleteTarget.name}\"?", color = TextPrimary) },
            text = {
                Text(
                    "This removes the project and its saved layout/admin configuration from this device.",
                    color = TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteItem(deleteTarget.id)
                        pendingDeleteItem = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CoralAccent, contentColor = Color.White)
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteItem = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ProjectHomeCard(
    item: SavedProjectSummary,
    isCurrent: Boolean,
    onOpenEditor: () -> Unit,
    onOpenAdmin: () -> Unit,
    onUseTemplate: () -> Unit,
    onDuplicate: () -> Unit,
    onRequestDelete: () -> Unit
) {
    val thumbBitmap by produceState<android.graphics.Bitmap?>(initialValue = null, item.thumbnailPath, item.updatedAtMs) {
        value = withContext(Dispatchers.IO) {
            val path = item.thumbnailPath ?: return@withContext null
            val file = File(path)
            if (file.exists()) BitmapFactory.decodeFile(file.absolutePath) else null
        }
    }

    Surface(
        color = StudioCard,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = if (isCurrent) 1.5.dp else 1.dp,
                color = if (isCurrent) CapCutCyan else StudioBorder,
                shape = RoundedCornerShape(16.dp)
            )
            .clickable { onOpenEditor() }
            .testTag("home_project_card_${item.id}")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 9:16 Mini Preview Thumbnail
                Box(
                    modifier = Modifier
                        .size(width = 62.dp, height = 104.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            Brush.verticalGradient(
                                if (item.isTemplate) {
                                    listOf(Color(0xFF1F3B2C), Color(0xFF0A140E))
                                } else {
                                    listOf(Color(0xFF1E293B), Color(0xFF0A0D10))
                                }
                            )
                        )
                        .border(1.dp, StudioBorder, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (thumbBitmap != null) {
                        Image(
                            bitmap = thumbBitmap!!.asImageBitmap(),
                            contentDescription = item.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.matchParentSize()
                        )
                    } else {
                        Icon(
                            imageVector = if (item.isTemplate) Icons.Rounded.AutoAwesome else Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = if (item.isTemplate) AmberTemplate else CapCutCyan,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            color = if (item.isTemplate) AmberTemplate.copy(alpha = 0.16f) else MintContainer,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = if (item.isTemplate) "TEMPLATE" else "PROJECT",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (item.isTemplate) AmberTemplate else MintPrimary,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                        if (isCurrent) {
                            Text(
                                text = "Active",
                                style = MaterialTheme.typography.labelSmall,
                                color = CapCutCyan
                            )
                        }
                    }

                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    val durSec = String.format(Locale.US, "%.1fs", item.totalDurationMs / 1000f)
                    Text(
                        text = "${item.sceneCount} scenes • $durSec • 9:16",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    IconButton(
                        onClick = onDuplicate,
                        modifier = Modifier.size(48.dp).testTag("home_duplicate_${item.id}")
                    ) {
                        Icon(Icons.Rounded.ContentCopy, "Duplicate", tint = TextSecondary, modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = onRequestDelete,
                        modifier = Modifier.size(48.dp).testTag("home_delete_${item.id}")
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, "Delete", tint = CoralAccent, modifier = Modifier.size(19.dp))
                    }
                }
            }

            // Card Action Row: Open Editor | Open Admin Panel | Use Template
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onOpenEditor,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CapCutCyan,
                        contentColor = Color(0xFF041414)
                    ),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("home_open_editor_${item.id}")
                ) {
                    Icon(Icons.Rounded.MovieCreation, null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Editor", maxLines = 1, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                }

                OutlinedButton(
                    onClick = onOpenAdmin,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .border(1.dp, StudioBorder, RoundedCornerShape(10.dp))
                        .testTag("home_open_admin_${item.id}")
                ) {
                    Icon(Icons.Rounded.AdminPanelSettings, null, tint = CapCutCyan, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Admin Panel", color = TextPrimary, maxLines = 1, style = MaterialTheme.typography.labelMedium)
                }

                if (item.isTemplate) {
                    Button(
                        onClick = onUseTemplate,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AmberTemplate,
                            contentColor = Color(0xFF141004)
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("home_use_template_${item.id}")
                    ) {
                        Text("Use", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                    }
                }
            }
        }
    }
}
