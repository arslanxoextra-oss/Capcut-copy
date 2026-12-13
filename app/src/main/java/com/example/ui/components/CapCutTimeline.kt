package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.media.AudioWaveformExtractor
import com.example.media.VideoFrameSampler
import com.example.model.AudioTrackSpec
import com.example.model.MediaKind
import com.example.model.OverlayType
import com.example.model.SceneLayoutType
import com.example.model.SceneSpec
import com.example.model.VideoProject
import com.example.ui.theme.CapCutAudioBar
import com.example.ui.theme.CapCutCyan
import com.example.ui.theme.CapCutOverlayBar
import com.example.ui.theme.CapCutTextBar
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioCard
import com.example.ui.theme.StudioElevated
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.TimelineSelectionKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun CapCutTimeline(
    project: VideoProject,
    currentTimeMs: Long,
    isPlaying: Boolean,
    timelineZoom: Float,
    selectedSceneId: String?,
    selectedOverlayId: String?,
    selectedCaptionId: String?,
    selectionKind: TimelineSelectionKind,
    frameSampler: VideoFrameSampler,
    waveformExtractor: AudioWaveformExtractor,
    onSeek: (Long) -> Unit,
    onSelectScene: (String) -> Unit,
    onResizeSceneDuration: (String, Long, Boolean) -> Unit,
    onToggleAllClipsMute: () -> Unit,
    onAddClipQuick: () -> Unit,
    onSelectAudioTrack: (Boolean) -> Unit,
    onAddAudioQuick: (Boolean) -> Unit,
    onSelectOverlay: (String) -> Unit,
    onSelectCaption: (String) -> Unit,
    onOpenCoverOrSetup: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val pxPerSecDp = 64.dp * timelineZoom.coerceIn(0.6f, 2.5f)
    val pxPerSec = with(density) { pxPerSecDp.toPx() }
    val totalMs = project.totalDurationMs.coerceAtLeast(1000L)
    val allMuted = remember(project.scenes) {
        project.scenes.all { sc -> sc.slots.all { !it.hasMedia || it.isMuted } }
    }

    val scrollState = rememberScrollState()

    // Sync scroll offset -> playhead time when user drags timeline horizontally
    LaunchedEffect(scrollState, pxPerSec, totalMs) {
        snapshotFlow { scrollState.value to scrollState.isScrollInProgress }
            .distinctUntilChanged()
            .collect { (scrollPx, scrolling) ->
                if (scrolling) {
                    val ms = ((scrollPx / pxPerSec) * 1000f).toLong().coerceIn(0L, totalMs)
                    onSeek(ms)
                }
            }
    }

    // Sync external currentTimeMs -> scroll offset during playback / button taps
    LaunchedEffect(currentTimeMs, pxPerSec) {
        if (!scrollState.isScrollInProgress) {
            val targetPx = ((currentTimeMs / 1000f) * pxPerSec).roundToInt()
            if (kotlin.math.abs(scrollState.value - targetPx) > 1) {
                scrollState.scrollTo(targetPx)
            }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .background(StudioObsidian)
    ) {
        val viewportWidthDp = maxWidth
        val playheadXFraction = 0.44f
        val leadingSpaceDp = viewportWidthDp * playheadXFraction
        val trailingSpaceDp = viewportWidthDp * (1f - playheadXFraction) + 80.dp
        val timelineContentWidthDp = (pxPerSecDp * (totalMs / 1000f)).coerceAtLeast(120.dp)

        Column(modifier = Modifier.fillMaxSize()) {
            // Top Time Header + Ruler
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(26.dp)
                    .background(StudioObsidian)
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${formatShortTimecode(currentTimeMs)} / ${formatShortTimecode(totalMs)}",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                    color = TextSecondary
                )
            }

            // Scrollable Tracks Stage with Center White Playhead
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .horizontalScroll(scrollState)
                ) {
                    // 1. Time Ruler Row
                    TimelineRulerRow(
                        totalMs = totalMs,
                        pxPerSecDp = pxPerSecDp,
                        leadingSpaceDp = leadingSpaceDp,
                        trailingSpaceDp = trailingSpaceDp
                    )

                    Spacer(Modifier.height(8.dp))

                    // 2. Main Video Filmstrip Track Row (with Mute + Cover docked just left of t=0)
                    Row(
                        modifier = Modifier.height(64.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Left area before t=0 holding Mute Clip & Cover controls like CapCut
                        Box(
                            modifier = Modifier.width(leadingSpaceDp),
                            contentAlignment = Alignment.CenterEnd
                        ) {
                            Row(
                                modifier = Modifier.padding(end = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                // Mute / Unmute Clip button
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { onToggleAllClipsMute() }
                                        .padding(horizontal = 6.dp, vertical = 4.dp)
                                        .testTag("mute_all_clips_button")
                                ) {
                                    Icon(
                                        imageVector = if (allMuted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                                        contentDescription = "Mute clip",
                                        tint = if (allMuted) TextSecondary else CapCutCyan,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = if (allMuted) "Unmute\nclip" else "Mute\nclip",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, lineHeight = 11.sp),
                                        color = TextSecondary,
                                        textAlign = TextAlign.Center
                                    )
                                }

                                // Cover / Template thumbnail button
                                val firstScene = project.scenes.firstOrNull()
                                val firstSlot = firstScene?.slots?.firstOrNull { it.hasMedia }
                                val coverThumb by produceState<Bitmap?>(initialValue = null, firstSlot?.mediaPath, firstSlot?.trimStartMs) {
                                    value = if (firstSlot?.mediaPath != null) {
                                        withContext(Dispatchers.IO) {
                                            if (firstSlot.mediaType == MediaKind.IMAGE) {
                                                frameSampler.getImageBitmap(firstSlot.mediaPath, 160)
                                            } else {
                                                frameSampler.getVideoFrameSync(firstSlot.mediaPath, firstSlot.trimStartMs, maxDim = 160)
                                            }
                                        }
                                    } else null
                                }
                                Box(
                                    modifier = Modifier
                                        .size(width = 48.dp, height = 56.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(StudioCard)
                                        .border(1.dp, StudioBorder, RoundedCornerShape(8.dp))
                                        .clickable { onOpenCoverOrSetup() },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (coverThumb != null) {
                                        Image(
                                            bitmap = coverThumb!!.asImageBitmap(),
                                            contentDescription = "Cover",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(Color.Black.copy(alpha = 0.42f))
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Icon(Icons.Rounded.Edit, null, tint = Color.White, modifier = Modifier.size(14.dp))
                                        Text("Cover", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = Color.White)
                                    }
                                }
                            }
                        }

                        // Filmstrip Scene Clips
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            project.scenes.forEachIndexed { idx, scene ->
                                val isSelected = scene.id == selectedSceneId && selectionKind == TimelineSelectionKind.SCENE_CLIP
                                val clipWidthDp = (pxPerSecDp * (scene.durationMs / 1000f)).coerceAtLeast(38.dp)

                                FilmstripClipBlock(
                                    index = idx,
                                    scene = scene,
                                    widthDp = clipWidthDp,
                                    pxPerSec = pxPerSec,
                                    isSelected = isSelected,
                                    frameSampler = frameSampler,
                                    onSelect = { onSelectScene(scene.id) },
                                    onResizeDuration = { newDurMs, commit ->
                                        onResizeSceneDuration(scene.id, newDurMs, commit)
                                    }
                                )
                            }

                            Spacer(Modifier.width(8.dp))

                            // CapCut White '+' Button to append a new clip
                            Surface(
                                color = Color.White,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .size(36.dp)
                                    .clickable { onAddClipQuick() }
                                    .testTag("timeline_add_clip_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = "Add Clip",
                                        tint = Color.Black,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.width(trailingSpaceDp))
                    }

                    Spacer(Modifier.height(8.dp))

                    // 3. Audio Waveform Track 1 (Voiceover / Extracted Audio - CapCut Cyan bar)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Spacer(Modifier.width(leadingSpaceDp))
                        AudioWaveformBar(
                            track = project.voiceoverTrack,
                            isVoiceover = true,
                            projectTotalMs = totalMs,
                            pxPerSecDp = pxPerSecDp,
                            isSelected = selectionKind == TimelineSelectionKind.VOICEOVER,
                            waveformExtractor = waveformExtractor,
                            onClick = {
                                if (project.voiceoverTrack.hasMedia) onSelectAudioTrack(true) else onAddAudioQuick(true)
                            }
                        )
                        Spacer(Modifier.width(trailingSpaceDp))
                    }

                    // 4. Background Music Waveform Track (if added)
                    if (project.musicTrack.hasMedia) {
                        Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Spacer(Modifier.width(leadingSpaceDp))
                            AudioWaveformBar(
                                track = project.musicTrack,
                                isVoiceover = false,
                                projectTotalMs = totalMs,
                                pxPerSecDp = pxPerSecDp,
                                isSelected = selectionKind == TimelineSelectionKind.MUSIC,
                                waveformExtractor = waveformExtractor,
                                onClick = { onSelectAudioTrack(false) }
                            )
                            Spacer(Modifier.width(trailingSpaceDp))
                        }
                    }

                    // 5. Overlays / Stickers / Text Track (shown if overlays exist)
                    if (project.overlays.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Spacer(Modifier.width(leadingSpaceDp))
                            Box(
                                modifier = Modifier
                                    .width(timelineContentWidthDp)
                                    .height(28.dp)
                            ) {
                                project.overlays.forEach { ov ->
                                    val startDp = pxPerSecDp * (ov.startMs / 1000f)
                                    val widthDp = (pxPerSecDp * ((ov.endMs - ov.startMs).coerceAtLeast(500L) / 1000f)).coerceAtLeast(36.dp)
                                    val isSel = ov.id == selectedOverlayId && selectionKind == TimelineSelectionKind.OVERLAY
                                    Surface(
                                        color = CapCutOverlayBar,
                                        shape = RoundedCornerShape(6.dp),
                                        modifier = Modifier
                                            .offset(x = startDp)
                                            .width(widthDp)
                                            .fillMaxHeight()
                                            .border(
                                                width = if (isSel) 1.5.dp else 0.5.dp,
                                                color = if (isSel) Color.White else Color.White.copy(alpha = 0.25f),
                                                shape = RoundedCornerShape(6.dp)
                                            )
                                            .clickable { onSelectOverlay(ov.id) }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            val tag = when (ov.type) {
                                                OverlayType.TEXT -> "T: ${ov.text}"
                                                OverlayType.EMOJI -> ov.text
                                                OverlayType.ARROW -> "Arrow"
                                                OverlayType.IMAGE -> "Sticker"
                                            }
                                            Text(
                                                text = tag,
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                color = Color.White,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.width(trailingSpaceDp))
                        }
                    }

                    // 6. Captions Track (shown if captions exist)
                    if (project.captions.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Spacer(Modifier.width(leadingSpaceDp))
                            Box(
                                modifier = Modifier
                                    .width(timelineContentWidthDp)
                                    .height(26.dp)
                            ) {
                                project.captions.forEach { cue ->
                                    val startDp = pxPerSecDp * (cue.startMs / 1000f)
                                    val widthDp = (pxPerSecDp * ((cue.endMs - cue.startMs).coerceAtLeast(400L) / 1000f)).coerceAtLeast(34.dp)
                                    val isSel = cue.id == selectedCaptionId && selectionKind == TimelineSelectionKind.CAPTION
                                    Surface(
                                        color = CapCutTextBar,
                                        shape = RoundedCornerShape(6.dp),
                                        modifier = Modifier
                                            .offset(x = startDp)
                                            .width(widthDp)
                                            .fillMaxHeight()
                                            .border(
                                                width = if (isSel) 1.5.dp else 0.5.dp,
                                                color = if (isSel) Color.White else Color.White.copy(alpha = 0.25f),
                                                shape = RoundedCornerShape(6.dp)
                                            )
                                            .clickable { onSelectCaption(cue.id) }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(Icons.Rounded.Subtitles, null, tint = Color.White, modifier = Modifier.size(11.dp))
                                            Text(
                                                text = cue.text,
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                color = Color.White,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.width(trailingSpaceDp))
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                }

                // Fixed Center White Playhead Vertical Needle
                Box(
                    modifier = Modifier
                        .offset(x = leadingSpaceDp - 1.dp)
                        .width(2.5.dp)
                        .fillMaxHeight()
                        .background(Color.White)
                )
            }
        }
    }
}

@Composable
private fun TimelineRulerRow(
    totalMs: Long,
    pxPerSecDp: Dp,
    leadingSpaceDp: Dp,
    trailingSpaceDp: Dp
) {
    val totalSecs = ((totalMs / 1000L) + 1).toInt().coerceAtLeast(2)
    Row(
        modifier = Modifier
            .height(20.dp)
            .background(StudioObsidian),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Spacer(Modifier.width(leadingSpaceDp))
        for (sec in 0..totalSecs) {
            Box(
                modifier = Modifier.width(pxPerSecDp),
                contentAlignment = Alignment.CenterStart
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = String.format(Locale.US, "%02d:%02d", sec / 60, sec % 60),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = TextMuted
                    )
                    Spacer(Modifier.weight(1f))
                    Box(
                        modifier = Modifier
                            .size(3.dp)
                            .clip(CircleShape)
                            .background(TextMuted.copy(alpha = 0.6f))
                    )
                    Spacer(Modifier.weight(1f))
                }
            }
        }
        Spacer(Modifier.width(trailingSpaceDp))
    }
}

@Composable
private fun FilmstripClipBlock(
    index: Int,
    scene: SceneSpec,
    widthDp: Dp,
    pxPerSec: Float,
    isSelected: Boolean,
    frameSampler: VideoFrameSampler,
    onSelect: () -> Unit,
    onResizeDuration: (Long, Boolean) -> Unit
) {
    val primarySlot = scene.slots.firstOrNull { it.hasMedia } ?: scene.slots.firstOrNull()
    val thumbCount = (widthDp.value / 44f).toInt().coerceIn(1, 6)

    val frames by produceState<List<Bitmap>>(
        initialValue = emptyList(),
        primarySlot?.mediaPath,
        primarySlot?.trimStartMs,
        primarySlot?.effectiveTrimEndMs,
        thumbCount
    ) {
        value = if (primarySlot?.hasMedia == true && primarySlot.mediaPath != null) {
            withContext(Dispatchers.IO) {
                if (primarySlot.mediaType == MediaKind.IMAGE) {
                    val bmp = frameSampler.getImageBitmap(primarySlot.mediaPath, 140)
                    if (bmp != null) List(thumbCount) { bmp } else emptyList()
                } else {
                    val span = (primarySlot.effectiveTrimEndMs - primarySlot.trimStartMs).coerceAtLeast(300L)
                    (0 until thumbCount).mapNotNull { i ->
                        val t = primarySlot.trimStartMs + (span * i) / thumbCount.coerceAtLeast(1)
                        frameSampler.getVideoFrameSync(primarySlot.mediaPath, t, maxDim = 140)
                    }
                }
            }
        } else emptyList()
    }

    var dragAccumulatedPx by remember(scene.id) { mutableFloatStateOf(0f) }
    var dragBaseDurMs by remember(scene.id) { mutableLongStateOf(scene.durationMs) }

    Box(
        modifier = Modifier
            .width(widthDp)
            .height(58.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(scene.background.primaryColorHex),
                        Color(scene.background.secondaryColorHex)
                    )
                )
            )
            .border(
                width = if (isSelected) 2.5.dp else 1.dp,
                color = if (isSelected) Color.White else StudioBorder,
                shape = RoundedCornerShape(8.dp)
            )
            .clickable { onSelect() }
            .testTag("timeline_clip_$index")
    ) {
        if (frames.isNotEmpty()) {
            Row(modifier = Modifier.fillMaxSize()) {
                frames.forEach { bmp ->
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = scene.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
            }
        } else {
            // Empty slot visual with layout badge
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f))
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = when (scene.layoutType) {
                        SceneLayoutType.HOST_INSET -> Icons.Rounded.PictureInPictureAlt
                        SceneLayoutType.PHONE_MOCKUP -> Icons.Rounded.PhoneAndroid
                        SceneLayoutType.FULLSCREEN_CLIP -> Icons.Rounded.Videocam
                    },
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.8f),
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = scene.title.substringAfter(". "),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Mute badge top-left if muted
        if (primarySlot?.isMuted == true && primarySlot.hasMedia) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(3.dp)
                    .size(15.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.65f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.VolumeOff, null, tint = Color.White, modifier = Modifier.size(10.dp))
            }
        }

        // Bottom-left tiny duration badge
        Text(
            text = String.format(Locale.US, "%.1fs", scene.durationMs / 1000f),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.SemiBold),
            color = Color.White,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(horizontal = 4.dp, vertical = 2.dp)
                .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(4.dp))
                .padding(horizontal = 3.dp)
        )

        // Draggable Right Trim Edge when selected
        if (isSelected) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(16.dp)
                    .fillMaxHeight()
                    .background(Color.White)
                    .pointerInput(scene.id, pxPerSec) {
                        detectDragGestures(
                            onDragStart = {
                                dragAccumulatedPx = 0f
                                dragBaseDurMs = scene.durationMs
                            },
                            onDragEnd = {
                                val deltaMs = ((dragAccumulatedPx / pxPerSec) * 1000f).toLong()
                                onResizeDuration((dragBaseDurMs + deltaMs).coerceIn(500L, 60_000L), true)
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                dragAccumulatedPx += dragAmount.x
                                val deltaMs = ((dragAccumulatedPx / pxPerSec) * 1000f).toLong()
                                onResizeDuration((dragBaseDurMs + deltaMs).coerceIn(500L, 60_000L), false)
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .height(18.dp)
                        .background(Color.Black, RoundedCornerShape(1.dp))
                )
            }
        }
    }
}

