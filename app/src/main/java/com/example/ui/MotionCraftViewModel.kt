package com.example.ui

import android.app.Application
import android.media.MediaPlayer
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.MediaStorageHelper
import com.example.data.MotionCraftDatabase
import com.example.data.MotionCraftRepository
import com.example.engine.CodecCapabilityChecker
import com.example.engine.DeviceVideoCapabilities
import com.example.engine.EffectDefinition
import com.example.engine.EffectsCatalog
import com.example.engine.KeyframeInterpolator
import com.example.engine.VideoExporter
import com.example.model.AppliedEffect
import com.example.model.Camera2DToolMode
import com.example.model.CameraControlMode
import com.example.model.CameraPathShape
import com.example.model.EasingType
import com.example.model.EditorLayer
import com.example.model.EffectRecipe
import com.example.model.EffectSection
import com.example.model.ExportCodec
import com.example.model.ExportQuality
import com.example.model.ExportResolution
import com.example.model.Keyframe
import com.example.model.LayerMask
import com.example.model.LayerType
import com.example.model.MaskKeyframe
import com.example.model.MaskShapeType
import com.example.model.MotionProject
import com.example.model.PerformanceSettings
import com.example.model.PreviewQuality
import com.example.model.SavedAnimation
import com.example.model.SavedLibraryCategory
import com.example.model.ShapeKind
import com.example.model.ShapeProperties
import com.example.model.SoundClip
import com.example.model.SoundFolder
import com.example.model.TextProperties
import com.example.model.defaultMaskPoints
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID
import kotlin.math.abs

sealed interface ExportStatus {
    data object Idle : ExportStatus
    data class Exporting(val progress: Float, val statusText: String) : ExportStatus
    data class Success(val fileName: String, val savedUri: String) : ExportStatus
    data class Error(val message: String) : ExportStatus
}

data class EffectsContextInfo(
    val targetLabel: String = "Select a layer",
    val reason: String = "Any effect works on any layer.",
    val isTransitionCut: Boolean = false
)

data class McAnimImportConflict(
    val incomingItems: List<SavedAnimation>,
    val conflictingNames: List<String>
)

class MotionCraftViewModel(application: Application) : AndroidViewModel(application) {

    private val database = MotionCraftDatabase.getInstance(application)
    private val repository = MotionCraftRepository(application, database.motionCraftDao())
    val mediaHelper = MediaStorageHelper(application)

    val projects: StateFlow<List<MotionProject>> = repository.projects
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val savedAnimations: StateFlow<List<SavedAnimation>> = repository.savedAnimations
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val soundFolders: StateFlow<List<SoundFolder>> = repository.soundFolders
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val allSoundClips: StateFlow<List<SoundClip>> = repository.allSoundClips
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val performanceSettings: StateFlow<PerformanceSettings> = repository.performanceSettings
        .stateIn(viewModelScope, SharingStarted.Eagerly, PerformanceSettings())

    val favoriteEffectIds: StateFlow<Set<String>> = repository.favoriteEffectIds
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    val recentEffectIds: StateFlow<List<String>> = repository.recentEffectIds
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val effectRecipes: StateFlow<List<EffectRecipe>> = repository.effectRecipes
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val deviceCapabilities: DeviceVideoCapabilities = CodecCapabilityChecker.inspectDevice()

    private val _currentProject = MutableStateFlow<MotionProject?>(null)
    val currentProject: StateFlow<MotionProject?> = _currentProject.asStateFlow()

    private val _selectedLayerId = MutableStateFlow<String?>(null)
    val selectedLayerId: StateFlow<String?> = _selectedLayerId.asStateFlow()

    private val _selectedCutPair = MutableStateFlow<Pair<String, String>?>(null)
    val selectedCutPair: StateFlow<Pair<String, String>?> = _selectedCutPair.asStateFlow()

    private val _effectsInitialSection = MutableStateFlow(EffectSection.VIDEO)
    val effectsInitialSection: StateFlow<EffectSection> = _effectsInitialSection.asStateFlow()

    private val _effectsContextBanner = MutableStateFlow(EffectsContextInfo())
    val effectsContextBanner: StateFlow<EffectsContextInfo> = _effectsContextBanner.asStateFlow()

    private val _isEffectSettingsOpen = MutableStateFlow(false)
    val isEffectSettingsOpen: StateFlow<Boolean> = _isEffectSettingsOpen.asStateFlow()

    private val _isLayerPropertiesOpen = MutableStateFlow(false)
    val isLayerPropertiesOpen: StateFlow<Boolean> = _isLayerPropertiesOpen.asStateFlow()

    private val _cameraAutoKey = MutableStateFlow(true)
    val cameraAutoKey: StateFlow<Boolean> = _cameraAutoKey.asStateFlow()

    private val _recentlyImportedAnimation = MutableStateFlow<SavedAnimation?>(null)
    val recentlyImportedAnimation: StateFlow<SavedAnimation?> = _recentlyImportedAnimation.asStateFlow()

    private val _pendingImportConflict = MutableStateFlow<McAnimImportConflict?>(null)
    val pendingImportConflict: StateFlow<McAnimImportConflict?> = _pendingImportConflict.asStateFlow()

    private val _copiedMotionKeyframes = MutableStateFlow<List<Keyframe>>(emptyList())
    val copiedMotionKeyframes: StateFlow<List<Keyframe>> = _copiedMotionKeyframes.asStateFlow()

    private val _playheadMs = MutableStateFlow(0L)
    val playheadMs: StateFlow<Long> = _playheadMs.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _isKeyframePanelOpen = MutableStateFlow(false)
    val isKeyframePanelOpen: StateFlow<Boolean> = _isKeyframePanelOpen.asStateFlow()

    private val _activeKeyframeId = MutableStateFlow<String?>(null)
    val activeKeyframeId: StateFlow<String?> = _activeKeyframeId.asStateFlow()

    private val _timelineZoom = MutableStateFlow(1.0f)
    val timelineZoom: StateFlow<Float> = _timelineZoom.asStateFlow()

    private val _canUndo = MutableStateFlow(false)
    val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()

    private val _canRedo = MutableStateFlow(false)
    val canRedo: StateFlow<Boolean> = _canRedo.asStateFlow()

    private val _exportStatus = MutableStateFlow<ExportStatus>(ExportStatus.Idle)
    val exportStatus: StateFlow<ExportStatus> = _exportStatus.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val undoStack = ArrayDeque<MotionProject>()
    private val redoStack = ArrayDeque<MotionProject>()
    private var gestureUndoBaseline: MotionProject? = null
    private var playbackJob: Job? = null
    private var exportJob: Job? = null
    private val activeAudioPlayers = mutableMapOf<String, MediaPlayer>()

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun showMessage(msg: String) {
        _snackbarMessage.value = msg
    }

    fun createNewProject(
        name: String,
        aspectWidth: Int = 1080,
        aspectHeight: Int = 1920,
        includeStarterElement: Boolean = true,
        onCreated: (String) -> Unit
    ) {
        viewModelScope.launch {
            val starterLayers = if (includeStarterElement) {
                listOf(
                    EditorLayer(
                        name = "Motion Shape",
                        type = LayerType.SHAPE,
                        trackIndex = 0,
                        startTimeMs = 0L,
                        endTimeMs = 6000L,
                        baseRotation = 12f,
                        shapeProps = ShapeProperties(
                            shapeKind = ShapeKind.ROUNDED_SQUARE,
                            colorHex = 0xFFA855F7L,
                            secondaryColorHex = 0xFF6E24E5L,
                            cornerRadiusDp = 28f
                        )
                    )
                )
            } else {
                emptyList()
            }

            val project = MotionProject(
                name = name.ifBlank { "Untitled Project" },
                durationMs = 15000L,
                aspectWidth = aspectWidth,
                aspectHeight = aspectHeight,
                layers = starterLayers
            )
            repository.saveProject(project)
            loadProjectIntoEditor(project)
            onCreated(project.id)
        }
    }

    fun openProject(projectId: String, onLoaded: () -> Unit) {
        viewModelScope.launch {
            val project = repository.getProject(projectId) ?: return@launch
            loadProjectIntoEditor(project)
            onLoaded()
        }
    }

    private fun loadProjectIntoEditor(project: MotionProject) {
        stopPlayback()
        undoStack.clear()
        redoStack.clear()
        _canUndo.value = false
        _canRedo.value = false
        _currentProject.value = project
        _selectedLayerId.value = project.layers.firstOrNull()?.id
        _selectedCutPair.value = null
        _playheadMs.value = 0L
        _isKeyframePanelOpen.value = false
        _isEffectSettingsOpen.value = false
        _activeKeyframeId.value = null
    }

    fun renameProject(projectId: String, newName: String) {
        if (newName.isBlank()) return
        viewModelScope.launch {
            val existing = repository.getProject(projectId) ?: return@launch
            val updated = existing.copy(name = newName.trim())
            repository.saveProject(updated)
            if (_currentProject.value?.id == projectId) {
                _currentProject.value = updated
            }
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            repository.deleteProject(projectId)
        }
    }

    fun updateCurrentProjectName(newName: String) {
        if (newName.isBlank()) return
        commitProjectChange { it.copy(name = newName.trim()) }
    }

    fun selectLayer(layerId: String?) {
        _selectedLayerId.value = layerId
        _selectedCutPair.value = null
        val layer = _currentProject.value?.layers?.firstOrNull { it.id == layerId }
        if (layer?.type == LayerType.EFFECT) {
            _isKeyframePanelOpen.value = false
            _isLayerPropertiesOpen.value = false
            _isEffectSettingsOpen.value = true
        } else {
            _isEffectSettingsOpen.value = false
            if (layer == null || layer.type == LayerType.AUDIO || layer.type == LayerType.CAMERA_3D || layer.type == LayerType.CAMERA_2D) {
                _isLayerPropertiesOpen.value = false
            }
        }
        if (_isKeyframePanelOpen.value) {
            val nearest = layer?.keyframes?.minByOrNull { abs(it.timeMs - _playheadMs.value) }
            _activeKeyframeId.value = nearest?.id
        }
    }

    fun selectCutPoint(firstLayerId: String, secondLayerId: String) {
        _selectedCutPair.value = firstLayerId to secondLayerId
        _selectedLayerId.value = firstLayerId
        _isKeyframePanelOpen.value = false
        _isEffectSettingsOpen.value = false
        _isLayerPropertiesOpen.value = false
    }

    fun closeEffectSettings() {
        _isEffectSettingsOpen.value = false
    }

    fun openLayerProperties() {
        val selected = _currentProject.value?.layers?.firstOrNull { it.id == _selectedLayerId.value } ?: return
        if (selected.type == LayerType.AUDIO || selected.type == LayerType.EFFECT) return
        _isKeyframePanelOpen.value = false
        _isEffectSettingsOpen.value = false
        _isLayerPropertiesOpen.value = true
    }

    fun closeLayerProperties() {
        _isLayerPropertiesOpen.value = false
    }

    fun seekTo(timeMs: Long) {
        val maxDur = _currentProject.value?.durationMs ?: 15000L
        val clamped = timeMs.coerceIn(0L, maxDur)
        _playheadMs.value = clamped
        val layerId = _selectedLayerId.value
        val layer = _currentProject.value?.layers?.firstOrNull { it.id == layerId }
        val atPlayhead = layer?.keyframes?.firstOrNull { abs(it.timeMs - clamped) <= 80L }
        if (atPlayhead != null) {
            _activeKeyframeId.value = atPlayhead.id
        }
        if (_isPlaying.value) {
            syncAudioToPlayhead()
        }
    }

