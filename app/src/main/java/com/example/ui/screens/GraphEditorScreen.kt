package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.engine.KeyframeInterpolator
import com.example.model.EasingType
import com.example.model.EditorLayer
import com.example.model.GraphProperty
import com.example.model.Keyframe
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
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

private enum class GraphBottomMode(val label: String) {
    VALUE("Value"),
    SPEED("Speed"),
    TIME_REMAP("Time remap")
}

private enum class GraphDragTarget {
    NONE,
    KEYFRAME,
    OUT_HANDLE,
    IN_HANDLE
}

@Composable
fun GraphEditorScreen(
    viewModel: MotionCraftViewModel,
    onDone: () -> Unit
) {
    val project by viewModel.currentProject.collectAsStateWithLifecycle()
    val selectedLayerId by viewModel.selectedLayerId.collectAsStateWithLifecycle()
    val playheadMs by viewModel.playheadMs.collectAsStateWithLifecycle()
    val activeKfId by viewModel.activeKeyframeId.collectAsStateWithLifecycle()
    val copiedMotion by viewModel.copiedMotionKeyframes.collectAsStateWithLifecycle()

    BackHandler { onDone() }

    val currentProject = project
    val layer = currentProject?.layers?.firstOrNull { it.id == selectedLayerId }
        ?: currentProject?.layers?.firstOrNull { it.type != LayerType.AUDIO && it.type != LayerType.EFFECT }

    if (layer == null) {
        Scaffold(containerColor = McBlack) { pad ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(pad)
                    .statusBarsPadding()
                    .padding(16.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(McSurface)
                        .clickable { onDone() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = McWhite)
                }
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Select a layer to open Graph editor", color = McSilverMuted)
                }
            }
        }
        return
    }

    var selectedProp by remember { mutableStateOf(GraphProperty.POSITION) }
    var bottomMode by remember { mutableStateOf(GraphBottomMode.VALUE) }
    var graphZoom by remember { mutableStateOf(1.0f) }

    val sortedKeyframes = remember(layer.keyframes) { layer.keyframes.sortedBy { it.timeMs } }
    val selectedKf = sortedKeyframes.firstOrNull { it.id == activeKfId } ?: sortedKeyframes.firstOrNull()

    val presetChoices = remember {
        listOf(
            "Linear" to EasingType.LINEAR,
            "Ease" to EasingType.SMOOTH,
            "Bounce" to EasingType.BOUNCE,
            "Elastic" to EasingType.ELASTIC,
            "Overshoot" to EasingType.OVERSHOOT,
            "Custom" to EasingType.CUSTOM
        )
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
            // Top bar: Back | "Graph editor" | Done
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(McObsidian)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(McSurface)
                        .border(1.dp, McSurfaceBorder, RoundedCornerShape(10.dp))
                        .clickable { onDone() }
                        .testTag("graph_back_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = McWhite, modifier = Modifier.size(18.dp))
                }

                Text("Graph editor", style = MaterialTheme.typography.titleLarge, color = McWhite)

                Box(
                    modifier = Modifier
                        .height(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Brush.horizontalGradient(listOf(McPurpleVibrant, McPurpleDeep)))
                        .clickable { onDone() }
                        .padding(horizontal = 18.dp)
                        .testTag("graph_done_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Done", style = MaterialTheme.typography.labelLarge, color = McWhite)
                }
            }

            // Property tabs: Position, Scale, Rotation, Opacity, 3D depth (or FOV for Camera)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(McBlack)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GraphProperty.entries.forEach { prop ->
                    val selected = selectedProp == prop
                    val label = when {
                        prop == GraphProperty.OPACITY && layer.type == LayerType.CAMERA_3D -> "FOV"
                        prop == GraphProperty.SCALE && layer.type == LayerType.CAMERA_2D -> "Zoom"
                        else -> prop.label
                    }
                    Box(
                        modifier = Modifier
                            .height(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) McPurpleVibrant else McSurface)
                            .border(1.dp, if (selected) McPurpleVibrant else McSurfaceBorder, RoundedCornerShape(10.dp))
                            .clickable { selectedProp = prop }
                            .padding(horizontal = 14.dp)
                            .testTag("graph_prop_${prop.name.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(label, style = MaterialTheme.typography.labelMedium, color = if (selected) McWhite else McSilver)
                    }
                }
            }

            // Interactive Curve Canvas
            GraphCurveCanvas(
                layer = layer,
                sortedKeyframes = sortedKeyframes,
                selectedKeyframe = selectedKf,
                property = selectedProp,
                bottomMode = bottomMode,
                playheadMs = playheadMs,
                zoom = graphZoom,
                onZoomChange = { graphZoom = (graphZoom * it).coerceIn(1f, 4f) },
                onSelectKeyframe = { kf ->
                    viewModel.selectKeyframeDiamond(layer.id, kf.id)
                },
                onUpdateKeyframe = { kfId, mutator ->
                    viewModel.updateLayerKeyframeById(layer.id, kfId, mutator)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 14.dp)
            )

            Spacer(modifier = Modifier.height(10.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Easing presets", style = MaterialTheme.typography.labelMedium, color = McSilver)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    presetChoices.forEach { (label, easing) ->
                        val isSelected = selectedKf?.easing == easing
                        Box(
                            modifier = Modifier
                                .height(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isSelected) McPurpleVibrant else McSurface)
                                .border(1.dp, if (isSelected) McPurpleVibrant else McSurfaceBorder, RoundedCornerShape(10.dp))
                                .clickable {
                                    val target = selectedKf ?: return@clickable
                                    viewModel.updateLayerKeyframeById(layer.id, target.id) { kf ->
                                        kf.copy(easing = easing)
                                    }
                                }
                                .padding(horizontal = 14.dp)
                                .testTag("graph_easing_${easing.name.lowercase()}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(label, style = MaterialTheme.typography.labelMedium, color = if (isSelected) McWhite else McSilver)
                        }
                    }
                }

                // Speed ramp controls
                Text("Speed ramp", style = MaterialTheme.typography.labelMedium, color = McSilver)

                val speedVal = selectedKf?.speedRamp ?: 1.0f
                val influenceVal = selectedKf?.speedInfluence ?: 0.45f

                GraphSliderRow(
                    label = "Speed",
                    valueText = String.format(Locale.US, "%.1fx", speedVal),
                    value = speedVal,
                    range = 0.25f..3.0f,
                    onValueChange = { v ->
                        val target = selectedKf ?: return@GraphSliderRow
                        viewModel.updateLayerKeyframeById(layer.id, target.id) { it.copy(speedRamp = v) }
                    }
                )

                GraphSliderRow(
                    label = "Influence",
                    valueText = "${(influenceVal * 100f).roundToInt()}%",
                    value = influenceVal,
                    range = 0f..1f,
                    onValueChange = { v ->
                        val target = selectedKf ?: return@GraphSliderRow
                        viewModel.updateLayerKeyframeById(layer.id, target.id) { kf ->
                            val clampedInf = v.coerceIn(0.05f, 0.95f)
                            kf.copy(
                                speedInfluence = v,
                                outHandleX = clampedInf * 0.7f,
                                inHandleX = clampedInf * 0.7f
                            )
                        }
                    }
                )

                // Add keyframe + Copy motion buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(McSurface)
                            .border(1.dp, McSurfaceBorder, RoundedCornerShape(12.dp))
                            .clickable {
                                val t = if (sortedKeyframes.isEmpty()) {
                                    layer.startTimeMs
                                } else {
                                    playheadMs.coerceIn(layer.startTimeMs, layer.endTimeMs)
                                }
                                viewModel.addGraphKeyframeAtTime(layer.id, t)
                            }
                            .testTag("graph_add_keyframe_btn"),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .rotate(45f)
                                .background(McWhite, RoundedCornerShape(1.5.dp))
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Add keyframe", style = MaterialTheme.typography.labelLarge, color = McWhite)
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(McSurface)
                            .border(1.dp, McSurfaceBorder, RoundedCornerShape(12.dp))
                            .clickable {
                                viewModel.selectLayer(layer.id)
                                viewModel.copyMotionFromSelectedLayer()
                            }
                            .testTag("graph_copy_motion_btn"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Copy motion", style = MaterialTheme.typography.labelLarge, color = McWhite)
                    }

                    if (copiedMotion.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .height(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(McPurpleVibrant.copy(alpha = 0.22f))
                                .border(1.dp, McPurpleVibrant, RoundedCornerShape(12.dp))
                                .clickable {
                                    viewModel.selectLayer(layer.id)
                                    viewModel.pasteMotionToSelectedLayer()
                                }
                                .padding(horizontal = 12.dp)
                                .testTag("graph_paste_motion_btn"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Paste", style = MaterialTheme.typography.labelLarge, color = McWhite)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Bottom tabs: Value | Speed | Time remap
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, McSurfaceBorder.copy(alpha = 0.5f))
                    .background(McObsidian)
                    .padding(vertical = 10.dp, horizontal = 14.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                GraphBottomMode.entries.forEach { mode ->
                    val selected = bottomMode == mode
                    Text(
                        text = mode.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) McPurpleLight else McSilverMuted,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { bottomMode = mode }
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                            .testTag("graph_mode_${mode.name.lowercase()}")
                    )
                }
            }
        }
    }
}