@Composable
private fun AudioWaveformBar(
    track: AudioTrackSpec,
    isVoiceover: Boolean,
    projectTotalMs: Long,
    pxPerSecDp: Dp,
    isSelected: Boolean,
    waveformExtractor: AudioWaveformExtractor,
    onClick: () -> Unit
) {
    if (!track.hasMedia) {
        Surface(
            color = StudioElevated.copy(alpha = 0.7f),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier
                .width((pxPerSecDp * 3.2f).coerceAtLeast(140.dp))
                .height(32.dp)
                .border(1.dp, StudioBorder, RoundedCornerShape(8.dp))
                .clickable { onClick() }
                .testTag(if (isVoiceover) "add_voiceover_timeline" else "add_music_timeline")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = if (isVoiceover) Icons.Rounded.Mic else Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = CapCutCyan,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = if (isVoiceover) "+ Add Audio / Voiceover" else "+ Add Music",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
        }
        return
    }

    val effectiveDur = (projectTotalMs - track.startAtMs).coerceAtLeast(1500L)
    val startDp = pxPerSecDp * (track.startAtMs / 1000f)
    val widthDp = (pxPerSecDp * (effectiveDur / 1000f)).coerceAtLeast(80.dp)
    val peaks by produceState<List<Float>>(initialValue = emptyList(), track.mediaPath) {
        value = waveformExtractor.extractPeaks(track.mediaPath, 56)
    }

    Box(
        modifier = Modifier
            .offset(x = startDp)
            .width(widthDp)
            .height(34.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (track.isMuted) StudioCard else CapCutAudioBar)
            .border(
                width = if (isSelected) 2.dp else 0.8.dp,
                color = if (isSelected) Color.White else CapCutCyan.copy(alpha = 0.45f),
                shape = RoundedCornerShape(6.dp)
            )
            .clickable { onClick() }
            .testTag("timeline_audio_${track.slotKey}")
    ) {
        // Real extracted waveform peaks
        Canvas(modifier = Modifier.fillMaxSize().padding(vertical = 3.dp, horizontal = 2.dp)) {
            val bars = if (peaks.isNotEmpty()) peaks else List(40) { 0.4f }
            val step = size.width / bars.size.coerceAtLeast(1)
            val centerY = size.height / 2f
            bars.forEachIndexed { idx, amp ->
                val x = idx * step + step * 0.4f
                val halfH = (size.height * 0.44f * amp).coerceAtLeast(2f)
                drawLine(
                    color = if (track.isMuted) Color.White.copy(alpha = 0.3f) else CapCutCyan.copy(alpha = 0.85f),
                    start = Offset(x, centerY - halfH),
                    end = Offset(x, centerY + halfH),
                    strokeWidth = (step * 0.55f).coerceIn(2f, 5f)
                )
            }
        }

        // Audio filename label overlaid cleanly like CapCut screenshot
        Text(
            text = File(track.mediaPath ?: "").nameWithoutExtension,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Medium),
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(horizontal = 8.dp)
                .background(Color.Black.copy(alpha = 0.35f), RoundedCornerShape(4.dp))
                .padding(horizontal = 4.dp, vertical = 1.dp)
        )
    }
}
