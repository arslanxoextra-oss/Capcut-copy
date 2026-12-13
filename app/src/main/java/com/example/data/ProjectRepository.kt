package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import com.example.model.DefaultTemplateFactory
import com.example.model.VideoProject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream

data class SavedProjectSummary(
    val id: String,
    val name: String,
    val isTemplate: Boolean,
    val totalDurationMs: Long,
    val sceneCount: Int,
    val thumbnailPath: String?,
    val updatedAtMs: Long
)

class ProjectRepository(
    private val context: Context,
    private val projectDao: ProjectDao,
    private val mediaStorage: MediaStorageHelper
) {
    val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    val savedItems: Flow<List<SavedProjectSummary>> = projectDao.observeAll().map { entities ->
        entities.map { entity ->
            SavedProjectSummary(
                id = entity.id,
                name = entity.name,
                isTemplate = entity.isTemplate,
                totalDurationMs = entity.totalDurationMs,
                sceneCount = entity.sceneCount,
                thumbnailPath = entity.thumbnailPath,
                updatedAtMs = entity.updatedAtMs
            )
        }
    }

    suspend fun ensureSeededAndLoadInitial(): VideoProject = withContext(Dispatchers.IO) {
        if (projectDao.count() == 0) {
            val defaultTemplate = DefaultTemplateFactory.createDefaultTemplate(asTemplate = true)
            saveProject(defaultTemplate, thumbnailBitmap = null)
            val initialProject = DefaultTemplateFactory.cloneWithEmptySlots(
                source = defaultTemplate,
                newName = "AI Reel #1 (Ready)",
                asTemplate = false
            )
            saveProject(initialProject, thumbnailBitmap = null)
            return@withContext initialProject
        }

        // Load most recently updated non-template project, or fall back to first item
        var latest: VideoProject? = null
        // Direct lookup via count/flow isn't needed if we query via helper or create default
        val firstId = projectDao.getLatestProjectId()
        if (firstId != null) {
            latest = loadProject(firstId)
        }
        latest ?: DefaultTemplateFactory.createDefaultTemplate(asTemplate = false).also {
            saveProject(it, null)
        }
    }

    suspend fun loadProject(id: String): VideoProject? = withContext(Dispatchers.IO) {
        val entity = projectDao.getById(id) ?: return@withContext null
        runCatching { json.decodeFromString<VideoProject>(entity.projectJson) }.getOrNull()
    }

    suspend fun saveProject(project: VideoProject, thumbnailBitmap: Bitmap? = null) =
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val updated = project.copy(updatedAtMs = now)
            val thumbFile = File(mediaStorage.thumbsDir, "${updated.id}.jpg")
            if (thumbnailBitmap != null) {
                runCatching {
                    FileOutputStream(thumbFile).use { out ->
                        thumbnailBitmap.compress(Bitmap.CompressFormat.JPEG, 82, out)
                    }
                }
            }
            val thumbPath = if (thumbFile.exists()) thumbFile.absolutePath else null
            val entity = ProjectEntity(
                id = updated.id,
                name = updated.name,
                isTemplate = updated.isTemplate,
                totalDurationMs = updated.totalDurationMs,
                sceneCount = updated.scenes.size,
                thumbnailPath = thumbPath,
                projectJson = json.encodeToString(updated),
                createdAtMs = updated.createdAtMs,
                updatedAtMs = now
            )
            projectDao.upsert(entity)
        }

    suspend fun duplicateItem(id: String): VideoProject? = withContext(Dispatchers.IO) {
        val source = loadProject(id) ?: return@withContext null
        val now = System.currentTimeMillis()
        val copy = source.copy(
            id = java.util.UUID.randomUUID().toString(),
            name = "${source.name} Copy",
            createdAtMs = now,
            updatedAtMs = now
        )
        saveProject(copy, null)
        copy
    }

    suspend fun createNewVideoFromTemplate(templateId: String): VideoProject? =
        withContext(Dispatchers.IO) {
            val template = loadProject(templateId) ?: return@withContext null
            val newProject = DefaultTemplateFactory.cloneWithEmptySlots(
                source = template,
                newName = "${template.name.removeSuffix(" (Template)")} Video",
                asTemplate = false
            )
            saveProject(newProject, null)
            newProject
        }

    suspend fun saveProjectAsTemplate(project: VideoProject, templateName: String): VideoProject =
        withContext(Dispatchers.IO) {
            val template = DefaultTemplateFactory.cloneWithEmptySlots(
                source = project,
                newName = templateName,
                asTemplate = true
            )
            saveProject(template, null)
            template
        }

    suspend fun deleteItem(id: String) = withContext(Dispatchers.IO) {
        projectDao.deleteById(id)
        File(mediaStorage.thumbsDir, "$id.jpg").delete()
    }
}
