package com.example.model

import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
enum class SceneLayoutType {
    HOST_INSET,
    FULLSCREEN_CLIP,
    PHONE_MOCKUP
}

@Serializable
enum class BackgroundType {
    SOLID,
    GRADIENT,
    IMAGE,
    VIDEO
}

@Serializable
enum class TexturePattern(val label: String) {
    NONE("None"),
    GRID("Grid"),
    DOTS("Dots"),
    DIAGONAL("Diagonal"),
    SCANLINES("Scanlines")
}

enum class CanvasSelectionTarget(val label: String) {
    CLIP_FRAME("Video Clip"),
    INSET_PIP("Inset PiP"),
    PHONE_FRAME("Phone Frame"),
    OVERLAY("Overlay"),
    MOCKUP_ARROW("Arrow"),
    MOCKUP_HIGHLIGHT("Highlight"),
    MOCKUP_LABEL("App Label"),
    EMOJI_BADGE("Emoji"),
    CAPTION("Caption"),
    BACKGROUND_TEXTURE("Texture / BG")
}

@Serializable
enum class MediaKind {
    NONE,
    VIDEO,
    IMAGE
}

@Serializable
enum class SlotMediaAcceptance {
    VIDEO_OR_IMAGE,
    VIDEO_ONLY,
    IMAGE_ONLY
}

@Serializable
enum class FitMode {
    COVER,
    CONTAIN,
    STRETCH
}

@Serializable
enum class ShortClipBehavior {
    LOOP,
    FREEZE_LAST_FRAME
}

@Serializable
enum class OverlayType {
    TEXT,
    EMOJI,
    ARROW,
    IMAGE
}

@Serializable
enum class TextAnimation {
    NONE,
    FADE,
    SLIDE_UP,
    POP
}

@Serializable
enum class AppFontChoice(val displayName: String) {
    POPPINS("Poppins"),
    NOTO_SANS_DEVANAGARI("Noto Sans Devanagari"),
    HIND("Hind"),
    PLUS_JAKARTA_SANS("Plus Jakarta Sans"),
    JETBRAINS_MONO("JetBrains Mono")
}

@Serializable
enum class ExportResolution(val label: String, val width: Int, val height: Int) {
    HD_720P("720p (720×1280)", 720, 1280),
    FHD_1080P("1080p (1080×1920)", 1080, 1920)
}

@Serializable
data class SceneBackground(
    val type: BackgroundType = BackgroundType.GRADIENT,
    val primaryColorHex: Long = 0xFF1B9C42,
    val secondaryColorHex: Long = 0xFF0A4A1E,
    val showGrid: Boolean = true,
    val showGlowVignette: Boolean = true,
    val mediaPath: String? = null,
    val texturePattern: TexturePattern = TexturePattern.GRID,
    val textureOpacity: Float = 0.14f,
    val textureScale: Float = 1.0f,
    val glowIntensity: Float = 0.45f,
    val vignetteIntensity: Float = 0.55f,
    val bgZoom: Float = 1.0f,
    val bgOffsetX: Float = 0f,
    val bgOffsetY: Float = 0f
)

@Serializable
data class SlotSpec(
    val id: String = UUID.randomUUID().toString(),
    val slotKey: String,
    val label: String,
    val acceptedMedia: SlotMediaAcceptance = SlotMediaAcceptance.VIDEO_OR_IMAGE,
    val mediaPath: String? = null,
    val mediaType: MediaKind = MediaKind.NONE,
    val sourceDurationMs: Long = 0L,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = 0L,
    val slotStartOffsetMs: Long = 0L,
    val slotEndOffsetMs: Long? = null,
    val fitMode: FitMode = FitMode.COVER,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val zoom: Float = 1f,
    val frameOffsetX: Float = 0f,
    val frameOffsetY: Float = 0f,
    val frameScale: Float = 1.0f,
    val playbackSpeed: Float = 1f,
    val volume: Float = 1f,
    val isMuted: Boolean = false,
    val shortClipBehavior: ShortClipBehavior = ShortClipBehavior.LOOP,
    val insetCornerRadiusDp: Float = 24f,
    val insetScale: Float = 0.44f,
    val insetAnchorX: Float = 0.28f,
    val insetAnchorY: Float = 0.72f
) {
    val hasMedia: Boolean get() = !mediaPath.isNullOrBlank() && mediaType != MediaKind.NONE
    val effectiveTrimEndMs: Long
        get() = if (trimEndMs > trimStartMs) trimEndMs else sourceDurationMs.coerceAtLeast(1000L)
}

@Serializable
data class PhoneMockupConfig(
    val customFrameImagePath: String? = null,
    val frameScale: Float = 0.84f,
    val frameOffsetX: Float = 0f,
    val frameOffsetY: Float = 0f,
    val showLabel: Boolean = false,
    val labelText: String = "",
    val labelX: Float = 0.5f,
    val labelY: Float = 0.36f,
    val labelScale: Float = 1.0f,
    val labelColorHex: Long = 0xFFFFFFFF,
    val labelAccentHex: Long = 0xFFEF4444,
    val labelAnimation: TextAnimation = TextAnimation.POP,
    val showArrow: Boolean = false,
    val arrowX: Float = 0.72f,
    val arrowY: Float = 0.45f,
    val arrowScale: Float = 1.0f,
    val arrowRotation: Float = -35f,
    val arrowPulse: Boolean = true,
    val showHighlightBox: Boolean = false,
    val highlightX: Float = 0.5f,
    val highlightY: Float = 0.42f,
    val highlightW: Float = 0.56f,
    val highlightH: Float = 0.12f
)

