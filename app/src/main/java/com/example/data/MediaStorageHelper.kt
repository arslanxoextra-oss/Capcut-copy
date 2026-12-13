package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.example.model.MediaKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

data class ImportedMediaInfo(
    val localPath: String,
    val mediaKind: MediaKind,
    val durationMs: Long,
    val displayName: String
)

class MediaStorageHelper(private val context: Context) {

    private val mediaDir: File
        get() = File(context.filesDir, "media").apply { if (!exists()) mkdirs() }

    val exportsDir: File
        get() = File(context.filesDir, "exports").apply { if (!exists()) mkdirs() }

    val thumbsDir: File
        get() = File(context.filesDir, "thumbs").apply { if (!exists()) mkdirs() }

    suspend fun importUri(uri: Uri, expectedAudioOnly: Boolean = false): ImportedMediaInfo =
        withContext(Dispatchers.IO) {
            val resolver = context.contentResolver
            val mimeType = resolver.getType(uri).orEmpty()
            val originalName = queryDisplayName(uri) ?: "clip_${System.currentTimeMillis()}"
            val ext = guessExtension(originalName, mimeType, expectedAudioOnly)
            val targetFile = File(mediaDir, "${UUID.randomUUID()}.$ext")

            resolver.openInputStream(uri)?.use { input ->
                FileOutputStream(targetFile).use { output ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                }
            } ?: error("Unable to open selected file")

            val kind = when {
                expectedAudioOnly -> MediaKind.NONE
                mimeType.startsWith("image/") || ext in listOf("png", "jpg", "jpeg", "webp") -> MediaKind.IMAGE
                else -> MediaKind.VIDEO
            }

            val durationMs = if (kind == MediaKind.IMAGE) {
                0L
            } else {
                probeDurationMs(targetFile.absolutePath)
            }

            ImportedMediaInfo(
                localPath = targetFile.absolutePath,
                mediaKind = kind,
                durationMs = durationMs,
                displayName = originalName
            )
        }

    fun probeDurationMs(path: String): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(path)
            val raw = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            raw?.toLongOrNull()?.coerceAtLeast(500L) ?: 4000L
        } catch (_: Throwable) {
            4000L
        } finally {
            try {
                retriever.release()
            } catch (_: Throwable) {
            }
        }
    }

    fun decodeImageBitmap(path: String, maxDim: Int = 1280): Bitmap? {
        return try {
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
    }

    private fun queryDisplayName(uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        } catch (_: Throwable) {
            null
        }
    }

    private fun guessExtension(name: String, mime: String, expectedAudio: Boolean): String {
        val dotExt = name.substringAfterLast('.', "").lowercase()
        if (dotExt.length in 2..5 && dotExt.all { it.isLetterOrDigit() }) return dotExt
        return when {
            expectedAudio || mime.startsWith("audio/") -> "m4a"
            mime.contains("png") -> "png"
            mime.contains("webp") -> "webp"
            mime.startsWith("image/") -> "jpg"
            else -> "mp4"
        }
    }
}
