package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.engine.KeyframeInterpolator
import com.example.model.CameraPathShape
import com.example.model.CameraViewPreset
import com.example.model.EditorLayer
import com.example.model.LayerType
import com.example.ui.MotionCraftViewModel
import com.example.ui.components.Camera3DViewport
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
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class CameraInspectorTab(val label: String) {
    TRANSFORM("Transform"),
    LENS("Lens"),
    LAYERS("Layers"),
    PATH("Path")
}

private enum class CameraValueField(val label: String, val unit: String, val range: ClosedFloatingPointRange<Float>) {
    POS_X("Position X", "", -600f..600f),
    POS_Y("Position Y", "", -600f..600f),
    POS_Z("Position Z", "", -600f..600f),
    ROT_X("Rot X", "°", -80f..80f),
    ROT_Y("Rot Y", "°", -180f..180f),
    ROT_Z("Rot Z", "°", -180f..180f),
    TARGET_X("Target X", "", -600f..600f),
    TARGET_Y("Target Y", "", -600f..600f),
    TARGET_Z("Target Z", "", -600f..600f),
    FOV("FOV", "°", 20f..100f)
}

@Composable
fun Camera3DScreen(
    viewModel: MotionCraftViewModel,
    onDone: () -> Unit,
    onOpenGraph: () -> Unit = {},
    onSwitchTo2D: () -> Unit = {}
) {
    val project by viewModel.currentProject.collectAsStateWithLifecycle()
    val selectedLayerId by viewModel.selectedLayerId.collectAsStateWithLifecycle()
    val playheadMs by viewModel.playheadMs.collectAsStateWithLifecycle()
    val isPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()
    val autoKey by viewModel.cameraAutoKey.collectAsStateWithLifecycle()

    BackHandler {
        viewModel.stopPlayback()
        onDone()
    }

    val currentProject = project ?: return
    val cameraLayer = currentProject.layers.firstOrNull { it.type == LayerType.CAMERA_3D }
    if (cameraLayer == null) {
        Scaffold(containerColor = McBlack) { pad ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(pad)
                    .statusBarsPadding()
                    .padding(16.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = McWhite,
                    modifier = Modifier.size(44.dp).clickable { onDone() }
                )
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No 3D Camera layer found", color = McSilverMuted)
                }
            }
        }
        return
    }

    var viewPreset by remember { mutableStateOf(CameraViewPreset.PERSP) }
    var throughCam by remember { mutableStateOf(false) }
    var activeTab by remember { mutableStateOf(CameraInspectorTab.TRANSFORM) }
    var editingField by remember { mutableStateOf<CameraValueField?>(null) }

    val eval = KeyframeInterpolator.evaluate(cameraLayer, playheadMs)
    val sceneLayers = currentProject.layers.filter {
        it.type != LayerType.AUDIO && it.type != LayerType.CAMERA_3D && it.type != LayerType.EFFECT
    }

    Scaffold(
        containerColor = McBlack,
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Top bar: back, 2D | 3D workspace switch (3D active), purple Done
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(McObsidian)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(McSurface)
                        .border(1.dp, McSurfaceBorder, RoundedCornerShape(10.dp))
                        .clickable {
                            viewModel.stopPlayback()
                            onDone()
                        }
                        .testTag("camera_3d_back"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = McWhite, modifier = Modifier.size(18.dp))
                }

                // 2D | 3D Workspace Switch Pill (Page 6)
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(McSurface)
                        .border(1.dp, McSurfaceBorder, RoundedCornerShape(10.dp))
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                viewModel.stopPlayback()
                                viewModel.switchWorkspace(to3D = false)
                                onSwitchTo2D()
                            }
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .testTag("camera_3d_switch_2d"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("2D", style = MaterialTheme.typography.labelLarge, color = McSilverMuted)
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(McPurpleVibrant)
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .testTag("camera_3d_switch_3d"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("3D", style = MaterialTheme.typography.labelLarge, color = McWhite)
                    }
                }

                Box(
                    modifier = Modifier
                        .height(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Brush.horizontalGradient(listOf(McPurpleVibrant, McPurpleDeep)))
                        .clickable {
                            viewModel.stopPlayback()
                            onDone()
                        }
                        .padding(horizontal = 18.dp)
                        .testTag("camera_3d_done"),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Done", style = MaterialTheme.typography.labelLarge, color = McWhite)
                }
            }

            // Viewport (~44% height) with interactive scene, DaVinci wireframe camera, cube gizmos & floating tools
            Camera3DViewport(
                project = currentProject,
                cameraLayer = cameraLayer,
                playheadMs = playheadMs,
                mediaHelper = viewModel.mediaHelper,
                viewPreset = viewPreset,
                throughCam = throughCam,
                selectedLayerId = selectedLayerId ?: cameraLayer.id,
                subtitleLabel = "3D workspace · ${cameraLayer.name}",
                onSelectViewPreset = { preset ->
                    viewPreset = preset
                    throughCam = (preset == CameraViewPreset.CAM)
                },
                onSelectMode = { mode ->
                    throughCam = false
                    if (viewPreset == CameraViewPreset.CAM) viewPreset = CameraViewPreset.PERSP
                    viewModel.setCameraMode(mode)
                },
                onToggleThroughCam = {
                    throughCam = !throughCam
                    if (throughCam) viewPreset = CameraViewPreset.CAM else viewPreset = CameraViewPreset.PERSP
                },
                onSelectSceneLayer = { layerId -> viewModel.selectLayer(layerId) },
                onTapCamera = { viewModel.selectLayer(cameraLayer.id) },
                onDragLayerAxis = { lid, axis, dx, dy ->
                    viewModel.applySelectedLayer3DViewportDrag(lid, axis, dx, dy)
                },
                onDragViewport = { mode, dx, dy -> viewModel.applyCameraViewportDrag(mode, dx, dy) },
                onUpdateField = { name, value -> viewModel.updateCameraField(name, value) },
                modifier = Modifier.weight(0.44f)
            )

            // Transport row: Timecode, Prev, Play, Next, Auto-key pill
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(McObsidian)
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${formatTimeShort(playheadMs)} / ${formatTimeShort(currentProject.durationMs)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = McSilver
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(McSurface)
                            .clickable {
                                viewModel.selectLayer(cameraLayer.id)
                                viewModel.navigateKeyframe(-1)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.SkipPrevious, "Previous keyframe", tint = McSilver, modifier = Modifier.size(18.dp))
                    }

                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(McPurpleVibrant)
                            .clickable { viewModel.togglePlayback() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            "Play/Pause",
                            tint = McWhite,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(McSurface)
                            .clickable {
                                viewModel.selectLayer(cameraLayer.id)
                                viewModel.navigateKeyframe(1)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.SkipNext, "Next keyframe", tint = McSilver, modifier = Modifier.size(18.dp))
                    }
                }

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (autoKey) McPurpleVibrant else McSurface)
                        .border(1.dp, if (autoKey) McPurpleVibrant else McSurfaceBorder, RoundedCornerShape(10.dp))
                        .clickable { viewModel.setCameraAutoKey(!autoKey) }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .testTag("camera_autokey_toggle"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .rotate(45f)
                            .background(McWhite, RoundedCornerShape(1.5.dp))
                    )
                    Text("Auto-key", style = MaterialTheme.typography.labelSmall, color = McWhite)
                }
            }

            // Keyframe Lanes: Position & Rotation
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(McObsidian)
                    .padding(horizontal = 14.dp, vertical = 2.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                CameraLaneRow("Position", cameraLayer, playheadMs) { viewModel.seekTo(it) }
                CameraLaneRow("Rotation", cameraLayer, playheadMs) { viewModel.seekTo(it) }
            }

            // Inspector Tabs: Transform, Lens, Layers, Path
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(McObsidian)
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CameraInspectorTab.entries.forEach { tab ->
                    val selected = activeTab == tab
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) McPurpleVibrant else McSurface)
                            .border(1.dp, if (selected) McPurpleVibrant else McSurfaceBorder, RoundedCornerShape(10.dp))
                            .clickable { activeTab = tab }
                            .testTag("camera_tab_${tab.name.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(tab.label, style = MaterialTheme.typography.labelMedium, color = if (selected) McWhite else McSilver)
                    }
                }
            }

            // Tab Content
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.56f)
                    .background(McObsidian)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when (activeTab) {
                    CameraInspectorTab.TRANSFORM -> {
                        TransformAxisRow(
                            title = "Position",
                            xVal = eval.posX,
                            yVal = eval.posY,
                            zVal = eval.depthZ,
                            xDisplay = String.format(Locale.US, "%.1f", eval.posX / 20f),
                            yDisplay = String.format(Locale.US, "%.1f", eval.posY / 20f),
                            zDisplay = String.format(Locale.US, "%.1f", (eval.depthZ / 20f) - 6.0f),
                            onTapX = { editingField = CameraValueField.POS_X },
                            onTapY = { editingField = CameraValueField.POS_Y },
                            onTapZ = { editingField = CameraValueField.POS_Z },
                            onScrubX = { dx -> viewModel.updateCameraField("POS_X", eval.posX + dx * 0.6f) },
                            onScrubY = { dx -> viewModel.updateCameraField("POS_Y", eval.posY + dx * 0.6f) },
                            onScrubZ = { dx -> viewModel.updateCameraField("POS_Z", eval.depthZ + dx * 0.6f) },
                            onDiamond = { viewModel.addOrToggleCameraKeyframeAtPlayhead() }
                        )
                        TransformAxisRow(
                            title = "Rotation",
                            xVal = eval.rotX,
                            yVal = eval.rotY,
                            zVal = eval.rotation,
                            xDisplay = "${eval.rotX.roundToInt()}°",
                            yDisplay = "${eval.rotY.roundToInt()}°",
                            zDisplay = "${eval.rotation.roundToInt()}°",
                            onTapX = { editingField = CameraValueField.ROT_X },
                            onTapY = { editingField = CameraValueField.ROT_Y },
                            onTapZ = { editingField = CameraValueField.ROT_Z },
                            onScrubX = { dx -> viewModel.updateCameraField("ROT_X", eval.rotX + dx * 0.25f) },
                            onScrubY = { dx -> viewModel.updateCameraField("ROT_Y", eval.rotY + dx * 0.25f) },
                            onScrubZ = { dx -> viewModel.updateCameraField("ROT_Z", eval.rotation + dx * 0.25f) },
                            onDiamond = { viewModel.addOrToggleCameraKeyframeAtPlayhead() }
                        )
                        TransformAxisRow(
                            title = "Target (look at)",
                            xVal = cameraLayer.targetPosX,
                            yVal = cameraLayer.targetPosY,
                            zVal = cameraLayer.targetPosZ,
                            xDisplay = String.format(Locale.US, "%.1f", cameraLayer.targetPosX / 20f),
                            yDisplay = String.format(Locale.US, "%.1f", cameraLayer.targetPosY / 20f),
                            zDisplay = String.format(Locale.US, "%.1f", cameraLayer.targetPosZ / 20f),
                            onTapX = { editingField = CameraValueField.TARGET_X },
                            onTapY = { editingField = CameraValueField.TARGET_Y },
                            onTapZ = { editingField = CameraValueField.TARGET_Z },
                            onScrubX = { dx -> viewModel.updateCameraField("TARGET_X", cameraLayer.targetPosX + dx * 0.5f) },
                            onScrubY = { dx -> viewModel.updateCameraField("TARGET_Y", cameraLayer.targetPosY + dx * 0.5f) },
                            onScrubZ = { dx -> viewModel.updateCameraField("TARGET_Z", cameraLayer.targetPosZ + dx * 0.5f) },
                            onDiamond = { viewModel.addOrToggleCameraKeyframeAtPlayhead() }
                        )
                    }

                    CameraInspectorTab.LENS -> {
                        val focalMm = ((50f * 50f) / eval.fov.coerceIn(20f, 100f)).roundToInt()
                        InspectorSliderRow("Focal length", "${focalMm} mm", eval.fov, 20f..100f) {
                            viewModel.updateCameraField("FOV", it)
                        }
                        InspectorSliderRow("Field of view", "${eval.fov.roundToInt()}°", eval.fov, 20f..100f) {
                            viewModel.updateCameraField("FOV", it)
                        }
                        InspectorSliderRow("Focus distance", "${cameraLayer.focusDistance.roundToInt()}", cameraLayer.focusDistance, 100f..1000f) {
                            viewModel.updateCameraLayerSettings(focusDistance = it)
                        }
                        InspectorSliderRow("Depth of field", "${(cameraLayer.depthOfField * 100).roundToInt()}%", cameraLayer.depthOfField, 0f..1f) {
                            viewModel.updateCameraLayerSettings(depthOfField = it)
                        }
                        InspectorSliderRow("Near clip", String.format(Locale.US, "%.1f", cameraLayer.nearClip), cameraLayer.nearClip, 0.1f..5.0f) {
                            viewModel.updateCameraLayerSettings(nearClip = it)
                        }
                        InspectorSliderRow("Far clip", "${cameraLayer.farClip.roundToInt()}", cameraLayer.farClip, 20f..500f) {
                            viewModel.updateCameraLayerSettings(farClip = it)
                        }
                    }

                    CameraInspectorTab.LAYERS -> {
                        if (sceneLayers.isEmpty()) {
                            Text("Add video, image, text, or shapes in Editor first.", color = McSilverMuted, style = MaterialTheme.typography.bodyMedium)
                        } else {
                            sceneLayers.forEach { l ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(McSurface)
                                        .border(1.dp, McSurfaceBorder, RoundedCornerShape(12.dp))
                                        .padding(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(l.name, style = MaterialTheme.typography.labelLarge, color = McWhite)
                                        Switch(
                                            checked = l.inCamera,
                                            onCheckedChange = { viewModel.toggleLayerInCamera(l.id) },
                                            colors = SwitchDefaults.colors(checkedThumbColor = McWhite, checkedTrackColor = McPurpleVibrant)
                                        )
                                    }
                                    if (l.inCamera) {
                                        InspectorSliderRow("Z depth", "${l.baseDepthZ.roundToInt()}", l.baseDepthZ, -400f..400f) {
                                            viewModel.updateLayerDepthZ(l.id, it)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    CameraInspectorTab.PATH -> {
                        Text("Camera path shape", style = MaterialTheme.typography.labelMedium, color = McSilver)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CameraPathShape.entries.forEach { shape ->
                                val selected = cameraLayer.pathShape == shape
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(36.dp)
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(if (selected) McPurpleVibrant else McSurface)
                                        .border(1.dp, if (selected) McPurpleVibrant else McSurfaceBorder, RoundedCornerShape(9.dp))
                                        .clickable { viewModel.updateCameraLayerSettings(pathShape = shape) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(shape.label, style = MaterialTheme.typography.labelSmall, color = McWhite)
                                }
                            }
                        }
                        InspectorSliderRow("Path smoothing", "${(cameraLayer.pathSmoothing * 100).roundToInt()}%", cameraLayer.pathSmoothing, 0f..1f) {
                            viewModel.updateCameraLayerSettings(pathSmoothing = it)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
            }

            // Bottom Actions: Graph | Reset camera | Add keyframe
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(McObsidian)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .height(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(McSurface)
                        .border(1.dp, McSurfaceBorder, RoundedCornerShape(12.dp))
                        .clickable {
                            viewModel.selectLayer(cameraLayer.id)
                            onOpenGraph()
                        }
                        .padding(horizontal = 12.dp)
                        .testTag("camera_open_graph_btn"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.Default.Timeline, "Graph editor", tint = McPurpleLight, modifier = Modifier.size(16.dp))
                    Text("Graph", style = MaterialTheme.typography.labelMedium, color = McWhite)
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(McSurface)
                        .border(1.dp, McSurfaceBorder, RoundedCornerShape(12.dp))
                        .clickable { viewModel.resetCameraTransform() }
                        .testTag("camera_reset_btn"),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Reset camera", style = MaterialTheme.typography.labelLarge, color = McSilver)
                }

                Box(
                    modifier = Modifier
                        .weight(1.1f)
                        .height(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Brush.horizontalGradient(listOf(McPurpleVibrant, McPurpleDeep)))
                        .clickable { viewModel.addOrToggleCameraKeyframeAtPlayhead() }
                        .testTag("camera_keyframe_btn"),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Add keyframe", style = MaterialTheme.typography.labelLarge, color = McWhite)
                }
            }
        }
    }

    editingField?.let { field ->
        val currentVal = when (field) {
            CameraValueField.POS_X -> eval.posX
            CameraValueField.POS_Y -> eval.posY
            CameraValueField.POS_Z -> eval.depthZ
            CameraValueField.ROT_X -> eval.rotX
            CameraValueField.ROT_Y -> eval.rotY
            CameraValueField.ROT_Z -> eval.rotation
            CameraValueField.TARGET_X -> cameraLayer.targetPosX
            CameraValueField.TARGET_Y -> cameraLayer.targetPosY
            CameraValueField.TARGET_Z -> cameraLayer.targetPosZ
            CameraValueField.FOV -> eval.fov
        }
        CameraValueEditDialog(
            field = field,
            initialValue = currentVal,
            onDismiss = { editingField = null },
            onApply = { newVal ->
                viewModel.updateCameraField(field.name, newVal)
                editingField = null
            }
        )
    }
}

@Composable
private fun CameraLaneRow(
    label: String,
    cameraLayer: EditorLayer,
    playheadMs: Long,
    onSeek: (Long) -> Unit
) {
    val clipSpan = (cameraLayer.endTimeMs - cameraLayer.startTimeMs).coerceAtLeast(1L)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = McSilverMuted,
            modifier = Modifier.width(56.dp)
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(26.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(McSurface)
                .pointerInput(cameraLayer.id) {
                    detectTapGestures { offset ->
                        val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                        onSeek((cameraLayer.startTimeMs + frac * clipSpan).toLong())
                    }
                }
                .pointerInput(cameraLayer.id) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        val frac = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                        onSeek((cameraLayer.startTimeMs + frac * clipSpan).toLong())
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val pad = 12.dp.toPx()
                val usableW = (size.width - pad * 2f).coerceAtLeast(1f)
                val r = 5.5.dp.toPx()
                for (kf in cameraLayer.keyframes) {
                    val frac = ((kf.timeMs - cameraLayer.startTimeMs).toFloat() / clipSpan.toFloat()).coerceIn(0f, 1f)
                    val x = pad + frac * usableW
                    val y = size.height / 2f
                    val isNear = abs(kf.timeMs - playheadMs) <= 80L
                    val dPath = Path().apply {
                        moveTo(x, y - r)
                        lineTo(x + r, y)
                        lineTo(x, y + r)
                        lineTo(x - r, y)
                        close()
                    }
                    drawPath(dPath, if (isNear) McPurpleVibrant else McWhite)
                    if (isNear) drawPath(dPath, McWhite, style = Stroke(width = 1.5f))
                }
                val pFrac = ((playheadMs - cameraLayer.startTimeMs).toFloat() / clipSpan.toFloat()).coerceIn(0f, 1f)
                val px = pad + pFrac * usableW
                drawLine(McWhite.copy(alpha = 0.75f), Offset(px, 0f), Offset(px, size.height), strokeWidth = 2f)
            }
        }
    }
}

