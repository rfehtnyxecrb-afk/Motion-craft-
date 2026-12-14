package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Animation
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RoundedCorner
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.Vignette
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.CameraViewPreset
import com.example.model.LayerType
import com.example.model.ShapeKind
import com.example.ui.MotionCraftViewModel
import com.example.ui.components.Camera3DViewport
import com.example.ui.components.EffectSettingsPanel
import com.example.ui.components.KeyframePanel
import com.example.ui.components.LayerTransformPanel
import com.example.ui.components.PreviewCanvas
import com.example.ui.components.TextEditorSheetContent
import com.example.ui.components.TimelineSection
import com.example.ui.theme.McBlack
import com.example.ui.theme.McObsidian
import com.example.ui.theme.McPurpleDeep
import com.example.ui.theme.McPurpleLight
import com.example.ui.theme.McPurpleVibrant
import com.example.ui.theme.McSilver
import com.example.ui.theme.McSilverMuted
import com.example.ui.theme.McSurface
import com.example.ui.theme.McSurfaceBorder
import com.example.ui.theme.McSurfaceElevated
import com.example.ui.theme.McWhite

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(
    viewModel: MotionCraftViewModel,
    onBack: () -> Unit,
    onOpenExport: () -> Unit,
    onOpenCamera3D: () -> Unit,
    onOpenCamera2D: () -> Unit = {},
    onOpenEffects: () -> Unit,
    onOpenLibrary: () -> Unit = {},
    onOpenGraph: () -> Unit = {},
    onOpenMask: () -> Unit = {}
) {
    val project by viewModel.currentProject.collectAsStateWithLifecycle()
    val selectedLayerId by viewModel.selectedLayerId.collectAsStateWithLifecycle()
    val playheadMs by viewModel.playheadMs.collectAsStateWithLifecycle()
    val isPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()
    val isKeyframePanelOpen by viewModel.isKeyframePanelOpen.collectAsStateWithLifecycle()
    val isEffectSettingsOpen by viewModel.isEffectSettingsOpen.collectAsStateWithLifecycle()
    val isLayerPropertiesOpen by viewModel.isLayerPropertiesOpen.collectAsStateWithLifecycle()
    val activeKeyframeId by viewModel.activeKeyframeId.collectAsStateWithLifecycle()
    val timelineZoom by viewModel.timelineZoom.collectAsStateWithLifecycle()
    val canUndo by viewModel.canUndo.collectAsStateWithLifecycle()
    val canRedo by viewModel.canRedo.collectAsStateWithLifecycle()
    val autoKey3D by viewModel.cameraAutoKey.collectAsStateWithLifecycle()
    val perfSettings by viewModel.performanceSettings.collectAsStateWithLifecycle()
    val savedAnimations by viewModel.savedAnimations.collectAsStateWithLifecycle()
    val soundClips by viewModel.allSoundClips.collectAsStateWithLifecycle()

    var showRenameProject by remember { mutableStateOf(false) }
    var showMediaSheet by remember { mutableStateOf(false) }
    var showShapesSheet by remember { mutableStateOf(false) }
    var showTextSheet by remember { mutableStateOf(false) }
    var editingExistingText by remember { mutableStateOf(false) }
    var showAudioSheet by remember { mutableStateOf(false) }
    var showApplyAnimSheet by remember { mutableStateOf(false) }
    var showFullscreenPreview by remember { mutableStateOf(false) }
    var viewPreset3D by remember { mutableStateOf(CameraViewPreset.PERSP) }
    var throughCam3D by remember { mutableStateOf(false) }

    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.importMediaUri(uri, isVideo = true)
    }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.importMediaUri(uri, isVideo = false)
    }

    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importAudioUri(uri)
    }

    BackHandler {
        when {
            showFullscreenPreview -> showFullscreenPreview = false
            isKeyframePanelOpen -> viewModel.closeKeyframePanel()
            isEffectSettingsOpen -> viewModel.closeEffectSettings()
            isLayerPropertiesOpen -> viewModel.closeLayerProperties()
            else -> {
                viewModel.stopPlayback()
                onBack()
            }
        }
    }

    val currentProject = project ?: return
    val selectedLayer = currentProject.layers.firstOrNull { it.id == selectedLayerId }
    val activeKeyframe = selectedLayer?.keyframes?.firstOrNull { it.id == activeKeyframeId }
        ?: selectedLayer?.keyframes?.firstOrNull()

    Scaffold(
        containerColor = McBlack,
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .statusBarsPadding()
        ) {
            // Top Bar: Back arrow | Project title (+ 3D badge) | 2D | 3D Switch | Export
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(McObsidian)
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(McSurface)
                        .border(1.dp, McSurfaceBorder, RoundedCornerShape(10.dp))
                        .clickable {
                            viewModel.stopPlayback()
                            onBack()
                        }
                        .testTag("editor_back_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back to Home",
                        tint = McWhite,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { showRenameProject = true },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = currentProject.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = McWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (currentProject.is3DWorkspace) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(McPurpleVibrant.copy(alpha = 0.28f))
                                .border(1.dp, McPurpleVibrant, RoundedCornerShape(6.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                .testTag("editor_3d_badge")
                        ) {
                            Text(
                                text = "3D",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = McPurpleLight
                            )
                        }
                    }
                }

                // 2D | 3D Workspace Switch (Page 3 & Page 4)
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(McSurface)
                        .border(1.dp, McSurfaceBorder, RoundedCornerShape(10.dp))
                        .padding(3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (!currentProject.is3DWorkspace) McPurpleVibrant else McSurface)
                            .clickable { viewModel.switchWorkspace(to3D = false) }
                            .padding(horizontal = 11.dp, vertical = 5.dp)
                            .testTag("editor_switch_2d"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "2D",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (!currentProject.is3DWorkspace) McWhite else McSilverMuted
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (currentProject.is3DWorkspace) McPurpleVibrant else McSurface)
                            .clickable { viewModel.switchWorkspace(to3D = true) }
                            .padding(horizontal = 11.dp, vertical = 5.dp)
                            .testTag("editor_switch_3d"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "3D",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (currentProject.is3DWorkspace) McWhite else McSilverMuted
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .height(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Brush.horizontalGradient(listOf(McPurpleVibrant, McPurpleDeep)))
                        .clickable {
                            viewModel.stopPlayback()
                            onOpenExport()
                        }
                        .padding(horizontal = 13.dp)
                        .testTag("editor_export_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Export", style = MaterialTheme.typography.labelLarge, color = McWhite)
                }
            }

            // Viewport Area: DaVinci 3D Viewport in 3D workspace mode (Page 4) or 2D PreviewCanvas
            val cam3DLayer = currentProject.layers.firstOrNull { it.type == LayerType.CAMERA_3D }
            val subPanelOpen = isKeyframePanelOpen || isEffectSettingsOpen || isLayerPropertiesOpen
            if (currentProject.is3DWorkspace && cam3DLayer != null && !subPanelOpen) {
                Camera3DViewport(
                    project = currentProject,
                    cameraLayer = cam3DLayer,
                    playheadMs = playheadMs,
                    mediaHelper = viewModel.mediaHelper,
                    viewPreset = viewPreset3D,
                    throughCam = throughCam3D,
                    selectedLayerId = selectedLayerId ?: cam3DLayer.id,
                    subtitleLabel = "3D workspace",
                    onSelectViewPreset = { preset ->
                        viewPreset3D = preset
                        throughCam3D = (preset == CameraViewPreset.CAM)
                    },
                    onSelectMode = { mode ->
                        throughCam3D = false
                        if (viewPreset3D == CameraViewPreset.CAM) viewPreset3D = CameraViewPreset.PERSP
                        viewModel.setCameraMode(mode)
                    },
                    onToggleThroughCam = {
                        throughCam3D = !throughCam3D
                        viewPreset3D = if (throughCam3D) CameraViewPreset.CAM else CameraViewPreset.PERSP
                    },
                    onSelectSceneLayer = { layerId -> viewModel.selectLayer(layerId) },
                    onTapCamera = {
                        viewModel.selectLayer(cam3DLayer.id)
                        onOpenCamera3D()
                    },
                    onDragLayerAxis = { lid, axis, dx, dy ->
                        viewModel.applySelectedLayer3DViewportDrag(lid, axis, dx, dy)
                    },
                    onDragViewport = { mode, dx, dy -> viewModel.applyCameraViewportDrag(mode, dx, dy) },
                    onUpdateField = { name, value -> viewModel.updateCameraField(name, value) },
                    modifier = Modifier.weight(1.22f)
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(if (subPanelOpen) 0.78f else 1.28f)
                ) {
                    PreviewCanvas(
                        project = currentProject,
                        playheadMs = playheadMs,
                        selectedLayerId = selectedLayerId,
                        previewQuality = perfSettings.previewQuality,
                        mediaHelper = viewModel.mediaHelper,
                        onSelectLayer = { viewModel.selectLayer(it) },
                        onBeginTransform = { viewModel.beginLayerTransformGesture() },
                        onApplyTransformDelta = { dx, dy, s, sx, sy, rot ->
                            viewModel.applyLayerTransformDelta(
                                dxPx = dx,
                                dyPx = dy,
                                scaleMultiplier = s,
                                scaleXMultiplier = sx,
                                scaleYMultiplier = sy,
                                rotationDeltaDeg = rot,
                                saveImmediately = false
                            )
                        },
                        onEndTransform = { viewModel.endLayerTransformGesture() },
                        showSelectionHandles = true,
                        modifier = Modifier.fillMaxSize()
                    )

                    val ratioLabel = when {
                        currentProject.aspectWidth == currentProject.aspectHeight -> "1:1"
                        currentProject.aspectWidth > currentProject.aspectHeight -> "16:9"
                        else -> "9:16"
                    }
                    Column(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(start = 18.dp, top = 12.dp)
                    ) {
                        Text(
                            if (currentProject.is3DWorkspace) "3D preview" else "Video preview",
                            style = MaterialTheme.typography.labelMedium,
                            color = McSilver
                        )
                        Text(
                            text = "$ratioLabel · ${currentProject.aspectHeight}p",
                            style = MaterialTheme.typography.labelSmall,
                            color = McSilverMuted
                        )
                    }

                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 18.dp, bottom = 10.dp)
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(McSurface.copy(alpha = 0.85f))
                            .border(1.dp, McSurfaceBorder, RoundedCornerShape(10.dp))
                            .clickable { showFullscreenPreview = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Fullscreen, "Fullscreen preview", tint = McWhite, modifier = Modifier.size(20.dp))
                    }
                }
            }

            // Playback Row: 3D workspace mode (Timecode | Prev | Play | Next | Auto-key) OR 2D mode (Timecode | Undo | Play | Redo | Keyframe)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(McObsidian)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${formatTimeShort(playheadMs)} / ${formatTimeShort(currentProject.durationMs)}",
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                    color = McSilver
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (currentProject.is3DWorkspace) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(McSurface)
                                .border(1.dp, McSurfaceBorder, RoundedCornerShape(10.dp))
                                .clickable { viewModel.navigateKeyframe(-1) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.SkipPrevious, "Previous keyframe", tint = McSilver, modifier = Modifier.size(18.dp))
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(McSurface)
                                .border(1.dp, McSurfaceBorder, RoundedCornerShape(10.dp))
                                .clickable(enabled = canUndo) { viewModel.undo() },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.Undo,
                                contentDescription = "Undo",
                                tint = if (canUndo) McSilver else McSilverMuted.copy(alpha = 0.35f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(McPurpleVibrant)
                            .clickable { viewModel.togglePlayback() }
                            .testTag("play_pause_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = McWhite,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    if (currentProject.is3DWorkspace) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(McSurface)
                                .border(1.dp, McSurfaceBorder, RoundedCornerShape(10.dp))
                                .clickable { viewModel.navigateKeyframe(1) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.SkipNext, "Next keyframe", tint = McSilver, modifier = Modifier.size(18.dp))
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(McSurface)
                                .border(1.dp, McSurfaceBorder, RoundedCornerShape(10.dp))
                                .clickable(enabled = canRedo) { viewModel.redo() },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.Redo,
                                contentDescription = "Redo",
                                tint = if (canRedo) McSilver else McSilverMuted.copy(alpha = 0.35f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                if (currentProject.is3DWorkspace) {
                    Row(
                        modifier = Modifier
                            .height(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (autoKey3D) McPurpleVibrant else McSurface)
                            .border(
                                1.dp,
                                if (autoKey3D) McPurpleVibrant else McSurfaceBorder,
                                RoundedCornerShape(10.dp)
                            )
                            .clickable { viewModel.setCameraAutoKey(!autoKey3D) }
                            .padding(horizontal = 12.dp)
                            .testTag("editor_3d_autokey_toggle"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .rotate(45f)
                                .background(McWhite, RoundedCornerShape(2.dp))
                        )
                        Text("Auto-key", style = MaterialTheme.typography.labelLarge, color = McWhite)
                    }
                } else {
                    // Keyframe button — adds ONE keyframe diamond at playhead & opens panel
                    Box(
                        modifier = Modifier
                            .height(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isKeyframePanelOpen) McPurpleVibrant else McSurface)
                            .border(
                                1.dp,
                                if (isKeyframePanelOpen) McPurpleVibrant else McSurfaceBorder,
                                RoundedCornerShape(10.dp)
                            )
                            .clickable { viewModel.onKeyframeButtonClicked() }
                            .padding(horizontal = 12.dp)
                            .testTag("keyframe_toggle_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .rotate(45f)
                                    .background(
                                        if (isKeyframePanelOpen) McWhite else McPurpleVibrant,
                                        RoundedCornerShape(2.dp)
                                    )
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Keyframe", style = MaterialTheme.typography.labelLarge, color = McWhite)
                        }
                    }
                }
            }

            // Bottom Region: KeyframePanel / EffectSettingsPanel / Full Multi-Track Timeline
            if (isKeyframePanelOpen && selectedLayer != null && activeKeyframe != null) {
                TimelineSection(
                    project = currentProject,
                    selectedLayerId = selectedLayerId,
                    playheadMs = playheadMs,
                    timelineZoom = timelineZoom,
                    focusedLayerOnly = true,
                    onSelectLayer = { viewModel.selectLayer(it) },
                    onTapDiamond = { layerId, kfId -> viewModel.selectKeyframeDiamond(layerId, kfId) },
                    onSeek = { viewModel.seekTo(it) },
                    onAdjustZoom = { viewModel.adjustZoom(it) },
                    onMoveOrTrimLayer = { id, s, e -> viewModel.moveOrTrimLayer(id, s, e) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(78.dp)
                )

                KeyframePanel(
                    layer = selectedLayer,
                    keyframe = activeKeyframe,
                    onUpdateKeyframe = { transform -> viewModel.updateActiveKeyframe(transform) },
                    onPrevKeyframe = { viewModel.navigateKeyframe(-1) },
                    onNextKeyframe = { viewModel.navigateKeyframe(1) },
                    onDeleteKeyframe = { viewModel.deleteActiveKeyframe() },
                    onClose = { viewModel.closeKeyframePanel() },
                    onSaveAnimation = { name -> viewModel.saveSelectedLayerAnimation(name) },
                    onOpenGraph = onOpenGraph,
                    modifier = Modifier.weight(1.1f)
                )
            } else if (isEffectSettingsOpen && selectedLayer != null && selectedLayer.type == LayerType.EFFECT) {
                TimelineSection(
                    project = currentProject,
                    selectedLayerId = selectedLayerId,
                    playheadMs = playheadMs,
                    timelineZoom = timelineZoom,
                    focusedLayerOnly = true,
                    onSelectLayer = { viewModel.selectLayer(it) },
                    onTapDiamond = { layerId, kfId -> viewModel.selectKeyframeDiamond(layerId, kfId) },
                    onSeek = { viewModel.seekTo(it) },
                    onAdjustZoom = { viewModel.adjustZoom(it) },
                    onMoveOrTrimLayer = { id, s, e -> viewModel.moveOrTrimLayer(id, s, e) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(74.dp)
                )

                val targetLayer = currentProject.layers.firstOrNull { it.id == selectedLayer.targetLayerId }
                EffectSettingsPanel(
                    effectLayer = selectedLayer,
                    targetLayer = targetLayer,
                    onUpdateEffect = { transform -> viewModel.updateActiveEffectSettings(selectedLayer.id, transform) },
                    onUpdateDurationMs = { durMs ->
                        viewModel.moveOrTrimLayer(selectedLayer.id, selectedLayer.startTimeMs, selectedLayer.startTimeMs + durMs)
                    },
                    onTogglePlaceInCamera = { enabled ->
                        targetLayer?.let { viewModel.setLayerInCameraForMake3D(it.id, enabled) }
                    },
                    onChangeEffect = {
                        viewModel.prepareEffectsForContext()
                        onOpenEffects()
                    },
                    onClose = { viewModel.closeEffectSettings() },
                    modifier = Modifier.weight(1.15f)
                )
            } else if (isLayerPropertiesOpen && selectedLayer != null) {
                TimelineSection(
                    project = currentProject,
                    selectedLayerId = selectedLayerId,
                    playheadMs = playheadMs,
                    timelineZoom = timelineZoom,
                    focusedLayerOnly = true,
                    onSelectLayer = { viewModel.selectLayer(it) },
                    onTapDiamond = { layerId, kfId -> viewModel.selectKeyframeDiamond(layerId, kfId) },
                    onSeek = { viewModel.seekTo(it) },
                    onAdjustZoom = { viewModel.adjustZoom(it) },
                    onMoveOrTrimLayer = { id, s, e -> viewModel.moveOrTrimLayer(id, s, e) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(74.dp)
                )

                LayerTransformPanel(
                    layer = selectedLayer,
                    playheadMs = playheadMs,
                    onBeginTransform = { viewModel.beginLayerTransformGesture() },
                    onEndTransform = { viewModel.endLayerTransformGesture() },
                    onSetTransform = { s, sx, sy, px, py, rot, rec ->
                        viewModel.setSelectedLayerTransform(
                            scale = s,
                            scaleX = sx,
                            scaleY = sy,
                            posX = px,
                            posY = py,
                            rotation = rot,
                            recordUndo = rec
                        )
                    },
                    onReset = { viewModel.resetSelectedLayerTransform() },
                    onClose = { viewModel.closeLayerProperties() },
                    modifier = Modifier.weight(1.15f)
                )
            } else {
                // Multi-Track Timeline (2D lanes or 3D Z-depth tracks)
                Column(modifier = Modifier.weight(0.95f)) {
                    TimelineSection(
                        project = currentProject,
                        selectedLayerId = selectedLayerId,
                        playheadMs = playheadMs,
                        timelineZoom = timelineZoom,
                        focusedLayerOnly = false,
                        onSelectLayer = { viewModel.selectLayer(it) },
                        onOpenCamera3D = onOpenCamera3D,
                        onOpenCamera2D = onOpenCamera2D,
                        onSelectCutPoint = { firstId, secondId ->
                            viewModel.selectCutPoint(firstId, secondId)
                            viewModel.prepareEffectsForContext()
                            onOpenEffects()
                        },
                        onTapDiamond = { layerId, kfId -> viewModel.selectKeyframeDiamond(layerId, kfId) },
                        onSeek = { viewModel.seekTo(it) },
                        onAdjustZoom = { viewModel.adjustZoom(it) },
                        onMoveOrTrimLayer = { id, s, e -> viewModel.moveOrTrimLayer(id, s, e) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    )
                }

                // Quick context pills: Transform/Scale, Keyframe, Mask, Graph, Edit Text, Undo/Redo in 3D, My Library
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(McObsidian)
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 3.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (currentProject.is3DWorkspace) {
                        QuickPillChip(
                            icon = Icons.Default.Timeline,
                            label = "Keyframe",
                            onClick = { viewModel.onKeyframeButtonClicked() }
                        )
                        if (canUndo) {
                            QuickPillChip(
                                icon = Icons.AutoMirrored.Filled.Undo,
                                label = "Undo",
                                onClick = { viewModel.undo() }
                            )
                        }
                    }
                    if (selectedLayer != null && selectedLayer.type != LayerType.AUDIO && selectedLayer.type != LayerType.EFFECT) {
                        QuickPillChip(
                            icon = Icons.Default.AspectRatio,
                            label = "Transform / Scale",
                            onClick = { viewModel.openLayerProperties() }
                        )
                        if (selectedLayer.type != LayerType.CAMERA_3D && selectedLayer.type != LayerType.CAMERA_2D) {
                            QuickPillChip(
                                icon = Icons.Default.Vignette,
                                label = "Mask",
                                onClick = onOpenMask
                            )
                        }
                        if (selectedLayer.keyframes.isNotEmpty()) {
                            QuickPillChip(
                                icon = Icons.Default.Timeline,
                                label = "Graph",
                                onClick = onOpenGraph
                            )
                        }
                    }
                    if (selectedLayer?.type == LayerType.TEXT) {
                        QuickPillChip(
                            icon = Icons.Default.Edit,
                            label = "Edit Text",
                            onClick = {
                                editingExistingText = true
                                showTextSheet = true
                            }
                        )
                    }
                    QuickPillChip(
                        icon = Icons.Default.Animation,
                        label = "My Library",
                        onClick = onOpenLibrary
                    )
                }

                // Action Strip: Split | Duplicate | Mask | Delete | Make 3D
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(McObsidian)
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ActionStripButton(
                        label = "Split",
                        modifier = Modifier.weight(1f).testTag("toolbar_split"),
                        onClick = { viewModel.splitSelectedLayerAtPlayhead() }
                    )
                    ActionStripButton(
                        label = "Duplicate",
                        modifier = Modifier.weight(1.1f).testTag("toolbar_duplicate"),
                        onClick = { viewModel.duplicateSelectedLayer() }
                    )
                    ActionStripButton(
                        label = "Mask",
                        modifier = Modifier.weight(0.95f).testTag("toolbar_mask"),
                        onClick = {
                            if (selectedLayer != null && selectedLayer.type != LayerType.AUDIO &&
                                selectedLayer.type != LayerType.EFFECT &&
                                selectedLayer.type != LayerType.CAMERA_3D &&
                                selectedLayer.type != LayerType.CAMERA_2D
                            ) {
                                onOpenMask()
                            } else {
                                viewModel.showMessage("Select a video, image, text, or shape layer to mask.")
                            }
                        }
                    )
                    ActionStripButton(
                        label = "Delete",
                        modifier = Modifier.weight(1f).testTag("toolbar_delete"),
                        onClick = { viewModel.deleteSelectedLayer() }
                    )
                    Box(
                        modifier = Modifier
                            .weight(1.15f)
                            .height(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Brush.horizontalGradient(listOf(McPurpleVibrant, McPurpleDeep)))
                            .clickable { viewModel.make3DQuickAction() }
                            .testTag("toolbar_make_3d"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Make 3D", style = MaterialTheme.typography.labelLarge, color = McWhite)
                    }
                }

                // Bottom Toolbar with separate 2D Camera and 3D Camera buttons (Pages 3, 4, 16)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(McObsidian)
                        .navigationBarsPadding()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ToolbarActionItem(
                        icon = Icons.Default.AddPhotoAlternate,
                        label = "Media",
                        onClick = { showMediaSheet = true },
                        modifier = Modifier.testTag("toolbar_media")
                    )
                    ToolbarActionItem(
                        icon = Icons.Default.AutoAwesome,
                        label = "Effects",
                        onClick = {
                            viewModel.prepareEffectsForContext()
                            onOpenEffects()
                        },
                        modifier = Modifier.testTag("toolbar_effects")
                    )
                    ToolbarActionItem(
                        icon = Icons.Default.CenterFocusStrong,
                        label = "2D Camera",
                        highlighted = !currentProject.is3DWorkspace && selectedLayer?.type == LayerType.CAMERA_2D,
                        onClick = {
                            viewModel.addOrSelect2DCameraLayer()
                            onOpenCamera2D()
                        },
                        modifier = Modifier.testTag("toolbar_2d_camera")
                    )
                    ToolbarActionItem(
                        icon = Icons.Default.Videocam,
                        label = "3D Camera",
                        highlighted = currentProject.is3DWorkspace,
                        onClick = { viewModel.enter3DCameraWorkspaceOneTap() },
                        modifier = Modifier.testTag("toolbar_3d_camera")
                    )
                    ToolbarActionItem(
                        icon = Icons.Default.TextFields,
                        label = "Text",
                        onClick = {
                            editingExistingText = false
                            showTextSheet = true
                        },
                        modifier = Modifier.testTag("toolbar_text")
                    )
                    ToolbarActionItem(
                        icon = Icons.Default.MusicNote,
                        label = "Audio",
                        onClick = { showAudioSheet = true },
                        modifier = Modifier.testTag("toolbar_audio")
                    )
                    ToolbarActionItem(
                        icon = Icons.Default.Category,
                        label = "Shapes",
                        onClick = { showShapesSheet = true },
                        modifier = Modifier.testTag("toolbar_shapes")
                    )
                }
            }
        }
    }

    if (showFullscreenPreview) {
        Dialog(
            onDismissRequest = { showFullscreenPreview = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(McBlack)
            ) {
                PreviewCanvas(
                    project = currentProject,
                    playheadMs = playheadMs,
                    selectedLayerId = null,
                    previewQuality = perfSettings.previewQuality,
                    mediaHelper = viewModel.mediaHelper,
                    onSelectLayer = {},
                    onBeginTransform = {},
                    onApplyTransformDelta = { _, _, _, _, _, _ -> },
                    onEndTransform = {},
                    showSelectionHandles = false,
                    modifier = Modifier.fillMaxSize()
                )
                IconButton(
                    onClick = { showFullscreenPreview = false },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(16.dp)
                        .clip(CircleShape)
                        .background(McSurface.copy(alpha = 0.8f))
                ) {
                    Icon(Icons.Default.Close, "Exit fullscreen", tint = McWhite)
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 24.dp)
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(McPurpleVibrant)
                        .clickable { viewModel.togglePlayback() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        "Play/Pause",
                        tint = McWhite
                    )
                }
            }
        }
    }

    if (showRenameProject) {
        RenameDialog(
            title = "Rename project",
            initialName = currentProject.name,
            onDismiss = { showRenameProject = false },
            onConfirm = {
                viewModel.updateCurrentProjectName(it)
                showRenameProject = false
            }
        )
    }

    if (showMediaSheet) {
        ModalBottomSheet(
            onDismissRequest = { showMediaSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = McObsidian,
            contentColor = McWhite
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Import Media", style = MaterialTheme.typography.titleLarge, color = McWhite)
                MediaOptionRow(
                    icon = Icons.Default.Movie,
                    title = "Import Video",
                    subtitle = "Pick from your phone's Photo Picker"
                ) {
                    showMediaSheet = false
                    videoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                }
                MediaOptionRow(
                    icon = Icons.Default.AddPhotoAlternate,
                    title = "Import Image / Logo",
                    subtitle = "Add photos or transparent PNGs for Raster Extrude"
                ) {
                    showMediaSheet = false
                    imagePickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }

    if (showShapesSheet) {
        ModalBottomSheet(
            onDismissRequest = { showShapesSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = McObsidian,
            contentColor = McWhite
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Add Shape", style = MaterialTheme.typography.titleLarge, color = McWhite)
                ShapeKind.entries.forEach { kind ->
                    MediaOptionRow(
                        icon = Icons.Default.RoundedCorner,
                        title = kind.label,
                        subtitle = "Vector motion graphic shape"
                    ) {
                        showShapesSheet = false
                        viewModel.addShapeLayer(kind)
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }

    if (showTextSheet) {
        ModalBottomSheet(
            onDismissRequest = { showTextSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = McObsidian,
            contentColor = McWhite
        ) {
            TextEditorSheetContent(
                initialProps = if (editingExistingText) selectedLayer?.textProps else null,
                isEditingExisting = editingExistingText,
                onConfirm = { props ->
                    if (editingExistingText) {
                        viewModel.updateSelectedTextLayer(props)
                    } else {
                        viewModel.addTextLayer(props)
                    }
                    showTextSheet = false
                }
            )
        }
    }

    if (showAudioSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAudioSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = McObsidian,
            contentColor = McWhite
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Add Audio", style = MaterialTheme.typography.titleLarge, color = McWhite)
                MediaOptionRow(
                    icon = Icons.Default.MusicNote,
                    title = "Import Audio File",
                    subtitle = "Select MP3, WAV, or M4A from your device"
                ) {
                    showAudioSheet = false
                    audioPickerLauncher.launch(arrayOf("audio/*"))
                }

                if (soundClips.isNotEmpty()) {
                    Text("From your Sound Library", style = MaterialTheme.typography.labelMedium, color = McSilver)
                    LazyColumn(
                        modifier = Modifier.height(200.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(soundClips, key = { it.id }) { clip ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(McSurface)
                                    .clickable {
                                        viewModel.addSoundClipToTimeline(clip)
                                        showAudioSheet = false
                                    }
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(clip.name, color = McWhite, style = MaterialTheme.typography.bodyMedium)
                                Text(formatTimeShort(clip.durationMs), color = McSilverMuted, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }

    if (showApplyAnimSheet) {
        ModalBottomSheet(
            onDismissRequest = { showApplyAnimSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = McObsidian,
            contentColor = McWhite
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Apply Saved Animation", style = MaterialTheme.typography.titleLarge, color = McWhite)
                LazyColumn(
                    modifier = Modifier.height(260.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(savedAnimations, key = { it.id }) { anim ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(McSurface)
                                .border(1.dp, McSurfaceBorder, RoundedCornerShape(12.dp))
                                .clickable {
                                    viewModel.applySavedAnimationToSelectedLayer(anim)
                                    showApplyAnimSheet = false
                                }
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(anim.name, color = McWhite, style = MaterialTheme.typography.titleMedium)
                            Text("${anim.keyframes.size} keyframes", color = McPurpleLight, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }
}

@Composable
private fun ActionStripButton(
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(McSurface)
            .border(1.dp, McSurfaceBorder, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = McWhite, maxLines = 1)
    }
}

@Composable
private fun ToolbarActionItem(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    highlighted: Boolean = false,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (highlighted) McPurpleVibrant.copy(alpha = 0.2f) else McObsidian)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(if (highlighted) McPurpleVibrant else McSurface)
                .border(1.4.dp, McPurpleVibrant, RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (highlighted) McWhite else McSilver,
                modifier = Modifier.size(15.dp)
            )
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = if (highlighted) McWhite else McSilver,
            maxLines = 1
        )
    }
}

@Composable
private fun QuickPillChip(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(McSurfaceElevated)
            .border(1.dp, McSurfaceBorder, RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(icon, null, tint = McPurpleLight, modifier = Modifier.size(13.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = McWhite)
    }
}

@Composable
private fun MediaOptionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(McSurface)
            .border(1.dp, McSurfaceBorder, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(McPurpleVibrant.copy(alpha = 0.2f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, null, tint = McPurpleLight)
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleMedium, color = McWhite)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = McSilverMuted)
        }
    }
}