    fun togglePlayback() {
        if (_isPlaying.value) {
            stopPlayback()
        } else {
            startPlayback()
        }
    }

    private fun startPlayback() {
        val project = _currentProject.value ?: return
        _isPlaying.value = true
        syncAudioToPlayhead()
        playbackJob?.cancel()
        playbackJob = viewModelScope.launch {
            val stepMs = 33L
            while (isActive && _isPlaying.value) {
                delay(stepMs)
                val next = _playheadMs.value + stepMs
                if (next >= project.durationMs) {
                    _playheadMs.value = 0L
                    syncAudioToPlayhead()
                } else {
                    _playheadMs.value = next
                }
            }
        }
    }

    fun stopPlayback() {
        _isPlaying.value = false
        playbackJob?.cancel()
        playbackJob = null
        releaseAllAudioPlayers()
    }

    private fun syncAudioToPlayhead() {
        releaseAllAudioPlayers()
        val project = _currentProject.value ?: return
        val now = _playheadMs.value
        val audioLayers = project.layers.filter {
            it.type == LayerType.AUDIO && it.mediaUri != null && now in it.startTimeMs..it.endTimeMs
        }
        for (layer in audioLayers) {
            val path = layer.mediaUri ?: continue
            if (!File(path).exists()) continue
            runCatching {
                val mp = MediaPlayer().apply {
                    setDataSource(path)
                    prepare()
                    val offset = (now - layer.startTimeMs + layer.mediaTrimStartMs)
                        .toInt()
                        .coerceIn(0, duration.coerceAtLeast(1))
                    seekTo(offset)
                    setVolume(layer.volume, layer.volume)
                    start()
                }
                activeAudioPlayers[layer.id] = mp
            }
        }
    }

    private fun releaseAllAudioPlayers() {
        activeAudioPlayers.values.forEach { mp ->
            runCatching {
                if (mp.isPlaying) mp.stop()
                mp.release()
            }
        }
        activeAudioPlayers.clear()
    }

    fun adjustZoom(delta: Float) {
        _timelineZoom.value = (_timelineZoom.value + delta).coerceIn(0.5f, 3.0f)
    }

    fun setZoom(zoom: Float) {
        _timelineZoom.value = zoom.coerceIn(0.5f, 3.0f)
    }

    fun importMediaUri(uri: Uri, isVideo: Boolean) {
        viewModelScope.launch {
            val info = mediaHelper.importMediaUri(uri, isVideoHint = isVideo)
            if (info == null) {
                _snackbarMessage.value = "Could not import selected media file."
                return@launch
            }
            val start = _playheadMs.value
            val dur = if (info.isVideo) info.durationMs.coerceIn(1500L, 15000L) else 4000L
            val currentProj = _currentProject.value
            val nextTrack = (currentProj?.layers?.maxOfOrNull { it.trackIndex } ?: -1) + 1
            val layer = EditorLayer(
                name = info.displayName,
                type = if (info.isVideo) LayerType.VIDEO else LayerType.IMAGE,
                trackIndex = nextTrack,
                startTimeMs = start,
                endTimeMs = start + dur,
                mediaUri = info.localPath,
                mediaDurationMs = info.durationMs,
                is3DOnlyLayer = currentProj?.is3DWorkspace == true
            )
            addLayer(layer)
        }
    }

    fun addShapeLayer(kind: ShapeKind = ShapeKind.ROUNDED_SQUARE) {
        val start = _playheadMs.value
        val currentProj = _currentProject.value
        val nextTrack = (currentProj?.layers?.maxOfOrNull { it.trackIndex } ?: -1) + 1
        val layer = EditorLayer(
            name = kind.label,
            type = LayerType.SHAPE,
            trackIndex = nextTrack,
            startTimeMs = start,
            endTimeMs = start + 4500L,
            shapeProps = ShapeProperties(shapeKind = kind),
            is3DOnlyLayer = currentProj?.is3DWorkspace == true
        )
        addLayer(layer)
    }

    fun addTextLayer(props: TextProperties) {
        val start = _playheadMs.value
        val currentProj = _currentProject.value
        val nextTrack = (currentProj?.layers?.maxOfOrNull { it.trackIndex } ?: -1) + 1
        val layer = EditorLayer(
            name = props.text.take(18).ifBlank { "Text" },
            type = LayerType.TEXT,
            trackIndex = nextTrack,
            startTimeMs = start,
            endTimeMs = start + 4500L,
            textProps = props,
            is3DOnlyLayer = currentProj?.is3DWorkspace == true
        )
        addLayer(layer)
    }

    fun updateSelectedTextLayer(props: TextProperties) {
        val id = _selectedLayerId.value ?: return
        commitProjectChange { project ->
            project.copy(
                layers = project.layers.map { layer ->
                    if (layer.id == id && layer.type == LayerType.TEXT) {
                        layer.copy(
                            name = props.text.take(18).ifBlank { "Text" },
                            textProps = props
                        )
                    } else layer
                }
            )
        }
    }

    fun importAudioUri(uri: Uri) {
        viewModelScope.launch {
            val info = mediaHelper.importMediaUri(uri, isVideoHint = false)
            if (info == null) {
                _snackbarMessage.value = "Could not import audio file."
                return@launch
            }
            val start = _playheadMs.value
            val dur = info.durationMs.coerceIn(1000L, 30000L)
            val nextTrack = (_currentProject.value?.layers?.maxOfOrNull { it.trackIndex } ?: -1) + 1
            val layer = EditorLayer(
                name = info.displayName,
                type = LayerType.AUDIO,
                trackIndex = nextTrack,
                startTimeMs = start,
                endTimeMs = start + dur,
                mediaUri = info.localPath,
                mediaDurationMs = info.durationMs
            )
            addLayer(layer)
        }
    }

    fun addSoundClipToTimeline(clip: SoundClip) {
        val start = _playheadMs.value
        val nextTrack = (_currentProject.value?.layers?.maxOfOrNull { it.trackIndex } ?: -1) + 1
        val layer = EditorLayer(
            name = clip.name,
            type = LayerType.AUDIO,
            trackIndex = nextTrack,
            startTimeMs = start,
            endTimeMs = start + clip.durationMs.coerceIn(1000L, 20000L),
            mediaUri = clip.uri,
            mediaDurationMs = clip.durationMs
        )
        addLayer(layer)
    }

    // Fix 3: Dual 2D | 3D Workspace rule & 1-tap automatic 3D Camera flow
    fun switchWorkspace(to3D: Boolean) {
        val project = _currentProject.value ?: return
        if (project.is3DWorkspace == to3D) return

        if (to3D) {
            enter3DCameraWorkspaceOneTap()
        } else {
            val had3D = project.layers.any { it.type == LayerType.CAMERA_3D || it.is3DOnlyLayer }
            commitProjectChange { p -> p.copy(is3DWorkspace = false) }
            val sel = _currentProject.value?.layers?.firstOrNull { it.id == _selectedLayerId.value }
            if (sel != null && (sel.type == LayerType.CAMERA_3D || sel.is3DOnlyLayer)) {
                _selectedLayerId.value = _currentProject.value?.layers?.firstOrNull {
                    !it.is3DOnlyLayer && it.type != LayerType.CAMERA_3D
                }?.id
            }
            if (had3D) {
                _snackbarMessage.value = "3D camera and 3D layers are hidden in 2D but kept in the project"
            }
        }
    }

    fun enter3DCameraWorkspaceOneTap() {
        val project = _currentProject.value ?: return
        val existingCamera = project.layers.firstOrNull { it.type == LayerType.CAMERA_3D }
        _isKeyframePanelOpen.value = false
        _isEffectSettingsOpen.value = false
        _isLayerPropertiesOpen.value = false
        _selectedCutPair.value = null

        if (existingCamera != null) {
            if (!project.is3DWorkspace) {
                commitProjectChange { p -> p.copy(is3DWorkspace = true) }
            }
            _selectedLayerId.value = existingCamera.id
            return
        }

        val projectDuration = project.durationMs.coerceAtLeast(12000L)
        val nextTrack = (project.layers.maxOfOrNull { it.trackIndex } ?: -1) + 1
        val camera = EditorLayer(
            name = "Camera 1",
            type = LayerType.CAMERA_3D,
            trackIndex = nextTrack,
            startTimeMs = 0L,
            endTimeMs = projectDuration,
            baseScale = 1.0f,
            basePosY = 36f,
            baseDepthZ = 0f,
            baseRotX = 12f,
            baseRotY = 24f,
            fov = 50f,
            cameraMode = CameraControlMode.ORBIT
        )
        commitProjectChange { p ->
            // Existing 2D layers enter the 3D scene as flat planes at Z = 0
            val syncedLayers = p.layers.map { l ->
                if (l.type != LayerType.AUDIO && l.type != LayerType.EFFECT && l.type != LayerType.CAMERA_2D) {
                    l.copy(inCamera = true)
                } else l
            }
            p.copy(
                is3DWorkspace = true,
                layers = syncedLayers + camera
            )
        }
        _selectedLayerId.value = camera.id
    }

    // Kept for backwards compatibility with existing callers/tests
    fun add3DCameraLayer() {
        enter3DCameraWorkspaceOneTap()
    }

    fun applySelectedLayer3DViewportDrag(
        targetLayerId: String,
        axis: String,
        dx: Float,
        dy: Float
    ) {
        val project = _currentProject.value ?: return
        val target = project.layers.firstOrNull { it.id == targetLayerId } ?: return
        if (target.type == LayerType.AUDIO || target.type == LayerType.EFFECT ||
            target.type == LayerType.CAMERA_3D || target.type == LayerType.CAMERA_2D
        ) return

        val playhead = _playheadMs.value
        val nearKf = target.keyframes.firstOrNull { abs(it.timeMs - playhead) <= 140L }
        val deltaX = dx * 0.9f
        val deltaY = dy * 0.9f
        val deltaZ = (-dx + dy) * 1.1f

        val updatedLayer = if (nearKf != null) {
            target.copy(
                keyframes = target.keyframes.map { kf ->
                    if (kf.id != nearKf.id) kf else when (axis) {
                        "X" -> kf.copy(posX = (kf.posX + deltaX).coerceIn(-1200f, 1200f))
                        "Y" -> kf.copy(posY = (kf.posY + deltaY).coerceIn(-1200f, 1200f))
                        "Z" -> kf.copy(depthZ = (kf.depthZ + deltaZ).coerceIn(-600f, 600f))
                        else -> kf.copy(
                            posX = (kf.posX + deltaX).coerceIn(-1200f, 1200f),
                            posY = (kf.posY + deltaY).coerceIn(-1200f, 1200f)
                        )
                    }
                }
            )
        } else if (_cameraAutoKey.value && target.keyframes.isNotEmpty()) {
            val eval = KeyframeInterpolator.evaluate(target, playhead)
            val newKf = when (axis) {
                "X" -> Keyframe(timeMs = playhead, posX = (eval.posX + deltaX).coerceIn(-1200f, 1200f), posY = eval.posY, depthZ = eval.depthZ, scale = eval.scale, scaleX = eval.scaleX, scaleY = eval.scaleY, rotation = eval.rotation, opacity = eval.opacity)
                "Y" -> Keyframe(timeMs = playhead, posX = eval.posX, posY = (eval.posY + deltaY).coerceIn(-1200f, 1200f), depthZ = eval.depthZ, scale = eval.scale, scaleX = eval.scaleX, scaleY = eval.scaleY, rotation = eval.rotation, opacity = eval.opacity)
                "Z" -> Keyframe(timeMs = playhead, posX = eval.posX, posY = eval.posY, depthZ = (eval.depthZ + deltaZ).coerceIn(-600f, 600f), scale = eval.scale, scaleX = eval.scaleX, scaleY = eval.scaleY, rotation = eval.rotation, opacity = eval.opacity)
                else -> Keyframe(timeMs = playhead, posX = (eval.posX + deltaX).coerceIn(-1200f, 1200f), posY = (eval.posY + deltaY).coerceIn(-1200f, 1200f), depthZ = eval.depthZ, scale = eval.scale, scaleX = eval.scaleX, scaleY = eval.scaleY, rotation = eval.rotation, opacity = eval.opacity)
            }
            target.copy(keyframes = (target.keyframes + newKf).sortedBy { it.timeMs })
        } else {
            when (axis) {
                "X" -> target.copy(basePosX = (target.basePosX + deltaX).coerceIn(-1200f, 1200f))
                "Y" -> target.copy(basePosY = (target.basePosY + deltaY).coerceIn(-1200f, 1200f))
                "Z" -> target.copy(baseDepthZ = (target.baseDepthZ + deltaZ).coerceIn(-600f, 600f))
                else -> target.copy(
                    basePosX = (target.basePosX + deltaX).coerceIn(-1200f, 1200f),
                    basePosY = (target.basePosY + deltaY).coerceIn(-1200f, 1200f)
                )
            }
        }

        val updatedProject = project.copy(
            layers = project.layers.map { if (it.id == target.id) updatedLayer else it },
            updatedAt = System.currentTimeMillis()
        )
        _currentProject.value = updatedProject
        viewModelScope.launch { repository.saveProject(updatedProject) }
    }