@Composable
private fun TransformAxisRow(
    title: String,
    xVal: Float,
    yVal: Float,
    zVal: Float,
    xDisplay: String,
    yDisplay: String,
    zDisplay: String,
    onTapX: () -> Unit,
    onTapY: () -> Unit,
    onTapZ: () -> Unit,
    onScrubX: (Float) -> Unit,
    onScrubY: (Float) -> Unit,
    onScrubZ: (Float) -> Unit,
    onDiamond: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.labelSmall, color = McSilverMuted)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AxisValuePill("X", Color(0xFFF87171), xDisplay, onTapX, onScrubX, Modifier.weight(1f))
            AxisValuePill("Y", Color(0xFF4ADE80), yDisplay, onTapY, onScrubY, Modifier.weight(1f))
            AxisValuePill("Z", Color(0xFF60A5FA), zDisplay, onTapZ, onScrubZ, Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clickable(onClick = onDiamond),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(11.dp)
                        .rotate(45f)
                        .background(McPurpleVibrant, RoundedCornerShape(2.dp))
                )
            }
        }
    }
}

@Composable
private fun AxisValuePill(
    axis: String,
    axisColor: Color,
    valueText: String,
    onTap: () -> Unit,
    onScrub: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .height(36.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(McSurface)
            .border(1.dp, McSurfaceBorder, RoundedCornerShape(9.dp))
            .clickable(onClick = onTap)
            .pointerInput(axis) {
                detectDragGestures { change, drag ->
                    change.consume()
                    onScrub(drag.x)
                }
            }
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(axis, color = axisColor, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
        Text(valueText, color = McWhite, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun InspectorSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = McSilver, modifier = Modifier.width(88.dp))
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = McWhite,
                activeTrackColor = McPurpleVibrant,
                inactiveTrackColor = McSurfaceElevated
            ),
            modifier = Modifier.weight(1f).height(26.dp)
        )
        Text(valueText, style = MaterialTheme.typography.labelSmall, color = McPurpleLight, modifier = Modifier.width(48.dp))
    }
}