@Serializable
data class EmojiBadgeSpec(
    val enabled: Boolean = false,
    val emoji: String = "😂",
    val xNormalized: Float = 0.84f,
    val yNormalized: Float = 0.85f,
    val sizeSp: Float = 44f
)

@Serializable
data class SceneSpec(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val layoutType: SceneLayoutType,
    val durationMs: Long = 4000L,
    val background: SceneBackground = SceneBackground(),
    val slots: List<SlotSpec> = emptyList(),
    val phoneMockupConfig: PhoneMockupConfig = PhoneMockupConfig(),
    val emojiBadge: EmojiBadgeSpec = EmojiBadgeSpec()
)

@Serializable
data class OverlayItem(
    val id: String = UUID.randomUUID().toString(),
    val type: OverlayType = OverlayType.TEXT,
    val text: String = "New Text",
    val fontChoice: AppFontChoice = AppFontChoice.NOTO_SANS_DEVANAGARI,
    val fontSizeSp: Float = 38f,
    val colorHex: Long = 0xFFFFFFFF,
    val strokeColorHex: Long = 0xFF000000,
    val strokeWidth: Float = 5f,
    val shadowEnabled: Boolean = true,
    val animation: TextAnimation = TextAnimation.POP,
    val imagePath: String? = null,
    val xNormalized: Float = 0.5f,
    val yNormalized: Float = 0.22f,
    val scale: Float = 1.0f,
    val rotationDeg: Float = 0f,
    val startMs: Long = 0L,
    val endMs: Long = 4000L,
    val pulse: Boolean = false
)

@Serializable
data class CaptionCue(
    val id: String = UUID.randomUUID().toString(),
    val startMs: Long,
    val endMs: Long,
    val text: String
)

@Serializable
data class CaptionStyle(
    val fontChoice: AppFontChoice = AppFontChoice.NOTO_SANS_DEVANAGARI,
    val fontSizeSp: Float = 32f,
    val textColorHex: Long = 0xFFFFFFFF,
    val strokeColorHex: Long = 0xFF000000,
    val highlightColorHex: Long = 0xFFFACC15,
    val xNormalized: Float = 0.5f,
    val yNormalized: Float = 0.83f
)

@Serializable
data class AudioTrackSpec(
    val id: String = UUID.randomUUID().toString(),
    val slotKey: String,
    val label: String,
    val mediaPath: String? = null,
    val sourceDurationMs: Long = 0L,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = 0L,
    val startAtMs: Long = 0L,
    val volume: Float = 1.0f,
    val isMuted: Boolean = false,
    val playbackSpeed: Float = 1.0f,
    val loop: Boolean = false
) {
    val hasMedia: Boolean get() = !mediaPath.isNullOrBlank()
}

@Serializable
data class VideoProject(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val isTemplate: Boolean = false,
    val templateLocked: Boolean = true,
    val fps: Int = 30,
    val width: Int = 720,
    val height: Int = 1280,
    val scenes: List<SceneSpec> = emptyList(),
    val overlays: List<OverlayItem> = emptyList(),
    val captions: List<CaptionCue> = emptyList(),
    val captionStyle: CaptionStyle = CaptionStyle(),
    val voiceoverTrack: AudioTrackSpec = AudioTrackSpec(
        slotKey = "voiceover_audio",
        label = "Voiceover Audio",
        volume = 1.0f,
        loop = false
    ),
    val musicTrack: AudioTrackSpec = AudioTrackSpec(
        slotKey = "background_music",
        label = "Background Music",
        volume = 0.35f,
        loop = true
    ),
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis()
) {
    val totalDurationMs: Long
        get() = scenes.sumOf { it.durationMs }.coerceAtLeast(1000L)

    fun sceneTimeRange(sceneIndex: Int): LongRange {
        var cursor = 0L
        scenes.forEachIndexed { idx, scene ->
            val end = cursor + scene.durationMs
            if (idx == sceneIndex) return cursor until end
            cursor = end
        }
        return 0L until 0L
    }

    fun sceneAt(timeMs: Long): Pair<Int, Long>? {
        var cursor = 0L
        scenes.forEachIndexed { idx, scene ->
            val end = cursor + scene.durationMs
            if (timeMs in cursor until end) {
                return idx to (timeMs - cursor)
            }
            cursor = end
        }
        if (scenes.isNotEmpty() && timeMs >= cursor) {
            val lastIdx = scenes.lastIndex
            return lastIdx to (scenes[lastIdx].durationMs - 1).coerceAtLeast(0L)
        }
        return null
    }
}
