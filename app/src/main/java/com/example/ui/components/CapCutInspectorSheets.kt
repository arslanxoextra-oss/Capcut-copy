package com.example.ui.components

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.AppFontChoice
import com.example.model.BackgroundType
import com.example.model.CaptionStyle
import com.example.model.DefaultTemplateFactory
import com.example.model.FitMode
import com.example.model.OverlayItem
import com.example.model.PhoneMockupConfig
import com.example.model.SceneBackground
import com.example.model.SceneLayoutType
import com.example.model.SceneSpec
import com.example.model.SlotSpec
import com.example.model.TextAnimation
import com.example.model.TexturePattern
import com.example.model.VideoProject
import com.example.ui.theme.AmberTemplate
import com.example.ui.theme.CapCutCyan
import com.example.ui.theme.CoralAccent
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioCard
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.CapCutInspectorSheet
import java.util.Locale

private val ExtraColorSwatches = listOf(
    0xFF1B9C42L, // Emerald
    0xFF0D4428L, // Forest
    0xFF0D9488L, // Teal
    0xFF1E3A8AL, // Indigo
    0xFF6D28D9L, // Violet
    0xFFBE123CL, // Crimson
    0xFFD97706L, // Amber
    0xFF090C10L  // Obsidian
)

@Composable
fun CapCutInspectorSheetHost(
    sheet: CapCutInspectorSheet,
    project: VideoProject,
    activeScene: SceneSpec?,
    activeSlot: SlotSpec?,
    selectedOverlay: OverlayItem?,
    onClose: () -> Unit,
    onSetSpeed: (String, String, Float) -> Unit,
    onSetSlotVolume: (String, String, Float) -> Unit,
    onSetAudioVolume: (Boolean, Float) -> Unit,
    onToggleAudioLoop: (Boolean) -> Unit,
    onSetFitAndZoom: (String, String, FitMode?, Float?, Float?, Float?) -> Unit,
    onSetSlotFrameGeometry: (String, String, Float?, Float?, Float?) -> Unit,
    onSetInsetGeometry: (String, String, Float?, Float?, Float?, Float?) -> Unit,
    onReplaceInsetSlot: (String, String) -> Unit,
    onSetSceneLayout: (String, SceneLayoutType) -> Unit,
    onApplyGreenPreset: (String, Long, Long, Boolean) -> Unit,
    onUpdateBackground: (String, (SceneBackground) -> SceneBackground) -> Unit,
    onUploadBgMedia: (String, Boolean) -> Unit,
    onUpdatePhoneMockup: (String, (PhoneMockupConfig) -> PhoneMockupConfig) -> Unit,
    onUploadCustomPhoneFrame: (String) -> Unit,
    onUpdateOverlay: (String, (OverlayItem) -> OverlayItem) -> Unit,
    onDeleteOverlay: (String) -> Unit,
    onAddCaption: (String) -> Unit,
    onUpdateCaption: (String, String) -> Unit,
    onDeleteCaption: (String) -> Unit,
    onImportSrt: () -> Unit,
    onUpdateCaptionStyle: ((CaptionStyle) -> CaptionStyle) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = StudioSurface,
        shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(max = 285.dp)
            .border(1.dp, StudioBorder, RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val title = when (sheet) {
                    CapCutInspectorSheet.SPEED -> "Playback Speed"
                    CapCutInspectorSheet.VOLUME -> "Volume & Audio Mix"
                    CapCutInspectorSheet.FIT_POSITION -> "Clip Position, Scale & Crop"
                    CapCutInspectorSheet.INSET_PIP_ADJUST -> "Host + Inset PiP"
                    CapCutInspectorSheet.LAYOUT_BG -> "Layout, Background & Texture"
                    CapCutInspectorSheet.MOCKUP_SETTINGS -> "Phone Mockup & Callouts"
                    CapCutInspectorSheet.TEXT_OVERLAY_STYLE -> "Overlay Style & Timing"
                    CapCutInspectorSheet.CAPTION_MANAGER -> "Captions & SRT"
                }
                Text(title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                IconButton(onClick = onClose, modifier = Modifier.size(36.dp).testTag("inspector_done_button")) {
                    Icon(Icons.Rounded.Check, "Done", tint = CapCutCyan)
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when (sheet) {
                    CapCutInspectorSheet.SPEED -> {
                        if (activeScene != null && activeSlot != null) {
                            Text(
                                text = "Speed: ${String.format(Locale.US, "%.2fx", activeSlot.playbackSpeed)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = CapCutCyan
                            )
                            Slider(
                                value = activeSlot.playbackSpeed.coerceIn(0.5f, 2.0f),
                                onValueChange = { onSetSpeed(activeScene.id, activeSlot.id, it) },
                                valueRange = 0.5f..2.0f,
                                colors = SliderDefaults.colors(thumbColor = CapCutCyan, activeTrackColor = CapCutCyan)
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                                listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { spd ->
                                    FilterChip(
                                        selected = kotlin.math.abs(activeSlot.playbackSpeed - spd) < 0.04f,
                                        onClick = { onSetSpeed(activeScene.id, activeSlot.id, spd) },
                                        label = { Text("${spd}x") }
                                    )
                                }
                            }
                        }
                    }

                    CapCutInspectorSheet.VOLUME -> {
                        if (activeScene != null && activeSlot != null) {
                            Text("Active Clip Volume (${(activeSlot.volume * 100).toInt()}%)", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            Slider(
                                value = if (activeSlot.isMuted) 0f else activeSlot.volume,
                                onValueChange = { onSetSlotVolume(activeScene.id, activeSlot.id, it) },
                                valueRange = 0f..1.5f,
                                colors = SliderDefaults.colors(thumbColor = CapCutCyan, activeTrackColor = CapCutCyan)
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Voiceover (${(project.voiceoverTrack.volume * 100).toInt()}%)", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Loop", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                Switch(checked = project.voiceoverTrack.loop, onCheckedChange = { onToggleAudioLoop(true) })
                            }
                        }
                        Slider(
                            value = if (project.voiceoverTrack.isMuted) 0f else project.voiceoverTrack.volume,
                            onValueChange = { onSetAudioVolume(true, it) },
                            valueRange = 0f..1.5f
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Music (${(project.musicTrack.volume * 100).toInt()}%)", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Loop", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                Switch(checked = project.musicTrack.loop, onCheckedChange = { onToggleAudioLoop(false) })
                            }
                        }
                        Slider(
                            value = if (project.musicTrack.isMuted) 0f else project.musicTrack.volume,
                            onValueChange = { onSetAudioVolume(false, it) },
                            valueRange = 0f..1.5f,
                            colors = SliderDefaults.colors(thumbColor = AmberTemplate, activeTrackColor = AmberTemplate)
                        )
                    }

                    CapCutInspectorSheet.FIT_POSITION -> {
                        if (activeScene != null && activeSlot != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Stage Frame Scale (${(activeSlot.frameScale * 100).toInt()}%)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CapCutCyan
                                )
                                OutlinedButton(
                                    onClick = { onSetSlotFrameGeometry(activeScene.id, activeSlot.id, 1f, 0f, 0f) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                    modifier = Modifier.height(30.dp)
                                ) {
                                    Icon(Icons.Rounded.RestartAlt, null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Reset", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            Slider(
                                value = activeSlot.frameScale.coerceIn(0.28f, 2.2f),
                                onValueChange = { onSetSlotFrameGeometry(activeScene.id, activeSlot.id, it, null, null) },
                                valueRange = 0.28f..2.2f,
                                colors = SliderDefaults.colors(thumbColor = CapCutCyan, activeTrackColor = CapCutCyan)
                            )
                            Text("Stage Move X / Y (or drag video directly on preview)", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Slider(
                                    value = activeSlot.frameOffsetX.coerceIn(-0.75f, 0.75f),
                                    onValueChange = { onSetSlotFrameGeometry(activeScene.id, activeSlot.id, null, it, null) },
                                    valueRange = -0.75f..0.75f,
                                    modifier = Modifier.weight(1f)
                                )
                                Slider(
                                    value = activeSlot.frameOffsetY.coerceIn(-0.75f, 0.75f),
                                    onValueChange = { onSetSlotFrameGeometry(activeScene.id, activeSlot.id, null, null, it) },
                                    valueRange = -0.75f..0.75f,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            Text("Inner Media Fit & Crop", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FitMode.entries.forEach { mode ->
                                    FilterChip(
                                        selected = activeSlot.fitMode == mode,
                                        onClick = { onSetFitAndZoom(activeScene.id, activeSlot.id, mode, null, null, null) },
                                        label = { Text(mode.name) }
                                    )
                                }
                            }
                            Text("Inner Zoom (${String.format(Locale.US, "%.2fx", activeSlot.zoom)})", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            Slider(
                                value = activeSlot.zoom,
                                onValueChange = { onSetFitAndZoom(activeScene.id, activeSlot.id, null, it, null, null) },
                                valueRange = 0.7f..2.2f
                            )
                            Text("Inner Crop Pan X / Y", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Slider(
                                    value = activeSlot.offsetX,
                                    onValueChange = { onSetFitAndZoom(activeScene.id, activeSlot.id, null, null, it, null) },
                                    valueRange = -1f..1f,
                                    modifier = Modifier.weight(1f)
                                )
                                Slider(
                                    value = activeSlot.offsetY,
                                    onValueChange = { onSetFitAndZoom(activeScene.id, activeSlot.id, null, null, null, it) },
                                    valueRange = -1f..1f,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    CapCutInspectorSheet.INSET_PIP_ADJUST -> {
                        val inset = activeScene?.slots?.getOrNull(1)
                        if (activeScene != null && inset != null) {
                            Button(
                                onClick = { onReplaceInsetSlot(activeScene.id, inset.id) },
                                colors = ButtonDefaults.buttonColors(containerColor = CapCutCyan, contentColor = Color.Black),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.SwapHoriz, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (inset.hasMedia) "Replace Inset PiP Clip" else "Upload Inset PiP Clip")
                            }
                            Text("PiP Size (${(inset.insetScale * 100).toInt()}%)", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            Slider(
                                value = inset.insetScale,
                                onValueChange = { onSetInsetGeometry(activeScene.id, inset.id, it, null, null, null) },
                                valueRange = 0.22f..0.72f
                            )
                            Text("Position X / Y (or drag on preview)", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Slider(
                                    value = inset.insetAnchorX,
                                    onValueChange = { onSetInsetGeometry(activeScene.id, inset.id, null, it, null, null) },
                                    valueRange = 0.18f..0.82f,
                                    modifier = Modifier.weight(1f)
                                )
                                Slider(
                                    value = inset.insetAnchorY,
                                    onValueChange = { onSetInsetGeometry(activeScene.id, inset.id, null, null, it, null) },
                                    valueRange = 0.20f..0.88f,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    CapCutInspectorSheet.LAYOUT_BG -> {
                        if (activeScene != null) {
                            val bg = activeScene.background
                            Text("Scene Layout", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                                FilterChip(
                                    selected = activeScene.layoutType == SceneLayoutType.FULLSCREEN_CLIP,
                                    onClick = { onSetSceneLayout(activeScene.id, SceneLayoutType.FULLSCREEN_CLIP) },
                                    label = { Text("Fullscreen") }
                                )
                                FilterChip(
                                    selected = activeScene.layoutType == SceneLayoutType.HOST_INSET,
                                    onClick = { onSetSceneLayout(activeScene.id, SceneLayoutType.HOST_INSET) },
                                    label = { Text("Host + Inset") }
                                )
                                FilterChip(
                                    selected = activeScene.layoutType == SceneLayoutType.PHONE_MOCKUP,
                                    onClick = { onSetSceneLayout(activeScene.id, SceneLayoutType.PHONE_MOCKUP) },
                                    label = { Text("Phone Mockup") }
                                )
                            }

                            // Editable Texture Pattern & Parameters
                            Text("Texture Pattern (Editable)", style = MaterialTheme.typography.labelSmall, color = CapCutCyan)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                                TexturePattern.entries.forEach { pat ->
                                    val isSelected = (if (bg.texturePattern == TexturePattern.GRID && !bg.showGrid) TexturePattern.NONE else bg.texturePattern) == pat
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = {
                                            onUpdateBackground(activeScene.id) { cur ->
                                                cur.copy(
                                                    texturePattern = pat,
                                                    showGrid = pat != TexturePattern.NONE
                                                )
                                            }
                                        },
                                        label = { Text(pat.label) },
                                        modifier = Modifier.testTag("texture_pattern_${pat.name.lowercase()}")
                                    )
                                }
                            }

                            Text(
                                text = "Texture Opacity (${(bg.textureOpacity * 100).toInt()}%) • Scale (${String.format(Locale.US, "%.1fx", bg.textureScale)})",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Slider(
                                    value = bg.textureOpacity.coerceIn(0f, 0.7f),
                                    onValueChange = { v -> onUpdateBackground(activeScene.id) { it.copy(textureOpacity = v) } },
                                    valueRange = 0f..0.7f,
                                    modifier = Modifier.weight(1f),
                                    colors = SliderDefaults.colors(thumbColor = CapCutCyan, activeTrackColor = CapCutCyan)
                                )
                                Slider(
                                    value = bg.textureScale.coerceIn(0.45f, 2.5f),
                                    onValueChange = { v -> onUpdateBackground(activeScene.id) { it.copy(textureScale = v) } },
                                    valueRange = 0.45f..2.5f,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Glow (${(bg.glowIntensity * 100).toInt()}%) & Vignette (${(bg.vignetteIntensity * 100).toInt()}%)", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                Switch(
                                    checked = bg.showGlowVignette,
                                    onCheckedChange = { b -> onUpdateBackground(activeScene.id) { it.copy(showGlowVignette = b) } }
                                )
                            }
                            if (bg.showGlowVignette) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Slider(
                                        value = bg.glowIntensity.coerceIn(0f, 1f),
                                        onValueChange = { v -> onUpdateBackground(activeScene.id) { it.copy(glowIntensity = v) } },
                                        valueRange = 0f..1f,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Slider(
                                        value = bg.vignetteIntensity.coerceIn(0f, 1f),
                                        onValueChange = { v -> onUpdateBackground(activeScene.id) { it.copy(vignetteIntensity = v) } },
                                        valueRange = 0f..1f,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }

                            Text("Green & Studio Gradient Presets", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                                DefaultTemplateFactory.GreenGradientPresets.forEach { (_, pair) ->
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(Brush.verticalGradient(listOf(Color(pair.first), Color(pair.second))))
                                            .border(
                                                width = if (bg.primaryColorHex == pair.first) 2.dp else 1.dp,
                                                color = if (bg.primaryColorHex == pair.first) CapCutCyan else StudioBorder,
                                                shape = CircleShape
                                            )
                                            .clickable {
                                                onApplyGreenPreset(
                                                    activeScene.id,
                                                    pair.first,
                                                    pair.second,
                                                    bg.texturePattern != TexturePattern.NONE
                                                )
                                            }
                                    )
                                }
                            }

                            Text("Top / Bottom Custom Colors", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                                ExtraColorSwatches.forEach { hex ->
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(Color(hex))
                                            .border(
                                                width = if (bg.primaryColorHex == hex) 2.dp else 1.dp,
                                                color = if (bg.primaryColorHex == hex) CapCutCyan else StudioBorder,
                                                shape = CircleShape
                                            )
                                            .clickable {
                                                onUpdateBackground(activeScene.id) {
                                                    it.copy(
                                                        type = BackgroundType.GRADIENT,
                                                        primaryColorHex = hex
                                                    )
                                                }
                                            }
                                    )
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { onUploadBgMedia(activeScene.id, false) }) { Text("BG Photo") }
                                OutlinedButton(onClick = { onUploadBgMedia(activeScene.id, true) }) { Text("BG Video") }
                            }

                            if (bg.type == BackgroundType.IMAGE || bg.type == BackgroundType.VIDEO) {
                                Text("BG Media Zoom (${String.format(Locale.US, "%.2fx", bg.bgZoom)})", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                Slider(
                                    value = bg.bgZoom.coerceIn(0.6f, 2.5f),
                                    onValueChange = { z -> onUpdateBackground(activeScene.id) { it.copy(bgZoom = z) } },
                                    valueRange = 0.6f..2.5f
                                )
                            }
                        }
                    }

                    CapCutInspectorSheet.MOCKUP_SETTINGS -> {
                        if (activeScene != null) {
                            val cfg = activeScene.phoneMockupConfig
                            var labelInput by remember(activeScene.id, cfg.labelText) { mutableStateOf(cfg.labelText) }
                            Text("Phone Scale (${(cfg.frameScale * 100).toInt()}%)", style = MaterialTheme.typography.labelSmall, color = CapCutCyan)
                            Slider(
                                value = cfg.frameScale.coerceIn(0.40f, 1.25f),
                                onValueChange = { s -> onUpdatePhoneMockup(activeScene.id) { it.copy(frameScale = s) } },
                                valueRange = 0.40f..1.25f
                            )

                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Show App Label", style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                                Switch(checked = cfg.showLabel, onCheckedChange = { b -> onUpdatePhoneMockup(activeScene.id) { it.copy(showLabel = b) } })
                            }
                            if (cfg.showLabel) {
                                OutlinedTextField(
                                    value = labelInput,
                                    onValueChange = {
                                        labelInput = it
                                        onUpdatePhoneMockup(activeScene.id) { c -> c.copy(labelText = it) }
                                    },
                                    label = { Text("Label (e.g. Promy / ChatGPT)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Text("Label Size (${String.format(Locale.US, "%.1fx", cfg.labelScale)})", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                Slider(
                                    value = cfg.labelScale.coerceIn(0.45f, 2.2f),
                                    onValueChange = { s -> onUpdatePhoneMockup(activeScene.id) { it.copy(labelScale = s) } },
                                    valueRange = 0.45f..2.2f
                                )
                            }

                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Red Pointing Arrow", style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                                Switch(checked = cfg.showArrow, onCheckedChange = { b -> onUpdatePhoneMockup(activeScene.id) { it.copy(showArrow = b) } })
                            }
                            if (cfg.showArrow) {
                                Text("Arrow Scale & Angle", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Slider(
                                        value = cfg.arrowScale.coerceIn(0.45f, 2.4f),
                                        onValueChange = { s -> onUpdatePhoneMockup(activeScene.id) { it.copy(arrowScale = s) } },
                                        valueRange = 0.45f..2.4f,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Slider(
                                        value = cfg.arrowRotation.coerceIn(-180f, 180f),
                                        onValueChange = { r -> onUpdatePhoneMockup(activeScene.id) { it.copy(arrowRotation = r) } },
                                        valueRange = -180f..180f,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }

                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Highlight Box", style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                                Switch(checked = cfg.showHighlightBox, onCheckedChange = { b -> onUpdatePhoneMockup(activeScene.id) { it.copy(showHighlightBox = b) } })
                            }
                            if (cfg.showHighlightBox) {
                                Text("Highlight Width / Height", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Slider(
                                        value = cfg.highlightW.coerceIn(0.16f, 0.90f),
                                        onValueChange = { hw -> onUpdatePhoneMockup(activeScene.id) { it.copy(highlightW = hw) } },
                                        valueRange = 0.16f..0.90f,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Slider(
                                        value = cfg.highlightH.coerceIn(0.04f, 0.45f),
                                        onValueChange = { hh -> onUpdatePhoneMockup(activeScene.id) { it.copy(highlightH = hh) } },
                                        valueRange = 0.04f..0.45f,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }

                            OutlinedButton(onClick = { onUploadCustomPhoneFrame(activeScene.id) }, modifier = Modifier.fillMaxWidth()) {
                                Text("Upload Custom Phone Frame PNG")
                            }
                        }
                    }

                    CapCutInspectorSheet.TEXT_OVERLAY_STYLE -> {
                        if (selectedOverlay == null) {
                            Text("Tap a text/emoji/sticker overlay in the timeline or canvas to edit its style.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        } else {
                            var txt by remember(selectedOverlay.id) { mutableStateOf(selectedOverlay.text) }
                            OutlinedTextField(
                                value = txt,
                                onValueChange = {
                                    txt = it
                                    onUpdateOverlay(selectedOverlay.id) { ov -> ov.copy(text = it) }
                                },
                                label = { Text("Text / Emoji") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                                AppFontChoice.entries.forEach { font ->
                                    FilterChip(
                                        selected = selectedOverlay.fontChoice == font,
                                        onClick = { onUpdateOverlay(selectedOverlay.id) { it.copy(fontChoice = font) } },
                                        label = { Text(font.displayName.substringBefore(" ")) }
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                                TextAnimation.entries.forEach { anim ->
                                    FilterChip(
                                        selected = selectedOverlay.animation == anim,
                                        onClick = { onUpdateOverlay(selectedOverlay.id) { it.copy(animation = anim) } },
                                        label = { Text(anim.name) }
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                Text("Scale: ${String.format(Locale.US, "%.1fx", selectedOverlay.scale)}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                OutlinedButton(onClick = { onDeleteOverlay(selectedOverlay.id) }) {
                                    Icon(Icons.Rounded.DeleteOutline, null, tint = CoralAccent, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Delete", color = CoralAccent)
                                }
                            }
                            Slider(
                                value = selectedOverlay.scale,
                                onValueChange = { s -> onUpdateOverlay(selectedOverlay.id) { it.copy(scale = s) } },
                                valueRange = 0.35f..2.8f
                            )
                        }
                    }

                    CapCutInspectorSheet.CAPTION_MANAGER -> {
                        var capText by remember { mutableStateOf("") }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = capText,
                                onValueChange = { capText = it },
                                label = { Text("Add Hindi / English caption") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Button(onClick = {
                                if (capText.isNotBlank()) {
                                    onAddCaption(capText)
                                    capText = ""
                                }
                            }) {
                                Icon(Icons.Rounded.Add, null)
                            }
                        }
                        Text("Caption Size (${project.captionStyle.fontSizeSp.toInt()}sp)", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        Slider(
                            value = project.captionStyle.fontSizeSp.coerceIn(18f, 58f),
                            onValueChange = { sz -> onUpdateCaptionStyle { it.copy(fontSizeSp = sz) } },
                            valueRange = 18f..58f
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                            OutlinedButton(onClick = onImportSrt, contentPadding = PaddingValues(horizontal = 10.dp)) {
                                Icon(Icons.Rounded.Subtitles, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Import .SRT")
                            }
                            FilterChip(
                                selected = project.captionStyle.highlightColorHex == 0xFFFACC15L,
                                onClick = { onUpdateCaptionStyle { it.copy(highlightColorHex = 0xFFFACC15L) } },
                                label = { Text("Yellow Highlight") }
                            )
                            FilterChip(
                                selected = project.captionStyle.highlightColorHex == 0xFF4ADE80L,
                                onClick = { onUpdateCaptionStyle { it.copy(highlightColorHex = 0xFF4ADE80L) } },
                                label = { Text("Green Highlight") }
                            )
                        }
                        project.captions.forEach { cue ->
                            Surface(color = StudioCard, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedTextField(
                                        value = cue.text,
                                        onValueChange = { onUpdateCaption(cue.id, it) },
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
    }
}
