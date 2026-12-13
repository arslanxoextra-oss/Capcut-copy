package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.unit.dp
import com.example.media.VideoFrameSampler
import com.example.model.DefaultTemplateFactory
import com.example.model.FitMode
import com.example.model.MediaKind
import com.example.model.SceneLayoutType
import com.example.model.VideoProject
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
import com.example.viewmodel.PendingTrimDraft
import com.example.viewmodel.TrimTarget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
fun TrimDurationDialog(
    draft: PendingTrimDraft,
    frameSampler: VideoFrameSampler,
    onUpdateDraft: ((PendingTrimDraft) -> PendingTrimDraft) -> Unit,
    onConfirmDone: () -> Unit,
    onCancel: () -> Unit
) {
    var previewTimeMs by remember(draft.mediaPath, draft.trimStartMs) { mutableLongStateOf(draft.trimStartMs) }

    val previewBitmap by produceState<Bitmap?>(initialValue = null, draft.mediaPath, previewTimeMs, draft.mediaKind) {
        value = withContext(Dispatchers.IO) {
            when (draft.mediaKind) {
                MediaKind.IMAGE -> frameSampler.getImageBitmap(draft.mediaPath, 540)
                MediaKind.VIDEO -> frameSampler.getVideoFrameSync(draft.mediaPath, previewTimeMs, quantizeMs = 50L, maxDim = 540)
                MediaKind.NONE -> null
            }
        }
    }

    val targetLabel = when (val t = draft.target) {
        is TrimTarget.Slot -> t.slotLabel
        is TrimTarget.Audio -> t.label
    }

    AlertDialog(
        onDismissRequest = onCancel,
        containerColor = StudioSurface,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Trim & Duration", color = TextPrimary)
                    Text(
                        text = "$targetLabel • ${draft.displayName.take(24)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MintPrimary
                    )
                }
                IconButton(onClick = onCancel) {
                    Icon(Icons.Rounded.Close, "Close", tint = TextSecondary)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Visual Preview of the selected clip
                if (draft.target is TrimTarget.Slot) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(170.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.Black)
                            .border(1.dp, StudioBorder, RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (previewBitmap != null) {
                            Image(
                                bitmap = previewBitmap!!.asImageBitmap(),
                                contentDescription = draft.displayName,
                                contentScale = if (draft.fitMode == FitMode.CONTAIN) ContentScale.Fit else ContentScale.Crop,
                                modifier = Modifier.matchParentSize()
                            )
                        } else {
                            Text("Loading preview...", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                    }
                } else {
                    Surface(
                        color = StudioCard,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Rounded.Audiotrack, null, tint = MintPrimary, modifier = Modifier.size(28.dp))
                            Column {
                                Text(draft.displayName, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                                Text(
                                    "Length: ${String.format(Locale.US, "%.1fs", draft.sourceDurationMs / 1000f)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }

                // Trim Source In / Out (for video or audio)
                if (draft.mediaKind != MediaKind.IMAGE && draft.sourceDurationMs > 500L) {
                    val maxMs = draft.sourceDurationMs.toFloat().coerceAtLeast(1000f)
                    val curStart = draft.trimStartMs.toFloat().coerceIn(0f, maxMs - 300f)
                    val curEnd = draft.trimEndMs.toFloat().coerceIn(curStart + 300f, maxMs)
                    val trimmedLen = ((curEnd - curStart) / 1000f).coerceAtLeast(0.3f)

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Clip Trim: ${formatTimecode(curStart.toLong())} – ${formatTimecode(curEnd.toLong())}",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = "${String.format(Locale.US, "%.1fs", trimmedLen)} used",
                                style = MaterialTheme.typography.labelSmall,
                                color = MintPrimary
                            )
                        }
                        RangeSlider(
                            value = curStart..curEnd,
                            onValueChange = { r ->
                                val newStart = r.start.toLong()
                                val newEnd = r.endInclusive.toLong().coerceAtLeast(newStart + 300L)
                                previewTimeMs = if (kotlin.math.abs(newStart - draft.trimStartMs) > 20L) newStart else newEnd
                                onUpdateDraft {
                                    it.copy(trimStartMs = newStart, trimEndMs = newEnd)
                                }
                            },
                            valueRange = 0f..maxMs,
                            colors = SliderDefaults.colors(thumbColor = MintPrimary, activeTrackColor = MintPrimary),
                            modifier = Modifier.testTag("trim_range_slider")
                        )
                    }
                }

                // Show Duration in Video (for Slots)
                if (draft.target is TrimTarget.Slot) {
                    val trimmedSpan = (draft.trimEndMs - draft.trimStartMs).coerceIn(500L, 60_000L)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Show Duration: ${String.format(Locale.US, "%.1fs", draft.showDurationMs / 1000f)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextPrimary
                            )
                            if (draft.mediaKind == MediaKind.VIDEO) {
                                Surface(
                                    color = MintContainer,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            onUpdateDraft { it.copy(showDurationMs = trimmedSpan) }
                                        }
                                ) {
                                    Text(
                                        text = "Match Trim (${String.format(Locale.US, "%.1fs", trimmedSpan / 1000f)})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MintPrimary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        Slider(
                            value = draft.showDurationMs.toFloat().coerceIn(500f, 30_000f),
                            onValueChange = { v ->
                                val snapped = ((v / 100f).toLong() * 100L).coerceIn(500L, 30_000L)
                                onUpdateDraft { it.copy(showDurationMs = snapped) }
                            },
                            valueRange = 500f..30_000f,
                            colors = SliderDefaults.colors(thumbColor = AmberTemplate, activeTrackColor = AmberTemplate),
                            modifier = Modifier.testTag("show_duration_slider")
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = draft.fitMode == FitMode.COVER,
                                onClick = { onUpdateDraft { it.copy(fitMode = FitMode.COVER) } },
                                label = { Text("Fill (Cover)") }
                            )
                            FilterChip(
                                selected = draft.fitMode == FitMode.CONTAIN,
                                onClick = { onUpdateDraft { it.copy(fitMode = FitMode.CONTAIN) } },
                                label = { Text("Fit (Contain)") }
                            )
                        }
                    }
                }

                // Loop toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (draft.target is TrimTarget.Audio) "Loop Audio" else "Loop if shorter than duration",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Switch(
                        checked = draft.loopIfShorter,
                        onCheckedChange = { b -> onUpdateDraft { it.copy(loopIfShorter = b) } }
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirmDone,
                colors = ButtonDefaults.buttonColors(containerColor = MintPrimary, contentColor = Color(0xFF04140B)),
                modifier = Modifier.height(46.dp).testTag("trim_done_button")
            ) {
                Icon(Icons.Rounded.Check, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Done")
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel) { Text("Cancel") }
        }
    )
}

