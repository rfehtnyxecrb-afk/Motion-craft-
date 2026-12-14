package com.example.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.engine.FontRegistry
import com.example.engine.FrameCanvasRenderer
import com.example.engine.KeyframeInterpolator
import com.example.model.Camera2DToolMode
import com.example.model.CameraPathShape
import com.example.model.EditorLayer
import com.example.model.LayerType
import com.example.ui.MotionCraftViewModel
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
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

private enum class Camera2DInspectorTab(val label: String) {
    TRANSFORM("Transform"),
    SHAKE("Shake"),
    LAYERS("Layers"),
    PATH("Path")
}

private enum class Camera2DValueField(val label: String, val unit: String, val range: ClosedFloatingPointRange<Float>) {
    POS_X("Position X", "", -800f..800f),
    POS_Y("Position Y", "", -800f..800f),
    ZOOM("Zoom", "%", 20f..500f),
    ROTATION("Rotation", "°", -360f..360f)
}

private enum class Camera2DViewportDrag {
    NONE,
    MOVE_FRAME,
    CORNER_ZOOM,
    ROTATE_HANDLE,
    MOVE_ANCHOR
}

@Composable
fun Camera2DScreen(
    viewModel: MotionCraftViewModel,
    onDone: () -> Unit,
    onOpenGraph: () -> Unit = {},
    onSwitchTo3D: () -> Unit = {}
) {
    val context = LocalContext.current
    val fontRegistry = remember(context) { FontRegistry(context) }
    val project by viewModel.currentProject.collectAsStateWithLifecycle()
    val playheadMs by viewModel.playheadMs.collectAsStateWithLifecycle()
    val isPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()
    val autoKey by viewModel.cameraAutoKey.collectAsStateWithLifecycle()

    BackHandler {
        viewModel.stopPlayback()
        onDone()
    }

    val currentProject = project ?: return
    val cameraLayer = currentProject.layers.firstOrNull { it.type == LayerType.CAMERA_2D }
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
                    Text("No 2D Camera layer found", color = McSilverMuted)
                }
            }
        }
        return
    }

    var fullCanvasView by remember { mutableStateOf(false) }
    var activeTab by remember { mutableStateOf(Camera2DInspectorTab.TRANSFORM) }
    var editingField by remember { mutableStateOf<Camera2DValueField?>(null) }

    val eval = KeyframeInterpolator.evaluate(cameraLayer, playheadMs)
    val pose = FrameCanvasRenderer.evaluate2DCameraPose(cameraLayer, timeMs = playheadMs)
    val sceneLayers = currentProject.layers.filter {
        !it.is3DOnlyLayer &&
            it.type != LayerType.AUDIO &&
            it.type != LayerType.CAMERA_3D &&
            it.type != LayerType.CAMERA_2D &&
            it.type != LayerType.EFFECT
    }

    val bitmapCache = remember(currentProject.id) { mutableStateMapOf<String, Bitmap>() }
    val quantizedBucket = (playheadMs / 120L) * 120L
    LaunchedEffect(sceneLayers.map { it.id }, quantizedBucket) {
        for (layer in sceneLayers) {
            val path = layer.mediaUri ?: continue
            if (layer.type == LayerType.IMAGE) {
                val key = "c2d_img:$path"
                if (!bitmapCache.containsKey(key)) {
                    viewModel.mediaHelper.loadImageBitmap(path, 540)?.let { bitmapCache[key] = it }
                }
            } else if (layer.type == LayerType.VIDEO) {
                val mediaTime = (playheadMs - layer.startTimeMs + layer.mediaTrimStartMs).coerceAtLeast(0L)
                val q = (mediaTime / 120L) * 120L
                val key = "c2d_vid:$path:$q"
                if (!bitmapCache.containsKey(key)) {
                    viewModel.mediaHelper.loadVideoFrame(path, q, 540)?.let {
                        bitmapCache["c2d_vid_latest:${layer.id}"] = it
                        bitmapCache[key] = it
                    }
                }
            }
        }
    }

    fun lookupBitmap(layer: EditorLayer, nowMs: Long): Bitmap? {
        val path = layer.mediaUri ?: return null
        return if (layer.type == LayerType.IMAGE) {
            bitmapCache["c2d_img:$path"]
        } else {
            val mediaTime = (nowMs - layer.startTimeMs + layer.mediaTrimStartMs).coerceAtLeast(0L)
            val q = (mediaTime / 120L) * 120L
            bitmapCache["c2d_vid:$path:$q"] ?: bitmapCache["c2d_vid_latest:${layer.id}"]
        }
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
            // 1. Top Bar: Back, 2D | 3D Switch (2D active), purple Done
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
                        .testTag("camera_2d_back"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = McWhite, modifier = Modifier.size(18.dp))
                }

                // 2D | 3D Switch (2D active)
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
                            .background(McPurpleVibrant)
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .testTag("camera_2d_switch_2d"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("2D", style = MaterialTheme.typography.labelLarge, color = McWhite)
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                viewModel.stopPlayback()
                                viewModel.switchWorkspace(to3D = true)
                                onSwitchTo3D()
                            }
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .testTag("camera_2d_switch_3d"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("3D", style = MaterialTheme.typography.labelLarge, color = McSilverMuted)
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
                        .testTag("camera_2d_done"),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Done", style = MaterialTheme.typography.labelLarge, color = McWhite)
                }
            }

            // 2. Interactive 2D Camera Viewport + Floating Tools
            Column(modifier = Modifier.weight(0.45f).background(Color(0xFF0A0A0E))) {
                Camera2DViewportBox(
                    project = currentProject,
                    cameraLayer = cameraLayer,
                    playheadMs = playheadMs,
                    fullCanvasView = fullCanvasView,
                    fontRegistry = fontRegistry,
                    bitmapLookup = { l, t -> lookupBitmap(l, t) },
                    onToggleFullCanvas = { fullCanvasView = it },
                    onDragCamera = { dx, dy, zoomMul, rotDelta, isAnchor ->
                        viewModel.applyCamera2DViewportDrag(
                            dxPx = dx,
                            dyPx = dy,
                            zoomMultiplier = zoomMul,
                            rotationDeltaDeg = rotDelta,
                            isAnchorDrag = isAnchor
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )

                // 3. Floating Tool Bar: Move, Zoom, Rotate, Shake, Anchor, Reset
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(McObsidian)
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Camera2DToolMode.entries.forEach { mode ->
                        val selected = cameraLayer.camera2DMode == mode && mode != Camera2DToolMode.RESET
                        Column(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) McPurpleVibrant.copy(alpha = 0.28f) else McSurface)
                                .border(1.dp, if (selected) McPurpleVibrant else McSurfaceBorder, RoundedCornerShape(8.dp))
                                .clickable {
                                    if (mode == Camera2DToolMode.SHAKE) {
                                        activeTab = Camera2DInspectorTab.SHAKE
                                    }
                                    viewModel.setCamera2DMode(mode)
                                }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                                .testTag("camera_2d_tool_${mode.name.lowercase()}"),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .border(1.5.dp, if (selected) McPurpleLight else McSilver, RoundedCornerShape(4.dp))
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(mode.label, style = MaterialTheme.typography.labelSmall, color = if (selected) McWhite else McSilver)
                        }
                    }
                }
            }

            // 4. Transport Row: Timecode, Prev, Play, Next, Auto-key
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
                            .clickable { viewModel.togglePlayback() }
                            .testTag("camera_2d_play_btn"),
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
                        .testTag("camera_2d_autokey_toggle"),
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

            // 5. Keyframe Lanes: Position, Zoom, Rotation
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(McObsidian)
                    .padding(horizontal = 14.dp, vertical = 2.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Camera2DLaneRow("Position", cameraLayer, playheadMs) { viewModel.seekTo(it) }
                Camera2DLaneRow("Zoom", cameraLayer, playheadMs) { viewModel.seekTo(it) }
                Camera2DLaneRow("Rotation", cameraLayer, playheadMs) { viewModel.seekTo(it) }
            }

            // 6. Inspector Tabs: Transform, Shake, Layers, Path
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(McObsidian)
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Camera2DInspectorTab.entries.forEach { tab ->
                    val selected = activeTab == tab
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) McPurpleVibrant else McSurface)
                            .border(1.dp, if (selected) McPurpleVibrant else McSurfaceBorder, RoundedCornerShape(10.dp))
                            .clickable { activeTab = tab }
                            .testTag("camera_2d_tab_${tab.name.lowercase()}"),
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
                    .weight(0.55f)
                    .background(McObsidian)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when (activeTab) {
                    Camera2DInspectorTab.TRANSFORM -> {
                        // Position X & Y
                        Text("Position", style = MaterialTheme.typography.labelSmall, color = McSilverMuted)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Camera2DValuePill(
                                prefix = "X",
                                prefixColor = Color(0xFFF87171),
                                valueText = "${pose.posX.roundToInt()}",
                                onTap = { editingField = Camera2DValueField.POS_X },
                                onScrub = { dx -> viewModel.updateCamera2DField("POS_X", pose.posX + dx * 0.8f) },
                                modifier = Modifier.weight(1f).testTag("camera_2d_pos_x")
                            )
                            Camera2DValuePill(
                                prefix = "Y",
                                prefixColor = Color(0xFF4ADE80),
                                valueText = "${pose.posY.roundToInt()}",
                                onTap = { editingField = Camera2DValueField.POS_Y },
                                onScrub = { dx -> viewModel.updateCamera2DField("POS_Y", pose.posY + dx * 0.8f) },
                                modifier = Modifier.weight(1f).testTag("camera_2d_pos_y")
                            )
                            Camera2DDiamondBtn { viewModel.addOrToggleCamera2DKeyframeAtPlayhead() }
                        }

                        // Zoom %
                        Text("Zoom", style = MaterialTheme.typography.labelSmall, color = McSilverMuted)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Camera2DValuePill(
                                prefix = "%",
                                prefixColor = McPurpleLight,
                                valueText = "${(eval.scale * 100f).roundToInt()}",
                                onTap = { editingField = Camera2DValueField.ZOOM },
                                onScrub = { dx -> viewModel.updateCamera2DField("ZOOM", eval.scale * 100f + dx * 0.45f) },
                                modifier = Modifier.weight(1f).testTag("camera_2d_zoom_field")
                            )
                            Camera2DDiamondBtn { viewModel.addOrToggleCamera2DKeyframeAtPlayhead() }
                        }

                        // Rotation °
                        Text("Rotation", style = MaterialTheme.typography.labelSmall, color = McSilverMuted)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Camera2DValuePill(
                                prefix = "°",
                                prefixColor = McPurpleLight,
                                valueText = "${eval.rotation.roundToInt()}",
                                onTap = { editingField = Camera2DValueField.ROTATION },
                                onScrub = { dx -> viewModel.updateCamera2DField("ROTATION", eval.rotation + dx * 0.35f) },
                                modifier = Modifier.weight(1f).testTag("camera_2d_rot_field")
                            )
                            Camera2DDiamondBtn { viewModel.addOrToggleCamera2DKeyframeAtPlayhead() }
                        }
                    }

                    Camera2DInspectorTab.SHAKE -> {
                        Camera2DSliderRow(
                            label = "Amount",
                            valueText = "${(cameraLayer.shakeAmount * 100).roundToInt()}%",
                            value = cameraLayer.shakeAmount,
                            range = 0f..1f
                        ) { viewModel.updateCamera2DShake(amount = it) }
                        Camera2DSliderRow(
                            label = "Speed",
                            valueText = String.format(Locale.US, "%.1fx", cameraLayer.shakeSpeed),
                            value = cameraLayer.shakeSpeed,
                            range = 0.2f..3.0f
                        ) { viewModel.updateCamera2DShake(speed = it) }
                        Camera2DSliderRow(
                            label = "Smoothness",
                            valueText = "${(cameraLayer.shakeSmoothness * 100).roundToInt()}%",
                            value = cameraLayer.shakeSmoothness,
                            range = 0f..1f
                        ) { viewModel.updateCamera2DShake(smoothness = it) }
                    }

                    Camera2DInspectorTab.LAYERS -> {
                        Text(
                            "Layers follow the 2D camera by default. Enable Pin to keep a logo or subtitle fixed on screen.",
                            style = MaterialTheme.typography.bodySmall,
                            color = McSilverMuted
                        )
                        if (sceneLayers.isEmpty()) {
                            Text("Add video, image, text, or shape layers in the editor.", color = McSilverMuted)
                        } else {
                            sceneLayers.forEach { l ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(McSurface)
                                        .border(1.dp, McSurfaceBorder, RoundedCornerShape(12.dp))
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(l.name, style = MaterialTheme.typography.labelLarge, color = McWhite)
                                        Text(
                                            if (l.pinnedIn2DCamera) "Pinned (fixed on screen)" else "Follows camera",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (l.pinnedIn2DCamera) McPurpleLight else McSilverMuted
                                        )
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text("Pin", style = MaterialTheme.typography.labelSmall, color = McSilver)
                                        Switch(
                                            checked = l.pinnedIn2DCamera,
                                            onCheckedChange = { viewModel.toggleLayerPinnedIn2DCamera(l.id) },
                                            colors = SwitchDefaults.colors(checkedThumbColor = McWhite, checkedTrackColor = McPurpleVibrant),
                                            modifier = Modifier.testTag("camera_2d_pin_${l.id}")
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Camera2DInspectorTab.PATH -> {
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
                                        .clickable { viewModel.updateCamera2DPath(shape = shape) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(shape.label, style = MaterialTheme.typography.labelSmall, color = McWhite)
                                }
                            }
                        }
                        Camera2DSliderRow(
                            label = "Path smoothing",
                            valueText = "${(cameraLayer.pathSmoothing * 100).roundToInt()}%",
                            value = cameraLayer.pathSmoothing,
                            range = 0f..1f
                        ) { viewModel.updateCamera2DPath(smoothing = it) }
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
                        .testTag("camera_2d_open_graph_btn"),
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
                        .clickable { viewModel.resetCamera2DTransform() }
                        .testTag("camera_2d_reset_btn"),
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
                        .clickable { viewModel.addOrToggleCamera2DKeyframeAtPlayhead() }
                        .testTag("camera_2d_keyframe_btn"),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Add keyframe", style = MaterialTheme.typography.labelLarge, color = McWhite)
                }
            }
        }
    }

    editingField?.let { field ->
        val currentVal = when (field) {
            Camera2DValueField.POS_X -> eval.posX
            Camera2DValueField.POS_Y -> eval.posY
            Camera2DValueField.ZOOM -> eval.scale * 100f
            Camera2DValueField.ROTATION -> eval.rotation
        }
        Camera2DValueEditDialog(
            field = field,
            initialValue = currentVal,
            onDismiss = { editingField = null },
            onApply = { newVal ->
                viewModel.updateCamera2DField(field.name, newVal)
                editingField = null
            }
        )
    }
}