    // Fix 7: 2D Camera (in the 2D workspace)
    fun addOrSelect2DCameraLayer(): EditorLayer? {
        val project = _currentProject.value ?: return null
        if (project.is3DWorkspace) {
            switchWorkspace(to3D = false)
        }
        val fresh = _currentProject.value ?: return null
        val existing = fresh.layers.firstOrNull { it.type == LayerType.CAMERA_2D }
        if (existing != null) {
            _selectedLayerId.value = existing.id
            _selectedCutPair.value = null
            return existing
        }
        val nextTrack = (fresh.layers.maxOfOrNull { it.trackIndex } ?: -1) + 1
        val cam2D = EditorLayer(
            name = "Camera 1",
            type = LayerType.CAMERA_2D,
            trackIndex = nextTrack,
            startTimeMs = 0L,
            endTimeMs = fresh.durationMs.coerceAtLeast(12000L),
            baseScale = 1.0f,
            basePosX = 0f,
            basePosY = 0f,
            baseRotation = 0f,
            camera2DMode = Camera2DToolMode.MOVE
        )
        addLayer(cam2D)
        return cam2D
    }

    fun setCamera2DMode(mode: Camera2DToolMode) {
        if (mode == Camera2DToolMode.RESET) {
            resetCamera2DTransform()
            return
        }
        val cam = _currentProject.value?.layers?.firstOrNull { it.type == LayerType.CAMERA_2D } ?: return
        commitProjectChange(recordUndo = false) { project ->
            project.copy(
                layers = project.layers.map { if (it.id == cam.id) it.copy(camera2DMode = mode) else it }
            )
        }
    }

    fun applyCamera2DViewportDrag(
        dxPx: Float = 0f,
        dyPx: Float = 0f,
        zoomMultiplier: Float = 1f,
        rotationDeltaDeg: Float = 0f,
        isAnchorDrag: Boolean = false
    ) {
        val cam = _currentProject.value?.layers?.firstOrNull { it.type == LayerType.CAMERA_2D } ?: return
        if (isAnchorDrag) {
            commitProjectChange(recordUndo = false) { project ->
                project.copy(
                    layers = project.layers.map { l ->
                        if (l.id != cam.id) l
                        else l.copy(
                            anchorX = (l.anchorX + dxPx * 0.0012f).coerceIn(-0.45f, 0.45f),
                            anchorY = (l.anchorY + dyPx * 0.0012f).coerceIn(-0.45f, 0.45f)
                        )
                    }
                )
            }
            return
        }

        val playhead = _playheadMs.value
        val nearKf = cam.keyframes.firstOrNull { abs(it.timeMs - playhead) <= 140L }
        fun mutate2DKf(kf: Keyframe): Keyframe = kf.copy(
            posX = (kf.posX + dxPx).coerceIn(-1200f, 1200f),
            posY = (kf.posY + dyPx).coerceIn(-1200f, 1200f),
            scale = (kf.scale * zoomMultiplier).coerceIn(0.20f, 5.0f),
            rotation = (kf.rotation + rotationDeltaDeg).coerceIn(-360f, 360f)
        )

        val updatedCam = if (nearKf != null) {
            cam.copy(keyframes = cam.keyframes.map { kf -> if (kf.id == nearKf.id) mutate2DKf(kf) else kf })
        } else if (_cameraAutoKey.value && cam.keyframes.isNotEmpty()) {
            val eval = KeyframeInterpolator.evaluate(cam, playhead)
            val newKf = mutate2DKf(
                Keyframe(
                    timeMs = playhead,
                    posX = eval.posX,
                    posY = eval.posY,
                    scale = eval.scale,
                    rotation = eval.rotation
                )
            )
            cam.copy(keyframes = (cam.keyframes + newKf).sortedBy { it.timeMs })
        } else {
            cam.copy(
                basePosX = (cam.basePosX + dxPx).coerceIn(-1200f, 1200f),
                basePosY = (cam.basePosY + dyPx).coerceIn(-1200f, 1200f),
                baseScale = (cam.baseScale * zoomMultiplier).coerceIn(0.20f, 5.0f),
                baseRotation = (cam.baseRotation + rotationDeltaDeg).coerceIn(-360f, 360f)
            )
        }

        val current = _currentProject.value ?: return
        val updatedProject = current.copy(
            layers = current.layers.map { if (it.id == cam.id) updatedCam else it },
            updatedAt = System.currentTimeMillis()
        )
        _currentProject.value = updatedProject
        viewModelScope.launch { repository.saveProject(updatedProject) }
    }

    fun updateCamera2DField(fieldName: String, newValue: Float) {
        val cam = _currentProject.value?.layers?.firstOrNull { it.type == LayerType.CAMERA_2D } ?: return
        val playhead = _playheadMs.value.coerceIn(cam.startTimeMs, cam.endTimeMs)
        val nearKf = cam.keyframes.firstOrNull { abs(it.timeMs - playhead) <= 140L }

        fun patch2DKf(kf: Keyframe): Keyframe = when (fieldName) {
            "POS_X" -> kf.copy(posX = newValue.coerceIn(-1200f, 1200f))
            "POS_Y" -> kf.copy(posY = newValue.coerceIn(-1200f, 1200f))
            "ZOOM" -> kf.copy(scale = (newValue / 100f).coerceIn(0.20f, 5.0f))
            "ROTATION" -> kf.copy(rotation = newValue.coerceIn(-360f, 360f))
            else -> kf
        }

        commitProjectChange { project ->
            project.copy(
                layers = project.layers.map { layer ->
                    if (layer.id != cam.id) layer
                    else if (nearKf != null) {
                        layer.copy(keyframes = layer.keyframes.map { kf -> if (kf.id == nearKf.id) patch2DKf(kf) else kf })
                    } else if (_cameraAutoKey.value && (fieldName != "ZOOM" || layer.keyframes.isNotEmpty() || abs(newValue - 100f) > 0.1f)) {
                        val eval = KeyframeInterpolator.evaluate(layer, playhead)
                        val seed = Keyframe(
                            timeMs = playhead,
                            posX = eval.posX,
                            posY = eval.posY,
                            scale = eval.scale,
                            rotation = eval.rotation
                        )
                        layer.copy(keyframes = (layer.keyframes + patch2DKf(seed)).sortedBy { it.timeMs })
                    } else {
                        when (fieldName) {
                            "POS_X" -> layer.copy(basePosX = newValue.coerceIn(-1200f, 1200f))
                            "POS_Y" -> layer.copy(basePosY = newValue.coerceIn(-1200f, 1200f))
                            "ZOOM" -> layer.copy(baseScale = (newValue / 100f).coerceIn(0.20f, 5.0f))
                            "ROTATION" -> layer.copy(baseRotation = newValue.coerceIn(-360f, 360f))
                            else -> layer
                        }
                    }
                }
            )
        }
    }

    fun updateCamera2DShake(
        amount: Float? = null,
        speed: Float? = null,
        smoothness: Float? = null
    ) {
        val cam = _currentProject.value?.layers?.firstOrNull { it.type == LayerType.CAMERA_2D } ?: return
        commitProjectChange(recordUndo = false) { project ->
            project.copy(
                layers = project.layers.map { l ->
                    if (l.id != cam.id) l
                    else l.copy(
                        shakeAmount = amount?.coerceIn(0f, 1f) ?: l.shakeAmount,
                        shakeSpeed = speed?.coerceIn(0.2f, 3.0f) ?: l.shakeSpeed,
                        shakeSmoothness = smoothness?.coerceIn(0f, 1f) ?: l.shakeSmoothness
                    )
                }
            )
        }
    }

    fun updateCamera2DPath(
        smoothing: Float? = null,
        shape: CameraPathShape? = null
    ) {
        val cam = _currentProject.value?.layers?.firstOrNull { it.type == LayerType.CAMERA_2D } ?: return
        commitProjectChange(recordUndo = false) { project ->
            project.copy(
                layers = project.layers.map { l ->
                    if (l.id != cam.id) l
                    else l.copy(
                        pathSmoothing = smoothing?.coerceIn(0f, 1f) ?: l.pathSmoothing,
                        pathShape = shape ?: l.pathShape
                    )
                }
            )
        }
    }

    fun toggleLayerPinnedIn2DCamera(targetLayerId: String) {
        commitProjectChange { project ->
            project.copy(
                layers = project.layers.map { l ->
                    if (l.id == targetLayerId) l.copy(pinnedIn2DCamera = !l.pinnedIn2DCamera) else l
                }
            )
        }
    }

    fun resetCamera2DTransform() {
        val cam = _currentProject.value?.layers?.firstOrNull { it.type == LayerType.CAMERA_2D } ?: return
        commitProjectChange(recordUndo = true) { project ->
            project.copy(
                layers = project.layers.map { l ->
                    if (l.id != cam.id) l
                    else l.copy(
                        basePosX = 0f,
                        basePosY = 0f,
                        baseScale = 1.0f,
                        baseRotation = 0f,
                        anchorX = 0f,
                        anchorY = 0f,
                        shakeAmount = 0f,
                        shakeSpeed = 1.0f,
                        shakeSmoothness = 0.5f,
                        keyframes = emptyList()
                    )
                }
            )
        }
        _snackbarMessage.value = "2D Camera reset"
    }

