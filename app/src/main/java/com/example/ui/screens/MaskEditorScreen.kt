package com.example.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.engine.FontRegistry
import com.example.engine.FrameCanvasRenderer
import com.example.model.EditorLayer
import com.example.model.LayerMask
import com.example.model.LayerType
import com.example.model.MaskBlendMode
import com.example.model.MaskPoint
import com.example.model.MaskShapeType
import com.example.model.MotionProject
import com.example.model.defaultMaskPoints
import com.example.ui.MotionCraftViewModel
import com.example.ui.theme.McBlack
import com.example.ui.theme.McObsidian
import com.example.ui.theme.McPurpleDeep
import com.example.ui.theme.McPurpleVibrant
import com.example.ui.theme.McSilver
import com.example.ui.theme.McSilverMuted
import com.example.ui.theme.McSurface
import com.example.ui.theme.McSurfaceBorder
import com.example.ui.theme.McSurfaceElevated
import com.example.ui.theme.McWhite
import kotlin.math.hypot
import kotlin.math.roundToInt

private enum class MaskDragKind {
    NONE,
    VERTEX,
    HANDLE_IN,
    HANDLE_OUT,
    FREEHAND_DRAW
}

@Composable
fun MaskEditorScreen(
    viewModel: MotionCraftViewModel,
    onDone: () -> Unit
) {
    val context = LocalContext.current
    val fontRegistry = remember(context) { FontRegistry(context) }
    val project by viewModel.currentProject.collectAsStateWithLifecycle()
    val selectedLayerId by viewModel.selectedLayerId.collectAsStateWithLifecycle()
    val playheadMs by viewModel.playheadMs.collectAsStateWithLifecycle()

    BackHandler { onDone() }

    val currentProject = project
    val layer = currentProject?.layers?.firstOrNull { it.id == selectedLayerId }
        ?.takeIf {
            it.type != LayerType.AUDIO &&
                it.type != LayerType.EFFECT &&
                it.type != LayerType.CAMERA_3D &&
                it.type != LayerType.CAMERA_2D
        }

    if (currentProject == null || layer == null) {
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
                    Text("Select a video, image, text, or shape layer first.", color = McSilverMuted)
                }
            }
        }
        return
    }

    var layerPreviewBitmap by remember(layer.id, layer.mediaUri, playheadMs) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(layer.id, layer.mediaUri, playheadMs / 150L) {
        val uri = layer.mediaUri
        if (uri != null) {
            layerPreviewBitmap = when (layer.type) {
                LayerType.IMAGE -> viewModel.mediaHelper.loadImageBitmap(uri, 600)
                LayerType.VIDEO -> {
                    val mTime = (playheadMs - layer.startTimeMs + layer.mediaTrimStartMs).coerceAtLeast(0L)
                    viewModel.mediaHelper.loadVideoFrame(uri, mTime, 600)
                }
                else -> null
            }
        }
    }

    var activeMaskId by remember(layer.id) { mutableStateOf(layer.masks.firstOrNull()?.id) }
    val activeMask = layer.masks.firstOrNull { it.id == activeMaskId } ?: layer.masks.firstOrNull()
    var activeTool by remember(activeMask?.id) {
        mutableStateOf(activeMask?.shapeType ?: MaskShapeType.PEN)
    }

    LaunchedEffect(layer.masks.size) {
        if (activeMaskId == null || layer.masks.none { it.id == activeMaskId }) {
            activeMaskId = layer.masks.firstOrNull()?.id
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
            // Top bar: Back | "Mask" | purple Done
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
                        .testTag("mask_back_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = McWhite, modifier = Modifier.size(18.dp))
                }

                Text("Mask", style = MaterialTheme.typography.titleLarge, color = McWhite)

                Box(
                    modifier = Modifier
                        .height(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Brush.horizontalGradient(listOf(McPurpleVibrant, McPurpleDeep)))
                        .clickable { onDone() }
                        .padding(horizontal = 18.dp)
                        .testTag("mask_done_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Done", style = MaterialTheme.typography.labelLarge, color = McWhite)
                }
            }

            // Layer Preview + Interactive Mask Handles
            MaskPreviewCanvas(
                project = currentProject,
                layer = layer,
                activeMask = activeMask,
                activeTool = activeTool,
                playheadMs = playheadMs,
                fontRegistry = fontRegistry,
                layerBitmap = layerPreviewBitmap,
                onEnsureMask = { tool ->
                    val created = viewModel.addMaskToSelectedLayer(tool)
                    if (created != null) {
                        activeMaskId = created.id
                    }
                    created
                },
                onUpdateMaskPoints = { maskId, newPoints ->
                    viewModel.updateMaskOnSelectedLayer(maskId) { m -> m.copy(points = newPoints) }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.95f)
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1.05f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Shape Tools Row: Rect, Circle, Star, Pen, Draw
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MaskShapeType.entries.forEach { shapeTool ->
                        val selected = activeTool == shapeTool
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) McPurpleVibrant else McSurface)
                                .border(1.dp, if (selected) McPurpleVibrant else McSurfaceBorder, RoundedCornerShape(10.dp))
                                .clickable {
                                    activeTool = shapeTool
                                    val cur = activeMask
                                    if (cur == null) {
                                        val created = viewModel.addMaskToSelectedLayer(shapeTool)
                                        if (created != null) activeMaskId = created.id
                                    } else {
                                        viewModel.updateMaskOnSelectedLayer(cur.id) { m ->
                                            m.copy(
                                                shapeType = shapeTool,
                                                points = if (shapeTool == MaskShapeType.DRAW) emptyList() else defaultMaskPoints(shapeTool)
                                            )
                                        }
                                    }
                                }
                                .testTag("mask_tool_${shapeTool.name.lowercase()}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(shapeTool.label, style = MaterialTheme.typography.labelMedium, color = if (selected) McWhite else McSilver)
                        }
                    }
                }

                // Multi-mask list header with Add Mask button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (layer.masks.isEmpty()) "No masks yet — tap a shape above" else "Masks (${layer.masks.size})",
                        style = MaterialTheme.typography.labelMedium,
                        color = McSilverMuted
                    )
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(McSurface)
                            .border(1.dp, McSurfaceBorder, RoundedCornerShape(8.dp))
                            .clickable {
                                val created = viewModel.addMaskToSelectedLayer(activeTool)
                                if (created != null) activeMaskId = created.id
                            }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                            .testTag("add_mask_button"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Default.Add, "Add mask", tint = McPurpleVibrant, modifier = Modifier.size(14.dp))
                        Text("Add mask", style = MaterialTheme.typography.labelSmall, color = McWhite)
                    }
                }

                // Mask items (Mask 1, Mask 2, ...)
                layer.masks.forEach { mask ->
                    val isMaskSelected = mask.id == activeMask?.id
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(McSurface)
                            .border(
                                1.2.dp,
                                if (isMaskSelected) McPurpleVibrant else McSurfaceBorder,
                                RoundedCornerShape(12.dp)
                            )
                            .clickable { activeMaskId = mask.id }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .testTag("mask_row_${mask.name.replace(" ", "_").lowercase()}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .border(
                                        2.dp,
                                        if (isMaskSelected) McPurpleVibrant else McSilverMuted,
                                        CircleShape
                                    )
                                    .background(if (isMaskSelected) McPurpleVibrant.copy(alpha = 0.25f) else Color.Transparent)
                            )
                            Text(mask.name, style = MaterialTheme.typography.labelLarge, color = McWhite)
                        }

                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            // Add / Subtract mode toggle
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (mask.mode == MaskBlendMode.SUBTRACT) Color(0xFF451A2B) else McSurfaceElevated)
                                    .border(1.dp, McSurfaceBorder, RoundedCornerShape(8.dp))
                                    .clickable {
                                        val nextMode = if (mask.mode == MaskBlendMode.ADD) MaskBlendMode.SUBTRACT else MaskBlendMode.ADD
                                        viewModel.updateMaskOnSelectedLayer(mask.id) { it.copy(mode = nextMode) }
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                                    .testTag("mask_mode_btn_${mask.id}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(mask.mode.label, style = MaterialTheme.typography.labelSmall, color = McWhite)
                            }

                            // Invert switch chip
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (mask.inverted) McPurpleVibrant else McSurfaceElevated)
                                    .border(1.dp, if (mask.inverted) McPurpleVibrant else McSurfaceBorder, RoundedCornerShape(8.dp))
                                    .clickable {
                                        viewModel.updateMaskOnSelectedLayer(mask.id) { it.copy(inverted = !it.inverted) }
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                                    .testTag("mask_invert_btn_${mask.id}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("Invert", style = MaterialTheme.typography.labelSmall, color = McWhite)
                            }

                            IconButton(
                                onClick = { viewModel.removeMaskFromSelectedLayer(mask.id) },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Default.DeleteOutline, "Remove mask", tint = McSilverMuted, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                // Sliders Card: Feather, Opacity, Expansion
                if (activeMask != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(McSurface)
                            .border(1.dp, McSurfaceBorder, RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        MaskSliderRow(
                            label = "Feather",
                            valueText = "${activeMask.feather.roundToInt()}",
                            value = activeMask.feather,
                            range = 0f..60f,
                            onValueChange = { v ->
                                viewModel.updateMaskOnSelectedLayer(activeMask.id) { it.copy(feather = v) }
                            }
                        )
                        MaskSliderRow(
                            label = "Opacity",
                            valueText = "${(activeMask.opacity * 100f).roundToInt()}%",
                            value = activeMask.opacity,
                            range = 0f..1f,
                            onValueChange = { v ->
                                viewModel.updateMaskOnSelectedLayer(activeMask.id) { it.copy(opacity = v) }
                            }
                        )
                        MaskSliderRow(
                            label = "Expansion",
                            valueText = "${activeMask.expansion.roundToInt()}",
                            value = activeMask.expansion,
                            range = -40f..40f,
                            onValueChange = { v ->
                                viewModel.updateMaskOnSelectedLayer(activeMask.id) { it.copy(expansion = v) }
                            }
                        )
                    }
                }
            }

            // Bottom Actions: Animate path | Track mask (disabled until tracking is built)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(McBlack)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(McSurface)
                        .border(1.dp, McSurfaceBorder, RoundedCornerShape(12.dp))
                        .clickable(enabled = activeMask != null) {
                            activeMask?.let { viewModel.animateMaskPathAtPlayhead(it.id) }
                        }
                        .testTag("mask_animate_path_btn"),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .rotate(45f)
                            .background(McPurpleVibrant, RoundedCornerShape(1.5.dp))
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Animate path", style = MaterialTheme.typography.labelLarge, color = McWhite)
                }

                // Explicitly disabled per Fix 6 specification until tracking is built
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(McSurface.copy(alpha = 0.45f))
                        .border(1.dp, McSurfaceBorder.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                        .testTag("mask_track_btn_disabled"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Track mask",
                        style = MaterialTheme.typography.labelLarge,
                        color = McSilverMuted.copy(alpha = 0.5f)
                    )
                }
            }
        }
    }
}

