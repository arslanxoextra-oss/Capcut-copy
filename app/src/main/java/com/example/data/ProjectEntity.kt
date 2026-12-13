package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val isTemplate: Boolean,
    val totalDurationMs: Long,
    val sceneCount: Int,
    val thumbnailPath: String?,
    val projectJson: String,
    val createdAtMs: Long,
    val updatedAtMs: Long
)