    fun addOrToggleCamera2DKeyframeAtPlayhead() {
        val cam = _currentProject.value?.layers?.firstOrNull { it.type == LayerType.CAMERA_2D } ?: return
        val playhead = _playheadMs.value.coerceIn(cam.startTimeMs, cam.endTimeMs)
        val existingNear = cam.keyframes.firstOrNull { abs(it.timeMs - playhead) <= 80L }
        if (existingNear != null) {
            _activeKeyframeId.value = existingNear.id
            _playheadMs.value = existingNear.timeMs
            _snackbarMessage.value = "Selected existing 2D camera keyframe"
            return
        }
        val eval = KeyframeInterpolator.evaluate(cam, playhead)
        val kf = Keyframe(
            timeMs = playhead,
            posX = eval.posX,
            posY = eval.posY,
            scale = eval.scale,
            rotation = eval.rotation
        )
        commitProjectChange { project ->
            project.copy(
                layers = project.layers.map { l ->
                    if (l.id == cam.id) l.copy(keyframes = (l.keyframes + kf).sortedBy { it.timeMs }) else l
                }
            )
        }
        _activeKeyframeId.value = kf.id
    }

    // Fix 3: 3D Camera Workspace controls
    fun setCameraAutoKey(enabled: Boolean) {
        _cameraAutoKey.value = enabled
    }

    fun setCameraMode(mode: CameraControlMode) {
        val cam = _currentProject.value?.layers?.firstOrNull { it.type == LayerType.CAMERA_3D } ?: return
        commitProjectChange(recordUndo = false) { project ->
            project.copy(
                layers = project.layers.map { if (it.id == cam.id) it.copy(cameraMode = mode) else it }
            )
        }
    }

    fun applyCameraViewportDrag(mode: CameraControlMode, dx: Float, dy: Float) {
        val cam = _currentProject.value?.layers?.firstOrNull { it.type == LayerType.CAMERA_3D } ?: return
        val playhead = _playheadMs.value
        val nearKf = cam.keyframes.firstOrNull { abs(it.timeMs - playhead) <= 140L }

        val updatedCam = if (nearKf != null) {
            cam.copy(
                keyframes = cam.keyframes.map { kf ->
                    if (kf.id == nearKf.id) applyDragToCameraTransform(mode, dx, dy, kf) else kf
                }
            )
        } else if (_cameraAutoKey.value && cam.keyframes.isNotEmpty()) {
            val eval = KeyframeInterpolator.evaluate(cam, playhead)
            val newKf = applyDragToCameraTransform(
                mode, dx, dy,
                Keyframe(
                    timeMs = playhead,
                    posX = eval.posX,
                    posY = eval.posY,
                    rotation = eval.rotation,
                    depthZ = eval.depthZ,
                    rotX = eval.rotX,
                    rotY = eval.rotY,
                    fov = eval.fov
                )
            )
            cam.copy(keyframes = (cam.keyframes + newKf).sortedBy { it.timeMs })
        } else {
            val baseKf = Keyframe(
                timeMs = playhead,
                posX = cam.basePosX,
                posY = cam.basePosY,
                rotation = cam.baseRotation,
                depthZ = cam.baseDepthZ,
                rotX = cam.baseRotX,
                rotY = cam.baseRotY,
                fov = cam.fov
            )
            val next = applyDragToCameraTransform(mode, dx, dy, baseKf)
            cam.copy(
                basePosX = next.posX,
                basePosY = next.posY,
                baseRotation = next.rotation,
                baseDepthZ = next.depthZ,
                baseRotX = next.rotX,
                baseRotY = next.rotY,
                fov = next.fov
            )
        }

        val current = _currentProject.value ?: return
        val updatedProject = current.copy(
            layers = current.layers.map { if (it.id == cam.id) updatedCam else it },
            updatedAt = System.currentTimeMillis()
        )
        _currentProject.value = updatedProject
        viewModelScope.launch { repository.saveProject(updatedProject) }
    }

    private fun applyDragToCameraTransform(
        mode: CameraControlMode,
        dx: Float,
        dy: Float,
        kf: Keyframe
    ): Keyframe {
        return when (mode) {
            CameraControlMode.MOVE -> kf.copy(
                posX = (kf.posX + dx * 0.65f).coerceIn(-600f, 600f),
                posY = (kf.posY + dy * 0.65f).coerceIn(-600f, 600f)
            )
            CameraControlMode.ROTATE -> kf.copy(
                rotY = (kf.rotY + dx * 0.25f).coerceIn(-180f, 180f),
                rotX = (kf.rotX + dy * 0.25f).coerceIn(-80f, 80f)
            )
            CameraControlMode.SCALE -> kf.copy(
                fov = (kf.fov + dy * 0.14f).coerceIn(20f, 100f)
            )
            CameraControlMode.ORBIT -> kf.copy(
                rotY = (kf.rotY + dx * 0.25f).coerceIn(-180f, 180f),
                rotX = (kf.rotX + dy * 0.25f).coerceIn(-80f, 80f)
            )
            CameraControlMode.DOLLY -> kf.copy(
                depthZ = (kf.depthZ + dy * 0.8f).coerceIn(-600f, 600f)
            )
            CameraControlMode.PAN -> kf.copy(
                posX = (kf.posX + dx * 0.6f).coerceIn(-600f, 600f),
                posY = (kf.posY + dy * 0.6f).coerceIn(-600f, 600f)
            )
            CameraControlMode.ZOOM -> kf.copy(
                fov = (kf.fov + dy * 0.12f).coerceIn(20f, 100f)
            )
            CameraControlMode.TARGET -> kf.copy(
                posX = (kf.posX + dx * 0.4f).coerceIn(-600f, 600f),
                rotY = (kf.rotY - dx * 0.15f).coerceIn(-180f, 180f)
            )
        }
    }

    fun updateCameraField(fieldName: String, newValue: Float) {
        val cam = _currentProject.value?.layers?.firstOrNull { it.type == LayerType.CAMERA_3D } ?: return
        val playhead = _playheadMs.value.coerceIn(cam.startTimeMs, cam.endTimeMs)

        if (fieldName == "TARGET_X" || fieldName == "TARGET_Y" || fieldName == "TARGET_Z") {
            commitProjectChange { project ->
                project.copy(
                    layers = project.layers.map { l ->
                        if (l.id != cam.id) l
                        else when (fieldName) {
                            "TARGET_X" -> l.copy(targetPosX = newValue.coerceIn(-600f, 600f))
                            "TARGET_Y" -> l.copy(targetPosY = newValue.coerceIn(-600f, 600f))
                            else -> l.copy(targetPosZ = newValue.coerceIn(-600f, 600f))
                        }
                    }
                )
            }
            return
        }

        val nearKf = cam.keyframes.firstOrNull { abs(it.timeMs - playhead) <= 140L }
        commitProjectChange { project ->
            project.copy(
                layers = project.layers.map { layer ->
                    if (layer.id != cam.id) layer
                    else if (nearKf != null) {
                        layer.copy(
                            keyframes = layer.keyframes.map { kf ->
                                if (kf.id == nearKf.id) patchCameraFieldOnKeyframe(kf, fieldName, newValue) else kf
                            }
                        )
                    } else if (_cameraAutoKey.value) {
                        val eval = KeyframeInterpolator.evaluate(layer, playhead)
                        val seedKf = Keyframe(
                            timeMs = playhead,
                            posX = eval.posX,
                            posY = eval.posY,
                            rotation = eval.rotation,
                            depthZ = eval.depthZ,
                            rotX = eval.rotX,
                            rotY = eval.rotY,
                            fov = eval.fov
                        )
                        val patched = patchCameraFieldOnKeyframe(seedKf, fieldName, newValue)
                        layer.copy(keyframes = (layer.keyframes + patched).sortedBy { it.timeMs })
                    } else {
                        when (fieldName) {
                            "POS_X" -> layer.copy(basePosX = newValue.coerceIn(-600f, 600f))
                            "POS_Y" -> layer.copy(basePosY = newValue.coerceIn(-600f, 600f))
                            "POS_Z" -> layer.copy(baseDepthZ = newValue.coerceIn(-600f, 600f))
                            "ROT_X" -> layer.copy(baseRotX = newValue.coerceIn(-80f, 80f))
                            "ROT_Y" -> layer.copy(baseRotY = newValue.coerceIn(-180f, 180f))
                            "ROT_Z" -> layer.copy(baseRotation = newValue.coerceIn(-180f, 180f))
                            "FOV" -> layer.copy(fov = newValue.coerceIn(20f, 100f))
                            else -> layer
                        }
                    }
                }
            )
        }
    }

    fun updateCameraLayerSettings(
        focusDistance: Float? = null,
        depthOfField: Float? = null,
        nearClip: Float? = null,
        farClip: Float? = null,
        pathSmoothing: Float? = null,
        pathShape: CameraPathShape? = null
    ) {
        val cam = _currentProject.value?.layers?.firstOrNull { it.type == LayerType.CAMERA_3D } ?: return
        commitProjectChange(recordUndo = false) { project ->
            project.copy(
                layers = project.layers.map { l ->
                    if (l.id != cam.id) l
                    else l.copy(
                        focusDistance = focusDistance ?: l.focusDistance,
                        depthOfField = depthOfField ?: l.depthOfField,
                        nearClip = nearClip ?: l.nearClip,
                        farClip = farClip ?: l.farClip,
                        pathSmoothing = pathSmoothing ?: l.pathSmoothing,
                        pathShape = pathShape ?: l.pathShape
                    )
                }
            )
        }
    }

    fun updateLayerDepthZ(targetLayerId: String, newDepthZ: Float) {
        commitProjectChange(recordUndo = false) { project ->
            project.copy(
                layers = project.layers.map { l ->
                    if (l.id == targetLayerId) l.copy(baseDepthZ = newDepthZ.coerceIn(-600f, 600f)) else l
                }
            )
        }
    }

    fun resetCameraTransform() {
        val cam = _currentProject.value?.layers?.firstOrNull { it.type == LayerType.CAMERA_3D } ?: return
        commitProjectChange(recordUndo = true) { project ->
            project.copy(
                layers = project.layers.map { l ->
                    if (l.id != cam.id) l
                    else l.copy(
                        basePosX = 0f,
                        basePosY = 36f,
                        baseDepthZ = 0f,
                        baseRotX = 12f,
                        baseRotY = 24f,
                        baseRotation = 0f,
                        fov = 50f,
                        targetPosX = 0f,
                        targetPosY = 0f,
                        targetPosZ = 0f,
                        keyframes = emptyList()
                    )
                }
            )
        }
        _snackbarMessage.value = "Camera reset"
    }

    fun addOrToggleCameraKeyframeAtPlayhead() {
        val cam = _currentProject.value?.layers?.firstOrNull { it.type == LayerType.CAMERA_3D } ?: return
        val playhead = _playheadMs.value.coerceIn(cam.startTimeMs, cam.endTimeMs)
        val existingNear = cam.keyframes.firstOrNull { abs(it.timeMs - playhead) <= 80L }
        if (existingNear != null) {
            _activeKeyframeId.value = existingNear.id
            _playheadMs.value = existingNear.timeMs
            _snackbarMessage.value = "Selected existing camera keyframe"
            return
        }
        val eval = KeyframeInterpolator.evaluate(cam, playhead)
        val kf = Keyframe(
            timeMs = playhead,
            posX = eval.posX,
            posY = eval.posY,
            rotation = eval.rotation,
            depthZ = eval.depthZ,
            rotX = eval.rotX,
            rotY = eval.rotY,
            fov = eval.fov
        )
        commitProjectChange { project ->
            project.copy(
                layers = project.layers.map { l ->
                    if (l.id == cam.id) l.copy(keyframes = (l.keyframes + kf).sortedBy { it.timeMs }) else l
                }
            )
        }
        _activeKeyframeId.value = kf.id
    }

