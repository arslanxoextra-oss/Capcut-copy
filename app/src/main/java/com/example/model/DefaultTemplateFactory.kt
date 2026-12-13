package com.example.model

import java.util.UUID

object DefaultTemplateFactory {

    val GreenGradientPresets: List<Pair<String, Pair<Long, Long>>> = listOf(
        "Emerald Studio" to (0xFF1A9D43L to 0xFF0A471DL),
        "Deep Host Green" to (0xFF0D4428L to 0xFF041A0FL),
        "Neon Mint Glow" to (0xFF22C55EL to 0xFF0E5327L),
        "Obsidian Slate" to (0xFF1E293BL to 0xFF090D14L),
        "Electric Teal" to (0xFF0D9488L to 0xFF042F2EL)
    )

    fun createDefaultTemplate(asTemplate: Boolean = false): VideoProject {
        val scenes = listOf(
            // Scene 1 (0–4s): Host + Inset
            SceneSpec(
                id = UUID.randomUUID().toString(),
                title = "1. Host + Inset Hook",
                layoutType = SceneLayoutType.HOST_INSET,
                durationMs = 4000L,
                background = SceneBackground(
                    type = BackgroundType.GRADIENT,
                    primaryColorHex = 0xFF0D4428L,
                    secondaryColorHex = 0xFF041A0FL,
                    showGrid = false,
                    showGlowVignette = true
                ),
                slots = listOf(
                    SlotSpec(
                        slotKey = "host_video",
                        label = "Host Talking Head",
                        acceptedMedia = SlotMediaAcceptance.VIDEO_OR_IMAGE,
                        fitMode = FitMode.COVER
                    ),
                    SlotSpec(
                        slotKey = "inset_video",
                        label = "Inset Preview Clip",
                        acceptedMedia = SlotMediaAcceptance.VIDEO_OR_IMAGE,
                        fitMode = FitMode.COVER,
                        insetCornerRadiusDp = 24f,
                        insetScale = 0.44f,
                        insetAnchorX = 0.28f,
                        insetAnchorY = 0.73f
                    )
                )
            ),
            // Scene 2 (4–12s): Fullscreen Clip
            SceneSpec(
                id = UUID.randomUUID().toString(),
                title = "2. Fullscreen AI Clip",
                layoutType = SceneLayoutType.FULLSCREEN_CLIP,
                durationMs = 8000L,
                background = SceneBackground(
                    type = BackgroundType.SOLID,
                    primaryColorHex = 0xFF090C10L,
                    secondaryColorHex = 0xFF090C10L,
                    showGrid = false,
                    showGlowVignette = false
                ),
                slots = listOf(
                    SlotSpec(
                        slotKey = "main_clip",
                        label = "Main AI Clip",
                        acceptedMedia = SlotMediaAcceptance.VIDEO_OR_IMAGE,
                        fitMode = FitMode.COVER
                    )
                ),
                emojiBadge = EmojiBadgeSpec(
                    enabled = true,
                    emoji = "😂",
                    xNormalized = 0.85f,
                    yNormalized = 0.85f,
                    sizeSp = 44f
                )
            ),
            // Scene 3 (12–16.5s): Phone Mockup 1 - Play Store Page
            createPhoneScene(
                title = "3. Play Store Page",
                durationMs = 4500L,
                showLabel = true,
                labelText = "Promy",
                showArrow = true,
                arrowX = 0.72f,
                arrowY = 0.44f,
                showHighlightBox = true,
                highlightX = 0.5f,
                highlightY = 0.44f,
                highlightW = 0.56f,
                highlightH = 0.11f
            ),
            // Scene 4 (16.5–21s): Phone Mockup 2 - Search Screen
            createPhoneScene(
                title = "4. App Search Screen",
                durationMs = 4500L,
                showHighlightBox = true,
                highlightX = 0.5f,
                highlightY = 0.25f,
                highlightW = 0.56f,
                highlightH = 0.08f
            ),
            // Scene 5 (21–25.5s): Phone Mockup 3 - Master Prompt Screen
            createPhoneScene(
                title = "5. Master Prompt Copy",
                durationMs = 4500L
            ),
            // Scene 6 (25.5–30s): Phone Mockup 4 - ChatGPT Prompt Typing
            createPhoneScene(
                title = "6. ChatGPT Prompt Typing",
                durationMs = 4500L,
                showLabel = true,
                labelText = "ChatGPT",
                labelAnimation = TextAnimation.SLIDE_UP
            ),
            // Scene 7 (30–35s): Phone Mockup 5 - ChatGPT Result
            createPhoneScene(
                title = "7. ChatGPT Result",
                durationMs = 5000L
            ),
            // Scene 8 (35–40s): Phone Mockup 6 - Video Generator & Progress
            createPhoneScene(
                title = "8. Video Gen & Progress",
                durationMs = 5000L,
                showArrow = true,
                arrowX = 0.73f,
                arrowY = 0.65f,
                showHighlightBox = true,
                highlightX = 0.5f,
                highlightY = 0.65f,
                highlightW = 0.54f,
                highlightH = 0.09f
            )
        )

        return VideoProject(
            id = UUID.randomUUID().toString(),
            name = if (asTemplate) "AI Reel Tutorial (9:16)" else "New AI Reel Video",
            isTemplate = asTemplate,
            templateLocked = true,
            fps = 30,
            width = 720,
            height = 1280,
            scenes = scenes,
            overlays = emptyList(),
            captions = emptyList(),
            captionStyle = CaptionStyle(),
            voiceoverTrack = AudioTrackSpec(
                slotKey = "voiceover_audio",
                label = "Voiceover Audio",
                volume = 1.0f,
                loop = false
            ),
            musicTrack = AudioTrackSpec(
                slotKey = "background_music",
                label = "Background Music",
                volume = 0.30f,
                loop = true
            )
        )
    }