private fun extractPropertyValue(kf: Keyframe, prop: GraphProperty, isCamera: Boolean): Float = when (prop) {
    GraphProperty.POSITION -> kf.posX
    GraphProperty.SCALE -> kf.scale * 100f
    GraphProperty.ROTATION -> kf.rotation
    GraphProperty.OPACITY -> if (isCamera) kf.fov else kf.opacity * 100f
    GraphProperty.DEPTH_3D -> kf.depthZ
}

private fun propertyRange(prop: GraphProperty, isCamera: Boolean): ClosedFloatingPointRange<Float> = when (prop) {
    GraphProperty.POSITION -> -400f..400f
    GraphProperty.SCALE -> 10f..400f
    GraphProperty.ROTATION -> -180f..180f
    GraphProperty.OPACITY -> if (isCamera) 20f..100f else 0f..100f
    GraphProperty.DEPTH_3D -> -300f..300f
}

private fun patchPropertyValue(kf: Keyframe, prop: GraphProperty, value: Float, isCamera: Boolean): Keyframe = when (prop) {
    GraphProperty.POSITION -> kf.copy(posX = value.coerceIn(-600f, 600f))
    GraphProperty.SCALE -> kf.copy(scale = (value / 100f).coerceIn(0.01f, 10f))
    GraphProperty.ROTATION -> kf.copy(rotation = value.coerceIn(-360f, 360f))
    GraphProperty.OPACITY -> if (isCamera) kf.copy(fov = value.coerceIn(20f, 100f)) else kf.copy(opacity = (value / 100f).coerceIn(0f, 1f))
    GraphProperty.DEPTH_3D -> kf.copy(depthZ = value.coerceIn(-400f, 400f))
}

