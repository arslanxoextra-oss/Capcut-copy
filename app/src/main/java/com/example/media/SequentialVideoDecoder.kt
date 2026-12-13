package com.example.media

import android.graphics.Bitmap
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import java.io.File

/**
 * Fast sequential video frame decoder for MP4 export.
 * Avoids MediaMetadataRetriever.OPTION_CLOSEST keyframe re-decoding on every frame,
 * yielding 20x-40x faster sequential frame extraction.
 */
class SequentialVideoDecoder(
    private val path: String,
    private val targetMaxDim: Int = 960
) {
    private var extractor: MediaExtractor? = null
    private var codec: MediaCodec? = null
    private var rotationDegrees: Int = 0
    private var inputDone = false
    private var outputDone = false

    private var currentBitmap: Bitmap? = null
    private var currentPtsUs: Long = Long.MIN_VALUE
    private var nextBitmap: Bitmap? = null
    private var nextPtsUs: Long = Long.MIN_VALUE

    private var initialized = false
    private var failed = false

    private fun ensureInitialized(): Boolean {
        if (initialized) return !failed
        initialized = true
        if (!File(path).exists()) {
            failed = true
            return false
        }
        return try {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(path)
                rotationDegrees = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                    ?.toIntOrNull() ?: 0
            } finally {
                runCatching { retriever.release() }
            }

            val ext = MediaExtractor()
            ext.setDataSource(path)
            var trackIdx = -1
            var format: MediaFormat? = null
            for (i in 0 until ext.trackCount) {
                val f = ext.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("video/")) {
                    trackIdx = i
                    format = f
                    break
                }
            }
            if (trackIdx < 0 || format == null) {
                ext.release()
                failed = true
                return false
            }
            ext.selectTrack(trackIdx)
            format.setInteger(
                MediaFormat.KEY_COLOR_FORMAT,
                MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible
            )
            val mime = format.getString(MediaFormat.KEY_MIME)!!
            val dec = MediaCodec.createDecoderByType(mime).apply {
                configure(format, null, null, 0)
                start()
            }
            extractor = ext
            codec = dec
            true
        } catch (_: Throwable) {
            failed = true
            false
        }
    }

    fun getFrameAtMs(targetMs: Long): Bitmap? {
        if (!ensureInitialized()) return null
        val targetUs = targetMs.coerceAtLeast(0L) * 1000L

        // If target jumped backwards (e.g., clip looped), seek back once
        if (currentPtsUs != Long.MIN_VALUE && targetUs < currentPtsUs - 80_000L) {
            seekTo(targetUs)
        }

        // Fast return if target falls within currently held frame
        if (currentBitmap != null && nextBitmap != null && targetUs in currentPtsUs until nextPtsUs) {
            return currentBitmap
        }
        if (nextBitmap != null && targetUs >= nextPtsUs) {
            promoteNext()
        }

        // Advance decoder forward until nextPtsUs > targetUs
        var safety = 0
        while ((currentBitmap == null || (nextPtsUs <= targetUs && !outputDone)) && safety < 240) {
            safety++
            if (!decodeNextFrame()) break
            if (nextPtsUs > targetUs && currentBitmap != null) {
                break
            }
            if (nextPtsUs <= targetUs && nextBitmap != null) {
                promoteNext()
            }
        }
        return currentBitmap ?: nextBitmap
    }

    private fun seekTo(targetUs: Long) {
        val ext = extractor ?: return
        val dec = codec ?: return
        runCatching {
            ext.seekTo(targetUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            dec.flush()
        }
        inputDone = false
        outputDone = false
        currentPtsUs = Long.MIN_VALUE
        nextPtsUs = Long.MIN_VALUE
        currentBitmap?.recycle()
        currentBitmap = null
        nextBitmap?.recycle()
        nextBitmap = null
    }

    private fun promoteNext() {
        val prev = currentBitmap
        currentBitmap = nextBitmap
        currentPtsUs = nextPtsUs
        nextBitmap = null
        nextPtsUs = Long.MIN_VALUE
        if (prev != null && prev !== currentBitmap) {
            prev.recycle()
        }
    }

    private fun decodeNextFrame(): Boolean {
        val ext = extractor ?: return false
        val dec = codec ?: return false
        val info = MediaCodec.BufferInfo()
        var iterations = 0

        while (!outputDone && iterations < 120) {
            iterations++
            if (!inputDone) {
                val inIdx = dec.dequeueInputBuffer(2000L)
                if (inIdx >= 0) {
                    val buf = dec.getInputBuffer(inIdx)!!
                    val size = ext.readSampleData(buf, 0)
                    if (size < 0) {
                        dec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    } else {
                        dec.queueInputBuffer(inIdx, 0, size, ext.sampleTime, 0)
                        ext.advance()
                    }
                }
            }

            val outIdx = dec.dequeueOutputBuffer(info, 2000L)
            if (outIdx >= 0) {
                val ptsUs = info.presentationTimeUs
                val isEos = (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                var decodedBmp: Bitmap? = null
                if (info.size > 0) {
                    val img = runCatching { dec.getOutputImage(outIdx) }.getOrNull()
                    if (img != null) {
                        decodedBmp = yuv420ImageToScaledBitmap(img, targetMaxDim, rotationDegrees)
                        img.close()
                    }
                }
                dec.releaseOutputBuffer(outIdx, false)
                if (isEos) outputDone = true

                if (decodedBmp != null) {
                    if (currentBitmap == null) {
                        currentBitmap = decodedBmp
                        currentPtsUs = ptsUs
                    } else {
                        nextBitmap?.recycle()
                        nextBitmap = decodedBmp
                        nextPtsUs = ptsUs
                    }
                    return true
                }
                if (isEos) return false
            } else if (outIdx == MediaCodec.INFO_TRY_AGAIN_LATER && inputDone) {
                // Keep looping briefly until EOS drains
            }
        }
        return false
    }

    private fun yuv420ImageToScaledBitmap(image: Image, maxDim: Int, rotationDeg: Int): Bitmap? {
        if (image.format != ImageFormat.YUV_420_888 || image.planes.size < 3) return null
        val srcW = image.width
        val srcH = image.height
        if (srcW <= 0 || srcH <= 0) return null

        val maxSrc = maxOf(srcW, srcH)
        val step = (maxSrc / maxDim).coerceAtLeast(1)
        val outW = (srcW / step).coerceAtLeast(1)
        val outH = (srcH / step).coerceAtLeast(1)

        val yPlane = image.planes[0]
        val uPlane = image.planes[1]
        val vPlane = image.planes[2]

        val yBuf = yPlane.buffer
        val uBuf = uPlane.buffer
        val vBuf = vPlane.buffer

        val yRowStride = yPlane.rowStride
        val yPixStride = yPlane.pixelStride
        val uvRowStride = uPlane.rowStride
        val uvPixStride = uPlane.pixelStride

        val pixels = IntArray(outW * outH)
        var dstIdx = 0

        for (oy in 0 until outH) {
            val sy = oy * step
            val yRowOffset = sy * yRowStride
            val uvRowOffset = (sy shr 1) * uvRowStride
            for (ox in 0 until outW) {
                val sx = ox * step
                val y = (yBuf.get(yRowOffset + sx * yPixStride).toInt() and 0xFF) - 16
                val uvIdx = uvRowOffset + (sx shr 1) * uvPixStride
                val u = (uBuf.get(uvIdx).toInt() and 0xFF) - 128
                val v = (vBuf.get(uvIdx).toInt() and 0xFF) - 128

                val y1192 = if (y < 0) 0 else 1192 * y
                var r = (y1192 + 1634 * v) shr 10
                var g = (y1192 - 833 * v - 400 * u) shr 10
                var b = (y1192 + 2066 * u) shr 10

                if (r < 0) r = 0 else if (r > 255) r = 255
                if (g < 0) g = 0 else if (g > 255) g = 255
                if (b < 0) b = 0 else if (b > 255) b = 255

                pixels[dstIdx++] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        }

        val rawBmp = Bitmap.createBitmap(pixels, outW, outH, Bitmap.Config.ARGB_8888)
        if (rotationDeg == 0) return rawBmp

        val m = Matrix().apply { postRotate(rotationDeg.toFloat()) }
        val rotated = Bitmap.createBitmap(rawBmp, 0, 0, rawBmp.width, rawBmp.height, m, true)
        if (rotated !== rawBmp) rawBmp.recycle()
        return rotated
    }

    fun release() {
        currentBitmap?.recycle()
        currentBitmap = null
        nextBitmap?.recycle()
        nextBitmap = null
        runCatching { codec?.stop(); codec?.release() }
        runCatching { extractor?.release() }
        codec = null
        extractor = null
    }
}
