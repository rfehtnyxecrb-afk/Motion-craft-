package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val durationMs: Long,
    val aspectWidth: Int,
    val aspectHeight: Int,
    val updatedAt: Long,
    val layersJson: String
)

@Entity(tableName = "saved_animations")
data class SavedAnimationEntity(
    @PrimaryKey val id: String,
    val name: String,
    val createdAt: Long,
    val keyframesJson: String
)

@Entity(tableName = "sound_folders")
data class SoundFolderEntity(
    @PrimaryKey val id: String,
    val name: String,
    val createdAt: Long
)

@Entity(tableName = "sound_clips")
data class SoundClipEntity(
    @PrimaryKey val id: String,
    val folderId: String,
    val name: String,
    val uri: String,
    val durationMs: Long,
    val createdAt: Long
)