@Composable
private fun CameraValueEditDialog(
    field: CameraValueField,
    initialValue: Float,
    onDismiss: () -> Unit,
    onApply: (Float) -> Unit
) {
    var sliderVal by remember { mutableStateOf(initialValue.coerceIn(field.range.start, field.range.endInclusive)) }
    var textVal by remember { mutableStateOf(String.format(Locale.US, "%.1f", sliderVal)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = McSurface,
        title = { Text("Edit ${field.label}", color = McWhite) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = textVal,
                    onValueChange = { raw ->
                        textVal = raw
                        raw.toFloatOrNull()?.let { parsed ->
                            sliderVal = parsed.coerceIn(field.range.start, field.range.endInclusive)
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    suffix = { if (field.unit.isNotEmpty()) Text(field.unit, color = McSilverMuted) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = McPurpleVibrant,
                        unfocusedBorderColor = McSurfaceBorder,
                        focusedTextColor = McWhite,
                        unfocusedTextColor = McWhite
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Slider(
                    value = sliderVal,
                    onValueChange = {
                        sliderVal = it
                        textVal = String.format(Locale.US, "%.1f", it)
                    },
                    valueRange = field.range,
                    colors = SliderDefaults.colors(
                        thumbColor = McWhite,
                        activeTrackColor = McPurpleVibrant,
                        inactiveTrackColor = McSurfaceElevated
                    )
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onApply(sliderVal) },
                colors = ButtonDefaults.buttonColors(containerColor = McPurpleVibrant)
            ) { Text("Apply") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = McSilver) }
        }
    )
}
