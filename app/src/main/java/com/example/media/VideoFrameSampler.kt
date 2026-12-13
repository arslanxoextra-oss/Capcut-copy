package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.os.Build
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class VideoFrameSampler(private val context: Context) {

    // Cache scaled preview bitmaps (~48MB cap) for smooth scrubbing & zero-flicker scene switches
    private val previewCache = object : LruCache<String, Bitmap>(48 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    private val imageCache = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    private val retrieverLock = Any()
    private val retrievers = LinkedHashMap<String, MediaMetadataRetriever>(4, 0.75f, true)

    fun getImageBitmap(path: String, maxDim: Int = 1280): Bitmap? {
        val key = "$path#$maxDim"
        imageCache.get(key)?.let { if (!it.isRecycled) return it }
        if (!File(path).exists()) return null

        val bmp = try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            var sample = 1
            while (bounds.outWidth / sample > maxDim * 2 || bounds.outHeight / sample > maxDim * 2) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeFile(path, opts)
        } catch (_: Throwable) {
            null
        }
        if (bmp != null) {
            imageCache.put(key, bmp)
        }
        return bmp
    }

    fun getVideoFrameSync(
        path: String,
        sourceTimeMs: Long,
        quantizeMs: Long = 33L,
        maxDim: Int = 720,
        exact: Boolean = false
    ): Bitmap? {
        if (!File(path).exists()) return null
        val quantized = if (exact) sourceTimeMs else (sourceTimeMs / quantizeMs) * quantizeMs
        val key = "$path#$quantized#$maxDim"
        previewCache.get(key)?.let { if (!it.isRecycled) return it }

        val frame = extractFrameInternal(path, quantized, maxDim, exact)
        if (frame != null) {
            previewCache.put(key, frame)
        }
        return frame
    }

    suspend fun preloadFrames(pathsAndTimes: List<Pair<String, Long>>) = withContext(Dispatchers.IO) {
        for ((path, timeMs) in pathsAndTimes) {
            if (File(path).exists()) {
                getVideoFrameSync(path, timeMs, quantizeMs = 66L, maxDim = 540, exact = false)
            }
        }
    }

    private fun extractFrameInternal(
        path: String,
        timeMs: Long,
        maxDim: Int,
        exact: Boolean
    ): Bitmap? {
        return synchronized(retrieverLock) {
            try {
                val retriever = getOrCreateRetriever(path) ?: return@synchronized null
                val timeUs = timeMs.coerceAtLeast(0L) * 1000L
                val option = if (exact) {
                    MediaMetadataRetriever.OPTION_CLOSEST
                } else {
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    retriever.getScaledFrameAtTime(timeUs, option, maxDim, maxDim)
                        ?: retriever.getFrameAtTime(timeUs, option)
                } else {
                    retriever.getFrameAtTime(timeUs, option)
                }
            } catch (_: Throwable) {
                retrievers.remove(path)?.let {
                    runCatching { it.release() }
                }
                null
            }
        }
    }

    private fun getOrCreateRetriever(path: String): MediaMetadataRetriever? {
        retrievers[path]?.let { return it }
        return try {
            val r = MediaMetadataRetriever()
            r.setDataSource(path)
            if (retrievers.size >= 5) {
                val oldestKey = retrievers.keys.firstOrNull()
                if (oldestKey != null) {
                    retrievers.remove(oldestKey)?.let { runCatching { it.release() } }
                }
            }
            retrievers[path] = r
            r
        } catch (_: Throwable) {
            null
        }
    }

    fun release() {
        synchronized(retrieverLock) {
            retrievers.values.forEach { runCatching { it.release() } }
            retrievers.clear()
        }
        previewCache.evictAll()
        imageCache.evictAll()
    }
}
