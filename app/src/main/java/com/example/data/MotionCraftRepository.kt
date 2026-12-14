package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.EditorLayer
import com.example.model.EffectRecipe
import com.example.model.Keyframe
import com.example.model.MotionProject
import com.example.model.PerformanceSettings
import com.example.model.PreviewQuality
import com.example.model.SavedAnimation
import com.example.model.SoundClip
import com.example.model.SoundFolder
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore by preferencesDataStore(name = "motion_craft_prefs")

class MotionCraftRepository(
    private val context: Context,
    private val dao: MotionCraftDao
) {
    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val layersAdapter = moshi.adapter<List<EditorLayer>>(
        Types.newParameterizedType(List::class.java, EditorLayer::class.java)
    )
    private val keyframesAdapter = moshi.adapter<List<Keyframe>>(
        Types.newParameterizedType(List::class.java, Keyframe::class.java)
    )
    private val savedAnimationAdapter = moshi.adapter(SavedAnimation::class.java)
    private val mcAnimFileAdapter = moshi.adapter(com.example.model.McAnimFile::class.java)
    private val recipesAdapter = moshi.adapter<List<EffectRecipe>>(
        Types.newParameterizedType(List::class.java, EffectRecipe::class.java)
    )
    private val stringListAdapter = moshi.adapter<List<String>>(
        Types.newParameterizedType(List::class.java, String::class.java)
    )

    private object PrefKeys {
        val PREVIEW_QUALITY = stringPreferencesKey("preview_quality")
        val CACHE_LIMIT_MB = intPreferencesKey("cache_limit_mb")
        val GPU_ACCELERATION = booleanPreferencesKey("gpu_acceleration")
        val FAVORITE_EFFECTS = stringSetPreferencesKey("favorite_effects")
        val RECENT_EFFECTS = stringPreferencesKey("recent_effects_json")
        val EFFECT_RECIPES = stringPreferencesKey("effect_recipes_json")
    }

    val projects: Flow<List<MotionProject>> = dao.observeProjects().map { list ->
        list.map { it.toDomain() }
    }

    val savedAnimations: Flow<List<SavedAnimation>> = dao.observeSavedAnimations().map { list ->
        list.map { it.toDomain() }
    }

    val soundFolders: Flow<List<SoundFolder>> = dao.observeSoundFolders().map { list ->
        list.map { SoundFolder(it.id, it.name, it.createdAt) }
    }

    val allSoundClips: Flow<List<SoundClip>> = dao.observeAllSoundClips().map { list ->
        list.map { SoundClip(it.id, it.folderId, it.name, it.uri, it.durationMs, it.createdAt) }
    }

    val performanceSettings: Flow<PerformanceSettings> = context.settingsDataStore.data.map { prefs ->
        val quality = prefs[PrefKeys.PREVIEW_QUALITY]?.let { name ->
            runCatching { PreviewQuality.valueOf(name) }.getOrNull()
        } ?: PreviewQuality.LOW
        PerformanceSettings(
            previewQuality = quality,
            frameCacheLimitMb = prefs[PrefKeys.CACHE_LIMIT_MB] ?: 96,
            gpuAcceleration = prefs[PrefKeys.GPU_ACCELERATION] ?: true
        )
    }

    val favoriteEffectIds: Flow<Set<String>> = context.settingsDataStore.data.map { prefs ->
        prefs[PrefKeys.FAVORITE_EFFECTS] ?: emptySet()
    }

    val recentEffectIds: Flow<List<String>> = context.settingsDataStore.data.map { prefs ->
        val json = prefs[PrefKeys.RECENT_EFFECTS] ?: return@map emptyList()
        runCatching { stringListAdapter.fromJson(json) }.getOrNull().orEmpty()
    }

    val effectRecipes: Flow<List<EffectRecipe>> = context.settingsDataStore.data.map { prefs ->
        val json = prefs[PrefKeys.EFFECT_RECIPES] ?: return@map emptyList()
        runCatching { recipesAdapter.fromJson(json) }.getOrNull().orEmpty()
    }

    suspend fun toggleFavoriteEffect(effectId: String) {
        context.settingsDataStore.edit { prefs ->
            val current = prefs[PrefKeys.FAVORITE_EFFECTS] ?: emptySet()
            prefs[PrefKeys.FAVORITE_EFFECTS] = if (effectId in current) current - effectId else current + effectId
        }
    }

    suspend fun recordRecentEffect(effectId: String) {
        context.settingsDataStore.edit { prefs ->
            val current = prefs[PrefKeys.RECENT_EFFECTS]?.let {
                runCatching { stringListAdapter.fromJson(it) }.getOrNull()
            }.orEmpty()
            val updated = (listOf(effectId) + current.filterNot { it == effectId }).take(24)
            prefs[PrefKeys.RECENT_EFFECTS] = stringListAdapter.toJson(updated)
        }
    }

    suspend fun saveEffectRecipe(recipe: EffectRecipe) {
        context.settingsDataStore.edit { prefs ->
            val current = prefs[PrefKeys.EFFECT_RECIPES]?.let {
                runCatching { recipesAdapter.fromJson(it) }.getOrNull()
            }.orEmpty()
            prefs[PrefKeys.EFFECT_RECIPES] = recipesAdapter.toJson(listOf(recipe) + current)
        }
    }

    suspend fun deleteEffectRecipe(recipeId: String) {
        context.settingsDataStore.edit { prefs ->
            val current = prefs[PrefKeys.EFFECT_RECIPES]?.let {
                runCatching { recipesAdapter.fromJson(it) }.getOrNull()
            }.orEmpty()
            prefs[PrefKeys.EFFECT_RECIPES] = recipesAdapter.toJson(current.filterNot { it.id == recipeId })
        }
    }

    suspend fun getProject(id: String): MotionProject? = dao.getProjectById(id)?.toDomain()

    suspend fun saveProject(project: MotionProject) {
        val updated = project.copy(updatedAt = System.currentTimeMillis())
        dao.upsertProject(
            ProjectEntity(
                id = updated.id,
                name = updated.name,
                durationMs = updated.durationMs,
                aspectWidth = updated.aspectWidth,
                aspectHeight = updated.aspectHeight,
                updatedAt = updated.updatedAt,
                layersJson = layersAdapter.toJson(updated.layers)
            )
        )
    }

    suspend fun deleteProject(id: String) = dao.deleteProjectById(id)

    suspend fun saveAnimation(animation: SavedAnimation) {
        dao.upsertSavedAnimation(
            SavedAnimationEntity(
                id = animation.id,
                name = animation.name,
                createdAt = animation.createdAt,
                keyframesJson = savedAnimationAdapter.toJson(animation)
            )
        )
    }

    fun encodeMcAnimJson(items: List<SavedAnimation>): String {
        return mcAnimFileAdapter.toJson(com.example.model.McAnimFile(items = items))
    }

    fun parseMcAnimJson(rawJson: String): List<SavedAnimation>? {
        val trimmed = rawJson.trim()
        if (trimmed.isEmpty()) return null
        val fileObj = runCatching { mcAnimFileAdapter.fromJson(trimmed) }.getOrNull()
        if (fileObj != null && fileObj.items.isNotEmpty()) {
            return fileObj.items
        }
        val singleObj = runCatching { savedAnimationAdapter.fromJson(trimmed) }.getOrNull()
        if (singleObj != null && singleObj.name.isNotBlank()) {
            return listOf(singleObj)
        }
        return null
    }

    suspend fun renameSavedAnimation(id: String, newName: String) {
        val all = dao.getAllSavedAnimationsOnce()
        val match = all.firstOrNull { it.id == id }
        if (match != null) {
            val domain = match.toDomain().copy(name = newName)
            saveAnimation(domain)
        } else {
            dao.renameSavedAnimation(id, newName)
        }
    }

    suspend fun deleteSavedAnimation(id: String) =
        dao.deleteSavedAnimation(id)

    suspend fun createSoundFolder(name: String): SoundFolder {
        val folder = SoundFolder(name = name)
        dao.upsertSoundFolder(SoundFolderEntity(folder.id, folder.name, folder.createdAt))
        return folder
    }

    suspend fun deleteSoundFolder(folderId: String) {
        dao.deleteClipsInFolder(folderId)
        dao.deleteSoundFolder(folderId)
    }

    suspend fun addSoundClip(clip: SoundClip) {
        dao.upsertSoundClip(
            SoundClipEntity(
                id = clip.id,
                folderId = clip.folderId,
                name = clip.name,
                uri = clip.uri,
                durationMs = clip.durationMs,
                createdAt = clip.createdAt
            )
        )
    }

    suspend fun deleteSoundClip(clipId: String) = dao.deleteSoundClip(clipId)

    suspend fun updatePerformanceSettings(settings: PerformanceSettings) {
        context.settingsDataStore.edit { prefs ->
            prefs[PrefKeys.PREVIEW_QUALITY] = settings.previewQuality.name
            prefs[PrefKeys.CACHE_LIMIT_MB] = settings.frameCacheLimitMb
            prefs[PrefKeys.GPU_ACCELERATION] = settings.gpuAcceleration
        }
    }

    private fun ProjectEntity.toDomain(): MotionProject {
        val parsedLayers = runCatching { layersAdapter.fromJson(layersJson) }.getOrNull().orEmpty()
        return MotionProject(
            id = id,
            name = name,
            durationMs = durationMs,
            aspectWidth = aspectWidth,
            aspectHeight = aspectHeight,
            updatedAt = updatedAt,
            layers = parsedLayers
        )
    }

    private fun SavedAnimationEntity.toDomain(): SavedAnimation {
        val trimmed = keyframesJson.trim()
        if (trimmed.startsWith("{")) {
            val parsedFull = runCatching { savedAnimationAdapter.fromJson(trimmed) }.getOrNull()
            if (parsedFull != null) {
                return parsedFull.copy(id = id, name = name, createdAt = createdAt)
            }
        }
        val parsedKfs = runCatching { keyframesAdapter.fromJson(keyframesJson) }.getOrNull().orEmpty()
        return SavedAnimation(
            id = id,
            name = name,
            createdAt = createdAt,
            keyframes = parsedKfs
        )
    }
}