@Composable
private fun Camera2DViewportBox(
    project: com.example.model.MotionProject,
    cameraLayer: EditorLayer,
    playheadMs: Long,
    fullCanvasView: Boolean,
    fontRegistry: FontRegistry,
    bitmapLookup: (EditorLayer, Long) -> Bitmap?,
    onToggleFullCanvas: (Boolean) -> Unit,
    onDragCamera: (dx: Float, dy: Float, zoomMul: Float, rotDelta: Float, isAnchor: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val eval = KeyframeInterpolator.evaluate(cameraLayer, playheadMs)
    val pose = FrameCanvasRenderer.evaluate2DCameraPose(cameraLayer, timeMs = playheadMs)

    // Find previous keyframe for dashed ghost frame + dashed trajectory line
    val sortedKfs = remember(cameraLayer.keyframes) { cameraLayer.keyframes.sortedBy { it.timeMs } }
    val prevKf = sortedKfs.lastOrNull { it.timeMs < playheadMs - 60L }

    val latestMode by rememberUpdatedState(cameraLayer.camera2DMode)
    val latestOnDrag by rememberUpdatedState(onDragCamera)
    val latestFullCanvas by rememberUpdatedState(fullCanvasView)

    var cachedFrameCenter by remember { mutableStateOf(Offset.Zero) }
    var cachedRotHandle by remember { mutableStateOf(Offset.Zero) }
    var cachedCorners by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var cachedUnitScale by remember { mutableStateOf(1f) }
    val latestFrameCenter by rememberUpdatedState(cachedFrameCenter)
    val latestRotHandle by rememberUpdatedState(cachedRotHandle)
    val latestCorners by rememberUpdatedState(cachedCorners)
    val latestUnitScale by rememberUpdatedState(cachedUnitScale)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(Color(0xFF0A0A0E))
            .pointerInput(cameraLayer.id) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val downPos = down.position
                    var prevPos = downPos
                    var multiTouch = false
                    val touchSlop = viewConfiguration.touchSlop
                    var moved = false

                    val rotHandle = latestRotHandle
                    val corners = latestCorners
                    val dragType = when {
                        latestMode == Camera2DToolMode.ANCHOR -> Camera2DViewportDrag.MOVE_ANCHOR
                        hypot(downPos.x - rotHandle.x, downPos.y - rotHandle.y) <= 46f -> Camera2DViewportDrag.ROTATE_HANDLE
                        corners.any { hypot(downPos.x - it.x, downPos.y - it.y) <= 46f } -> Camera2DViewportDrag.CORNER_ZOOM
                        else -> Camera2DViewportDrag.MOVE_FRAME
                    }

                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) break

                        if (pressed.size >= 2) {
                            multiTouch = true
                            moved = true
                            val zoom = event.calculateZoom()
                            val rotDelta = event.calculateRotation()
                            val pan = event.calculatePan()
                            val uScale = latestUnitScale.coerceAtLeast(0.1f)
                            val invZoom = if (abs(zoom) > 0.001f) zoom else 1f
                            if (abs(invZoom - 1f) > 0.001f || abs(rotDelta) > 0.02f || pan.getDistance() > 0.2f) {
                                latestOnDrag(pan.x / uScale, pan.y / uScale, invZoom, rotDelta, false)
                            }
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        } else if (!multiTouch) {
                            val p = pressed.first()
                            if ((p.position - downPos).getDistance() > touchSlop) moved = true
                            if (moved && p.positionChanged()) {
                                val delta = p.position - prevPos
                                val uScale = latestUnitScale.coerceAtLeast(0.1f)
                                val fc = latestFrameCenter
                                when (dragType) {
                                    Camera2DViewportDrag.MOVE_ANCHOR -> {
                                        latestOnDrag(delta.x, delta.y, 1f, 0f, true)
                                    }
                                    Camera2DViewportDrag.ROTATE_HANDLE -> {
                                        val a0 = atan2(prevPos.y - fc.y, prevPos.x - fc.x)
                                        val a1 = atan2(p.position.y - fc.y, p.position.x - fc.x)
                                        var deg = (a1 - a0) * 180f / PI.toFloat()
                                        if (deg > 180f) deg -= 360f
                                        if (deg < -180f) deg += 360f
                                        latestOnDrag(0f, 0f, 1f, deg, false)
                                    }
                                    Camera2DViewportDrag.CORNER_ZOOM -> {
                                        val d0 = (prevPos - fc).getDistance().coerceAtLeast(16f)
                                        val d1 = (p.position - fc).getDistance().coerceAtLeast(12f)
                                        // Dragging corner inward zooms in (smaller crop = higher zoom %), outward zooms out
                                        val factor = (d0 / d1).coerceIn(0.8f, 1.25f)
                                        latestOnDrag(0f, 0f, factor, 0f, false)
                                    }
                                    Camera2DViewportDrag.MOVE_FRAME -> {
                                        when (latestMode) {
                                            Camera2DToolMode.ZOOM -> {
                                                val zMul = (1f - delta.y * 0.005f).coerceIn(0.85f, 1.15f)
                                                latestOnDrag(0f, 0f, zMul, 0f, false)
                                            }
                                            Camera2DToolMode.ROTATE -> {
                                                latestOnDrag(0f, 0f, 1f, delta.x * 0.35f, false)
                                            }
                                            else -> {
                                                val canvasScale = if (latestFullCanvas) 0.52f else 0.78f
                                                latestOnDrag(
                                                    delta.x / (uScale * canvasScale),
                                                    delta.y / (uScale * canvasScale),
                                                    1f,
                                                    0f,
                                                    false
                                                )
                                            }
                                        }
                                    }
                                    Camera2DViewportDrag.NONE -> Unit
                                }
                                prevPos = p.position
                                p.consume()
                            }
                        }
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val viewW = size.width
            val viewH = size.height
            val projRatio = (project.aspectWidth.toFloat() / project.aspectHeight.toFloat()).coerceIn(0.45f, 2.0f)
            val viewScaleFactor = if (fullCanvasView) 0.52f else 0.78f

            // Fit base project canvas inside viewport
            val maxCanvasH = viewH * viewScaleFactor
            val maxCanvasW = viewW * viewScaleFactor
            val baseH: Float
            val baseW: Float
            if (maxCanvasW / maxCanvasH > projRatio) {
                baseH = maxCanvasH
                baseW = baseH * projRatio
            } else {
                baseW = maxCanvasW
                baseH = baseW / projRatio
            }
            val baseLeft = (viewW - baseW) * 0.5f
            val baseTop = (viewH - baseH) * 0.5f + viewH * 0.04f
            val uScale = (minOf(baseW, baseH) / 1080f).coerceAtLeast(0.05f)
            cachedUnitScale = uScale

            // 1. Draw the full un-transformed 2D workspace scene cleanly inside the workspace canvas rect
            drawIntoCanvas { c ->
                val save = c.nativeCanvas.save()
                c.nativeCanvas.translate(baseLeft, baseTop)
                FrameCanvasRenderer.drawFrame(
                    canvas = c.nativeCanvas,
                    width = baseW,
                    height = baseH,
                    project = project,
                    timeMs = playheadMs,
                    fontRegistry = fontRegistry,
                    bitmapLookup = bitmapLookup,
                    apply2DCamera = false
                )
                c.nativeCanvas.restoreToCount(save)
            }

            // Compute exact camera crop rectangle in viewport coordinates matching FrameCanvasRenderer inverse matrix
            fun computeCameraCorners(
                camPosX: Float,
                camPosY: Float,
                camZoom: Float,
                camRot: Float,
                anchorX: Float,
                anchorY: Float
            ): List<Offset> {
                val pivotX = baseW * (0.5f + anchorX)
                val pivotY = baseH * (0.5f + anchorY)
                val worldCenterX = pivotX + camPosX * uScale
                val worldCenterY = pivotY + camPosY * uScale
                val rad = camRot * PI.toFloat() / 180f
                val cosR = cos(rad)
                val sinR = sin(rad)
                val z = camZoom.coerceIn(0.2f, 5.0f)

                fun mapCorner(outX: Float, outY: Float): Offset {
                    val ox = (outX - pivotX) / z
                    val oy = (outY - pivotY) / z
                    val wx = worldCenterX + ox * cosR - oy * sinR
                    val wy = worldCenterY + ox * sinR + oy * cosR
                    return Offset(baseLeft + wx, baseTop + wy)
                }
                return listOf(
                    mapCorner(0f, 0f),
                    mapCorner(baseW, 0f),
                    mapCorner(baseW, baseH),
                    mapCorner(0f, baseH)
                )
            }

            val camCorners = computeCameraCorners(
                camPosX = pose.posX + pose.shakeDx,
                camPosY = pose.posY + pose.shakeDy,
                camZoom = pose.zoom,
                camRot = pose.rotation + pose.shakeRot,
                anchorX = pose.anchorX,
                anchorY = pose.anchorY
            )
            cachedCorners = camCorners
            val camCenter = Offset(
                (camCorners[0].x + camCorners[2].x) * 0.5f,
                (camCorners[0].y + camCorners[2].y) * 0.5f
            )
            cachedFrameCenter = camCenter

            val cameraPolygonPath = android.graphics.Path().apply {
                moveTo(camCorners[0].x, camCorners[0].y)
                lineTo(camCorners[1].x, camCorners[1].y)
                lineTo(camCorners[2].x, camCorners[2].y)
                lineTo(camCorners[3].x, camCorners[3].y)
                close()
            }

            // 2. Dim everything outside the purple camera frame (Page 15 & 16)
            val outsidePath = android.graphics.Path().apply {
                addRect(0f, 0f, viewW, viewH, android.graphics.Path.Direction.CW)
            }
            outsidePath.op(cameraPolygonPath, android.graphics.Path.Op.DIFFERENCE)
            drawPath(
                path = outsidePath.asComposePath(),
                color = Color.Black.copy(alpha = 0.62f)
            )

            // 3. Draw dashed ghost frame & dashed connector line from previous keyframe (Page 15 & 16)
            if (prevKf != null) {
                val ghostCorners = computeCameraCorners(
                    camPosX = prevKf.posX,
                    camPosY = prevKf.posY,
                    camZoom = prevKf.scale,
                    camRot = prevKf.rotation,
                    anchorX = pose.anchorX,
                    anchorY = pose.anchorY
                )
                val ghostCenter = Offset(
                    (ghostCorners[0].x + ghostCorners[2].x) * 0.5f,
                    (ghostCorners[0].y + ghostCorners[2].y) * 0.5f
                )
                val ghostPath = Path().apply {
                    moveTo(ghostCorners[0].x, ghostCorners[0].y)
                    lineTo(ghostCorners[1].x, ghostCorners[1].y)
                    lineTo(ghostCorners[2].x, ghostCorners[2].y)
                    lineTo(ghostCorners[3].x, ghostCorners[3].y)
                    close()
                }
                drawPath(
                    path = ghostPath,
                    color = Color.White.copy(alpha = 0.35f),
                    style = Stroke(width = 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f))
                )
                drawLine(
                    color = McPurpleLight.copy(alpha = 0.7f),
                    start = ghostCenter,
                    end = camCenter,
                    strokeWidth = 2.4f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                )
            }

            // 4. Draw purple camera frame outline
            drawPath(
                path = cameraPolygonPath.asComposePath(),
                color = McPurpleVibrant,
                style = Stroke(width = 3.2f)
            )

            // 5. Top stem + circular rotation handle above frame
            val topMid = Offset(
                (camCorners[0].x + camCorners[1].x) * 0.5f,
                (camCorners[0].y + camCorners[1].y) * 0.5f
            )
            val edgeDx = camCorners[1].x - camCorners[0].x
            val edgeDy = camCorners[1].y - camCorners[0].y
            val edgeLen = hypot(edgeDx, edgeDy).coerceAtLeast(1f)
            val upX = edgeDy / edgeLen
            val upY = -edgeDx / edgeLen
            val rotHandle = Offset(topMid.x + upX * 32f, topMid.y + upY * 32f)
            cachedRotHandle = rotHandle

            drawLine(McPurpleVibrant, topMid, rotHandle, strokeWidth = 2.6f)
            drawCircle(Color.White, radius = 8f, center = rotHandle)
            drawCircle(McPurpleVibrant, radius = 8f, center = rotHandle, style = Stroke(width = 2.2f))

            // 6. 4 Corner white square zoom handles
            val hSize = 13f
            camCorners.forEach { corner ->
                drawRect(
                    color = Color.White,
                    topLeft = Offset(corner.x - hSize / 2f, corner.y - hSize / 2f),
                    size = Size(hSize, hSize)
                )
                drawRect(
                    color = McPurpleVibrant,
                    topLeft = Offset(corner.x - hSize / 2f, corner.y - hSize / 2f),
                    size = Size(hSize, hSize),
                    style = Stroke(width = 2f)
                )
            }

            // 7. Center "+" crosshair (moves when Anchor tool drags anchorX/Y)
            val pivotScreen = Offset(
                baseLeft + baseW * (0.5f + pose.anchorX) + (pose.posX + pose.shakeDx) * uScale,
                baseTop + baseH * (0.5f + pose.anchorY) + (pose.posY + pose.shakeDy) * uScale
            )
            drawLine(Color.White.copy(alpha = 0.85f), Offset(pivotScreen.x - 12f, pivotScreen.y), Offset(pivotScreen.x + 12f, pivotScreen.y), strokeWidth = 2f)
            drawLine(Color.White.copy(alpha = 0.85f), Offset(pivotScreen.x, pivotScreen.y - 12f), Offset(pivotScreen.x, pivotScreen.y + 12f), strokeWidth = 2f)
        }

        // Top Chips: "Camera view" & "Full canvas" + "2D workspace · Camera 1"
        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 12.dp, top = 8.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (!fullCanvasView) McPurpleVibrant else McObsidian.copy(alpha = 0.88f))
                        .border(1.dp, if (!fullCanvasView) McPurpleVibrant else McSurfaceBorder, RoundedCornerShape(10.dp))
                        .clickable { onToggleFullCanvas(false) }
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                        .testTag("camera_2d_chip_camera_view")
                ) {
                    Text("Camera view", style = MaterialTheme.typography.labelSmall, color = McWhite)
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (fullCanvasView) McPurpleVibrant else McObsidian.copy(alpha = 0.88f))
                        .border(1.dp, if (fullCanvasView) McPurpleVibrant else McSurfaceBorder, RoundedCornerShape(10.dp))
                        .clickable { onToggleFullCanvas(true) }
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                        .testTag("camera_2d_chip_full_canvas")
                ) {
                    Text("Full canvas", style = MaterialTheme.typography.labelSmall, color = McWhite)
                }
            }
            Text(
                text = "2D workspace · ${cameraLayer.name}",
                style = MaterialTheme.typography.labelSmall,
                color = McPurpleLight
            )
        }

        // Right-top live Zoom badge
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(end = 12.dp, top = 10.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(McObsidian.copy(alpha = 0.85f))
                .border(1.dp, McSurfaceBorder, RoundedCornerShape(8.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Text(
                text = "${(eval.scale * 100f).roundToInt()}%",
                style = MaterialTheme.typography.labelSmall,
                color = McSilver
            )
        }
    }
}

