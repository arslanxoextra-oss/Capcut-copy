package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.media.VideoFrameSampler
import com.example.model.AppFontChoice
import com.example.model.BackgroundType
import com.example.model.CanvasSelectionTarget
import com.example.model.CaptionCue
import com.example.model.CaptionStyle
import com.example.model.FitMode
import com.example.model.MediaKind
import com.example.model.OverlayItem
import com.example.model.OverlayType
import com.example.model.PhoneMockupConfig
import com.example.model.SceneBackground
import com.example.model.SceneLayoutType
import com.example.model.SceneSpec
import com.example.model.ShortClipBehavior
import com.example.model.SlotSpec
import com.example.model.TextAnimation
import com.example.model.TexturePattern
import com.example.model.VideoProject
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

class SceneCanvasRenderer(
    private val context: Context,
    private val frameSampler: VideoFrameSampler
) {
    private val typefaceCache = mutableMapOf<AppFontChoice, Typeface>()

    private fun getTypeface(choice: AppFontChoice): Typeface {
        return typefaceCache.getOrPut(choice) {
            val resId = when (choice) {
                AppFontChoice.POPPINS -> R.font.poppins
                AppFontChoice.NOTO_SANS_DEVANAGARI -> R.font.noto_sans_devanagari
                AppFontChoice.HIND -> R.font.hind
                AppFontChoice.PLUS_JAKARTA_SANS -> R.font.plus_jakarta_sans
                AppFontChoice.JETBRAINS_MONO -> R.font.jetbrains_mono
            }
            ResourcesCompat.getFont(context, resId) ?: Typeface.DEFAULT_BOLD
        }
    }

    fun renderFrame(
        canvas: Canvas,
        width: Int,
        height: Int,
        project: VideoProject,
        timeMs: Long,
        exactVideoSeek: Boolean = false,
        selectedSlotId: String? = null,
        selectedOverlayId: String? = null,
        activeCanvasTarget: CanvasSelectionTarget? = null,
        videoFrameOverride: ((path: String, sourceTimeMs: Long) -> Bitmap?)? = null
    ) {
        val w = width.toFloat()
        val h = height.toFloat()
        canvas.drawColor(Color.BLACK)

        val sceneEntry = project.sceneAt(timeMs)
        if (sceneEntry != null) {
            val (sceneIndex, sceneLocalMs) = sceneEntry
            val scene = project.scenes[sceneIndex]

            // 1. Background & Texture
            drawBackground(canvas, w, h, scene.background, sceneLocalMs, exactVideoSeek, videoFrameOverride)

            // 2. Scene Layout & Slots
            when (scene.layoutType) {
                SceneLayoutType.HOST_INSET -> drawHostInsetScene(
                    canvas, w, h, scene, sceneLocalMs, exactVideoSeek, selectedSlotId, activeCanvasTarget, videoFrameOverride
                )
                SceneLayoutType.FULLSCREEN_CLIP -> drawFullscreenScene(
                    canvas, w, h, scene, sceneLocalMs, exactVideoSeek, selectedSlotId, activeCanvasTarget, videoFrameOverride
                )
                SceneLayoutType.PHONE_MOCKUP -> drawPhoneMockupScene(
                    canvas, w, h, scene, sceneLocalMs, exactVideoSeek, selectedSlotId, activeCanvasTarget, videoFrameOverride
                )
            }
        }

        // 3. Continuous Overlays (Text, Emoji, Arrow, Image)
        for (overlay in project.overlays) {
            if (timeMs in overlay.startMs..overlay.endMs) {
                drawOverlay(canvas, w, h, overlay, timeMs, overlay.id == selectedOverlayId)
            }
        }

        // 4. Active Caption Cue with word highlight
        val activeCue = project.captions.firstOrNull { timeMs in it.startMs..it.endMs }
        if (activeCue != null) {
            drawCaption(canvas, w, h, activeCue, project.captionStyle, timeMs, activeCanvasTarget == CanvasSelectionTarget.CAPTION)
        }
    }

    private fun drawBackground(
        canvas: Canvas,
        w: Float,
        h: Float,
        bg: SceneBackground,
        sceneLocalMs: Long,
        exactVideoSeek: Boolean,
        videoFrameOverride: ((path: String, sourceTimeMs: Long) -> Bitmap?)? = null
    ) {
        val primary = bg.primaryColorHex.toInt()
        val secondary = bg.secondaryColorHex.toInt()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        when (bg.type) {
            BackgroundType.SOLID -> {
                paint.color = primary
                canvas.drawRect(0f, 0f, w, h, paint)
            }
            BackgroundType.GRADIENT -> {
                paint.shader = LinearGradient(
                    0f, 0f, w * 0.2f, h,
                    primary, secondary,
                    Shader.TileMode.CLAMP
                )
                canvas.drawRect(0f, 0f, w, h, paint)
                paint.shader = null
            }
            BackgroundType.IMAGE -> {
                val bmp = bg.mediaPath?.let { frameSampler.getImageBitmap(it, max(w, h).toInt()) }
                if (bmp != null) {
                    drawBitmapInRect(canvas, bmp, RectF(0f, 0f, w, h), FitMode.COVER, bg.bgOffsetX, bg.bgOffsetY, bg.bgZoom)
                } else {
                    paint.shader = LinearGradient(0f, 0f, 0f, h, primary, secondary, Shader.TileMode.CLAMP)
                    canvas.drawRect(0f, 0f, w, h, paint)
                    paint.shader = null
                }
            }
            BackgroundType.VIDEO -> {
                val bmp = bg.mediaPath?.let { path ->
                    videoFrameOverride?.invoke(path, sceneLocalMs)
                        ?: frameSampler.getVideoFrameSync(path, sceneLocalMs, maxDim = max(w, h).toInt(), exact = exactVideoSeek)
                }
                if (bmp != null) {
                    drawBitmapInRect(canvas, bmp, RectF(0f, 0f, w, h), FitMode.COVER, bg.bgOffsetX, bg.bgOffsetY, bg.bgZoom)
                } else {
                    paint.shader = LinearGradient(0f, 0f, 0f, h, primary, secondary, Shader.TileMode.CLAMP)
                    canvas.drawRect(0f, 0f, w, h, paint)
                    paint.shader = null
                }
            }
        }

        val effectivePattern = if (bg.texturePattern == TexturePattern.GRID && !bg.showGrid) TexturePattern.NONE else bg.texturePattern
        val texAlpha = (bg.textureOpacity.coerceIn(0f, 0.7f) * 255).toInt()
        val texScale = bg.textureScale.coerceIn(0.45f, 2.5f)
        if (effectivePattern != TexturePattern.NONE && texAlpha > 2) {
            val texPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(texAlpha, 255, 255, 255)
                strokeWidth = max(1f, (w / 440f) * (0.7f + texScale * 0.3f))
            }
            val step = (w / 9f) * texScale
            when (effectivePattern) {
                TexturePattern.GRID -> {
                    var x = step * 0.5f
                    while (x < w) {
                        canvas.drawLine(x, 0f, x, h, texPaint)
                        x += step
                    }
                    var y = step * 0.5f
                    while (y < h) {
                        canvas.drawLine(0f, y, w, y, texPaint)
                        y += step
                    }
                }
                TexturePattern.DOTS -> {
                    val dotR = max(1.8f, (w / 180f) * texScale)
                    var y = step * 0.4f
                    while (y < h) {
                        var x = step * 0.4f
                        while (x < w) {
                            canvas.drawCircle(x, y, dotR, texPaint)
                            x += step
                        }
                        y += step
                    }
                }
                TexturePattern.DIAGONAL -> {
                    var d = -h
                    while (d < w + h) {
                        canvas.drawLine(d, 0f, d + h, h, texPaint)
                        d += step * 0.85f
                    }
                }
                TexturePattern.SCANLINES -> {
                    val lineStep = max(6f, step * 0.28f)
                    var y = 0f
                    while (y < h) {
                        canvas.drawLine(0f, y, w, y, texPaint)
                        y += lineStep
                    }
                }
                TexturePattern.NONE -> {}
            }
        }

        if (bg.showGlowVignette) {
            val glowA = (bg.glowIntensity.coerceIn(0f, 1f) * 140).toInt()
            val vigA = (bg.vignetteIntensity.coerceIn(0f, 1f) * 210).toInt()
            val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    w * 0.5f, h * 0.48f, w * 0.85f,
                    intArrayOf(
                        Color.argb(glowA, 160, 255, 180),
                        Color.argb(0, 0, 0, 0),
                        Color.argb(vigA, 0, 10, 5)
                    ),
                    floatArrayOf(0f, 0.58f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, w, h, glowPaint)
        }
    }

    private fun computeSlotFrameRect(w: Float, h: Float, slot: SlotSpec): RectF {
        val sc = slot.frameScale.coerceIn(0.25f, 2.2f)
        val fw = w * sc
        val fh = h * sc
        val left = (w - fw) / 2f + slot.frameOffsetX * w
        val top = (h - fh) / 2f + slot.frameOffsetY * h
        return RectF(left, top, left + fw, top + fh)
    }

    private fun drawHostInsetScene(
        canvas: Canvas,
        w: Float,
        h: Float,
        scene: SceneSpec,
        sceneLocalMs: Long,
        exactVideoSeek: Boolean,
        selectedSlotId: String?,
        activeCanvasTarget: CanvasSelectionTarget? = null,
        videoFrameOverride: ((path: String, sourceTimeMs: Long) -> Bitmap?)? = null
    ) {
        val hostSlot = scene.slots.getOrNull(0)
        val insetSlot = scene.slots.getOrNull(1)

        if (hostSlot != null) {
            val hostRect = computeSlotFrameRect(w, h, hostSlot)
            val cornerR = if (hostSlot.frameScale < 0.99f) w * 0.04f else 0f
            drawSlotInRect(
                canvas = canvas,
                rect = hostRect,
                cornerRadius = cornerR,
                slot = hostSlot,
                sceneLocalMs = sceneLocalMs,
                exactVideoSeek = exactVideoSeek,
                isSelected = (hostSlot.id == selectedSlotId && activeCanvasTarget == CanvasSelectionTarget.CLIP_FRAME),
                emptyTitle = "HOST VIDEO",
                emptySubtitle = "Tap slot to upload talking head",
                videoFrameOverride = videoFrameOverride
            )
        }

        if (insetSlot != null) {
            val insetW = w * insetSlot.insetScale.coerceIn(0.22f, 0.72f)
            val insetH = insetW * (16f / 11f)
            val cx = w * insetSlot.insetAnchorX.coerceIn(0.18f, 0.82f)
            val cy = h * insetSlot.insetAnchorY.coerceIn(0.25f, 0.86f)
            val insetRect = RectF(
                (cx - insetW / 2f).coerceIn(w * 0.04f, w - insetW - w * 0.04f),
                (cy - insetH / 2f).coerceIn(h * 0.08f, h - insetH - h * 0.04f),
                0f, 0f
            ).apply {
                right = left + insetW
                bottom = top + insetH
            }
            val radius = (insetSlot.insetCornerRadiusDp / 360f) * w

            // Soft drop shadow behind inset card
            val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(160, 0, 0, 0)
                setShadowLayer(w * 0.035f, 0f, w * 0.015f, Color.argb(180, 0, 0, 0))
            }
            canvas.drawRoundRect(insetRect, radius, radius, shadowPaint)

            drawSlotInRect(
                canvas = canvas,
                rect = insetRect,
                cornerRadius = radius,
                slot = insetSlot,
                sceneLocalMs = sceneLocalMs,
                exactVideoSeek = exactVideoSeek,
                isSelected = (insetSlot.id == selectedSlotId || activeCanvasTarget == CanvasSelectionTarget.INSET_PIP),
                emptyTitle = "INSET CLIP",
                emptySubtitle = "Upload preview",
                videoFrameOverride = videoFrameOverride
            )

            // Subtle white rim on inset
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = max(2f, w / 260f)
                color = if (activeCanvasTarget == CanvasSelectionTarget.INSET_PIP) Color.parseColor("#00E5CC")
                else if (insetSlot.id == selectedSlotId) Color.parseColor("#22C55E")
                else Color.argb(90, 255, 255, 255)
            }
            canvas.drawRoundRect(insetRect, radius, radius, borderPaint)
        }
    }

    private fun drawFullscreenScene(
        canvas: Canvas,
        w: Float,
        h: Float,
        scene: SceneSpec,
        sceneLocalMs: Long,
        exactVideoSeek: Boolean,
        selectedSlotId: String?,
        activeCanvasTarget: CanvasSelectionTarget? = null,
        videoFrameOverride: ((path: String, sourceTimeMs: Long) -> Bitmap?)? = null
    ) {
        val mainSlot = scene.slots.firstOrNull()
        if (mainSlot != null) {
            val mainRect = computeSlotFrameRect(w, h, mainSlot)
            val cornerR = if (mainSlot.frameScale < 0.99f) w * 0.04f else 0f
            drawSlotInRect(
                canvas = canvas,
                rect = mainRect,
                cornerRadius = cornerR,
                slot = mainSlot,
                sceneLocalMs = sceneLocalMs,
                exactVideoSeek = exactVideoSeek,
                isSelected = (mainSlot.id == selectedSlotId && activeCanvasTarget == CanvasSelectionTarget.CLIP_FRAME),
                emptyTitle = "FULLSCREEN CLIP",
                emptySubtitle = "Tap slot to upload 9:16 AI clip",
                videoFrameOverride = videoFrameOverride
            )
        }

        if (scene.emojiBadge.enabled && scene.emojiBadge.emoji.isNotBlank()) {
            val pulse = 1f + 0.07f * sin((sceneLocalMs / 220.0)).toFloat()
            val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = (scene.emojiBadge.sizeSp / 360f) * w * pulse
                textAlign = Paint.Align.CENTER
                setShadowLayer(w * 0.02f, 0f, w * 0.01f, Color.argb(140, 0, 0, 0))
            }
            val x = w * scene.emojiBadge.xNormalized
            val y = h * scene.emojiBadge.yNormalized
            canvas.drawText(scene.emojiBadge.emoji, x, y, textPaint)
            if (activeCanvasTarget == CanvasSelectionTarget.EMOJI_BADGE) {
                val r = textPaint.textSize * 0.72f
                val sel = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = max(2f, w / 220f)
                    color = Color.parseColor("#00E5CC")
                    pathEffect = DashPathEffect(floatArrayOf(10f, 8f), 0f)
                }
                canvas.drawRoundRect(RectF(x - r, y - r * 1.1f, x + r, y + r * 0.35f), 12f, 12f, sel)
            }
        }
    }

    private fun drawPhoneMockupScene(
        canvas: Canvas,
        w: Float,
        h: Float,
        scene: SceneSpec,
        sceneLocalMs: Long,
        exactVideoSeek: Boolean,
        selectedSlotId: String?,
        activeCanvasTarget: CanvasSelectionTarget? = null,
        videoFrameOverride: ((path: String, sourceTimeMs: Long) -> Bitmap?)? = null
    ) {
        val cfg = scene.phoneMockupConfig
        val scale = cfg.frameScale.coerceIn(0.40f, 1.25f)
        val phoneW = w * scale
        val phoneH = phoneW * (19.5f / 9.2f)
        val clampedH = min(phoneH, h * (0.88f * (scale / 0.84f).coerceIn(0.5f, 1.1f)))
        val clampedW = clampedH * (9.2f / 19.5f)
        val left = (w - clampedW) / 2f + cfg.frameOffsetX * w
        val top = (h - clampedH) / 2f + cfg.frameOffsetY * h
        val outerRect = RectF(left, top, left + clampedW, top + clampedH)
        val outerRadius = clampedW * 0.135f
        val bezelThickness = clampedW * 0.036f
        val screenRect = RectF(
            outerRect.left + bezelThickness,
            outerRect.top + bezelThickness,
            outerRect.right - bezelThickness,
            outerRect.bottom - bezelThickness
        )
        val screenRadius = outerRadius - bezelThickness * 0.7f

        // Phone soft drop shadow
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(130, 0, 0, 0)
            setShadowLayer(w * 0.055f, 0f, w * 0.025f, Color.argb(190, 0, 0, 0))
        }
        canvas.drawRoundRect(outerRect, outerRadius, outerRadius, shadowPaint)

        // Built-in metallic outer frame (drawn behind screen)
        if (cfg.customFrameImagePath == null) {
            val sideBtnPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#2A3038")
            }
            val btnW = clampedW * 0.015f
            // Left volume buttons
            canvas.drawRoundRect(
                RectF(outerRect.left - btnW, outerRect.top + clampedH * 0.22f, outerRect.left + 2f, outerRect.top + clampedH * 0.29f),
                btnW, btnW, sideBtnPaint
            )
            canvas.drawRoundRect(
                RectF(outerRect.left - btnW, outerRect.top + clampedH * 0.31f, outerRect.left + 2f, outerRect.top + clampedH * 0.38f),
                btnW, btnW, sideBtnPaint
            )
            // Right power button
            canvas.drawRoundRect(
                RectF(outerRect.right - 2f, outerRect.top + clampedH * 0.26f, outerRect.right + btnW, outerRect.top + clampedH * 0.36f),
                btnW, btnW, sideBtnPaint
            )

            val chassisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    outerRect.left, outerRect.top, outerRect.right, outerRect.bottom,
                    intArrayOf(Color.parseColor("#2B313B"), Color.parseColor("#111419"), Color.parseColor("#232830")),
                    null,
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRoundRect(outerRect, outerRadius, outerRadius, chassisPaint)

            val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = max(2f, w / 280f)
                color = Color.argb(120, 255, 255, 255)
            }
            canvas.drawRoundRect(outerRect, outerRadius, outerRadius, rimPaint)
        }

        // Screen content slot
        val screenSlot = scene.slots.firstOrNull()
        if (screenSlot != null) {
            drawSlotInRect(
                canvas = canvas,
                rect = screenRect,
                cornerRadius = screenRadius,
                slot = screenSlot,
                sceneLocalMs = sceneLocalMs,
                exactVideoSeek = exactVideoSeek,
                isSelected = screenSlot.id == selectedSlotId,
                emptyTitle = scene.title.uppercase(),
                emptySubtitle = "Upload screen recording",
                videoFrameOverride = videoFrameOverride
            )
        }

        // Dynamic Island / speaker pill if built-in frame
        if (cfg.customFrameImagePath == null) {
            val pillW = clampedW * 0.28f
            val pillH = clampedH * 0.024f
            val pillRect = RectF(
                outerRect.centerX() - pillW / 2f,
                screenRect.top + clampedH * 0.015f,
                outerRect.centerX() + pillW / 2f,
                screenRect.top + clampedH * 0.015f + pillH
            )
            val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#080A0D") }
            canvas.drawRoundRect(pillRect, pillH / 2f, pillH / 2f, pillPaint)
        } else {
            // Draw custom uploaded phone frame PNG on top
            val customFrame = frameSampler.getImageBitmap(cfg.customFrameImagePath, max(w, h).toInt())
            if (customFrame != null) {
                drawBitmapInRect(canvas, customFrame, outerRect, FitMode.STRETCH, 0f, 0f, 1f)
            }
        }

        if (activeCanvasTarget == CanvasSelectionTarget.PHONE_FRAME) {
            val sel = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = max(3f, w / 180f)
                color = Color.parseColor("#00E5CC")
                pathEffect = DashPathEffect(floatArrayOf(12f, 8f), 0f)
            }
            canvas.drawRoundRect(outerRect, outerRadius, outerRadius, sel)
        }

        // Optional Highlight Box
        if (cfg.showHighlightBox) {
            val pulseAlpha = (180 + 75 * sin(sceneLocalMs / 160.0)).toInt().coerceIn(110, 255)
            val boxW = w * cfg.highlightW
            val boxH = h * cfg.highlightH
            val boxRect = RectF(
                w * cfg.highlightX - boxW / 2f,
                h * cfg.highlightY - boxH / 2f,
                w * cfg.highlightX + boxW / 2f,
                h * cfg.highlightY + boxH / 2f
            )
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(38, 250, 204, 21)
            }
            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = max(4f, w / 130f)
                color = if (activeCanvasTarget == CanvasSelectionTarget.MOCKUP_HIGHLIGHT) {
                    Color.parseColor("#00E5CC")
                } else {
                    Color.argb(pulseAlpha, 239, 68, 68)
                }
                setShadowLayer(w * 0.02f, 0f, 0f, Color.argb(180, 239, 68, 68))
            }
            val r = w * 0.028f
            canvas.drawRoundRect(boxRect, r, r, fillPaint)
            canvas.drawRoundRect(boxRect, r, r, strokePaint)
        }

        // Optional Animated Logo / App Label (e.g., "Promy" or "ChatGPT")
        if (cfg.showLabel && cfg.labelText.isNotBlank()) {
            drawAnimatedBannerText(
                canvas = canvas,
                w = w,
                h = h,
                text = cfg.labelText,
                xNorm = cfg.labelX,
                yNorm = cfg.labelY,
                fontChoice = AppFontChoice.POPPINS,
                sizeSp = 44f * cfg.labelScale.coerceIn(0.45f, 2.2f),
                colorInt = cfg.labelColorHex.toInt(),
                strokeInt = Color.parseColor("#090D10"),
                strokeW = 8f,
                animation = cfg.labelAnimation,
                elapsedMs = sceneLocalMs
            )
            if (activeCanvasTarget == CanvasSelectionTarget.MOCKUP_LABEL) {
                val sel = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = max(2f, w / 220f)
                    color = Color.parseColor("#00E5CC")
                    pathEffect = DashPathEffect(floatArrayOf(10f, 8f), 0f)
                }
                val lw = w * 0.34f * cfg.labelScale
                val lh = h * 0.06f * cfg.labelScale
                canvas.drawRoundRect(
                    RectF(w * cfg.labelX - lw, h * cfg.labelY - lh, w * cfg.labelX + lw, h * cfg.labelY + lh),
                    12f, 12f, sel
                )
            }
        }

        // Optional Pulsing Red Pointing Arrow
        if (cfg.showArrow) {
            drawPointingArrow(
                canvas = canvas,
                w = w,
                h = h,
                xNorm = cfg.arrowX,
                yNorm = cfg.arrowY,
                scale = cfg.arrowScale,
                rotationDeg = cfg.arrowRotation,
                pulse = cfg.arrowPulse,
                timeMs = sceneLocalMs
            )
            if (activeCanvasTarget == CanvasSelectionTarget.MOCKUP_ARROW) {
                val sel = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = max(2f, w / 220f)
                    color = Color.parseColor("#00E5CC")
                    pathEffect = DashPathEffect(floatArrayOf(10f, 8f), 0f)
                }
                val ar = w * 0.11f * cfg.arrowScale
                canvas.drawCircle(w * cfg.arrowX, h * cfg.arrowY, ar, sel)
            }
        }
    }

    private fun drawSlotInRect(
        canvas: Canvas,
        rect: RectF,
        cornerRadius: Float,
        slot: SlotSpec,
        sceneLocalMs: Long,
        exactVideoSeek: Boolean,
        isSelected: Boolean,
        emptyTitle: String,
        emptySubtitle: String,
        videoFrameOverride: ((path: String, sourceTimeMs: Long) -> Bitmap?)? = null
    ) {
        val slotStart = slot.slotStartOffsetMs.coerceAtLeast(0L)
        val slotEnd = slot.slotEndOffsetMs
        if (sceneLocalMs < slotStart || (slotEnd != null && sceneLocalMs > slotEnd)) {
            return
        }

        val clipPath = Path().apply {
            addRoundRect(rect, cornerRadius, cornerRadius, Path.Direction.CW)
        }
        val saveCount = canvas.save()
        canvas.clipPath(clipPath)

        val localActiveMs = ((sceneLocalMs - slotStart).coerceAtLeast(0L) * slot.playbackSpeed).toLong()
        val trimStart = slot.trimStartMs.coerceAtLeast(0L)
        val trimSpan = (slot.effectiveTrimEndMs - trimStart).coerceAtLeast(500L)

        val bmp: Bitmap? = when (slot.mediaType) {
            MediaKind.IMAGE -> slot.mediaPath?.let {
                frameSampler.getImageBitmap(it, max(rect.width(), rect.height()).toInt().coerceAtLeast(480))
            }
            MediaKind.VIDEO -> slot.mediaPath?.let { path ->
                val targetInTrim = when (slot.shortClipBehavior) {
                    ShortClipBehavior.LOOP -> trimStart + (localActiveMs % trimSpan)
                    ShortClipBehavior.FREEZE_LAST_FRAME -> (trimStart + localActiveMs).coerceAtMost(trimStart + trimSpan - 33L)
                }
                videoFrameOverride?.invoke(path, targetInTrim)
                    ?: frameSampler.getVideoFrameSync(
                        path = path,
                        sourceTimeMs = targetInTrim,
                        maxDim = max(rect.width(), rect.height()).toInt().coerceAtLeast(480),
                        exact = exactVideoSeek
                    )
            }
            MediaKind.NONE -> null
        }

        if (bmp != null) {
            drawBitmapInRect(
                canvas = canvas,
                bitmap = bmp,
                target = rect,
                fitMode = slot.fitMode,
                offsetX = slot.offsetX,
                offsetY = slot.offsetY,
                zoom = slot.zoom
            )
        } else {
            drawEmptySlotPlaceholder(canvas, rect, cornerRadius, emptyTitle, emptySubtitle, isSelected)
        }

        canvas.restoreToCount(saveCount)

        if (isSelected && bmp != null) {
            val selPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = max(4f, rect.width() / 110f)
                color = Color.parseColor("#22C55E")
            }
            canvas.drawRoundRect(rect, cornerRadius, cornerRadius, selPaint)
        }
    }

    private fun drawEmptySlotPlaceholder(
        canvas: Canvas,
        rect: RectF,
        cornerRadius: Float,
        title: String,
        subtitle: String,
        isSelected: Boolean
    ) {
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isSelected) Color.argb(215, 16, 48, 30) else Color.argb(195, 14, 20, 28)
        }
        canvas.drawRect(rect, bgPaint)

        val w = rect.width()
        val inset = max(6f, w * 0.03f)
        val dashRect = RectF(rect.left + inset, rect.top + inset, rect.right - inset, rect.bottom - inset)
        val dashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = max(2.5f, w / 120f)
            color = if (isSelected) Color.parseColor("#4ADE80") else Color.argb(160, 148, 163, 184)
            pathEffect = DashPathEffect(floatArrayOf(w * 0.04f, w * 0.03f), 0f)
        }
        canvas.drawRoundRect(dashRect, (cornerRadius - inset).coerceAtLeast(12f), (cornerRadius - inset).coerceAtLeast(12f), dashPaint)

        // Center upload circle + plus icon
        val circleR = min(rect.width(), rect.height()) * 0.10f
        val circlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(45, 34, 197, 94)
        }
        val cx = rect.centerX()
        val cy = rect.centerY() - circleR * 0.5f
        canvas.drawCircle(cx, cy, circleR, circlePaint)

        val plusPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#4ADE80")
            strokeWidth = max(3f, circleR * 0.18f)
            strokeCap = Paint.Cap.ROUND
        }
        val arm = circleR * 0.45f
        canvas.drawLine(cx - arm, cy, cx + arm, cy, plusPaint)
        canvas.drawLine(cx, cy - arm, cx, cy + arm, plusPaint)

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            typeface = getTypeface(AppFontChoice.PLUS_JAKARTA_SANS)
            textSize = min(rect.width() * 0.055f, 34f).coerceAtLeast(15f)
            isFakeBoldText = true
        }
        val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#94A3B8")
            textAlign = Paint.Align.CENTER
            typeface = getTypeface(AppFontChoice.PLUS_JAKARTA_SANS)
            textSize = min(rect.width() * 0.040f, 24f).coerceAtLeast(12f)
        }
        canvas.drawText(title, cx, cy + circleR * 1.9f, titlePaint)
        canvas.drawText(subtitle, cx, cy + circleR * 2.8f, subPaint)
    }

    private fun drawBitmapInRect(
        canvas: Canvas,
        bitmap: Bitmap,
        target: RectF,
        fitMode: FitMode,
        offsetX: Float,
        offsetY: Float,
        zoom: Float
    ) {
        val bw = bitmap.width.toFloat().coerceAtLeast(1f)
        val bh = bitmap.height.toFloat().coerceAtLeast(1f)
        val tw = target.width().coerceAtLeast(1f)
        val th = target.height().coerceAtLeast(1f)

        val matrix = Matrix()
        val (sx, sy) = when (fitMode) {
            FitMode.COVER -> {
                val s = max(tw / bw, th / bh) * zoom
                s to s
            }
            FitMode.CONTAIN -> {
                val s = min(tw / bw, th / bh) * zoom
                s to s
            }
            FitMode.STRETCH -> {
                (tw / bw) * zoom to (th / bh) * zoom
            }
        }
        val scaledW = bw * sx
        val scaledH = bh * sy
        val dx = target.left + (tw - scaledW) / 2f + offsetX * (tw * 0.4f)
        val dy = target.top + (th - scaledH) / 2f + offsetY * (th * 0.4f)

        matrix.postScale(sx, sy)
        matrix.postTranslate(dx, dy)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(bitmap, matrix, paint)
    }

    private fun drawOverlay(
        canvas: Canvas,
        w: Float,
        h: Float,
        item: OverlayItem,
        timeMs: Long,
        isSelected: Boolean
    ) {
        val elapsed = (timeMs - item.startMs).coerceAtLeast(0L)
        val x = w * item.xNormalized
        val y = h * item.yNormalized

        val saveCount = canvas.save()
        canvas.translate(x, y)
        canvas.rotate(item.rotationDeg)
        val pulseFactor = if (item.pulse) 1f + 0.08f * sin(elapsed / 160.0).toFloat() else 1f
        canvas.scale(item.scale * pulseFactor, item.scale * pulseFactor)

        when (item.type) {
            OverlayType.TEXT -> {
                drawAnimatedBannerText(
                    canvas = canvas,
                    w = w,
                    h = h,
                    text = item.text,
                    xNorm = 0f,
                    yNorm = 0f,
                    useAbsoluteZero = true,
                    fontChoice = item.fontChoice,
                    sizeSp = item.fontSizeSp,
                    colorInt = item.colorHex.toInt(),
                    strokeInt = item.strokeColorHex.toInt(),
                    strokeW = item.strokeWidth,
                    animation = item.animation,
                    elapsedMs = elapsed,
                    shadow = item.shadowEnabled
                )
            }
            OverlayType.EMOJI -> {
                val p = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    textSize = (item.fontSizeSp / 360f) * w * 1.3f
                    textAlign = Paint.Align.CENTER
                    if (item.shadowEnabled) {
                        setShadowLayer(w * 0.02f, 0f, w * 0.01f, Color.argb(150, 0, 0, 0))
                    }
                }
                canvas.drawText(item.text.ifBlank { "🔥" }, 0f, p.textSize * 0.35f, p)
            }
            OverlayType.ARROW -> {
                drawArrowShape(canvas, w * 0.14f)
            }
            OverlayType.IMAGE -> {
                val bmp = item.imagePath?.let { frameSampler.getImageBitmap(it, (w * 0.6f).toInt()) }
                if (bmp != null) {
                    val targetW = w * 0.28f
                    val targetH = targetW * (bmp.height.toFloat() / bmp.width.coerceAtLeast(1))
                    val rect = RectF(-targetW / 2f, -targetH / 2f, targetW / 2f, targetH / 2f)
                    drawBitmapInRect(canvas, bmp, rect, FitMode.CONTAIN, 0f, 0f, 1f)
                }
            }
        }

        if (isSelected) {
            val box = RectF(-w * 0.14f, -w * 0.08f, w * 0.14f, w * 0.08f)
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = max(2f, w / 220f)
                color = Color.parseColor("#FACC15")
                pathEffect = DashPathEffect(floatArrayOf(10f, 8f), 0f)
            }
            canvas.drawRoundRect(box, 12f, 12f, p)
        }

        canvas.restoreToCount(saveCount)
    }

    private fun drawAnimatedBannerText(
        canvas: Canvas,
        w: Float,
        h: Float,
        text: String,
        xNorm: Float,
        yNorm: Float,
        fontChoice: AppFontChoice,
        sizeSp: Float,
        colorInt: Int,
        strokeInt: Int,
        strokeW: Float,
        animation: TextAnimation,
        elapsedMs: Long,
        shadow: Boolean = true,
        useAbsoluteZero: Boolean = false
    ) {
        val progress = (elapsedMs / 280f).coerceIn(0f, 1f)
        val eased = 1f - (1f - progress) * (1f - progress)

        var alpha = 255
        var dy = 0f
        var scale = 1f

        when (animation) {
            TextAnimation.NONE -> {}
            TextAnimation.FADE -> alpha = (255 * eased).toInt()
            TextAnimation.SLIDE_UP -> {
                alpha = (255 * eased).toInt()
                dy = (1f - eased) * h * 0.04f
            }
            TextAnimation.POP -> {
                alpha = (255 * (progress * 1.4f).coerceAtMost(1f)).toInt()
                scale = if (progress < 0.7f) 0.7f + 0.42f * (progress / 0.7f)
                else 1.12f - 0.12f * ((progress - 0.7f) / 0.3f)
            }
        }

        val cx = if (useAbsoluteZero) 0f else w * xNorm
        val cy = (if (useAbsoluteZero) 0f else h * yNorm) + dy

        val save = canvas.save()
        canvas.translate(cx, cy)
        canvas.scale(scale, scale)

        val textSizePx = (sizeSp / 360f) * w
        val tf = getTypeface(fontChoice)
        val maxWidth = (w * 0.86f).toInt().coerceAtLeast(100)

        val strokePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = tf
            textSize = textSizePx
            isFakeBoldText = true
            style = Paint.Style.STROKE
            strokeWidth = (strokeW / 360f) * w
            strokeJoin = Paint.Join.ROUND
            color = Color.argb(alpha, Color.red(strokeInt), Color.green(strokeInt), Color.blue(strokeInt))
            if (shadow) {
                setShadowLayer(w * 0.02f, 0f, w * 0.008f, Color.argb((alpha * 0.7f).toInt(), 0, 0, 0))
            }
        }

        val fillPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = tf
            textSize = textSizePx
            isFakeBoldText = true
            style = Paint.Style.FILL
            color = Color.argb(alpha, Color.red(colorInt), Color.green(colorInt), Color.blue(colorInt))
        }

        val strokeLayout = StaticLayout.Builder.obtain(text, 0, text.length, strokePaint, maxWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .build()
        val fillLayout = StaticLayout.Builder.obtain(text, 0, text.length, fillPaint, maxWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .build()

        canvas.translate(-maxWidth / 2f, -fillLayout.height / 2f)
        strokeLayout.draw(canvas)
        fillLayout.draw(canvas)
        canvas.restoreToCount(save)
    }

    private fun drawPointingArrow(
        canvas: Canvas,
        w: Float,
        h: Float,
        xNorm: Float,
        yNorm: Float,
        scale: Float,
        rotationDeg: Float,
        pulse: Boolean,
        timeMs: Long
    ) {
        val pulseScale = if (pulse) 1f + 0.12f * sin(timeMs / 150.0).toFloat() else 1f
        val save = canvas.save()
        canvas.translate(w * xNorm, h * yNorm)
        canvas.rotate(rotationDeg)
        canvas.scale(scale * pulseScale, scale * pulseScale)
        drawArrowShape(canvas, w * 0.13f)
        canvas.restoreToCount(save)
    }

    private fun drawArrowShape(canvas: Canvas, size: Float) {
        val path = Path().apply {
            // Bold pointing arrow tip at (-size*0.5, 0) pointing left-ward so rotation aims cleanly
            moveTo(-size * 0.55f, 0f)
            lineTo(-size * 0.05f, -size * 0.42f)
            lineTo(-size * 0.05f, -size * 0.16f)
            lineTo(size * 0.55f, -size * 0.16f)
            lineTo(size * 0.55f, size * 0.16f)
            lineTo(-size * 0.05f, size * 0.16f)
            lineTo(-size * 0.05f, size * 0.42f)
            close()
        }
        val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = size * 0.13f
            strokeJoin = Paint.Join.ROUND
            color = Color.WHITE
            setShadowLayer(size * 0.22f, 0f, size * 0.08f, Color.argb(180, 0, 0, 0))
        }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.parseColor("#EF4444")
        }
        canvas.drawPath(path, outline)
        canvas.drawPath(path, fill)
    }

    private fun drawCaption(
        canvas: Canvas,
        w: Float,
        h: Float,
        cue: CaptionCue,
        style: CaptionStyle,
        timeMs: Long,
        isSelected: Boolean = false
    ) {
        val words = cue.text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return

        val progress = ((timeMs - cue.startMs).toFloat() / (cue.endMs - cue.startMs).coerceAtLeast(1L)).coerceIn(0f, 0.999f)
        val activeWordIdx = (progress * words.size).toInt().coerceIn(0, words.lastIndex)

        val tf = getTypeface(style.fontChoice)
        val textSizePx = (style.fontSizeSp / 360f) * w
        val maxLineW = w * 0.86f
        val spaceW = textSizePx * 0.28f

        val basePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = tf
            textSize = textSizePx
            isFakeBoldText = true
        }

        // Wrap words into centered lines
        val lines = mutableListOf<List<Pair<Int, String>>>()
        var currentLine = mutableListOf<Pair<Int, String>>()
        var currentW = 0f

        words.forEachIndexed { idx, word ->
            val wordW = basePaint.measureText(word)
            val addedW = if (currentLine.isEmpty()) wordW else wordW + spaceW
            if (currentW + addedW > maxLineW && currentLine.isNotEmpty()) {
                lines.add(currentLine)
                currentLine = mutableListOf(idx to word)
                currentW = wordW
            } else {
                currentLine.add(idx to word)
                currentW += addedW
            }
        }
        if (currentLine.isNotEmpty()) lines.add(currentLine)

        val lineHeight = textSizePx * 1.25f
        val totalH = lines.size * lineHeight
        val centerX = w * style.xNormalized
        var cursorY = h * style.yNormalized - totalH / 2f + textSizePx

        val strokePaint = TextPaint(basePaint).apply {
            this.style = Paint.Style.STROKE
            strokeWidth = max(4f, textSizePx * 0.16f)
            strokeJoin = Paint.Join.ROUND
            color = style.strokeColorHex.toInt()
            setShadowLayer(w * 0.018f, 0f, w * 0.008f, Color.argb(190, 0, 0, 0))
        }
        val normalFillPaint = TextPaint(basePaint).apply {
            this.style = Paint.Style.FILL
            color = style.textColorHex.toInt()
        }
        val highlightFillPaint = TextPaint(basePaint).apply {
            this.style = Paint.Style.FILL
            color = style.highlightColorHex.toInt()
        }

        for (line in lines) {
            val lineW = line.sumOf { basePaint.measureText(it.second).toDouble() }.toFloat() +
                spaceW * (line.size - 1).coerceAtLeast(0)
            var cursorX = centerX - lineW / 2f

            for ((wordIdx, word) in line) {
                val wordW = basePaint.measureText(word)
                val isHighlighted = wordIdx == activeWordIdx
                canvas.drawText(word, cursorX, cursorY, strokePaint)
                canvas.drawText(word, cursorX, cursorY, if (isHighlighted) highlightFillPaint else normalFillPaint)
                cursorX += wordW + spaceW
            }
            cursorY += lineHeight
        }

        if (isSelected) {
            val sel = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.style = Paint.Style.STROKE
                strokeWidth = max(2f, w / 220f)
                color = Color.parseColor("#00E5CC")
                pathEffect = DashPathEffect(floatArrayOf(10f, 8f), 0f)
            }
            val topY = h * style.yNormalized - totalH / 2f - 8f
            canvas.drawRoundRect(
                RectF(centerX - maxLineW * 0.45f, topY, centerX + maxLineW * 0.45f, topY + totalH + 16f),
                12f, 12f, sel
            )
        }
    }
}