@Composable
private fun MaskPreviewCanvas(
    project: MotionProject,
    layer: EditorLayer,
    activeMask: LayerMask?,
    activeTool: MaskShapeType,
    playheadMs: Long,
    fontRegistry: FontRegistry,
    layerBitmap: Bitmap?,
    onEnsureMask: (MaskShapeType) -> LayerMask?,
    onUpdateMaskPoints: (String, List<MaskPoint>) -> Unit,
    modifier: Modifier = Modifier
) {
    val freehandStroke = remember { mutableStateListOf<MaskPoint>() }
    val latestMask by rememberUpdatedState(activeMask)
    val latestTool by rememberUpdatedState(activeTool)
    val latestEnsure by rememberUpdatedState(onEnsureMask)
    val latestUpdate by rememberUpdatedState(onUpdateMaskPoints)

    // Render single layer centered cleanly without masks so user can see outside dimmed area
    val previewProject = remember(project, layer) {
        project.copy(
            layers = listOf(
                layer.copy(
                    masks = emptyList(),
                    inCamera = false,
                    basePosX = 0f,
                    basePosY = 0f,
                    baseRotation = 0f,
                    keyframes = emptyList()
                )
            )
        )
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.radialGradient(
                    listOf(Color(0xFF211438), Color(0xFF0E0B18))
                )
            )
            .border(1.dp, McSurfaceBorder, RoundedCornerShape(16.dp))
            .testTag("mask_preview_canvas")
            .pointerInput(layer.id, activeMask?.id, activeTool) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val w = size.width.toFloat().coerceAtLeast(1f)
                    val h = size.height.toFloat().coerceAtLeast(1f)
                    val boxHalfW = w * 0.34f
                    val boxHalfH = h * 0.34f
                    val cx = w * 0.5f
                    val cy = h * 0.5f

                    fun normToScreen(nx: Float, ny: Float): Offset =
                        Offset(cx + nx * boxHalfW, cy + ny * boxHalfH)

                    fun screenToNorm(pos: Offset): Pair<Float, Float> =
                        ((pos.x - cx) / boxHalfW).coerceIn(-1.25f, 1.25f) to ((pos.y - cy) / boxHalfH).coerceIn(-1.25f, 1.25f)

                    val curMask = latestMask ?: latestEnsure(latestTool) ?: return@awaitEachGesture
                    var dragKind = MaskDragKind.NONE
                    var dragPointIdx = -1

                    if (latestTool == MaskShapeType.DRAW) {
                        dragKind = MaskDragKind.FREEHAND_DRAW
                        freehandStroke.clear()
                        val (nx, ny) = screenToNorm(down.position)
                        freehandStroke.add(MaskPoint(nx, ny))
                    } else {
                        val pts = curMask.points
                        // 1. Check Bezier handles first when Pen or Circle
                        for (i in pts.indices) {
                            val pt = pts[i]
                            if (pt.handleOutX != 0f || pt.handleOutY != 0f || latestTool == MaskShapeType.PEN) {
                                val outPos = normToScreen(pt.x + pt.handleOutX, pt.y + pt.handleOutY)
                                if (hypot(down.position.x - outPos.x, down.position.y - outPos.y) <= 44f) {
                                    dragKind = MaskDragKind.HANDLE_OUT
                                    dragPointIdx = i
                                    break
                                }
                                val inPos = normToScreen(pt.x + pt.handleInX, pt.y + pt.handleInY)
                                if (hypot(down.position.x - inPos.x, down.position.y - inPos.y) <= 44f) {
                                    dragKind = MaskDragKind.HANDLE_IN
                                    dragPointIdx = i
                                    break
                                }
                            }
                        }
                        // 2. Check vertex squares (>= 44px touch radius)
                        if (dragKind == MaskDragKind.NONE) {
                            for (i in pts.indices) {
                                val vPos = normToScreen(pts[i].x, pts[i].y)
                                if (hypot(down.position.x - vPos.x, down.position.y - vPos.y) <= 46f) {
                                    dragKind = MaskDragKind.VERTEX
                                    dragPointIdx = i
                                    break
                                }
                            }
                        }
                    }

                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) break
                        val p = pressed.first()
                        if (p.positionChanged()) {
                            val (nx, ny) = screenToNorm(p.position)
                            when (dragKind) {
                                MaskDragKind.FREEHAND_DRAW -> {
                                    val last = freehandStroke.lastOrNull()
                                    if (last == null || hypot(nx - last.x, ny - last.y) > 0.06f) {
                                        freehandStroke.add(MaskPoint(nx, ny))
                                    }
                                    p.consume()
                                }
                                MaskDragKind.VERTEX -> {
                                    val pts = (latestMask?.points ?: curMask.points).toMutableList()
                                    if (dragPointIdx in pts.indices) {
                                        pts[dragPointIdx] = pts[dragPointIdx].copy(x = nx, y = ny)
                                        latestUpdate(curMask.id, pts)
                                    }
                                    p.consume()
                                }
                                MaskDragKind.HANDLE_OUT -> {
                                    val pts = (latestMask?.points ?: curMask.points).toMutableList()
                                    if (dragPointIdx in pts.indices) {
                                        val base = pts[dragPointIdx]
                                        pts[dragPointIdx] = base.copy(
                                            handleOutX = (nx - base.x).coerceIn(-0.8f, 0.8f),
                                            handleOutY = (ny - base.y).coerceIn(-0.8f, 0.8f)
                                        )
                                        latestUpdate(curMask.id, pts)
                                    }
                                    p.consume()
                                }
                                MaskDragKind.HANDLE_IN -> {
                                    val pts = (latestMask?.points ?: curMask.points).toMutableList()
                                    if (dragPointIdx in pts.indices) {
                                        val base = pts[dragPointIdx]
                                        pts[dragPointIdx] = base.copy(
                                            handleInX = (nx - base.x).coerceIn(-0.8f, 0.8f),
                                            handleInY = (ny - base.y).coerceIn(-0.8f, 0.8f)
                                        )
                                        latestUpdate(curMask.id, pts)
                                    }
                                    p.consume()
                                }
                                MaskDragKind.NONE -> Unit
                            }
                        }
                    }

                    if (dragKind == MaskDragKind.FREEHAND_DRAW && freehandStroke.size >= 3) {
                        latestUpdate(curMask.id, freehandStroke.toList())
                        freehandStroke.clear()
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawIntoCanvas { composeCanvas ->
                FrameCanvasRenderer.drawFrame(
                    canvas = composeCanvas.nativeCanvas,
                    width = size.width,
                    height = size.height,
                    project = previewProject,
                    timeMs = playheadMs,
                    fontRegistry = fontRegistry,
                    bitmapLookup = { _, _ -> layerBitmap },
                    selectedLayerId = null,
                    drawSelectionOutline = false
                )
            }

            val boxHalfW = size.width * 0.34f
            val boxHalfH = size.height * 0.34f
            val cx = size.width * 0.5f
            val cy = size.height * 0.5f

            fun normToScreen(nx: Float, ny: Float): Offset =
                Offset(cx + nx * boxHalfW, cy + ny * boxHalfH)

            // Draw dimmed overlay outside the active masks
            if (layer.masks.isNotEmpty()) {
                val androidMaskPath = FrameCanvasRenderer.buildCombinedMaskPath(
                    masks = layer.masks,
                    halfW = boxHalfW,
                    halfH = boxHalfH,
                    timeMs = playheadMs
                )
                androidMaskPath.offset(cx, cy)

                val fullFramePath = android.graphics.Path().apply {
                    addRect(0f, 0f, size.width, size.height, android.graphics.Path.Direction.CW)
                }
                fullFramePath.op(androidMaskPath, android.graphics.Path.Op.DIFFERENCE)
                drawPath(
                    path = fullFramePath.asComposePath(),
                    color = Color.Black.copy(alpha = 0.62f)
                )
            }

            // Draw dashed white outline + draggable point squares + Bezier handles for activeMask
            if (activeMask != null && activeMask.points.size >= 2) {
                val activeAndroidPath = FrameCanvasRenderer.buildSingleMaskPath(
                    mask = activeMask,
                    halfW = boxHalfW,
                    halfH = boxHalfH,
                    timeMs = playheadMs
                )
                activeAndroidPath.offset(cx, cy)
                drawPath(
                    path = activeAndroidPath.asComposePath(),
                    color = Color.White,
                    style = Stroke(
                        width = 3f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f)
                    )
                )

                val showHandles = activeMask.shapeType == MaskShapeType.PEN || activeMask.shapeType == MaskShapeType.CIRCLE
                val ptSize = 11f
                activeMask.points.forEach { pt ->
                    val v = normToScreen(pt.x, pt.y)
                    if (showHandles && (pt.handleOutX != 0f || pt.handleOutY != 0f || activeMask.shapeType == MaskShapeType.PEN)) {
                        val outP = normToScreen(pt.x + pt.handleOutX, pt.y + pt.handleOutY)
                        drawLine(McPurpleVibrant, v, outP, strokeWidth = 2f)
                        drawCircle(McPurpleVibrant, radius = 6f, center = outP)
                    }
                    drawRect(
                        color = Color.White,
                        topLeft = Offset(v.x - ptSize / 2f, v.y - ptSize / 2f),
                        size = Size(ptSize, ptSize)
                    )
                    drawRect(
                        color = McPurpleVibrant,
                        topLeft = Offset(v.x - ptSize / 2f, v.y - ptSize / 2f),
                        size = Size(ptSize, ptSize),
                        style = Stroke(width = 2f)
                    )
                }
            }

            // Live freehand preview stroke while drawing
            if (freehandStroke.size >= 2) {
                val p = Path()
                freehandStroke.forEachIndexed { idx, pt ->
                    val s = normToScreen(pt.x, pt.y)
                    if (idx == 0) p.moveTo(s.x, s.y) else p.lineTo(s.x, s.y)
                }
                drawPath(p, Color.White, style = Stroke(width = 3.5f))
            }
        }
    }
}

@Composable
private fun MaskSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = McSilver, modifier = Modifier.width(80.dp))
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = McWhite,
                activeTrackColor = McPurpleVibrant,
                inactiveTrackColor = McSurfaceElevated
            ),
            modifier = Modifier.weight(1f).height(26.dp)
        )
        Text(valueText, style = MaterialTheme.typography.labelMedium, color = McWhite, modifier = Modifier.width(44.dp))
    }
}