    private fun patchCameraFieldOnKeyframe(kf: Keyframe, fieldName: String, newValue: Float): Keyframe {
        return when (fieldName) {
            "POS_X" -> kf.copy(posX = newValue.coerceIn(-600f, 600f))
            "POS_Y" -> kf.copy(posY = newValue.coerceIn(-600f, 600f))
            "POS_Z" -> kf.copy(depthZ = newValue.coerceIn(-600f, 600f))
            "ROT_X" -> kf.copy(rotX = newValue.coerceIn(-80f, 80f))
            "ROT_Y" -> kf.copy(rotY = newValue.coerceIn(-180f, 180f))
            "ROT_Z" -> kf.copy(rotation = newValue.coerceIn(-180f, 180f))
            "FOV" -> kf.copy(fov = newValue.coerceIn(20f, 100f))
            else -> kf
        }
    }

    fun toggleLayerInCamera(targetLayerId: String) {
        commitProjectChange { project ->
            project.copy(
                layers = project.layers.map { layer ->
                    if (layer.id == targetLayerId) layer.copy(inCamera = !layer.inCamera) else layer
                }
            )
        }
    }

    fun setLayerInCameraForMake3D(targetLayerId: String, enabled: Boolean) {
        commitProjectChange { project ->
            val hasCamera = project.layers.any { it.type == LayerType.CAMERA_3D }
            val updatedLayers = project.layers.map { layer ->
                if (layer.id == targetLayerId) layer.copy(inCamera = enabled) else layer
            }
            val finalLayers = if (enabled && !hasCamera) {
                val nextTrack = (updatedLayers.maxOfOrNull { it.trackIndex } ?: -1) + 1
                updatedLayers + EditorLayer(
                    name = "Camera 1",
                    type = LayerType.CAMERA_3D,
                    trackIndex = nextTrack,
                    startTimeMs = 0L,
                    endTimeMs = project.durationMs,
                    basePosY = 36f,
                    baseRotX = 12f,
                    baseRotY = 24f,
                    fov = 50f
                )
            } else updatedLayers
            project.copy(layers = finalLayers)
        }
    }

    private fun addLayer(layer: EditorLayer) {
        commitProjectChange { project ->
            val newDuration = maxOf(project.durationMs, layer.endTimeMs + 1000L)
            project.copy(
                durationMs = newDuration,
                layers = project.layers + layer
            )
        }
        _selectedLayerId.value = layer.id
        _selectedCutPair.value = null
    }

    fun duplicateSelectedLayer() {
        val project = _currentProject.value ?: return
        val id = _selectedLayerId.value ?: return
        val original = project.layers.firstOrNull { it.id == id } ?: return
        if (original.type == LayerType.CAMERA_3D || original.type == LayerType.CAMERA_2D) {
            _snackbarMessage.value = "Only one camera track is needed per workspace."
            return
        }
        val nextTrack = (project.layers.maxOfOrNull { it.trackIndex } ?: 0) + 1
        val shiftMs = 400L
        val dup = original.copy(
            id = UUID.randomUUID().toString(),
            name = "${original.name} copy",
            trackIndex = nextTrack,
            startTimeMs = original.startTimeMs + shiftMs,
            endTimeMs = original.endTimeMs + shiftMs,
            basePosX = original.basePosX + 36f,
            basePosY = original.basePosY + 36f,
            keyframes = original.keyframes.map {
                it.copy(id = UUID.randomUUID().toString(), timeMs = it.timeMs + shiftMs)
            },
            effects = original.effects.map { it.copy(id = UUID.randomUUID().toString()) }
        )
        addLayer(dup)
    }

    fun splitSelectedLayerAtPlayhead() {
        val id = _selectedLayerId.value ?: return
        val playhead = _playheadMs.value
        val project = _currentProject.value ?: return
        val target = project.layers.firstOrNull { it.id == id } ?: return
        if (playhead <= target.startTimeMs + 250L || playhead >= target.endTimeMs - 250L) {
            _snackbarMessage.value = "Move playhead inside the selected clip to split."
            return
        }
        val firstPart = target.copy(
            endTimeMs = playhead,
            keyframes = target.keyframes.filter { it.timeMs <= playhead }
        )
        val secondPart = target.copy(
            id = UUID.randomUUID().toString(),
            startTimeMs = playhead,
            mediaTrimStartMs = target.mediaTrimStartMs + (playhead - target.startTimeMs),
            keyframes = target.keyframes.filter { it.timeMs >= playhead }
        )
        commitProjectChange { p ->
            p.copy(
                layers = p.layers.flatMap { if (it.id == id) listOf(firstPart, secondPart) else listOf(it) }
            )
        }
        _selectedLayerId.value = secondPart.id
    }

    fun deleteSelectedLayer() {
        val id = _selectedLayerId.value ?: return
        commitProjectChange { project ->
            project.copy(
                layers = project.layers.filterNot { it.id == id || it.targetLayerId == id }
            )
        }
        _selectedLayerId.value = _currentProject.value?.layers?.firstOrNull()?.id
        _isKeyframePanelOpen.value = false
        _isEffectSettingsOpen.value = false
        _activeKeyframeId.value = null
    }

    fun moveOrTrimLayer(layerId: String, newStartMs: Long, newEndMs: Long) {
        val safeStart = newStartMs.coerceAtLeast(0L)
        val safeEnd = newEndMs.coerceAtLeast(safeStart + 400L)
        commitProjectChange(recordUndo = true) { project ->
            val maxDur = maxOf(project.durationMs, safeEnd)
            project.copy(
                durationMs = maxDur,
                layers = project.layers.map { layer ->
                    if (layer.id == layerId) {
                        val delta = safeStart - layer.startTimeMs
                        val shiftedKfs = if (layer.endTimeMs - layer.startTimeMs == safeEnd - safeStart) {
                            layer.keyframes.map { it.copy(timeMs = (it.timeMs + delta).coerceIn(safeStart, safeEnd)) }
                        } else {
                            layer.keyframes.map { it.copy(timeMs = it.timeMs.coerceIn(safeStart, safeEnd)) }
                        }
                        layer.copy(startTimeMs = safeStart, endTimeMs = safeEnd, keyframes = shiftedKfs)
                    } else layer
                }
            )
        }
    }

    fun beginLayerTransformGesture() {
        if (gestureUndoBaseline == null) {
            gestureUndoBaseline = _currentProject.value
        }
    }

    fun endLayerTransformGesture() {
        val baseline = gestureUndoBaseline ?: return
        gestureUndoBaseline = null
        val current = _currentProject.value ?: return
        if (baseline != current) {
            if (undoStack.size >= 40) undoStack.removeFirst()
            undoStack.addLast(baseline)
            redoStack.clear()
            _canUndo.value = undoStack.isNotEmpty()
            _canRedo.value = false
            viewModelScope.launch { repository.saveProject(current) }
        }
    }

    fun dragLayerOnCanvas(dxPx: Float, dyPx: Float) {
        applyLayerTransformDelta(dxPx = dxPx, dyPx = dyPx, saveImmediately = true)
    }

    fun applyLayerTransformDelta(
        dxPx: Float = 0f,
        dyPx: Float = 0f,
        scaleMultiplier: Float = 1f,
        scaleXMultiplier: Float = 1f,
        scaleYMultiplier: Float = 1f,
        rotationDeltaDeg: Float = 0f,
        saveImmediately: Boolean = false
    ) {
        val id = _selectedLayerId.value ?: return
        val project = _currentProject.value ?: return
        val layer = project.layers.firstOrNull { it.id == id } ?: return
        if (layer.type == LayerType.EFFECT || layer.type == LayerType.AUDIO) return
        val activeKfId = _activeKeyframeId.value
        val playhead = _playheadMs.value

        fun mutateKf(kf: Keyframe): Keyframe = kf.copy(
            posX = (kf.posX + dxPx).coerceIn(-1200f, 1200f),
            posY = (kf.posY + dyPx).coerceIn(-1600f, 1600f),
            scale = (kf.scale * scaleMultiplier).coerceIn(0.01f, 10.0f),
            scaleX = (kf.scaleX * scaleXMultiplier).coerceIn(0.05f, 10.0f),
            scaleY = (kf.scaleY * scaleYMultiplier).coerceIn(0.05f, 10.0f),
            rotation = kf.rotation + rotationDeltaDeg
        )

        val updatedLayer = if (_isKeyframePanelOpen.value && activeKfId != null) {
            layer.copy(
                keyframes = layer.keyframes.map { kf -> if (kf.id == activeKfId) mutateKf(kf) else kf }
            )
        } else if (layer.keyframes.isNotEmpty()) {
            val near = layer.keyframes.firstOrNull { abs(it.timeMs - playhead) <= 150L }
            if (near != null) {
                layer.copy(
                    keyframes = layer.keyframes.map { if (it.id == near.id) mutateKf(it) else it }
                )
            } else {
                layer.copy(
                    basePosX = (layer.basePosX + dxPx).coerceIn(-1200f, 1200f),
                    basePosY = (layer.basePosY + dyPx).coerceIn(-1600f, 1600f),
                    baseScale = (layer.baseScale * scaleMultiplier).coerceIn(0.01f, 10.0f),
                    baseScaleX = (layer.baseScaleX * scaleXMultiplier).coerceIn(0.05f, 10.0f),
                    baseScaleY = (layer.baseScaleY * scaleYMultiplier).coerceIn(0.05f, 10.0f),
                    baseRotation = layer.baseRotation + rotationDeltaDeg
                )
            }
        } else {
            layer.copy(
                basePosX = (layer.basePosX + dxPx).coerceIn(-1200f, 1200f),
                basePosY = (layer.basePosY + dyPx).coerceIn(-1600f, 1600f),
                baseScale = (layer.baseScale * scaleMultiplier).coerceIn(0.01f, 10.0f),
                baseScaleX = (layer.baseScaleX * scaleXMultiplier).coerceIn(0.05f, 10.0f),
                baseScaleY = (layer.baseScaleY * scaleYMultiplier).coerceIn(0.05f, 10.0f),
                baseRotation = layer.baseRotation + rotationDeltaDeg
            )
        }

        val updatedProject = project.copy(
            layers = project.layers.map { if (it.id == id) updatedLayer else it },
            updatedAt = System.currentTimeMillis()
        )
        _currentProject.value = updatedProject
        if (saveImmediately) {
            viewModelScope.launch { repository.saveProject(updatedProject) }
        }
    }