@Composable
fun ManualSetupDialog(
    project: VideoProject,
    selectedSceneId: String?,
    onDismiss: () -> Unit,
    onAddScene: (SceneLayoutType) -> Unit,
    onMoveScene: (String, Int) -> Unit,
    onDeleteScene: (String) -> Unit,
    onSelectScene: (String) -> Unit,
    onApplyGreenPreset: (sceneId: String, primaryHex: Long, secondaryHex: Long, showGrid: Boolean) -> Unit,
    onAddCaption: (String) -> Unit,
    onUpdateCaption: (String, String) -> Unit,
    onDeleteCaption: (String) -> Unit,
    onImportSrt: () -> Unit,
    onSaveAsTemplate: (String) -> Unit
) {
    var templateName by remember { mutableStateOf("${project.name} Template") }
    var newCaptionText by remember { mutableStateOf("") }
    val activeScene = project.scenes.find { it.id == selectedSceneId } ?: project.scenes.firstOrNull()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioSurface,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Video Setup", color = TextPrimary)
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, "Close", tint = TextSecondary)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 1. Add Clips / Scenes manually
                Text("Add Clip / Scene", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(onClick = { onAddScene(SceneLayoutType.HOST_INSET) }) {
                        Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Host + Inset")
                    }
                    OutlinedButton(onClick = { onAddScene(SceneLayoutType.FULLSCREEN_CLIP) }) {
                        Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Fullscreen Clip")
                    }
                    OutlinedButton(onClick = { onAddScene(SceneLayoutType.PHONE_MOCKUP) }) {
                        Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Phone Mockup")
                    }
                }

                // 2. Scene list (reorder / delete)
                Text("Scenes (${project.scenes.size})", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    project.scenes.forEach { scene ->
                        val isSel = scene.id == activeScene?.id
                        Surface(
                            color = if (isSel) StudioElevated else StudioCard,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, if (isSel) MintPrimary else StudioBorder, RoundedCornerShape(10.dp))
                                .clickable { onSelectScene(scene.id) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${scene.title} (${String.format(Locale.US, "%.1fs", scene.durationMs / 1000f)})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = { onMoveScene(scene.id, -1) }, modifier = Modifier.size(34.dp)) {
                                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Up", tint = TextSecondary)
                                }
                                IconButton(onClick = { onMoveScene(scene.id, 1) }, modifier = Modifier.size(34.dp)) {
                                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Down", tint = TextSecondary)
                                }
                                if (project.scenes.size > 1) {
                                    IconButton(onClick = { onDeleteScene(scene.id) }, modifier = Modifier.size(34.dp)) {
                                        Icon(Icons.Rounded.DeleteOutline, "Delete", tint = CoralAccent, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                // 3. Background Preset for selected scene
                if (activeScene != null) {
                    Text("Background (${activeScene.title})", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DefaultTemplateFactory.GreenGradientPresets.forEach { (name, pair) ->
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.clickable {
                                    onApplyGreenPreset(activeScene.id, pair.first, pair.second, activeScene.layoutType == SceneLayoutType.PHONE_MOCKUP)
                                }
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(Brush.verticalGradient(listOf(Color(pair.first), Color(pair.second))))
                                        .border(1.dp, StudioBorder, CircleShape)
                                )
                                Text(name.substringBefore(" "), style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            }
                        }
                    }
                }

                // 4. Captions (Hindi + English / SRT)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Captions (${project.captions.size})", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                    OutlinedButton(onClick = onImportSrt, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp), modifier = Modifier.height(34.dp)) {
                        Icon(Icons.Rounded.Subtitles, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Import .SRT", style = MaterialTheme.typography.labelSmall)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newCaptionText,
                        onValueChange = { newCaptionText = it },
                        label = { Text("Add Hindi / English caption") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            if (newCaptionText.isNotBlank()) {
                                onAddCaption(newCaptionText)
                                newCaptionText = ""
                            }
                        },
                        modifier = Modifier.height(50.dp)
                    ) { Text("Add") }
                }
                project.captions.forEach { cue ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = cue.text,
                            onValueChange = { onUpdateCaption(cue.id, it) },
                            label = { Text("${formatTimecode(cue.startMs)}–${formatTimecode(cue.endMs)}") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { onDeleteCaption(cue.id) }) {
                            Icon(Icons.Rounded.DeleteOutline, "Delete Caption", tint = CoralAccent)
                        }
                    }
                }

                // 5. Save as Reusable Template
                Text("Save Reusable Template", style = MaterialTheme.typography.titleSmall, color = AmberTemplate)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = templateName,
                        onValueChange = { templateName = it },
                        label = { Text("Template Name") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = { onSaveAsTemplate(templateName) },
                        colors = ButtonDefaults.buttonColors(containerColor = AmberTemplate, contentColor = Color.Black),
                        modifier = Modifier.height(50.dp)
                    ) {
                        Icon(Icons.Rounded.Save, null, modifier = Modifier.size(18.dp))
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text("Done") }
        }
    )
}