@Composable
private fun GraphCurveCanvas(
    layer: EditorLayer,
    sortedKeyframes: List<Keyframe>,
    selectedKeyframe: Keyframe?,
    property: GraphProperty,
    bottomMode: GraphBottomMode,
    playheadMs: Long,
    zoom: Float,
    onZoomChange: (Float) -> Unit,
    onSelectKeyframe: (Keyframe) -> Unit,
    onUpdateKeyframe: (String, (Keyframe) -> Keyframe) -> Unit,
    modifier: Modifier = Modifier
) {
    val isCamera = layer.type == LayerType.CAMERA_3D
    val range = propertyRange(property, isCamera)
    val spanMs = (layer.endTimeMs - layer.startTimeMs).coerceAtLeast(1000L)
    val visibleSpanMs = (spanMs.toFloat() / zoom).toLong().coerceAtLeast(400L)
    val windowStartMs = (playheadMs - visibleSpanMs / 2L).coerceIn(layer.startTimeMs, (layer.endTimeMs - visibleSpanMs).coerceAtLeast(layer.startTimeMs))
    val windowEndMs = (windowStartMs + visibleSpanMs).coerceAtLeast(windowStartMs + 400L)

    val latestKeyframes by rememberUpdatedState(sortedKeyframes)
    val latestSelected by rememberUpdatedState(selectedKeyframe)
    val latestOnSelect by rememberUpdatedState(onSelectKeyframe)
    val latestOnUpdate by rememberUpdatedState(onUpdateKeyframe)
    val latestOnZoom by rememberUpdatedState(onZoomChange)

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF151026), Color(0xFF0C0B12))
                )
            )
            .border(1.dp, McSurfaceBorder, RoundedCornerShape(16.dp))
            .testTag("graph_curve_canvas")
            .pointerInput(property, windowStartMs, windowEndMs) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val w = size.width.toFloat().coerceAtLeast(1f)
                    val h = size.height.toFloat().coerceAtLeast(1f)
                    val padL = 36f
                    val padR = 24f
                    val padT = 26f
                    val padB = 34f
                    val plotW = (w - padL - padR).coerceAtLeast(1f)
                    val plotH = (h - padT - padB).coerceAtLeast(1f)

                    fun timeToX(tMs: Long): Float =
                        padL + ((tMs - windowStartMs).toFloat() / (windowEndMs - windowStartMs).toFloat()) * plotW

                    fun valToY(v: Float): Float {
                        val norm = ((v - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)
                        return padT + (1f - norm) * plotH
                    }

                    fun xToTime(x: Float): Long {
                        val frac = ((x - padL) / plotW).coerceIn(0f, 1f)
                        return windowStartMs + (frac * (windowEndMs - windowStartMs)).toLong()
                    }

                    fun yToVal(y: Float): Float {
                        val norm = (1f - (y - padT) / plotH).coerceIn(0f, 1f)
                        return range.start + norm * (range.endInclusive - range.start)
                    }

                    var targetType = GraphDragTarget.NONE
                    var activeId: String? = null

                    val sel = latestSelected
                    val selIdx = if (sel != null) latestKeyframes.indexOfFirst { it.id == sel.id } else -1

                    // Check handles of selected keyframe first (44px+ hit zone)
                    if (sel != null) {
                        val sx = timeToX(sel.timeMs)
                        val sy = valToY(extractPropertyValue(sel, property, isCamera))
                        val nextKf = latestKeyframes.getOrNull(selIdx + 1)
                        val prevKf = latestKeyframes.getOrNull(selIdx - 1)

                        if (nextKf != null) {
                            val nx = timeToX(nextKf.timeMs)
                            val ny = valToY(extractPropertyValue(nextKf, property, isCamera))
                            val outPos = Offset(sx + (nx - sx) * sel.outHandleX, sy + (ny - sy) * sel.outHandleY)
                            if (hypot(down.position.x - outPos.x, down.position.y - outPos.y) <= 44f) {
                                targetType = GraphDragTarget.OUT_HANDLE
                                activeId = sel.id
                            }
                        }
                        if (targetType == GraphDragTarget.NONE && prevKf != null) {
                            val px = timeToX(prevKf.timeMs)
                            val py = valToY(extractPropertyValue(prevKf, property, isCamera))
                            val inPos = Offset(sx - (sx - px) * sel.inHandleX, sy - (sy - py) * (1f - sel.inHandleY))
                            if (hypot(down.position.x - inPos.x, down.position.y - inPos.y) <= 44f) {
                                targetType = GraphDragTarget.IN_HANDLE
                                activeId = sel.id
                            }
                        }
                    }

                    // Otherwise check keyframe diamonds
                    if (targetType == GraphDragTarget.NONE) {
                        for (kf in latestKeyframes) {
                            val kx = timeToX(kf.timeMs)
                            val ky = valToY(extractPropertyValue(kf, property, isCamera))
                            if (hypot(down.position.x - kx, down.position.y - ky) <= 44f) {
                                targetType = GraphDragTarget.KEYFRAME
                                activeId = kf.id
                                latestOnSelect(kf)
                                break
                            }
                        }
                    }

                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) break

                        if (pressed.size >= 2) {
                            val zoomFactor = event.calculateZoom()
                            if (abs(zoomFactor - 1f) > 0.005f) {
                                latestOnZoom(zoomFactor)
                            }
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        } else {
                            val p = pressed.first()
                            if (p.positionChanged() && activeId != null) {
                                val currentList = latestKeyframes
                                val idx = currentList.indexOfFirst { it.id == activeId }
                                val kf = currentList.getOrNull(idx)
                                if (kf != null) {
                                    when (targetType) {
                                        GraphDragTarget.KEYFRAME -> {
                                            val minT = currentList.getOrNull(idx - 1)?.timeMs?.plus(60L) ?: layer.startTimeMs
                                            val maxT = currentList.getOrNull(idx + 1)?.timeMs?.minus(60L) ?: layer.endTimeMs
                                            val newTime = xToTime(p.position.x).coerceIn(minT, maxT.coerceAtLeast(minT))
                                            val newVal = yToVal(p.position.y)
                                            latestOnUpdate(kf.id) { cur ->
                                                patchPropertyValue(cur.copy(timeMs = newTime), property, newVal, isCamera)
                                            }
                                        }
                                        GraphDragTarget.OUT_HANDLE -> {
                                            val nextKf = currentList.getOrNull(idx + 1)
                                            if (nextKf != null) {
                                                val sx = timeToX(kf.timeMs)
                                                val sy = valToY(extractPropertyValue(kf, property, isCamera))
                                                val nx = timeToX(nextKf.timeMs)
                                                val ny = valToY(extractPropertyValue(nextKf, property, isCamera))
                                                val dxSpan = (nx - sx).coerceAtLeast(10f)
                                                val dySpan = (ny - sy)
                                                val hx = ((p.position.x - sx) / dxSpan).coerceIn(0.05f, 0.95f)
                                                val hy = if (abs(dySpan) > 8f) {
                                                    ((p.position.y - sy) / dySpan).coerceIn(-0.4f, 1.4f)
                                                } else {
                                                    ((sy - p.position.y) / 90f).coerceIn(-0.4f, 1.4f)
                                                }
                                                latestOnUpdate(kf.id) { cur ->
                                                    cur.copy(
                                                        easing = EasingType.CUSTOM,
                                                        outHandleX = hx,
                                                        outHandleY = hy
                                                    )
                                                }
                                            }
                                        }
                                        GraphDragTarget.IN_HANDLE -> {
                                            val prevKf = currentList.getOrNull(idx - 1)
                                            if (prevKf != null) {
                                                val sx = timeToX(kf.timeMs)
                                                val sy = valToY(extractPropertyValue(kf, property, isCamera))
                                                val px = timeToX(prevKf.timeMs)
                                                val py = valToY(extractPropertyValue(prevKf, property, isCamera))
                                                val dxSpan = (sx - px).coerceAtLeast(10f)
                                                val dySpan = (sy - py)
                                                val hx = ((sx - p.position.x) / dxSpan).coerceIn(0.05f, 0.95f)
                                                val hy = if (abs(dySpan) > 8f) {
                                                    (1f - (sy - p.position.y) / dySpan).coerceIn(-0.4f, 1.4f)
                                                } else {
                                                    (1f - (p.position.y - sy) / 90f).coerceIn(-0.4f, 1.4f)
                                                }
                                                latestOnUpdate(kf.id) { cur ->
                                                    cur.copy(
                                                        easing = EasingType.CUSTOM,
                                                        inHandleX = hx,
                                                        inHandleY = hy
                                                    )
                                                }
                                            }
                                        }
                                        GraphDragTarget.NONE -> Unit
                                    }
                                    p.consume()
                                }
                            }
                        }
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val padL = 36f
            val padR = 24f
            val padT = 26f
            val padB = 34f
            val plotW = (size.width - padL - padR).coerceAtLeast(1f)
            val plotH = (size.height - padT - padB).coerceAtLeast(1f)

            fun timeToX(tMs: Long): Float =
                padL + ((tMs - windowStartMs).toFloat() / (windowEndMs - windowStartMs).toFloat()) * plotW

            fun valToY(v: Float): Float {
                val norm = ((v - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)
                return padT + (1f - norm) * plotH
            }

            // Grid lines (4x4)
            val gridColor = Color.White.copy(alpha = 0.08f)
            for (i in 0..4) {
                val x = padL + plotW * (i / 4f)
                drawLine(gridColor, Offset(x, padT), Offset(x, padT + plotH), strokeWidth = 1.2f)
                val y = padT + plotH * (i / 4f)
                drawLine(gridColor, Offset(padL, y), Offset(padL + plotW, y), strokeWidth = 1.2f)
            }

            // Playhead vertical indicator
            val px = timeToX(playheadMs.coerceIn(windowStartMs, windowEndMs))
            drawLine(McPurpleVibrant.copy(alpha = 0.45f), Offset(px, padT), Offset(px, padT + plotH), strokeWidth = 2f)

            // Sample evaluated curve
            val samples = 72
            val curvePath = Path()
            var prevVal = 0f
            for (i in 0..samples) {
                val frac = i / samples.toFloat()
                val tMs = windowStartMs + (frac * (windowEndMs - windowStartMs)).toLong()
                val eval = KeyframeInterpolator.evaluate(layer, tMs)
                val rawVal = when (property) {
                    GraphProperty.POSITION -> eval.posX
                    GraphProperty.SCALE -> eval.scale * 100f
                    GraphProperty.ROTATION -> eval.rotation
                    GraphProperty.OPACITY -> if (isCamera) eval.fov else eval.opacity * 100f
                    GraphProperty.DEPTH_3D -> eval.depthZ
                }
                val plotY = when (bottomMode) {
                    GraphBottomMode.VALUE -> valToY(rawVal)
                    GraphBottomMode.SPEED -> {
                        val delta = if (i == 0) 0f else abs(rawVal - prevVal) * 6f
                        val norm = (delta / ((range.endInclusive - range.start) * 0.25f)).coerceIn(0f, 1f)
                        padT + (1f - norm) * plotH
                    }
                    GraphBottomMode.TIME_REMAP -> {
                        val remapNorm = ((tMs - layer.startTimeMs).toFloat() / spanMs.toFloat()).coerceIn(0f, 1f)
                        val speedMul = selectedKeyframe?.speedRamp ?: 1f
                        val curved = (remapNorm * speedMul).coerceIn(0f, 1f)
                        padT + (1f - curved) * plotH
                    }
                }
                prevVal = rawVal
                val cx = padL + frac * plotW
                if (i == 0) curvePath.moveTo(cx, plotY) else curvePath.lineTo(cx, plotY)
            }

            drawPath(
                path = curvePath,
                color = Color(0xFFB784FF),
                style = Stroke(width = 4.5f, cap = StrokeCap.Round)
            )

            // Draw keyframe diamonds + Bezier handles for selected diamond
            sortedKeyframes.forEachIndexed { idx, kf ->
                val kx = timeToX(kf.timeMs)
                val ky = valToY(extractPropertyValue(kf, property, isCamera))
                val isSelected = kf.id == selectedKeyframe?.id

                if (isSelected) {
                    val nextKf = sortedKeyframes.getOrNull(idx + 1)
                    if (nextKf != null) {
                        val nx = timeToX(nextKf.timeMs)
                        val ny = valToY(extractPropertyValue(nextKf, property, isCamera))
                        val hx = kx + (nx - kx) * kf.outHandleX
                        val hy = ky + (ny - ky) * kf.outHandleY
                        drawLine(Color.White.copy(alpha = 0.7f), Offset(kx, ky), Offset(hx, hy), strokeWidth = 2f)
                        drawCircle(Color.White, radius = 7.dp.toPx(), center = Offset(hx, hy))
                    }
                    val prevKf = sortedKeyframes.getOrNull(idx - 1)
                    if (prevKf != null) {
                        val pvx = timeToX(prevKf.timeMs)
                        val pvy = valToY(extractPropertyValue(prevKf, property, isCamera))
                        val hx = kx - (kx - pvx) * kf.inHandleX
                        val hy = ky - (ky - pvy) * (1f - kf.inHandleY)
                        drawLine(Color.White.copy(alpha = 0.7f), Offset(kx, ky), Offset(hx, hy), strokeWidth = 2f)
                        drawCircle(Color.White, radius = 7.dp.toPx(), center = Offset(hx, hy))
                    }
                }

                val r = if (isSelected) 9.dp.toPx() else 7.dp.toPx()
                val dPath = Path().apply {
                    moveTo(kx, ky - r)
                    lineTo(kx + r, ky)
                    lineTo(kx, ky + r)
                    lineTo(kx - r, ky)
                    close()
                }
                drawPath(dPath, if (isSelected) McPurpleVibrant else Color(0xFF9361F0))
                drawPath(dPath, Color.White, style = Stroke(width = 2.5f))
            }
        }

        // Axis labels
        val startSec = String.format(Locale.US, "%.0fs", windowStartMs / 1000f)
        val endSec = String.format(Locale.US, "%.1fs", windowEndMs / 1000f).removeSuffix(".0s") + "s"
        Text(
            text = startSec,
            style = MaterialTheme.typography.labelSmall,
            color = McSilverMuted,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 14.dp, bottom = 6.dp)
        )
        Text(
            text = endSec,
            style = MaterialTheme.typography.labelSmall,
            color = McSilverMuted,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 14.dp, bottom = 6.dp)
        )
        Text(
            text = "${range.endInclusive.roundToInt()}",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = McSilverMuted,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 8.dp, top = 8.dp)
        )
        Text(
            text = "${range.start.roundToInt()}",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = McSilverMuted,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 8.dp, bottom = 24.dp)
        )
    }
}

@Composable
private fun GraphSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = McSilver, modifier = Modifier.width(74.dp))
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = McWhite,
                activeTrackColor = McPurpleVibrant,
                inactiveTrackColor = McSurfaceElevated
            ),
            modifier = Modifier.weight(1f).height(28.dp)
        )
        Text(valueText, style = MaterialTheme.typography.labelMedium, color = McWhite, modifier = Modifier.width(46.dp))
    }
}