    fun setSelectedLayerTransform(
        scale: Float? = null,
        scaleX: Float? = null,
        scaleY: Float? = null,
        posX: Float? = null,
        posY: Float? = null,
        rotation: Float? = null,
        recordUndo: Boolean = false
    ) {
        val id = _selectedLayerId.value ?: return
        val playhead = _playheadMs.value
        val activeKfId = _activeKeyframeId.value
        commitProjectChange(recordUndo = recordUndo) { project ->
            project.copy(
                layers = project.layers.map { layer ->
                    if (layer.id != id) layer
                    else {
                        val targetKf = if (_isKeyframePanelOpen.value && activeKfId != null) {
                            layer.keyframes.firstOrNull { it.id == activeKfId }
                        } else {
                            layer.keyframes.firstOrNull { abs(it.timeMs - playhead) <= 150L }
                        }
                        if (targetKf != null) {
                            layer.copy(
                                keyframes = layer.keyframes.map { kf ->
                                    if (kf.id == targetKf.id) {
                                        kf.copy(
                                            scale = (scale ?: kf.scale).coerceIn(0.01f, 10.0f),
                                            scaleX = (scaleX ?: kf.scaleX).coerceIn(0.05f, 10.0f),
                                            scaleY = (scaleY ?: kf.scaleY).coerceIn(0.05f, 10.0f),
                                            posX = (posX ?: kf.posX).coerceIn(-1200f, 1200f),
                                            posY = (posY ?: kf.posY).coerceIn(-1600f, 1600f),
                                            rotation = rotation ?: kf.rotation
                                        )
                                    } else kf
                                }
                            )
                        } else {
                            layer.copy(
                                baseScale = (scale ?: layer.baseScale).coerceIn(0.01f, 10.0f),
                                baseScaleX = (scaleX ?: layer.baseScaleX).coerceIn(0.05f, 10.0f),
                                baseScaleY = (scaleY ?: layer.baseScaleY).coerceIn(0.05f, 10.0f),
                                basePosX = (posX ?: layer.basePosX).coerceIn(-1200f, 1200f),
                                basePosY = (posY ?: layer.basePosY).coerceIn(-1600f, 1600f),
                                baseRotation = rotation ?: layer.baseRotation
                            )
                        }
                    }
                }
            )
        }
    }

    fun resetSelectedLayerTransform() {
        setSelectedLayerTransform(
            scale = 1.0f,
            scaleX = 1.0f,
            scaleY = 1.0f,
            posX = 0f,
            posY = 0f,
            rotation = 0f,
            recordUndo = true
        )
        _snackbarMessage.value = "Layer transform reset"
    }

    // Phase 4: Keyframe button adds ONE keyframe at playhead & opens panel automatically
    fun onKeyframeButtonClicked() {
        val project = _currentProject.value ?: return
        val layerId = _selectedLayerId.value ?: project.layers.firstOrNull()?.id
        if (layerId == null) {
            _snackbarMessage.value = "Add or select a layer first."
            return
        }
        _selectedLayerId.value = layerId
        _isEffectSettingsOpen.value = false
        _isLayerPropertiesOpen.value = false
        val layer = project.layers.firstOrNull { it.id == layerId } ?: return
        val playhead = _playheadMs.value.coerceIn(layer.startTimeMs, layer.endTimeMs)
        _playheadMs.value = playhead

        val existingNear = layer.keyframes.firstOrNull { abs(it.timeMs - playhead) <= 80L }
        if (existingNear != null) {
            _playheadMs.value = existingNear.timeMs
            _activeKeyframeId.value = existingNear.id
            _isKeyframePanelOpen.value = true
            return
        }

        val evaluated = KeyframeInterpolator.evaluate(layer, playhead)
        val newKf = Keyframe(
            timeMs = playhead,
            posX = evaluated.posX,
            posY = evaluated.posY,
            scale = evaluated.scale,
            scaleX = evaluated.scaleX,
            scaleY = evaluated.scaleY,
            rotation = evaluated.rotation,
            opacity = evaluated.opacity,
            colorHex = evaluated.colorHex,
            rotX = evaluated.rotX,
            rotY = evaluated.rotY,
            depthZ = evaluated.depthZ,
            fov = evaluated.fov,
            easing = EasingType.EASE_OUT
        )

        commitProjectChange { p ->
            p.copy(
                layers = p.layers.map { l ->
                    if (l.id == layerId) {
                        l.copy(keyframes = (l.keyframes + newKf).sortedBy { it.timeMs })
                    } else l
                }
            )
        }
        _activeKeyframeId.value = newKf.id
        _isKeyframePanelOpen.value = true
    }

    fun selectKeyframeDiamond(layerId: String, keyframeId: String) {
        val project = _currentProject.value ?: return
        val layer = project.layers.firstOrNull { it.id == layerId } ?: return
        val kf = layer.keyframes.firstOrNull { it.id == keyframeId } ?: return
        _selectedLayerId.value = layerId
        _playheadMs.value = kf.timeMs
        _activeKeyframeId.value = kf.id
        _isEffectSettingsOpen.value = false
        _isKeyframePanelOpen.value = true
    }

    fun closeKeyframePanel() {
        _isKeyframePanelOpen.value = false
    }

    fun navigateKeyframe(direction: Int) {
        val project = _currentProject.value ?: return
        val layerId = _selectedLayerId.value ?: return
        val layer = project.layers.firstOrNull { it.id == layerId } ?: return
        val sorted = layer.keyframes.sortedBy { it.timeMs }
        if (sorted.isEmpty()) return

        val curIdx = sorted.indexOfFirst { it.id == _activeKeyframeId.value }
        val nextIdx = if (curIdx == -1) 0 else (curIdx + direction).coerceIn(0, sorted.lastIndex)
        val target = sorted[nextIdx]
        _activeKeyframeId.value = target.id
        _playheadMs.value = target.timeMs
    }

    fun updateActiveKeyframe(transform: (Keyframe) -> Keyframe) {
        val layerId = _selectedLayerId.value ?: return
        val kfId = _activeKeyframeId.value ?: return
        val layer = _currentProject.value?.layers?.firstOrNull { it.id == layerId } ?: return
        val activeKf = layer.keyframes.firstOrNull { it.id == kfId } ?: return
        if (abs(_playheadMs.value - activeKf.timeMs) > 80L) {
            _playheadMs.value = activeKf.timeMs
        }
        commitProjectChange(recordUndo = false) { project ->
            project.copy(
                layers = project.layers.map { l ->
                    if (l.id == layerId) {
                        l.copy(
                            keyframes = l.keyframes.map { kf ->
                                if (kf.id == kfId) transform(kf) else kf
                            }
                        )
                    } else l
                }
            )
        }
    }

    fun deleteActiveKeyframe() {
        val layerId = _selectedLayerId.value ?: return
        val kfId = _activeKeyframeId.value ?: return
        commitProjectChange { project ->
            project.copy(
                layers = project.layers.map { l ->
                    if (l.id == layerId) {
                        l.copy(keyframes = l.keyframes.filterNot { it.id == kfId })
                    } else l
                }
            )
        }
        val remaining = _currentProject.value?.layers?.firstOrNull { it.id == layerId }?.keyframes
        val nextKf = remaining?.firstOrNull()
        _activeKeyframeId.value = nextKf?.id
        if (nextKf != null) {
            _playheadMs.value = nextKf.timeMs
        } else {
            _isKeyframePanelOpen.value = false
        }
    }

    fun saveSelectedLayerAnimation(
        name: String,
        categoryOverride: SavedLibraryCategory? = null
    ) {
        val project = _currentProject.value ?: return
        val layerId = _selectedLayerId.value ?: project.layers.firstOrNull()?.id ?: return
        val layer = project.layers.firstOrNull { it.id == layerId } ?: return
        if (layer.keyframes.isEmpty() && layer.effects.isEmpty()) {
            _snackbarMessage.value = "Add at least one keyframe or effect before saving."
            return
        }
        val normalized = layer.keyframes.sortedBy { it.timeMs }.map { kf ->
            kf.copy(
                id = UUID.randomUUID().toString(),
                timeMs = (kf.timeMs - layer.startTimeMs).coerceAtLeast(0L)
            )
        }
        val spanMs = (layer.endTimeMs - layer.startTimeMs).coerceAtLeast(1000L)
        val clipEffects = project.layers
            .filter { it.type == LayerType.EFFECT && it.targetLayerId == layer.id }
            .flatMap { it.effects }
        val allEffects = (layer.effects + clipEffects).distinctBy { it.id }

        val resolvedCategory = categoryOverride ?: when {
            layer.type == LayerType.CAMERA_3D || layer.type == LayerType.CAMERA_2D -> SavedLibraryCategory.MOTION
            allEffects.isNotEmpty() && normalized.isEmpty() -> SavedLibraryCategory.RECIPES
            else -> SavedLibraryCategory.ANIMATIONS
        }

        viewModelScope.launch {
            repository.saveAnimation(
                SavedAnimation(
                    name = name.ifBlank { "Custom Animation" },
                    keyframes = normalized,
                    category = resolvedCategory,
                    isImported = false,
                    effects = allEffects,
                    durationMs = spanMs,
                    sourceLayerType = layer.type
                )
            )
            _snackbarMessage.value = "Saved \"$name\" to My Library"
        }
    }

    fun applySavedAnimationToSelectedLayer(
        animation: SavedAnimation,
        fitToClip: Boolean = false
    ) {
        val project = _currentProject.value ?: return
        val targetLayer = if (animation.category == SavedLibraryCategory.MOTION ||
            animation.sourceLayerType == LayerType.CAMERA_3D ||
            animation.sourceLayerType == LayerType.CAMERA_2D
        ) {
            if (project.is3DWorkspace) {
                project.layers.firstOrNull { it.type == LayerType.CAMERA_3D }
            } else {
                project.layers.firstOrNull { it.type == LayerType.CAMERA_2D }
                    ?: project.layers.firstOrNull { it.id == _selectedLayerId.value }
            }
        } else {
            project.layers.firstOrNull { it.id == _selectedLayerId.value && it.type != LayerType.AUDIO && it.type != LayerType.EFFECT }
                ?: project.layers.firstOrNull { it.type != LayerType.AUDIO && it.type != LayerType.EFFECT }
        } ?: run {
            _snackbarMessage.value = "Open a project and select a layer first."
            return
        }

        val clipDur = (targetLayer.endTimeMs - targetLayer.startTimeMs).coerceAtLeast(400L)
        val savedSpan = animation.keyframes.maxOfOrNull { it.timeMs }?.coerceAtLeast(1L)
            ?: animation.durationMs.coerceAtLeast(1L)

        commitProjectChange { proj ->
            proj.copy(
                layers = proj.layers.map { layer ->
                    if (layer.id != targetLayer.id) layer
                    else {
                        val remapped = animation.keyframes.map { kf ->
                            val scaledOffset = if (fitToClip && savedSpan > 0L) {
                                ((kf.timeMs.toFloat() / savedSpan.toFloat()) * clipDur).toLong()
                            } else {
                                kf.timeMs
                            }
                            kf.copy(
                                id = UUID.randomUUID().toString(),
                                timeMs = (layer.startTimeMs + scaledOffset).coerceIn(layer.startTimeMs, layer.endTimeMs)
                            )
                        }
                        val mergedEffects = (layer.effects + animation.effects.map { it.copy(id = UUID.randomUUID().toString()) })
                            .distinctBy { it.effectId }
                        layer.copy(
                            keyframes = if (remapped.isNotEmpty()) remapped else layer.keyframes,
                            effects = mergedEffects
                        )
                    }
                }
            )
        }
        _recentlyImportedAnimation.value = null
        _snackbarMessage.value = "Applied \"${animation.name}\" to ${targetLayer.name}"
    }

    fun duplicateSavedAnimation(animation: SavedAnimation) {
        viewModelScope.launch {
            repository.saveAnimation(
                animation.copy(
                    id = UUID.randomUUID().toString(),
                    name = "${animation.name} copy",
                    createdAt = System.currentTimeMillis()
                )
            )
            _snackbarMessage.value = "Duplicated \"${animation.name}\""
        }
    }