@Composable
private fun Camera2DLaneRow(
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
                .height(22.dp)
                .clip(RoundedCornerShape(7.dp))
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
                val r = 5.dp.toPx()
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
private fun Camera2DValuePill(
    prefix: String,
    prefixColor: Color,
    valueText: String,
    onTap: () -> Unit,
    onScrub: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .height(38.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(McSurface)
            .border(1.dp, McSurfaceBorder, RoundedCornerShape(10.dp))
            .clickable(onClick = onTap)
            .pointerInput(prefix) {
                detectDragGestures { change, drag ->
                    change.consume()
                    onScrub(drag.x)
                }
            }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(prefix, color = prefixColor, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
        Text(valueText, color = McWhite, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun Camera2DDiamondBtn(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clickable(onClick = onClick),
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

@Composable
private fun Camera2DSliderRow(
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
private fun Camera2DValueEditDialog(
    field: Camera2DValueField,
    initialValue: Float,
    onDismiss: () -> Unit,
    onApply: (Float) -> Unit
) {
    var sliderVal by remember { mutableStateOf(initialValue.coerceIn(field.range.start, field.range.endInclusive)) }
    var textVal by remember { mutableStateOf(String.format(Locale.US, "%.0f", sliderVal)) }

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
                        textVal = String.format(Locale.US, "%.0f", it)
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