    fun createPhoneScene(
        title: String = "Phone Mockup Scene",
        durationMs: Long = 4500L,
        showLabel: Boolean = false,
        labelText: String = "",
        labelAnimation: TextAnimation = TextAnimation.POP,
        showArrow: Boolean = false,
        arrowX: Float = 0.72f,
        arrowY: Float = 0.45f,
        showHighlightBox: Boolean = false,
        highlightX: Float = 0.5f,
        highlightY: Float = 0.42f,
        highlightW: Float = 0.56f,
        highlightH: Float = 0.11f
    ): SceneSpec {
        return SceneSpec(
            id = UUID.randomUUID().toString(),
            title = title,
            layoutType = SceneLayoutType.PHONE_MOCKUP,
            durationMs = durationMs,
            background = SceneBackground(
                type = BackgroundType.GRADIENT,
                primaryColorHex = 0xFF1FB34DL,
                secondaryColorHex = 0xFF0C5A25L,
                showGrid = true,
                showGlowVignette = true
            ),
            slots = listOf(
                SlotSpec(
                    slotKey = "screen_recording",
                    label = "Screen Recording",
                    acceptedMedia = SlotMediaAcceptance.VIDEO_OR_IMAGE,
                    fitMode = FitMode.COVER
                )
            ),
            phoneMockupConfig = PhoneMockupConfig(
                showLabel = showLabel,
                labelText = labelText,
                labelAnimation = labelAnimation,
                showArrow = showArrow,
                arrowX = arrowX,
                arrowY = arrowY,
                showHighlightBox = showHighlightBox,
                highlightX = highlightX,
                highlightY = highlightY,
                highlightW = highlightW,
                highlightH = highlightH
            )
        )
    }

    fun createSceneForLayout(layoutType: SceneLayoutType, index: Int): SceneSpec {
        return when (layoutType) {
            SceneLayoutType.HOST_INSET -> SceneSpec(
                title = "Scene $index: Host + Inset",
                layoutType = SceneLayoutType.HOST_INSET,
                durationMs = 4000L,
                background = SceneBackground(
                    type = BackgroundType.GRADIENT,
                    primaryColorHex = 0xFF0D4428L,
                    secondaryColorHex = 0xFF041A0FL,
                    showGrid = false,
                    showGlowVignette = true
                ),
                slots = listOf(
                    SlotSpec(slotKey = "host_video", label = "Host Video"),
                    SlotSpec(
                        slotKey = "inset_video",
                        label = "Inset Video",
                        insetCornerRadiusDp = 24f,
                        insetScale = 0.44f,
                        insetAnchorX = 0.28f,
                        insetAnchorY = 0.73f
                    )
                )
            )
            SceneLayoutType.FULLSCREEN_CLIP -> SceneSpec(
                title = "Scene $index: Fullscreen Clip",
                layoutType = SceneLayoutType.FULLSCREEN_CLIP,
                durationMs = 6000L,
                background = SceneBackground(
                    type = BackgroundType.SOLID,
                    primaryColorHex = 0xFF090C10L,
                    secondaryColorHex = 0xFF090C10L,
                    showGrid = false,
                    showGlowVignette = false
                ),
                slots = listOf(
                    SlotSpec(slotKey = "main_clip", label = "Main Clip")
                ),
                emojiBadge = EmojiBadgeSpec(enabled = true, emoji = "🔥")
            )
            SceneLayoutType.PHONE_MOCKUP -> createPhoneScene(
                title = "Scene $index: Phone Mockup",
                durationMs = 4500L
            )
        }
    }

    /**
     * Clones a project or template as a fresh video project with all slot media cleared,
     * preserving layouts, backgrounds, phone frames, overlays, and timing structure.
     */
    fun cloneWithEmptySlots(source: VideoProject, newName: String, asTemplate: Boolean = false): VideoProject {
        val now = System.currentTimeMillis()
        return source.copy(
            id = UUID.randomUUID().toString(),
            name = newName,
            isTemplate = asTemplate,
            scenes = source.scenes.map { scene ->
                scene.copy(
                    id = UUID.randomUUID().toString(),
                    slots = scene.slots.map { slot ->
                        slot.copy(
                            id = UUID.randomUUID().toString(),
                            mediaPath = null,
                            mediaType = MediaKind.NONE,
                            sourceDurationMs = 0L,
                            trimStartMs = 0L,
                            trimEndMs = 0L
                        )
                    }
                )
            },
            overlays = source.overlays.map { it.copy(id = UUID.randomUUID().toString()) },
            captions = emptyList(),
            voiceoverTrack = source.voiceoverTrack.copy(
                id = UUID.randomUUID().toString(),
                mediaPath = null,
                sourceDurationMs = 0L,
                trimStartMs = 0L,
                trimEndMs = 0L
            ),
            musicTrack = source.musicTrack.copy(
                id = UUID.randomUUID().toString(),
                mediaPath = null,
                sourceDurationMs = 0L,
                trimStartMs = 0L,
                trimEndMs = 0L
            ),
            createdAtMs = now,
            updatedAtMs = now
        )
    }
}
