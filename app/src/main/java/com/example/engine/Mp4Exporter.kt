package com.example.engine

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.opengl.GLUtils
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.view.Surface
import com.example.media.SequentialVideoDecoder
import com.example.media.VideoFrameSampler
import com.example.model.ExportResolution
import com.example.model.MediaKind
import com.example.model.ShortClipBehavior
import com.example.model.VideoProject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.coroutines.coroutineContext
import kotlin.math.min

data class ExportProgress(
    val fraction: Float,
    val stage: String
)

class Mp4Exporter(
    private val context: Context,
    private val frameSampler: VideoFrameSampler
) {
    private val renderer = SceneCanvasRenderer(context, frameSampler)

    suspend fun exportProject(
        project: VideoProject,
        resolution: ExportResolution,
        outputFile: File,
        onProgress: (ExportProgress) -> Unit
    ): File = withContext(Dispatchers.Default) {
        val width = resolution.width
        val height = resolution.height
        val fps = project.fps.coerceIn(24, 60)
        val totalDurationMs = project.totalDurationMs.coerceAtLeast(1000L)
        val totalFrames = ((totalDurationMs * fps) / 1000L).toInt().coerceAtLeast(1)

        if (outputFile.exists()) outputFile.delete()
        outputFile.parentFile?.mkdirs()

        // Step 1: Mix all audio tracks into stereo 44.1kHz PCM Shorts if any audio source exists
        onProgress(ExportProgress(0.03f, "Mixing audio tracks..."))
        val sampleRate = 44100
        val channels = 2
        val mixedPcm = mixProjectAudio(project, totalDurationMs, sampleRate, channels)

        // Step 2: Configure MediaMuxer + Video Encoder + Audio Encoder
        val videoFormat = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, if (width >= 1080) 8_000_000 else 4_500_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }

        val videoEncoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        videoEncoder.configure(videoFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        val inputSurface = videoEncoder.createInputSurface()
        videoEncoder.start()

        val hasAudio = mixedPcm != null
        val audioEncoder = if (hasAudio) {
            val aFmt = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, channels).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, 128_000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
            }
            MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).apply {
                configure(aFmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                start()
            }
        } else null

        val muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var videoTrackIdx = -1
        var audioTrackIdx = -1
        var muxerStarted = false

        val eglHelper = EglBitmapSurface(inputSurface, width, height)
        val frameBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val frameCanvas = Canvas(frameBitmap)
        val sequentialDecoders = mutableMapOf<String, SequentialVideoDecoder>()
        val targetDecodeDim = maxOf(width, height)

        try {
            val vInfo = MediaCodec.BufferInfo()

            for (frameIdx in 0 until totalFrames) {
                coroutineContext.ensureActive()
                val timeMs = (frameIdx * 1000L) / fps
                val ptsNs = (frameIdx * 1_000_000_000L) / fps

                renderer.renderFrame(
                    canvas = frameCanvas,
                    width = width,
                    height = height,
                    project = project,
                    timeMs = timeMs,
                    exactVideoSeek = false,
                    videoFrameOverride = { path, sourceTimeMs ->
                        val dec = sequentialDecoders.getOrPut(path) {
                            SequentialVideoDecoder(path, targetDecodeDim)
                        }
                        dec.getFrameAtMs(sourceTimeMs)
                    }
                )

                eglHelper.drawBitmap(frameBitmap, ptsNs)

                val outState = drainEncoder(
                    codec = videoEncoder,
                    info = vInfo,
                    endOfStream = false,
                    onFormatChanged = { fmt ->
                        if (videoTrackIdx == -1) {
                            videoTrackIdx = muxer.addTrack(fmt)
                            if (!hasAudio || audioTrackIdx != -1) {
                                muxer.start()
                                muxerStarted = true
                            }
                        }
                    },
                    onBuffer = { buf, bi ->
                        if (muxerStarted && videoTrackIdx != -1) {
                            muxer.writeSampleData(videoTrackIdx, buf, bi)
                        }
                    }
                )
                if (outState < 0) break

                val videoFrac = 0.08f + 0.78f * ((frameIdx + 1).toFloat() / totalFrames)
                if (frameIdx % 5 == 0 || frameIdx == totalFrames - 1) {
                    onProgress(ExportProgress(videoFrac, "Rendering frame ${frameIdx + 1}/$totalFrames"))
                }
            }

            videoEncoder.signalEndOfInputStream()
            drainEncoder(
                codec = videoEncoder,
                info = vInfo,
                endOfStream = true,
                onFormatChanged = { fmt ->
                    if (videoTrackIdx == -1) {
                        videoTrackIdx = muxer.addTrack(fmt)
                        if (!hasAudio || audioTrackIdx != -1) {
                            muxer.start()
                            muxerStarted = true
                        }
                    }
                },
                onBuffer = { buf, bi ->
                    if (muxerStarted && videoTrackIdx != -1) {
                        muxer.writeSampleData(videoTrackIdx, buf, bi)
                    }
                }
            )

            // Step 3: Encode mixed PCM audio to AAC
            if (hasAudio && audioEncoder != null && mixedPcm != null) {
                onProgress(ExportProgress(0.90f, "Encoding AAC audio..."))
                encodePcmToMuxer(
                    pcm = mixedPcm,
                    sampleRate = sampleRate,
                    channels = channels,
                    audioEncoder = audioEncoder,
                    onFormatChanged = { fmt ->
                        if (audioTrackIdx == -1) {
                            audioTrackIdx = muxer.addTrack(fmt)
                            if (videoTrackIdx != -1 && !muxerStarted) {
                                muxer.start()
                                muxerStarted = true
                            }
                        }
                    },
                    onBuffer = { buf, bi ->
                        if (muxerStarted && audioTrackIdx != -1) {
                            muxer.writeSampleData(audioTrackIdx, buf, bi)
                        }
                    }
                )
            }

            onProgress(ExportProgress(1f, "MP4 export ready"))
        } finally {
            sequentialDecoders.values.forEach { runCatching { it.release() } }
            sequentialDecoders.clear()
            runCatching { frameBitmap.recycle() }
            runCatching { eglHelper.release() }
            runCatching { videoEncoder.stop(); videoEncoder.release() }
            runCatching { audioEncoder?.stop(); audioEncoder?.release() }
            if (muxerStarted) {
                runCatching { muxer.stop() }
            }
            runCatching { muxer.release() }
            runCatching { inputSurface.release() }
        }

        outputFile
    }

    fun saveToPublicGallery(mp4File: File): String? {
        if (!mp4File.exists()) return null
        return try {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, mp4File.name)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/ReelForge")
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return null
            resolver.openOutputStream(uri)?.use { out ->
                FileInputStream(mp4File).use { input -> input.copyTo(out) }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Video.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            uri.toString()
        } catch (_: Throwable) {
            null
        }
    }

    private fun drainEncoder(
        codec: MediaCodec,
        info: MediaCodec.BufferInfo,
        endOfStream: Boolean,
        onFormatChanged: (MediaFormat) -> Unit,
        onBuffer: (ByteBuffer, MediaCodec.BufferInfo) -> Unit
    ): Int {
        val timeoutUs = if (endOfStream) 3000L else 0L
        var loops = 0
        while (loops < 300) {
            loops++
            val outIndex = codec.dequeueOutputBuffer(info, timeoutUs)
            when {
                outIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    if (!endOfStream) return 0
                }
                outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    onFormatChanged(codec.outputFormat)
                }
                outIndex >= 0 -> {
                    val outBuf = codec.getOutputBuffer(outIndex)
                    if (outBuf != null && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && info.size > 0) {
                        outBuf.position(info.offset)
                        outBuf.limit(info.offset + info.size)
                        onBuffer(outBuf, info)
                    }
                    codec.releaseOutputBuffer(outIndex, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        return 1
                    }
                }
            }
        }
        return 0
    }

    private fun encodePcmToMuxer(
        pcm: ShortArray,
        sampleRate: Int,
        channels: Int,
        audioEncoder: MediaCodec,
        onFormatChanged: (MediaFormat) -> Unit,
        onBuffer: (ByteBuffer, MediaCodec.BufferInfo) -> Unit
    ) {
        val info = MediaCodec.BufferInfo()
        var sampleCursor = 0
        val totalSamples = pcm.size
        var eosSent = false

        while (true) {
            if (!eosSent) {
                val inIdx = audioEncoder.dequeueInputBuffer(10_000L)
                if (inIdx >= 0) {
                    val inBuf = audioEncoder.getInputBuffer(inIdx)!!
                    inBuf.clear()
                    val maxShorts = (inBuf.capacity() / 2).coerceAtMost(totalSamples - sampleCursor)
                    val ptsUs = ((sampleCursor / channels) * 1_000_000L) / sampleRate
                    if (maxShorts <= 0) {
                        audioEncoder.queueInputBuffer(inIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        eosSent = true
                    } else {
                        val byteBuf = ByteBuffer.allocate(maxShorts * 2).order(ByteOrder.LITTLE_ENDIAN)
                        for (i in 0 until maxShorts) {
                            byteBuf.putShort(pcm[sampleCursor + i])
                        }
                        inBuf.put(byteBuf.array())
                        audioEncoder.queueInputBuffer(inIdx, 0, maxShorts * 2, ptsUs, 0)
                        sampleCursor += maxShorts
                    }
                }
            }

            val outIdx = audioEncoder.dequeueOutputBuffer(info, 10_000L)
            when {
                outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> onFormatChanged(audioEncoder.outputFormat)
                outIdx >= 0 -> {
                    val outBuf = audioEncoder.getOutputBuffer(outIdx)
                    if (outBuf != null && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && info.size > 0) {
                        outBuf.position(info.offset)
                        outBuf.limit(info.offset + info.size)
                        onBuffer(outBuf, info)
                    }
                    audioEncoder.releaseOutputBuffer(outIdx, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                }
            }
        }
    }

    private fun mixProjectAudio(
        project: VideoProject,
        totalDurationMs: Long,
        targetSampleRate: Int,
        targetChannels: Int
    ): ShortArray? {
        val totalFrames = ((totalDurationMs * targetSampleRate) / 1000L).toInt().coerceAtLeast(1)
        val mixBuffer = FloatArray(totalFrames * targetChannels)
        var anyAudio = false

        fun mixSource(
            path: String?,
            volume: Float,
            isMuted: Boolean,
            trimStartMs: Long,
            trimEndMs: Long,
            timelineStartMs: Long,
            timelineEndMs: Long,
            loop: Boolean,
            speed: Float
        ) {
            if (path.isNullOrBlank() || isMuted || volume <= 0.01f || !File(path).exists()) return
            val decoded = decodeAudioToStereoPcm(path, targetSampleRate) ?: return
            if (decoded.isEmpty()) return
            anyAudio = true

            val srcFrames = decoded.size / 2
            val trimStartFrame = ((trimStartMs * targetSampleRate) / 1000L).toInt().coerceIn(0, srcFrames - 1)
            val trimEndFrame = if (trimEndMs > trimStartMs) {
                ((trimEndMs * targetSampleRate) / 1000L).toInt().coerceIn(trimStartFrame + 1, srcFrames)
            } else srcFrames
            val trimLen = (trimEndFrame - trimStartFrame).coerceAtLeast(1)

            val outStartFrame = ((timelineStartMs * targetSampleRate) / 1000L).toInt().coerceIn(0, totalFrames)
            val outEndFrame = ((timelineEndMs * targetSampleRate) / 1000L).toInt().coerceIn(outStartFrame, totalFrames)

            for (outF in outStartFrame until outEndFrame) {
                val relOut = ((outF - outStartFrame) * speed).toInt()
                val srcRel = if (loop) relOut % trimLen else relOut
                if (srcRel >= trimLen) break
                val srcF = trimStartFrame + srcRel
                val srcIdx = srcF * 2
                val dstIdx = outF * 2
                mixBuffer[dstIdx] += decoded[srcIdx] * volume
                mixBuffer[dstIdx + 1] += decoded[srcIdx + 1] * volume
            }
        }

        // 1. Voiceover continuous track
        val vo = project.voiceoverTrack
        mixSource(
            path = vo.mediaPath,
            volume = vo.volume,
            isMuted = vo.isMuted,
            trimStartMs = vo.trimStartMs,
            trimEndMs = vo.trimEndMs,
            timelineStartMs = vo.startAtMs,
            timelineEndMs = totalDurationMs,
            loop = vo.loop,
            speed = vo.playbackSpeed
        )

        // 2. Background music continuous track
        val bgm = project.musicTrack
        mixSource(
            path = bgm.mediaPath,
            volume = bgm.volume,
            isMuted = bgm.isMuted,
            trimStartMs = bgm.trimStartMs,
            trimEndMs = bgm.trimEndMs,
            timelineStartMs = bgm.startAtMs,
            timelineEndMs = totalDurationMs,
            loop = bgm.loop,
            speed = bgm.playbackSpeed
        )

        // 3. Scene video slots audio
        var sceneStart = 0L
        for (scene in project.scenes) {
            val sceneEnd = sceneStart + scene.durationMs
            for (slot in scene.slots) {
                if (slot.hasMedia && slot.mediaType == MediaKind.VIDEO && !slot.isMuted && slot.volume > 0.01f) {
                    val slotStart = sceneStart + slot.slotStartOffsetMs
                    val slotEnd = min(sceneEnd, sceneStart + (slot.slotEndOffsetMs ?: scene.durationMs))
                    mixSource(
                        path = slot.mediaPath,
                        volume = slot.volume,
                        isMuted = slot.isMuted,
                        trimStartMs = slot.trimStartMs,
                        trimEndMs = slot.trimEndMs,
                        timelineStartMs = slotStart,
                        timelineEndMs = slotEnd,
                        loop = slot.shortClipBehavior == ShortClipBehavior.LOOP,
                        speed = slot.playbackSpeed
                    )
                }
            }
            sceneStart = sceneEnd
        }

        if (!anyAudio) return null

        val out = ShortArray(mixBuffer.size)
        for (i in mixBuffer.indices) {
            val clamped = mixBuffer[i].coerceIn(-32767f, 32767f)
            out[i] = clamped.toInt().toShort()
        }
        return out
    }

    private fun decodeAudioToStereoPcm(path: String, targetSampleRate: Int): ShortArray? {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        return try {
            extractor.setDataSource(path)
            var audioTrackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    format = f
                    break
                }
            }
            if (audioTrackIndex < 0 || format == null) return null
            extractor.selectTrack(audioTrackIndex)

            val mime = format.getString(MediaFormat.KEY_MIME)!!
            val srcRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            val srcChannels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)

            codec = MediaCodec.createDecoderByType(mime).apply {
                configure(format, null, null, 0)
                start()
            }

            var rawSamples = ShortArray(srcRate * srcChannels * 8)
            var sampleCount = 0
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var currentRate = srcRate
            var currentCh = srcChannels

            while (!outputDone) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(2000L)
                    if (inIdx >= 0) {
                        val buf = codec.getInputBuffer(inIdx)!!
                        val sampleSize = extractor.readSampleData(buf, 0)
                        if (sampleSize < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(info, 2000L)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFmt = codec.outputFormat
                        if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            currentRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        }
                        if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            currentCh = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        }
                    }
                    outIdx >= 0 -> {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && info.size > 0) {
                            outBuf.position(info.offset)
                            outBuf.limit(info.offset + info.size)
                            val shortBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                            val needed = shortBuf.remaining()
                            if (sampleCount + needed > rawSamples.size) {
                                rawSamples = rawSamples.copyOf(maxOf(rawSamples.size * 2, sampleCount + needed))
                            }
                            shortBuf.get(rawSamples, sampleCount, needed)
                            sampleCount += needed
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
            }

            // Resample & convert to stereo targetSampleRate
            val srcFrames = sampleCount / currentCh.coerceAtLeast(1)
            if (srcFrames <= 0) return null
            val ratio = currentRate.toDouble() / targetSampleRate.toDouble()
            val outFrames = (srcFrames / ratio).toInt().coerceAtLeast(1)
            val result = ShortArray(outFrames * 2)

            for (f in 0 until outFrames) {
                val srcF = (f * ratio).toInt().coerceIn(0, srcFrames - 1)
                val base = srcF * currentCh
                val left = rawSamples[base]
                val right = if (currentCh >= 2) rawSamples[base + 1] else left
                result[f * 2] = left
                result[f * 2 + 1] = right
            }
            result
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { codec?.stop(); codec?.release() }
            runCatching { extractor.release() }
        }
    }

    /**
     * Minimal EGL14 + GLES2 quad renderer to push Bitmaps to MediaCodec Surface with exact timestamps.
     */
    private class EglBitmapSurface(
        surface: Surface,
        private val width: Int,
        private val height: Int
    ) {
        private var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
        private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
        private var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE
        private var programId = 0
        private var textureId = 0
        private var posHandle = 0
        private var texHandle = 0
        private var samplerHandle = 0

        private val vertexBuffer: FloatBuffer = ByteBuffer.allocateDirect(16 * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
                put(
                    floatArrayOf(
                        -1f, -1f, 0f, 1f,
                        1f, -1f, 1f, 1f,
                        -1f, 1f, 0f, 0f,
                        1f, 1f, 1f, 0f
                    )
                )
                position(0)
            }

        init {
            eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            val version = IntArray(2)
            EGL14.eglInitialize(eglDisplay, version, 0, version, 1)

            val attribList = intArrayOf(
                EGL14.EGL_RED_SIZE, 8,
                EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                0x3142, 1, // EGL_RECORDABLE_ANDROID
                EGL14.EGL_NONE
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val numConfigs = IntArray(1)
            EGL14.eglChooseConfig(eglDisplay, attribList, 0, configs, 0, 1, numConfigs, 0)

            val ctxAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
            eglContext = EGL14.eglCreateContext(eglDisplay, configs[0], EGL14.EGL_NO_CONTEXT, ctxAttribs, 0)
            val surfAttribs = intArrayOf(EGL14.EGL_NONE)
            eglSurface = EGL14.eglCreateWindowSurface(eglDisplay, configs[0], surface, surfAttribs, 0)
            EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)

            val vs = compileShader(
                GLES20.GL_VERTEX_SHADER,
                """
                attribute vec4 aPos;
                attribute vec2 aTex;
                varying vec2 vTex;
                void main() {
                    gl_Position = aPos;
                    vTex = aTex;
                }
                """.trimIndent()
            )
            val fs = compileShader(
                GLES20.GL_FRAGMENT_SHADER,
                """
                precision mediump float;
                varying vec2 vTex;
                uniform sampler2D uTex;
                void main() {
                    gl_FragColor = texture2D(uTex, vTex);
                }
                """.trimIndent()
            )
            programId = GLES20.glCreateProgram().also {
                GLES20.glAttachShader(it, vs)
                GLES20.glAttachShader(it, fs)
                GLES20.glLinkProgram(it)
            }
            posHandle = GLES20.glGetAttribLocation(programId, "aPos")
            texHandle = GLES20.glGetAttribLocation(programId, "aTex")
            samplerHandle = GLES20.glGetUniformLocation(programId, "uTex")

            val textures = IntArray(1)
            GLES20.glGenTextures(1, textures, 0)
            textureId = textures[0]
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        }

        fun drawBitmap(bitmap: Bitmap, ptsNs: Long) {
            GLES20.glViewport(0, 0, width, height)
            GLES20.glClearColor(0f, 0f, 0f, 1f)
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)

            GLES20.glUseProgram(programId)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId)
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
            GLES20.glUniform1i(samplerHandle, 0)

            vertexBuffer.position(0)
            GLES20.glEnableVertexAttribArray(posHandle)
            GLES20.glVertexAttribPointer(posHandle, 2, GLES20.GL_FLOAT, false, 16, vertexBuffer)

            vertexBuffer.position(2)
            GLES20.glEnableVertexAttribArray(texHandle)
            GLES20.glVertexAttribPointer(texHandle, 2, GLES20.GL_FLOAT, false, 16, vertexBuffer)

            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)

            EGLExt.eglPresentationTimeANDROID(eglDisplay, eglSurface, ptsNs)
            EGL14.eglSwapBuffers(eglDisplay, eglSurface)
        }

        fun release() {
            if (eglDisplay !== EGL14.EGL_NO_DISPLAY) {
                EGL14.eglMakeCurrent(eglDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                EGL14.eglDestroySurface(eglDisplay, eglSurface)
                EGL14.eglDestroyContext(eglDisplay, eglContext)
                EGL14.eglReleaseThread()
                EGL14.eglTerminate(eglDisplay)
            }
            eglDisplay = EGL14.EGL_NO_DISPLAY
            eglContext = EGL14.EGL_NO_CONTEXT
            eglSurface = EGL14.EGL_NO_SURFACE
        }

        private fun compileShader(type: Int, code: String): Int {
            return GLES20.glCreateShader(type).also { shader ->
                GLES20.glShaderSource(shader, code)
                GLES20.glCompileShader(shader)
            }
        }
    }
}
