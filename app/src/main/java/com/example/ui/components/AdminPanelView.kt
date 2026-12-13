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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.SavedProjectSummary
import com.example.media.VideoFrameSampler
import com.example.model.AudioTrackSpec
import com.example.model.MediaKind
import com.example.model.OverlayItem
import com.example.model.SceneSpec
import com.example.model.SlotSpec
import com.example.model.VideoProject
import com.example.ui.theme.AmberTemplate
import com.example.ui.theme.CapCutCyan
import com.example.ui.theme.CoralAccent
import com.example.ui.theme.MintContainer
import com.example.ui.theme.MintPrimary
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioCard
import com.example.ui.theme.StudioElevated
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

@Composable
fun AdminPanelView(
    project: VideoProject,
    savedItems: List<SavedProjectSummary>,
    selectedSceneId: String?,
    frameSampler: VideoFrameSampler,
    onSelectPostOrTemplate: (String) -> Unit,
    onUseTemplateAsNewPost: (String) -> Unit,
    onJumpToScene: (String) -> Unit,
    onUploadOrReplaceSlot: (sceneId: String, slotId: String) -> Unit,
    onTrimExistingSlot: (sceneId: String, slotId: String) -> Unit,
    onClearSlot: (sceneId: String, slotId: String) -> Unit,
    onUploadOrReplaceAudio: (isVoiceover: Boolean) -> Unit,
    onTrimExistingAudio: (isVoiceover: Boolean) -> Unit,
    onToggleAudioMute: (isVoiceover: Boolean) -> Unit,
    onClearAudio: (isVoiceover: Boolean) -> Unit,
    onUpdateOverlayText: (overlayId: String, newText: String) -> Unit,
    onDeleteOverlay: (overlayId: String) -> Unit,
    onUpdateCaptionText: (cueId: String, newText: String) -> Unit,
    onDeleteCaption: (cueId: String) -> Unit,
    onEditSceneTexture: (sceneId: String) -> Unit,
    onSaveTemplate: () -> Unit,
    onBackToCapCut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val totalParts = project.scenes.sumOf { it.slots.size } + 2
    val filledParts = project.scenes.sumOf { s -> s.slots.count { it.hasMedia } } +
        (if (project.voiceoverTrack.hasMedia) 1 else 0) +
        (if (project.musicTrack.hasMedia) 1 else 0)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(StudioSurface)
    ) {
        // Admin Panel Header with Post Switcher + Save Template
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(StudioElevated)
                .border(1.dp, StudioBorder)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.AdminPanelSettings, null, tint = CapCutCyan, modifier = Modifier.size(22.dp))
                    Column {
                        Text(
                            text = "Admin Panel • $filledParts/$totalParts parts ready",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                        Text(
                            text = "Select any post below & change any clip, audio or text",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = onSaveTemplate,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier.height(34.dp).testTag("admin_save_template_button")
                    ) {
                        Icon(Icons.Rounded.BookmarkAdd, null, tint = AmberTemplate, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Save", color = AmberTemplate, style = MaterialTheme.typography.labelSmall)
                    }
                    Button(
                        onClick = onBackToCapCut,
                        colors = ButtonDefaults.buttonColors(containerColor = CapCutCyan, contentColor = Color.Black),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier.height(34.dp).testTag("admin_back_to_editor_button")
                    ) {
                        Icon(Icons.Rounded.Edit, null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Timeline", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            // Switch between saved Posts / Templates right inside Admin Panel
            if (savedItems.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    savedItems.forEach { item ->
                        val isActive = item.id == project.id
                        Surface(
                            color = if (isActive) CapCutCyan.copy(alpha = 0.16f) else StudioCard,
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .border(
                                    width = 1.dp,
                                    color = if (isActive) CapCutCyan else StudioBorder,
                                    shape = RoundedCornerShape(999.dp)
                                )
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { onSelectPostOrTemplate(item.id) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = if (item.isTemplate) "T: ${item.name}" else item.name,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isActive) CapCutCyan else TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (item.isTemplate && isActive) {
                                    Surface(
                                        color = AmberTemplate,
                                        shape = RoundedCornerShape(4.dp),
                                        modifier = Modifier.clickable { onUseTemplateAsNewPost(item.id) }
                                    ) {
                                        Text(
                                            text = "+ Clone",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.Black,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Scrollable List of EVERY Editable Part in this Post
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "section_clips") {
                Text(
                    text = "VIDEO CLIPS & SCREEN RECORDINGS (${project.scenes.sumOf { it.slots.size }})",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary
                )
            }

            project.scenes.forEachIndexed { sceneIndex, scene ->
                val sceneRange = project.sceneTimeRange(sceneIndex)
                val isSelectedScene = scene.id == selectedSceneId
                items(scene.slots.size, key = { idx -> scene.slots[idx].id }) { slotIdx ->
                    val slot = scene.slots[slotIdx]
                    AdminSlotCard(
                        scene = scene,
                        sceneStartMs = sceneRange.first,
                        slot = slot,
                        isActiveScene = isSelectedScene,
                        frameSampler = frameSampler,
                        onCardTap = { onJumpToScene(scene.id) },
                        onReplace = { onUploadOrReplaceSlot(scene.id, slot.id) },
                        onTrim = { onTrimExistingSlot(scene.id, slot.id) },
                        onClear = { onClearSlot(scene.id, slot.id) }
                    )
                }
            }

            item(key = "section_textures") {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "SCENE TEXTURES & BACKGROUNDS",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary
                )
            }
            item(key = "scene_texture_chips") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    project.scenes.forEachIndexed { idx, scene ->
                        OutlinedButton(
                            onClick = { onEditSceneTexture(scene.id) },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.height(40.dp)
                        ) {
                            Text(
                                text = "${idx + 1}. ${scene.background.texturePattern.label} • Edit BG",
                                style = MaterialTheme.typography.labelSmall,
                                color = CapCutCyan
                            )
                        }
                    }
                }
            }

            item(key = "section_audio") {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "AUDIO TRACKS",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary
                )
            }

            item(key = "audio_voiceover") {
                AdminAudioCard(
                    track = project.voiceoverTrack,
                    isVoiceover = true,
                    accent = CapCutCyan,
                    onReplace = { onUploadOrReplaceAudio(true) },
                    onTrim = { onTrimExistingAudio(true) },
                    onToggleMute = { onToggleAudioMute(true) },
                    onClear = { onClearAudio(true) }
                )
            }

            item(key = "audio_music") {
                AdminAudioCard(
                    track = project.musicTrack,
                    isVoiceover = false,
                    accent = AmberTemplate,
                    onReplace = { onUploadOrReplaceAudio(false) },
                    onTrim = { onTrimExistingAudio(false) },
                    onToggleMute = { onToggleAudioMute(false) },
                    onClear = { onClearAudio(false) }
                )
            }

            if (project.overlays.isNotEmpty()) {
                item(key = "section_overlays") {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "TEXT & STICKER OVERLAYS (${project.overlays.size})",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary
                    )
                }
                items(project.overlays, key = { it.id }) { ov ->
                    AdminOverlayCard(
                        overlay = ov,
                        onUpdateText = { onUpdateOverlayText(ov.id, it) },
                        onDelete = { onDeleteOverlay(ov.id) }
                    )
                }
            }

            if (project.captions.isNotEmpty()) {
                item(key = "section_captions") {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "CAPTIONS (${project.captions.size})",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary
                    )
                }
                items(project.captions, key = { it.id }) { cue ->
                    Surface(
                        color = StudioCard,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, StudioBorder, RoundedCornerShape(12.dp))
                    ) {
                        var txt by remember(cue.id, cue.text) { mutableStateOf(cue.text) }
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Subtitles, null, tint = AmberTemplate, modifier = Modifier.size(20.dp))
                            OutlinedTextField(
                                value = txt,
                                onValueChange = {
                                    txt = it
                                    onUpdateCaptionText(cue.id, it)
                                },
                                label = { Text("${formatTimecode(cue.startMs)}–${formatTimecode(cue.endMs)}") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { onDeleteCaption(cue.id) }) {
                                Icon(Icons.Rounded.DeleteOutline, "Delete", tint = CoralAccent)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminSlotCard(
    scene: SceneSpec,
    sceneStartMs: Long,
    slot: SlotSpec,
    isActiveScene: Boolean,
    frameSampler: VideoFrameSampler,
    onCardTap: () -> Unit,
    onReplace: () -> Unit,
    onTrim: () -> Unit,
    onClear: () -> Unit
) {
    val thumbBitmap by produceState<Bitmap?>(initialValue = null, slot.mediaPath, slot.trimStartMs) {
        value = if (slot.hasMedia && slot.mediaPath != null) {
            withContext(Dispatchers.IO) {
                if (slot.mediaType == MediaKind.IMAGE) {
                    frameSampler.getImageBitmap(slot.mediaPath, 240)
                } else {
                    frameSampler.getVideoFrameSync(slot.mediaPath, slot.trimStartMs, maxDim = 240)
                }
            }
        } else null
    }

    Surface(
        color = if (isActiveScene) StudioElevated else StudioCard,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = if (isActiveScene) 1.5.dp else 1.dp,
                color = if (isActiveScene) CapCutCyan else StudioBorder,
                shape = RoundedCornerShape(14.dp)
            )
            .clickable { onCardTap() }
            .testTag("admin_card_${slot.slotKey}")
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(width = 48.dp, height = 74.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (slot.hasMedia) Color.Black else StudioSurface)
                    .border(1.dp, StudioBorder, RoundedCornerShape(10.dp))
                    .clickable { onReplace() },
                contentAlignment = Alignment.Center
            ) {
                if (thumbBitmap != null) {
                    Image(
                        bitmap = thumbBitmap!!.asImageBitmap(),
                        contentDescription = slot.label,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Videocam,
                        contentDescription = null,
                        tint = if (slot.hasMedia) CapCutCyan else TextMuted,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = scene.title,
                    style = MaterialTheme.typography.labelSmall,
                    color = CapCutCyan,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = slot.label,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val durStr = String.format(Locale.US, "%.1fs", scene.durationMs / 1000f)
                val subText = if (slot.hasMedia) {
                    "Show $durStr • Trim ${formatTimecode(slot.trimStartMs)}–${formatTimecode(slot.effectiveTrimEndMs)}"
                } else {
                    "Show $durStr • Empty slot"
                }
                Text(
                    text = "${formatTimecode(sceneStartMs)} • $subText",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (slot.hasMedia) TextSecondary else AmberTemplate,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (!slot.hasMedia) {
                Button(
                    onClick = onReplace,
                    colors = ButtonDefaults.buttonColors(containerColor = CapCutCyan, contentColor = Color(0xFF04140B)),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                    modifier = Modifier.height(44.dp).testTag("upload_btn_${slot.slotKey}")
                ) {
                    Icon(Icons.Rounded.FileUpload, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Upload")
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(
                        onClick = onTrim,
                        modifier = Modifier.size(42.dp).testTag("trim_btn_${slot.slotKey}")
                    ) {
                        Icon(Icons.Rounded.ContentCut, "Trim & Duration", tint = TextPrimary)
                    }
                    Button(
                        onClick = onReplace,
                        colors = ButtonDefaults.buttonColors(containerColor = MintContainer, contentColor = MintPrimary),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier.height(42.dp).testTag("replace_btn_${slot.slotKey}")
                    ) {
                        Icon(Icons.Rounded.SwapHoriz, null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Replace")
                    }
                    IconButton(onClick = onClear, modifier = Modifier.size(38.dp)) {
                        Icon(Icons.Rounded.DeleteOutline, "Clear", tint = CoralAccent, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminAudioCard(
    track: AudioTrackSpec,
    isVoiceover: Boolean,
    accent: Color,
    onReplace: () -> Unit,
    onTrim: () -> Unit,
    onToggleMute: () -> Unit,
    onClear: () -> Unit
) {
    Surface(
        color = StudioCard,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, StudioBorder, RoundedCornerShape(14.dp))
            .testTag("admin_card_${track.slotKey}")
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accent.copy(alpha = 0.14f))
                    .clickable { onReplace() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isVoiceover) Icons.Rounded.Mic else Icons.Rounded.MusicNote,
                    contentDescription = track.label,
                    tint = accent,
                    modifier = Modifier.size(24.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(track.label, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Text(
                    text = if (track.hasMedia) {
                        "${File(track.mediaPath ?: "").name.take(20)} • ${formatTimecode(track.trimStartMs)}–${formatTimecode(track.trimEndMs.takeIf { it > 0 } ?: track.sourceDurationMs)}"
                    } else {
                        "Empty audio track"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (!track.hasMedia) {
                Button(
                    onClick = onReplace,
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color(0xFF06120B)),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                    modifier = Modifier.height(44.dp)
                ) {
                    Icon(Icons.Rounded.FileUpload, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Upload")
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    IconButton(onClick = onToggleMute, modifier = Modifier.size(40.dp)) {
                        Icon(
                            if (track.isMuted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                            "Mute",
                            tint = if (track.isMuted) CoralAccent else accent
                        )
                    }
                    IconButton(onClick = onTrim, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Rounded.ContentCut, "Trim Audio", tint = TextPrimary)
                    }
                    Button(
                        onClick = onReplace,
                        colors = ButtonDefaults.buttonColors(containerColor = accent.copy(alpha = 0.18f), contentColor = accent),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier.height(40.dp)
                    ) {
                        Text("Replace")
                    }
                    IconButton(onClick = onClear, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Rounded.DeleteOutline, "Clear", tint = CoralAccent, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminOverlayCard(
    overlay: OverlayItem,
    onUpdateText: (String) -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        color = StudioCard,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, StudioBorder, RoundedCornerShape(12.dp))
    ) {
        var textInput by remember(overlay.id, overlay.text) { mutableStateOf(overlay.text) }
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Rounded.TextFields, null, tint = CapCutCyan, modifier = Modifier.size(20.dp))
            OutlinedTextField(
                value = textInput,
                onValueChange = {
                    textInput = it
                    onUpdateText(it)
                },
                label = { Text("${overlay.type.name} • ${formatTimecode(overlay.startMs)}–${formatTimecode(overlay.endMs)}") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onDelete) {
                Icon(Icons.Rounded.DeleteOutline, "Delete", tint = CoralAccent)
            }
        }
    }
}
