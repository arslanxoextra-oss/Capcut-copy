package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.SceneCanvasRenderer
import com.example.model.CanvasSelectionTarget
import com.example.model.SceneLayoutType
import com.example.model.VideoProject
import com.example.ui.theme.CapCutCyan
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioCard
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Locale
import kotlin.math.abs

@Composable
fun PreviewCanvasPlayer(
    project: VideoProject,
    renderer: SceneCanvasRenderer,
    currentTimeMs: Long,
    isPlaying: Boolean,
    isFullscreen: Boolean,
    canUndo: Boolean,
    canRedo: Boolean,
    selectedSlotId: String?,
    selectedOverlayId: String?,
    activeCanvasTarget: CanvasSelectionTarget,
    onTogglePlay: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onSplitAtPlayhead: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onSelectAndUploadEmptySlot: (sceneId: String, slotId: String) -> Unit,
    onSelectOverlay: (String?) -> Unit,
    onSelectCanvasTarget: (CanvasSelectionTarget) -> Unit,
    onTransformCanvasTarget: (
        target: CanvasSelectionTarget,
        dxNorm: Float,
        dyNorm: Float,
        zoomFactor: Float,
        rotateDeltaDeg: Float
    ) -> Unit,
    onResetActiveTransform: () -> Unit,
    onOpenTargetInspector: (CanvasSelectionTarget) -> Unit,
    modifier: Modifier = Modifier
) {
    var canvasSize by remember { mutableStateOf(IntSize(360, 640)) }
    val currentScene = remember(project, currentTimeMs) {
        project.sceneAt(currentTimeMs)?.first?.let { project.scenes.getOrNull(it) }
    }
    val hasActiveOverlay = remember(project, currentTimeMs) {
        project.overlays.any { currentTimeMs in it.startMs..it.endMs }
    }
    val hasActiveCaption = remember(project, currentTimeMs) {
        project.captions.any { currentTimeMs in it.startMs..it.endMs }
    }

    val availableTargets = remember(currentScene, hasActiveOverlay, hasActiveCaption, selectedOverlayId) {
        buildList {
            if (currentScene != null) {
                when (currentScene.layoutType) {
                    SceneLayoutType.HOST_INSET -> {
                        add(CanvasSelectionTarget.CLIP_FRAME)
                        add(CanvasSelectionTarget.INSET_PIP)
                    }
                    SceneLayoutType.FULLSCREEN_CLIP -> {
                        add(CanvasSelectionTarget.CLIP_FRAME)
                        if (currentScene.emojiBadge.enabled) add(CanvasSelectionTarget.EMOJI_BADGE)
                    }
                    SceneLayoutType.PHONE_MOCKUP -> {
                        add(CanvasSelectionTarget.PHONE_FRAME)
                        if (currentScene.phoneMockupConfig.showArrow) add(CanvasSelectionTarget.MOCKUP_ARROW)
                        if (currentScene.phoneMockupConfig.showHighlightBox) add(CanvasSelectionTarget.MOCKUP_HIGHLIGHT)
                        if (currentScene.phoneMockupConfig.showLabel) add(CanvasSelectionTarget.MOCKUP_LABEL)
                    }
                }
                add(CanvasSelectionTarget.BACKGROUND_TEXTURE)
            }
            if (hasActiveOverlay || selectedOverlayId != null) {
                add(CanvasSelectionTarget.OVERLAY)
            }
            if (hasActiveCaption) {
                add(CanvasSelectionTarget.CAPTION)
            }
        }
    }

    val effectiveTarget = if (activeCanvasTarget in availableTargets) {
        activeCanvasTarget
    } else {
        availableTargets.firstOrNull() ?: CanvasSelectionTarget.CLIP_FRAME
    }

    Column(
        modifier = modifier
            .background(StudioObsidian)
            .padding(top = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 9:16 Interactive Stage
        Box(
            modifier = Modifier
                .weight(1f, fill = true)
                .aspectRatio(9f / 16f)
                .clip(RoundedCornerShape(10.dp))
                .border(1.dp, StudioBorder.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                .background(Color.Black)
                .onSizeChanged { canvasSize = it }
                .pointerInput(project.id, currentTimeMs, selectedOverlayId, effectiveTarget) {
                    detectTapGestures { offset ->
                        val w = canvasSize.width.toFloat().coerceAtLeast(1f)
                        val h = canvasSize.height.toFloat().coerceAtLeast(1f)
                        val normX = offset.x / w
                        val normY = offset.y / h

                        // 1. Overlays hit test
                        val hitOverlay = project.overlays.lastOrNull { ov ->
                            currentTimeMs in ov.startMs..ov.endMs &&
                                abs(ov.xNormalized - normX) < 0.16f &&
                                abs(ov.yNormalized - normY) < 0.10f
                        }
                        if (hitOverlay != null) {
                            onSelectOverlay(hitOverlay.id)
                            onSelectCanvasTarget(CanvasSelectionTarget.OVERLAY)
                            return@detectTapGestures
                        }

                        // 2. Caption hit test
                        val activeCaption = project.captions.firstOrNull { currentTimeMs in it.startMs..it.endMs }
                        if (activeCaption != null &&
                            abs(normX - project.captionStyle.xNormalized) < 0.36f &&
                            abs(normY - project.captionStyle.yNormalized) < 0.085f
                        ) {
                            onSelectCanvasTarget(CanvasSelectionTarget.CAPTION)
                            return@detectTapGestures
                        }

                        val scenePair = project.sceneAt(currentTimeMs) ?: return@detectTapGestures
                        val scene = project.scenes[scenePair.first]

                        when (scene.layoutType) {
                            SceneLayoutType.HOST_INSET -> {
                                val host = scene.slots.getOrNull(0)
                                val inset = scene.slots.getOrNull(1)
                                if (inset != null &&
                                    abs(normX - inset.insetAnchorX) < inset.insetScale * 0.58f &&
                                    abs(normY - inset.insetAnchorY) < inset.insetScale * 0.65f
                                ) {
                                    onSelectCanvasTarget(CanvasSelectionTarget.INSET_PIP)
                                    if (!inset.hasMedia) {
                                        onSelectAndUploadEmptySlot(scene.id, inset.id)
                                    }
                                    return@detectTapGestures
                                }
                                if (host != null) {
                                    val halfSpan = 0.5f * host.frameScale.coerceIn(0.25f, 2.2f)
                                    val insideHost = abs(normX - (0.5f + host.frameOffsetX)) <= halfSpan &&
                                        abs(normY - (0.5f + host.frameOffsetY)) <= halfSpan
                                    if (!insideHost && host.hasMedia) {
                                        onSelectCanvasTarget(CanvasSelectionTarget.BACKGROUND_TEXTURE)
                                    } else {
                                        onSelectCanvasTarget(CanvasSelectionTarget.CLIP_FRAME)
                                        if (!host.hasMedia) {
                                            onSelectAndUploadEmptySlot(scene.id, host.id)
                                        }
                                    }
                                }
                            }
                            SceneLayoutType.FULLSCREEN_CLIP -> {
                                val badge = scene.emojiBadge
                                if (badge.enabled &&
                                    abs(normX - badge.xNormalized) < 0.12f &&
                                    abs(normY - badge.yNormalized) < 0.09f
                                ) {
                                    onSelectCanvasTarget(CanvasSelectionTarget.EMOJI_BADGE)
                                    return@detectTapGestures
                                }
                                val main = scene.slots.firstOrNull()
                                if (main != null) {
                                    val halfSpan = 0.5f * main.frameScale.coerceIn(0.25f, 2.2f)
                                    val insideMain = abs(normX - (0.5f + main.frameOffsetX)) <= halfSpan &&
                                        abs(normY - (0.5f + main.frameOffsetY)) <= halfSpan
                                    if (!insideMain && main.hasMedia) {
                                        onSelectCanvasTarget(CanvasSelectionTarget.BACKGROUND_TEXTURE)
                                    } else {
                                        onSelectCanvasTarget(CanvasSelectionTarget.CLIP_FRAME)
                                        if (!main.hasMedia) {
                                            onSelectAndUploadEmptySlot(scene.id, main.id)
                                        }
                                    }
                                }
                            }
                            SceneLayoutType.PHONE_MOCKUP -> {
                                val cfg = scene.phoneMockupConfig
                                if (cfg.showArrow &&
                                    abs(normX - cfg.arrowX) < 0.11f &&
                                    abs(normY - cfg.arrowY) < 0.08f
                                ) {
                                    onSelectCanvasTarget(CanvasSelectionTarget.MOCKUP_ARROW)
                                    return@detectTapGestures
                                }
                                if (cfg.showLabel &&
                                    abs(normX - cfg.labelX) < 0.28f &&
                                    abs(normY - cfg.labelY) < 0.08f
                                ) {
                                    onSelectCanvasTarget(CanvasSelectionTarget.MOCKUP_LABEL)
                                    return@detectTapGestures
                                }
                                if (cfg.showHighlightBox &&
                                    abs(normX - cfg.highlightX) < cfg.highlightW * 0.55f &&
                                    abs(normY - cfg.highlightY) < cfg.highlightH * 0.65f
                                ) {
                                    onSelectCanvasTarget(CanvasSelectionTarget.MOCKUP_HIGHLIGHT)
                                    return@detectTapGestures
                                }

                                val screenSlot = scene.slots.firstOrNull()
                                val halfW = (cfg.frameScale * 0.48f).coerceIn(0.20f, 0.52f)
                                val halfH = (cfg.frameScale * 0.46f).coerceIn(0.24f, 0.50f)
                                val insidePhone = abs(normX - (0.5f + cfg.frameOffsetX)) <= halfW &&
                                    abs(normY - (0.5f + cfg.frameOffsetY)) <= halfH
                                if (insidePhone) {
                                    onSelectCanvasTarget(CanvasSelectionTarget.PHONE_FRAME)
                                    if (screenSlot != null && !screenSlot.hasMedia) {
                                        onSelectAndUploadEmptySlot(scene.id, screenSlot.id)
                                    }
                                } else {
                                    onSelectCanvasTarget(CanvasSelectionTarget.BACKGROUND_TEXTURE)
                                }
                            }
                        }
                    }
                }
                .pointerInput(project.id, currentTimeMs, selectedOverlayId, effectiveTarget) {
                    detectTransformGestures { _, pan, zoom, rotation ->
                        if (pan == Offset.Zero && zoom == 1f && rotation == 0f) return@detectTransformGestures
                        val w = canvasSize.width.toFloat().coerceAtLeast(1f)
                        val h = canvasSize.height.toFloat().coerceAtLeast(1f)
                        onTransformCanvasTarget(
                            effectiveTarget,
                            pan.x / w,
                            pan.y / h,
                            zoom,
                            rotation
                        )
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawIntoCanvas { canvas ->
                    renderer.renderFrame(
                        canvas = canvas.nativeCanvas,
                        width = size.width.toInt().coerceAtLeast(1),
                        height = size.height.toInt().coerceAtLeast(1),
                        project = project,
                        timeMs = currentTimeMs,
                        exactVideoSeek = false,
                        selectedSlotId = selectedSlotId,
                        selectedOverlayId = selectedOverlayId,
                        activeCanvasTarget = if (isFullscreen) null else effectiveTarget
                    )
                }
            }

            // Active layer + 9:16 badge top-right
            Surface(
                color = Color.Black.copy(alpha = 0.62f),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
            ) {
                Text(
                    text = if (isFullscreen) "9:16" else "${effectiveTarget.label} • 9:16",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = CapCutCyan,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }

        // Direct Stage Target & Scale Bar (Move on preview + quick - / + scale + reset + style)
        if (!isFullscreen && availableTargets.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(StudioSurface)
                    .border(1.dp, StudioBorder.copy(alpha = 0.6f))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    availableTargets.forEach { target ->
                        val selected = target == effectiveTarget
                        Surface(
                            color = if (selected) CapCutCyan.copy(alpha = 0.2f) else StudioCard,
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .border(
                                    width = 1.dp,
                                    color = if (selected) CapCutCyan else StudioBorder,
                                    shape = RoundedCornerShape(999.dp)
                                )
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { onSelectCanvasTarget(target) }
                                .testTag("canvas_target_chip_${target.name.lowercase()}")
                        ) {
                            Text(
                                text = target.label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = if (selected) CapCutCyan else TextSecondary,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                            )
                        }
                    }
                }

                // Scale Down / Scale Up / Reset / Edit Style
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(
                        onClick = { onTransformCanvasTarget(effectiveTarget, 0f, 0f, 0.90f, 0f) },
                        modifier = Modifier.size(34.dp).testTag("canvas_scale_down_button")
                    ) {
                        Icon(Icons.Rounded.Remove, "Scale Down", tint = TextPrimary, modifier = Modifier.size(16.dp))
                    }
                    IconButton(
                        onClick = { onTransformCanvasTarget(effectiveTarget, 0f, 0f, 1.10f, 0f) },
                        modifier = Modifier.size(34.dp).testTag("canvas_scale_up_button")
                    ) {
                        Icon(Icons.Rounded.Add, "Scale Up", tint = CapCutCyan, modifier = Modifier.size(16.dp))
                    }
                    IconButton(
                        onClick = onResetActiveTransform,
                        modifier = Modifier.size(34.dp).testTag("canvas_reset_transform_button")
                    ) {
                        Icon(Icons.Rounded.RestartAlt, "Reset Position & Scale", tint = TextSecondary, modifier = Modifier.size(16.dp))
                    }
                    IconButton(
                        onClick = { onOpenTargetInspector(effectiveTarget) },
                        modifier = Modifier.size(34.dp).testTag("canvas_edit_target_button")
                    ) {
                        Icon(Icons.Rounded.Tune, "Edit Properties", tint = CapCutCyan, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        // CapCut Transport Bar: Fullscreen | Play/Pause | Split, Undo, Redo
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .background(StudioObsidian)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onToggleFullscreen,
                    modifier = Modifier.size(40.dp).testTag("fullscreen_preview_button")
                ) {
                    Icon(
                        imageVector = if (isFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                        contentDescription = "Fullscreen Preview",
                        tint = TextPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            IconButton(
                onClick = onTogglePlay,
                modifier = Modifier.size(42.dp).testTag("play_pause_button")
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    tint = Color.White,
                    modifier = Modifier.size(28.dp)
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                IconButton(
                    onClick = onSplitAtPlayhead,
                    modifier = Modifier.size(40.dp).testTag("quick_split_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCut,
                        contentDescription = "Split at Playhead",
                        tint = CapCutCyan,
                        modifier = Modifier.size(19.dp)
                    )
                }
                IconButton(
                    onClick = onUndo,
                    enabled = canUndo,
                    modifier = Modifier.size(40.dp).testTag("undo_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Undo,
                        contentDescription = "Undo",
                        tint = if (canUndo) TextPrimary else TextMuted.copy(alpha = 0.4f),
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = onRedo,
                    enabled = canRedo,
                    modifier = Modifier.size(40.dp).testTag("redo_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Redo,
                        contentDescription = "Redo",
                        tint = if (canRedo) TextPrimary else TextMuted.copy(alpha = 0.4f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

fun formatTimecode(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    val tenths = (ms % 1000L) / 100L
    return String.format(Locale.US, "%02d:%02d.%d", mins, secs, tenths)
}

fun formatShortTimecode(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return String.format(Locale.US, "%02d:%02d", mins, secs)
}
