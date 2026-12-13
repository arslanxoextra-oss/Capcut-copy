package com.example.data

import android.content.Context
import android.net.Uri
import com.example.model.VideoProject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class TemplateBundleManager(
    private val context: Context,
    private val mediaStorage: MediaStorageHelper
) {
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    suspend fun exportJson(project: VideoProject, targetUri: Uri) = withContext(Dispatchers.IO) {
        val text = json.encodeToString(project)
        context.contentResolver.openOutputStream(targetUri)?.use { out ->
            out.write(text.toByteArray(Charsets.UTF_8))
        } ?: error("Cannot write JSON to selected destination")
    }

    suspend fun exportZip(project: VideoProject, targetUri: Uri) = withContext(Dispatchers.IO) {
        val mediaMapping = mutableMapOf<String, String>() // localPath -> zipEntryName
        var idx = 0
        fun registerFile(path: String?): String? {
            if (path.isNullOrBlank()) return null
            val f = File(path)
            if (!f.exists()) return null
            return mediaMapping.getOrPut(path) {
                idx++
                "media/${idx}_${f.name}"
            }
        }

        val portable = project.copy(
            scenes = project.scenes.map { scene ->
                scene.copy(
                    background = scene.background.copy(mediaPath = registerFile(scene.background.mediaPath)),
                    phoneMockupConfig = scene.phoneMockupConfig.copy(
                        customFrameImagePath = registerFile(scene.phoneMockupConfig.customFrameImagePath)
                    ),
                    slots = scene.slots.map { slot ->
                        slot.copy(mediaPath = registerFile(slot.mediaPath))
                    }
                )
            },
            overlays = project.overlays.map { ov ->
                ov.copy(imagePath = registerFile(ov.imagePath))
            },
            voiceoverTrack = project.voiceoverTrack.copy(mediaPath = registerFile(project.voiceoverTrack.mediaPath)),
            musicTrack = project.musicTrack.copy(mediaPath = registerFile(project.musicTrack.mediaPath))
        )

        context.contentResolver.openOutputStream(targetUri)?.use { rawOut ->
            ZipOutputStream(BufferedOutputStream(rawOut)).use { zos ->
                zos.putNextEntry(ZipEntry("template.json"))
                zos.write(json.encodeToString(portable).toByteArray(Charsets.UTF_8))
                zos.closeEntry()

                for ((localPath, zipEntryPath) in mediaMapping) {
                    val file = File(localPath)
                    if (file.exists()) {
                        zos.putNextEntry(ZipEntry(zipEntryPath))
                        FileInputStream(file).use { fis -> fis.copyTo(zos) }
                        zos.closeEntry()
                    }
                }
            }
        } ?: error("Cannot write ZIP bundle to selected destination")
    }

    suspend fun importBundle(uri: Uri): VideoProject = withContext(Dispatchers.IO) {
        val tempBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: error("Unable to read selected template file")

        val isZip = tempBytes.size >= 4 &&
            tempBytes[0] == 0x50.toByte() &&
            tempBytes[1] == 0x4B.toByte()

        if (!isZip) {
            val parsed = json.decodeFromString<VideoProject>(tempBytes.toString(Charsets.UTF_8))
            return@withContext parsed.copy(
                id = UUID.randomUUID().toString(),
                updatedAtMs = System.currentTimeMillis()
            )
        }

        val mediaDir = File(context.filesDir, "media").apply { if (!exists()) mkdirs() }
        val extractedMap = mutableMapOf<String, String>()
        var templateJsonText: String? = null

        ZipInputStream(BufferedInputStream(tempBytes.inputStream())).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    if (entry.name == "template.json" || entry.name.endsWith(".json")) {
                        templateJsonText = zis.readBytes().toString(Charsets.UTF_8)
                    } else if (entry.name.startsWith("media/")) {
                        val safeName = entry.name.substringAfterLast('/').ifBlank { "asset.bin" }
                        val outFile = File(mediaDir, "${UUID.randomUUID()}_$safeName")
                        FileOutputStream(outFile).use { fos -> zis.copyTo(fos) }
                        extractedMap[entry.name] = outFile.absolutePath
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        val parsed = json.decodeFromString<VideoProject>(
            templateJsonText ?: error("ZIP bundle does not contain template.json")
        )

        fun remap(zipPath: String?): String? = zipPath?.let { extractedMap[it] ?: it.takeIf { File(it).exists() } }

        parsed.copy(
            id = UUID.randomUUID().toString(),
            updatedAtMs = System.currentTimeMillis(),
            scenes = parsed.scenes.map { scene ->
                scene.copy(
                    background = scene.background.copy(mediaPath = remap(scene.background.mediaPath)),
                    phoneMockupConfig = scene.phoneMockupConfig.copy(
                        customFrameImagePath = remap(scene.phoneMockupConfig.customFrameImagePath)
                    ),
                    slots = scene.slots.map { slot ->
                        slot.copy(mediaPath = remap(slot.mediaPath))
                    }
                )
            },
            overlays = parsed.overlays.map { it.copy(imagePath = remap(it.imagePath)) },
            voiceoverTrack = parsed.voiceoverTrack.copy(mediaPath = remap(parsed.voiceoverTrack.mediaPath)),
            musicTrack = parsed.musicTrack.copy(mediaPath = remap(parsed.musicTrack.mediaPath))
        )
    }
}
