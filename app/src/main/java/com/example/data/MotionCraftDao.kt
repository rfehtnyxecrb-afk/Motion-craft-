package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface MotionCraftDao {

    @Query("SELECT * FROM projects ORDER BY updatedAt DESC")
    fun observeProjects(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects WHERE id = :id LIMIT 1")
    suspend fun getProjectById(id: String): ProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProject(project: ProjectEntity)

    @Query("DELETE FROM projects WHERE id = :id")
    suspend fun deleteProjectById(id: String)

    @Query("SELECT * FROM saved_animations ORDER BY createdAt DESC")
    fun observeSavedAnimations(): Flow<List<SavedAnimationEntity>>

    @Query("SELECT * FROM saved_animations ORDER BY createdAt DESC")
    suspend fun getAllSavedAnimationsOnce(): List<SavedAnimationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSavedAnimation(animation: SavedAnimationEntity)

    @Query("UPDATE saved_animations SET name = :name WHERE id = :id")
    suspend fun renameSavedAnimation(id: String, name: String)

    @Query("DELETE FROM saved_animations WHERE id = :id")
    suspend fun deleteSavedAnimation(id: String)

    @Query("SELECT * FROM sound_folders ORDER BY createdAt ASC")
    fun observeSoundFolders(): Flow<List<SoundFolderEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSoundFolder(folder: SoundFolderEntity)

    @Query("DELETE FROM sound_folders WHERE id = :id")
    suspend fun deleteSoundFolder(id: String)

    @Query("SELECT * FROM sound_clips WHERE folderId = :folderId ORDER BY createdAt DESC")
    fun observeSoundClipsInFolder(folderId: String): Flow<List<SoundClipEntity>>

    @Query("SELECT * FROM sound_clips ORDER BY createdAt DESC")
    fun observeAllSoundClips(): Flow<List<SoundClipEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSoundClip(clip: SoundClipEntity)

    @Query("DELETE FROM sound_clips WHERE folderId = :folderId")
    suspend fun deleteClipsInFolder(folderId: String)

    @Query("DELETE FROM sound_clips WHERE id = :id")
    suspend fun deleteSoundClip(id: String)
}