    fun renameSavedAnimation(id: String, newName: String) {
        if (newName.isBlank()) return
        viewModelScope.launch { repository.renameSavedAnimation(id, newName.trim()) }
    }

    fun deleteSavedAnimation(id: String) {
        viewModelScope.launch { repository.deleteSavedAnimation(id) }
    }

    fun exportSavedAnimationsToFile(items: List<SavedAnimation>): File? {
        if (items.isEmpty()) return null
        val json = repository.encodeMcAnimJson(items)
        val safeBase = (items.first().name.replace(Regex("[^A-Za-z0-9_-]"), "_").take(24)).ifBlank { "motion_craft" }
        val outFile = File(getApplication<Application>().cacheDir, "${safeBase}.mcanim")
        outFile.writeText(json)
        return outFile
    }

    fun importMcAnimFromUri(uri: Uri) {
        viewModelScope.launch {
            val content = runCatching {
                getApplication<Application>().contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()
            if (content == null) {
                _snackbarMessage.value = "Could not read selected .mcanim file."
                return@launch
            }
            importMcAnimJsonText(content)
        }
    }

    fun importMcAnimJsonText(rawJson: String) {
        val parsed = repository.parseMcAnimJson(rawJson)
        if (parsed.isNullOrEmpty()) {
            _snackbarMessage.value = "Invalid .mcanim animation file."
            return
        }
        val existingNames = savedAnimations.value.map { it.name.lowercase() }.toSet()
        val conflicts = parsed.filter { it.name.lowercase() in existingNames }.map { it.name }
        if (conflicts.isNotEmpty()) {
            _pendingImportConflict.value = McAnimImportConflict(parsed, conflicts)
        } else {
            finalizeMcAnimImport(parsed, replaceExisting = false)
        }
    }

    fun resolveMcAnimImportConflict(replaceExisting: Boolean) {
        val pending = _pendingImportConflict.value ?: return
        _pendingImportConflict.value = null
        finalizeMcAnimImport(pending.incomingItems, replaceExisting = replaceExisting)
    }

    fun dismissMcAnimImportConflict() {
        _pendingImportConflict.value = null
    }

    fun dismissImportedBanner() {
        _recentlyImportedAnimation.value = null
    }

    private fun finalizeMcAnimImport(items: List<SavedAnimation>, replaceExisting: Boolean) {
        viewModelScope.launch {
            val existingByName = savedAnimations.value.associateBy { it.name.lowercase() }
            var lastSaved: SavedAnimation? = null
            for (item in items) {
                val match = existingByName[item.name.lowercase()]
                val finalItem = if (match != null && replaceExisting) {
                    item.copy(id = match.id, isImported = true, createdAt = System.currentTimeMillis())
                } else if (match != null) {
                    item.copy(
                        id = UUID.randomUUID().toString(),
                        name = "${item.name} (Imported)",
                        isImported = true,
                        createdAt = System.currentTimeMillis()
                    )
                } else {
                    item.copy(
                        id = UUID.randomUUID().toString(),
                        isImported = true,
                        createdAt = System.currentTimeMillis()
                    )
                }
                repository.saveAnimation(finalItem)
                lastSaved = finalItem
            }
            _recentlyImportedAnimation.value = lastSaved
            if (lastSaved != null) {
                _snackbarMessage.value = "Imported '${lastSaved.name}'"
            }
        }
    }

    // Fix 5: Graph Editor curve & speed ramp helpers
    fun copyMotionFromSelectedLayer() {
        val layer = _currentProject.value?.layers?.firstOrNull { it.id == _selectedLayerId.value } ?: return
        if (layer.keyframes.isEmpty()) {
            _snackbarMessage.value = "No keyframes to copy on ${layer.name}"
            return
        }
        val normalized = layer.keyframes.sortedBy { it.timeMs }.map { kf ->
            kf.copy(timeMs = (kf.timeMs - layer.startTimeMs).coerceAtLeast(0L))
        }
        _copiedMotionKeyframes.value = normalized
        _snackbarMessage.value = "Copied ${normalized.size} keyframe(s)"
    }

    fun pasteMotionToSelectedLayer() {
        val copied = _copiedMotionKeyframes.value
        if (copied.isEmpty()) {
            _snackbarMessage.value = "Copy motion from a layer first."
            return
        }
        val layerId = _selectedLayerId.value ?: return
        commitProjectChange { project ->
            project.copy(
                layers = project.layers.map { l ->
                    if (l.id != layerId) l
                    else {
                        val pasted = copied.map { kf ->
                            kf.copy(
                                id = UUID.randomUUID().toString(),
                                timeMs = (l.startTimeMs + kf.timeMs).coerceIn(l.startTimeMs, l.endTimeMs)
                            )
                        }
                        l.copy(keyframes = pasted)
                    }
                }
            )
        }
        _snackbarMessage.value = "Pasted ${copied.size} keyframe(s)"
    }

    fun updateLayerKeyframeById(layerId: String, kfId: String, transform: (Keyframe) -> Keyframe) {
        commitProjectChange(recordUndo = false) { project ->
            project.copy(
                layers = project.layers.map { l ->
                    if (l.id != layerId) l
                    else l.copy(
                        keyframes = l.keyframes.map { kf -> if (kf.id == kfId) transform(kf) else kf }
                            .sortedBy { it.timeMs }
                    )
                }
            )
        }
    }

    fun addGraphKeyframeAtTime(layerId: String, timeMs: Long) {
        val project = _currentProject.value ?: return
        val layer = project.layers.firstOrNull { it.id == layerId } ?: return
        val clamped = timeMs.coerceIn(layer.startTimeMs, layer.endTimeMs)
        val existingNear = layer.keyframes.firstOrNull { abs(it.timeMs - clamped) <= 75L }
        if (existingNear != null) {
            _activeKeyframeId.value = existingNear.id
            _playheadMs.value = existingNear.timeMs
            return
        }
        val eval = KeyframeInterpolator.evaluate(layer, clamped)
        val newKf = Keyframe(
            timeMs = clamped,
            posX = eval.posX,
            posY = eval.posY,
            scale = eval.scale,
            scaleX = eval.scaleX,
            scaleY = eval.scaleY,
            rotation = eval.rotation,
            opacity = eval.opacity,
            colorHex = eval.colorHex,
            rotX = eval.rotX,
            rotY = eval.rotY,
            depthZ = eval.depthZ,
            fov = eval.fov
        )
        commitProjectChange { p ->
            p.copy(
                layers = p.layers.map { l ->
                    if (l.id == layerId) l.copy(keyframes = (l.keyframes + newKf).sortedBy { it.timeMs }) else l
                }
            )
        }
        _activeKeyframeId.value = newKf.id
        _playheadMs.value = clamped
    }

    // Fix 6: Multi-layer Mask management
    fun addMaskToSelectedLayer(shapeType: MaskShapeType = MaskShapeType.RECT): LayerMask? {
        val layerId = _selectedLayerId.value ?: return null
        val layer = _currentProject.value?.layers?.firstOrNull { it.id == layerId } ?: return null
        val nextNum = layer.masks.size + 1
        val newMask = LayerMask(
            name = "Mask $nextNum",
            shapeType = shapeType,
            points = defaultMaskPoints(shapeType)
        )
        commitProjectChange { project ->
            project.copy(
                layers = project.layers.map { l ->
                    if (l.id == layerId) l.copy(masks = l.masks + newMask) else l
                }
            )
        }
        return newMask
    }

    fun updateMaskOnSelectedLayer(maskId: String, transform: (LayerMask) -> LayerMask) {
        val layerId = _selectedLayerId.value ?: return
        commitProjectChange(recordUndo = false) { project ->
            project.copy(
                layers = project.layers.map { l ->
                    if (l.id != layerId) l
                    else l.copy(masks = l.masks.map { m -> if (m.id == maskId) transform(m) else m })
                }
            )
        }
    }

    fun removeMaskFromSelectedLayer(maskId: String) {
        val layerId = _selectedLayerId.value ?: return
        commitProjectChange { project ->
            project.copy(
                layers = project.layers.map { l ->
                    if (l.id != layerId) l
                    else l.copy(masks = l.masks.filterNot { it.id == maskId })
                }
            )
        }
    }

    fun animateMaskPathAtPlayhead(maskId: String) {
        val layerId = _selectedLayerId.value ?: return
        val playhead = _playheadMs.value
        commitProjectChange { project ->
            project.copy(
                layers = project.layers.map { l ->
                    if (l.id != layerId) l
                    else l.copy(
                        masks = l.masks.map { m ->
                            if (m.id != maskId) m
                            else {
                                val existing = m.pathKeyframes.firstOrNull { abs(it.timeMs - playhead) <= 80L }
                                val updatedKfs = if (existing != null) {
                                    m.pathKeyframes.map { kf ->
                                        if (kf.id == existing.id) kf.copy(points = m.points) else kf
                                    }
                                } else {
                                    (m.pathKeyframes + MaskKeyframe(timeMs = playhead, points = m.points))
                                        .sortedBy { it.timeMs }
                                }
                                m.copy(pathKeyframes = updatedKfs)
                            }
                        }
                    )
                }
            )
        }
        _snackbarMessage.value = "Mask path keyframe saved"
    }

    // Step 8A–8F: Context-aware Effects opening & Effects track creation
    fun prepareEffectsForContext(forceSection: EffectSection? = null) {
        val project = _currentProject.value
        val cutPair = _selectedCutPair.value
        if (forceSection != null) {
            _effectsInitialSection.value = forceSection
            val selected = project?.layers?.firstOrNull { it.id == _selectedLayerId.value }
            _effectsContextBanner.value = EffectsContextInfo(
                targetLabel = if (selected != null) "Applying to: ${layerTypeLabel(selected)} \"${selected.name}\"" else "Applying to project",
                reason = "Opened on ${forceSection.title} effects.",
                isTransitionCut = forceSection == EffectSection.TRANSITIONS
            )
            return
        }

        if (cutPair != null && project != null) {
            val c1 = project.layers.firstOrNull { it.id == cutPair.first }
            val c2 = project.layers.firstOrNull { it.id == cutPair.second }
            if (c1 != null && c2 != null) {
                _effectsInitialSection.value = EffectSection.TRANSITIONS
                _effectsContextBanner.value = EffectsContextInfo(
                    targetLabel = "Between: ${c1.name} → ${c2.name}",
                    reason = "Opened on Transitions because a cut point between two clips is selected.",
                    isTransitionCut = true
                )
                return
            }
        }

        val selected = project?.layers?.firstOrNull { it.id == _selectedLayerId.value }
            ?: project?.layers?.firstOrNull { it.type != LayerType.AUDIO }

        if (selected == null) {
            _effectsInitialSection.value = EffectSection.VIDEO
            _effectsContextBanner.value = EffectsContextInfo(
                targetLabel = "No active layer",
                reason = "Add a clip or layer first, or browse all 1,000 effects."
            )
            return
        }

        val has3DEffect = selected.effects.any { eff ->
            EffectsCatalog.findById(eff.effectId)?.section == EffectSection.THREE_D
        }
        val (section, reason) = when {
            selected.type == LayerType.TEXT ->
                EffectSection.TEXT to "Opened on Text effects because a text layer is selected."
            selected.type == LayerType.CAMERA_3D ->
                EffectSection.CAMERA to "Opened on Camera effects because a 3D camera layer is selected."
            selected.type == LayerType.CAMERA_2D ->
                EffectSection.CAMERA to "Opened on Camera effects because a 2D camera layer is selected."
            has3DEffect || (selected.type == LayerType.EFFECT && selected.effects.firstOrNull()?.let {
                EffectsCatalog.findById(it.effectId)?.section == EffectSection.THREE_D
            } == true) ->
                EffectSection.THREE_D to "Opened on 3D effects because a 3D or Make 3D layer is selected."
            else ->
                EffectSection.VIDEO to "Opened on Video effects because a visual layer is selected."
        }
        _effectsInitialSection.value = section
        _effectsContextBanner.value = EffectsContextInfo(
            targetLabel = "Applying to: ${layerTypeLabel(selected)} \"${selected.name}\"",
            reason = reason
        )
    }

    private fun layerTypeLabel(layer: EditorLayer): String = when (layer.type) {
        LayerType.TEXT -> "Text layer"
        LayerType.CAMERA_3D -> "3D Camera"
        LayerType.CAMERA_2D -> "2D Camera"
        LayerType.VIDEO -> "Video clip"
        LayerType.IMAGE -> "Image layer"
        LayerType.SHAPE -> "Shape layer"
        LayerType.EFFECT -> "Effect clip"
        LayerType.AUDIO -> "Audio clip"
    }

    fun make3DQuickAction() {
        val rasterExtrude = EffectsCatalog.findById("3d_convert_raster_extrude_soft") ?: return
        applyEffectFromLibrary(rasterExtrude)
    }

    fun applyEffectFromLibrary(effect: EffectDefinition) {
        val project = _currentProject.value ?: return
        viewModelScope.launch { repository.recordRecentEffect(effect.id) }

        val cutPair = _selectedCutPair.value
        val appliedEffect = AppliedEffect(
            effectId = effect.id,
            intensity = effect.defaultIntensity,
            speed = effect.defaultSpeed,
            extrusionDepth = if (effect.supportsExtrusion) effect.defaultExtrusionDepth else 0f
        )

        val currentSelected = project.layers.firstOrNull { it.id == _selectedLayerId.value }
        val targetLayer: EditorLayer? = when {
            effect.section == EffectSection.CAMERA -> {
                if (project.is3DWorkspace) {
                    project.layers.firstOrNull { it.type == LayerType.CAMERA_3D } ?: run {
                        enter3DCameraWorkspaceOneTap()
                        _currentProject.value?.layers?.firstOrNull { it.type == LayerType.CAMERA_3D }
                    }
                } else {
                    project.layers.firstOrNull { it.type == LayerType.CAMERA_2D } ?: run {
                        addOrSelect2DCameraLayer()
                    }
                }
            }
            currentSelected?.type == LayerType.EFFECT -> {
                project.layers.firstOrNull { it.id == currentSelected.targetLayerId }
                    ?: project.layers.firstOrNull { it.type != LayerType.AUDIO && it.type != LayerType.EFFECT }
            }
            currentSelected != null && currentSelected.type != LayerType.AUDIO -> currentSelected
            else -> project.layers.firstOrNull { it.type != LayerType.AUDIO && it.type != LayerType.EFFECT }
        }

        val freshProject = _currentProject.value ?: return
        val nextTrack = (freshProject.layers.maxOfOrNull { it.trackIndex } ?: -1) + 1

        val (startMs, endMs, secId) = if (effect.section == EffectSection.TRANSITIONS && cutPair != null) {
            val c1 = freshProject.layers.firstOrNull { it.id == cutPair.first }
            val cutAt = c1?.endTimeMs ?: _playheadMs.value
            val halfDur = 750L
            Triple((cutAt - halfDur).coerceAtLeast(0L), cutAt + halfDur, cutPair.second)
        } else if (targetLayer != null) {
            Triple(targetLayer.startTimeMs, targetLayer.endTimeMs, null)
        } else {
            val s = _playheadMs.value
            Triple(s, s + 3000L, null)
        }

        val effectClip = EditorLayer(
            name = effect.name,
            type = LayerType.EFFECT,
            trackIndex = nextTrack,
            startTimeMs = startMs,
            endTimeMs = endMs,
            is3DOnlyLayer = freshProject.is3DWorkspace && targetLayer?.is3DOnlyLayer == true,
            targetLayerId = targetLayer?.id ?: cutPair?.first,
            secondaryLayerId = secId,
            effects = listOf(appliedEffect)
        )

        addLayer(effectClip)
        _isKeyframePanelOpen.value = false
        _isEffectSettingsOpen.value = true
        _snackbarMessage.value = "Applied ${effect.name}"
    }

    fun updateActiveEffectSettings(
        effectLayerId: String,
        transform: (AppliedEffect) -> AppliedEffect
    ) {
        commitProjectChange(recordUndo = false) { project ->
            project.copy(
                layers = project.layers.map { layer ->
                    if (layer.id == effectLayerId && layer.type == LayerType.EFFECT) {
                        layer.copy(effects = layer.effects.map(transform))
                    } else layer
                }
            )
        }
    }

    fun toggleFavoriteEffect(effectId: String) {
        viewModelScope.launch { repository.toggleFavoriteEffect(effectId) }
    }

    fun saveCurrentTargetEffectsAsRecipe(name: String) {
        val project = _currentProject.value ?: return
        val sel = project.layers.firstOrNull { it.id == _selectedLayerId.value }
        val activeIds = when {
            sel?.type == LayerType.EFFECT -> sel.effects.map { it.effectId }
            sel != null -> {
                val clipIds = project.layers
                    .filter { it.type == LayerType.EFFECT && it.targetLayerId == sel.id }
                    .flatMap { it.effects.map { e -> e.effectId } }
                (sel.effects.map { it.effectId } + clipIds).distinct()
            }
            else -> emptyList()
        }
        if (activeIds.isEmpty()) {
            _snackbarMessage.value = "Apply at least one effect to save a recipe."
            return
        }
        viewModelScope.launch {
            repository.saveEffectRecipe(EffectRecipe(name = name.ifBlank { "My Recipe" }, effectIds = activeIds))
            _snackbarMessage.value = "Saved recipe \"$name\""
        }
    }

    fun applyEffectRecipe(recipe: EffectRecipe) {
        recipe.effectIds.forEach { id ->
            EffectsCatalog.findById(id)?.let { applyEffectFromLibrary(it) }
        }
        _snackbarMessage.value = "Applied recipe \"${recipe.name}\""
    }

    fun deleteEffectRecipe(recipeId: String) {
        viewModelScope.launch { repository.deleteEffectRecipe(recipeId) }
    }

    fun toggleEffectOnSelectedLayer(effectId: String, supportsExtrusion: Boolean = false) {
        EffectsCatalog.findById(effectId)?.let { applyEffectFromLibrary(it) }
    }

    fun updateEffectParams(effectId: String, intensity: Float, speed: Float, extrusionDepth: Float) {
        val layerId = _selectedLayerId.value ?: return
        commitProjectChange { project ->
            project.copy(
                layers = project.layers.map { layer ->
                    if (layer.id == layerId) {
                        layer.copy(
                            effects = layer.effects.map { eff ->
                                if (eff.effectId == effectId) {
                                    eff.copy(intensity = intensity, speed = speed, extrusionDepth = extrusionDepth)
                                } else eff
                            }
                        )
                    } else layer
                }
            )
        }
    }

    fun updateLayer3DRotation(rotX: Float, rotY: Float) {
        val layerId = _selectedLayerId.value ?: return
        commitProjectChange { project ->
            project.copy(
                layers = project.layers.map { layer ->
                    if (layer.id == layerId) layer.copy(baseRotX = rotX, baseRotY = rotY) else layer
                }
            )
        }
    }

    fun undo() {
        val prev = undoStack.removeLastOrNull() ?: return
        _currentProject.value?.let { redoStack.addLast(it) }
        _currentProject.value = prev
        _canUndo.value = undoStack.isNotEmpty()
        _canRedo.value = redoStack.isNotEmpty()
        viewModelScope.launch { repository.saveProject(prev) }
    }

    fun redo() {
        val next = redoStack.removeLastOrNull() ?: return
        _currentProject.value?.let { undoStack.addLast(it) }
        _currentProject.value = next
        _canUndo.value = undoStack.isNotEmpty()
        _canRedo.value = redoStack.isNotEmpty()
        viewModelScope.launch { repository.saveProject(next) }
    }

    private fun commitProjectChange(recordUndo: Boolean = true, transform: (MotionProject) -> MotionProject) {
        val current = _currentProject.value ?: return
        val updated = transform(current).copy(updatedAt = System.currentTimeMillis())
        if (recordUndo) {
            if (undoStack.size >= 40) undoStack.removeFirst()
            undoStack.addLast(current)
            redoStack.clear()
            _canUndo.value = undoStack.isNotEmpty()
            _canRedo.value = false
        }
        _currentProject.value = updated
        viewModelScope.launch { repository.saveProject(updated) }
    }

    // Sound Library management
    fun createSoundFolder(name: String) {
        if (name.isBlank()) return
        viewModelScope.launch { repository.createSoundFolder(name.trim()) }
    }

    fun deleteSoundFolder(folderId: String) {
        viewModelScope.launch { repository.deleteSoundFolder(folderId) }
    }

    fun importSoundIntoFolder(folderId: String, uri: Uri) {
        viewModelScope.launch {
            val info = mediaHelper.importMediaUri(uri, isVideoHint = false)
            if (info == null) {
                _snackbarMessage.value = "Failed to import sound file."
                return@launch
            }
            repository.addSoundClip(
                SoundClip(
                    folderId = folderId,
                    name = info.displayName,
                    uri = info.localPath,
                    durationMs = info.durationMs
                )
            )
            _snackbarMessage.value = "Imported \"${info.displayName}\""
        }
    }

    fun deleteSoundClip(clipId: String) {
        viewModelScope.launch { repository.deleteSoundClip(clipId) }
    }

    fun updatePerformanceSettings(settings: PerformanceSettings) {
        viewModelScope.launch {
            repository.updatePerformanceSettings(settings)
            if (settings.previewQuality == PreviewQuality.LOW) {
                mediaHelper.clearCache()
            }
        }
    }

    // Export MP4
    fun startExport(
        resolution: ExportResolution,
        fps: Int,
        codec: ExportCodec,
        quality: ExportQuality
    ) {
        val project = _currentProject.value ?: return
        stopPlayback()
        exportJob?.cancel()
        exportJob = viewModelScope.launch {
            _exportStatus.value = ExportStatus.Exporting(0f, "Preparing ${resolution.label} ${fps}fps ${codec.label} encoder...")
            val result = VideoExporter.exportProject(
                context = getApplication(),
                project = project,
                resolution = resolution,
                fps = fps,
                codec = codec,
                quality = quality,
                mediaHelper = mediaHelper,
                onProgress = { p, msg ->
                    _exportStatus.value = ExportStatus.Exporting(p, msg)
                }
            )
            _exportStatus.value = result
        }
    }

    fun cancelExport() {
        exportJob?.cancel()
        exportJob = null
        _exportStatus.value = ExportStatus.Idle
    }

    fun resetExportStatus() {
        _exportStatus.value = ExportStatus.Idle
    }

    override fun onCleared() {
        super.onCleared()
        stopPlayback()
        mediaHelper.clearCache()
    }
}
