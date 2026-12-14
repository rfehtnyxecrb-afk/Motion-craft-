package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.data.MediaStorageHelper
import com.example.engine.FontRegistry
import com.example.engine.FrameCanvasRenderer
import com.example.engine.LayerScreenBounds
import com.example.model.LayerType
import com.example.model.MotionProject
import com.example.model.PreviewQuality
import com.example.ui.theme.McBlack
import com.example.ui.theme.McPurpleVibrant
import com.example.ui.theme.McSilverMuted
import com.example.ui.theme.McSurfaceBorder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

private enum class DragHandleMode {
    NONE,
    MOVE,
    CORNER_SCALE,
    EDGE_WIDTH,
    EDGE_HEIGHT,
    ROTATE
}

@Composable
fun PreviewCanvas(
    project: MotionProject,
    playheadMs: Long,
    selectedLayerId: String?,
    previewQuality: PreviewQuality,
    mediaHelper: MediaStorageHelper,
    onSelectLayer: (String) -> Unit,
    onBeginTransform: () -> Unit,
    onApplyTransformDelta: (
        dxPx: Float,
        dyPx: Float,
        scaleMultiplier: Float,
        scaleXMultiplier: Float,
        scaleYMultiplier: Float,
        rotationDeltaDeg: Float
    ) -> Unit,
    onEndTransform: () -> Unit,
    showSelectionHandles: Boolean = true,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val fontRegistry = remember(context) { FontRegistry(context) }
    val bitmapCache = remember(project.id) { mutableStateMapOf<String, Bitmap>() }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    val maxBitmapDim = when (previewQuality) {
        PreviewQuality.LOW -> 420
        PreviewQuality.MEDIUM -> 720
        PreviewQuality.HIGH -> 1080
    }

    val activeMediaLayers = project.layers.filter {
        (it.type == LayerType.IMAGE || it.type == LayerType.VIDEO) &&
            it.mediaUri != null &&
            playheadMs in it.startTimeMs..it.endTimeMs
    }

    val quantizedBucket = (playheadMs / 120L) * 120L
    LaunchedEffect(activeMediaLayers.map { it.id }, quantizedBucket, maxBitmapDim) {
        for (layer in activeMediaLayers) {
            val path = layer.mediaUri ?: continue
            if (layer.type == LayerType.IMAGE) {
                val key = "img:$path:$maxBitmapDim"
                if (!bitmapCache.containsKey(key)) {
                    mediaHelper.loadImageBitmap(path, maxBitmapDim)?.let { bitmapCache[key] = it }
                }
            } else if (layer.type == LayerType.VIDEO) {
                val mediaTime = (playheadMs - layer.startTimeMs + layer.mediaTrimStartMs).coerceAtLeast(0L)
                val qMediaTime = (mediaTime / 120L) * 120L
                val key = "vid:$path:$qMediaTime:$maxBitmapDim"
                if (!bitmapCache.containsKey(key)) {
                    mediaHelper.loadVideoFrame(path, qMediaTime, maxBitmapDim)?.let {
                        bitmapCache["vid_latest:${layer.id}"] = it
                        bitmapCache[key] = it
                    }
                }
            }
        }
    }

    fun lookupBitmap(layer: com.example.model.EditorLayer, nowMs: Long): Bitmap? {
        val path = layer.mediaUri ?: return null
        return if (layer.type == LayerType.IMAGE) {
            bitmapCache["img:$path:$maxBitmapDim"]
        } else {
            val mediaTime = (nowMs - layer.startTimeMs + layer.mediaTrimStartMs).coerceAtLeast(0L)
            val qMediaTime = (mediaTime / 120L) * 120L
            bitmapCache["vid:$path:$qMediaTime:$maxBitmapDim"] ?: bitmapCache["vid_latest:${layer.id}"]
        }
    }

    val rotHandleOffsetPx = with(density) { 28.dp.toPx() }
    val hitRadiusPx = maxOf(46f, with(density) { 24.dp.toPx() }) // >= 48dp diameter touch zone (> 44px req)

    val visibleLayerBounds: List<LayerScreenBounds> = if (canvasSize.width > 0 && canvasSize.height > 0) {
        val w = canvasSize.width.toFloat()
        val h = canvasSize.height.toFloat()
        project.layers
            .filter {
                it.type != LayerType.AUDIO &&
                    it.type != LayerType.CAMERA_3D &&
                    it.type != LayerType.CAMERA_2D &&
                    it.type != LayerType.EFFECT &&
                    (project.is3DWorkspace || !it.is3DOnlyLayer) &&
                    playheadMs in it.startTimeMs..it.endTimeMs
            }
            .sortedBy { it.trackIndex }
            .mapNotNull { layer ->
                FrameCanvasRenderer.computeLayerScreenBounds(
                    width = w,
                    height = h,
                    project = project,
                    layer = layer,
                    timeMs = playheadMs,
                    fontRegistry = fontRegistry,
                    bitmap = lookupBitmap(layer, playheadMs)
                )
            }
    } else emptyList()

    val selectedBounds = visibleLayerBounds.firstOrNull { it.layerId == selectedLayerId }

    val latestBoundsList by rememberUpdatedState(visibleLayerBounds)
    val latestSelectedBounds by rememberUpdatedState(selectedBounds)
    val latestSelectedId by rememberUpdatedState(selectedLayerId)
    val latestOnSelect by rememberUpdatedState(onSelectLayer)
    val latestOnBegin by rememberUpdatedState(onBeginTransform)
    val latestOnApply by rememberUpdatedState(onApplyTransformDelta)
    val latestOnEnd by rememberUpdatedState(onEndTransform)

    val ratio = (project.aspectWidth.toFloat() / project.aspectHeight.toFloat()).coerceIn(0.45f, 2.0f)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(McBlack)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .aspectRatio(ratio, matchHeightConstraintsFirst = true)
                .clip(RoundedCornerShape(10.dp))
                .background(McBlack)
                .border(1.dp, McSurfaceBorder.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                .testTag("preview_canvas_box")
                .onSizeChanged { canvasSize = it }
                .pointerInput(showSelectionHandles) {
                    if (!showSelectionHandles) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val downPos = down.position
                        val unitScale = (minOf(size.width, size.height) / 1080f).coerceAtLeast(0.1f)
                        val touchSlop = viewConfiguration.touchSlop

                        var dragMode = DragHandleMode.NONE
                        var activeBounds = latestSelectedBounds
                        if (activeBounds != null) {
                            dragMode = hitTestSelectionHandles(
                                point = downPos,
                                bounds = activeBounds,
                                rotHandleOffsetPx = rotHandleOffsetPx,
                                hitRadiusPx = hitRadiusPx
                            )
                        }

                        var hadMultiTouch = false
                        var movedPastSlop = false
                        var prevSinglePos = downPos
                        var gestureBegun = false

                        fun ensureBegun() {
                            if (!gestureBegun) {
                                gestureBegun = true
                                latestOnBegin()
                            }
                        }

                        if (dragMode == DragHandleMode.NONE) {
                            // Check if down landed on a visible layer so dragging can move it immediately
                            val hitLayer = latestBoundsList.lastOrNull { b ->
                                pointInRotatedBox(downPos, b, paddingPx = 12f)
                            }
                            if (hitLayer != null && hitLayer.layerId == latestSelectedId) {
                                dragMode = DragHandleMode.MOVE
                            } else if (hitLayer != null) {
                                // Still treat as potential tap-to-select OR drag-to-move after selecting
                                dragMode = DragHandleMode.MOVE
                            } else if (activeBounds != null) {
                                dragMode = DragHandleMode.MOVE
                            }
                        }

                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.isEmpty()) break

                            val currentBounds = latestSelectedBounds

                            if (pressed.size >= 2) {
                                // Two-finger pinch to scale + twist to rotate anywhere on preview
                                hadMultiTouch = true
                                movedPastSlop = true
                                ensureBegun()
                                val zoom = event.calculateZoom()
                                val rotDelta = event.calculateRotation()
                                val pan = event.calculatePan()
                                if (abs(zoom - 1f) > 0.0005f || abs(rotDelta) > 0.02f || pan.getDistance() > 0.2f) {
                                    latestOnApply(
                                        pan.x / unitScale,
                                        pan.y / unitScale,
                                        zoom,
                                        1f,
                                        1f,
                                        rotDelta
                                    )
                                }
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                                prevSinglePos = event.calculateCentroid(useCurrent = true)
                            } else {
                                val p = pressed.first()
                                if (hadMultiTouch) {
                                    // Avoid jump when lifting one of two fingers
                                    prevSinglePos = p.position
                                    hadMultiTouch = false
                                    continue
                                }

                                val currPos = p.position
                                val totalDist = (currPos - downPos).getDistance()
                                if (!movedPastSlop && totalDist > touchSlop) {
                                    movedPastSlop = true
                                    // If user dragged starting on an unselected layer, switch selection to it
                                    if (dragMode == DragHandleMode.MOVE) {
                                        val hitOnDown = latestBoundsList.lastOrNull { b ->
                                            pointInRotatedBox(downPos, b, paddingPx = 12f)
                                        }
                                        if (hitOnDown != null && hitOnDown.layerId != latestSelectedId) {
                                            latestOnSelect(hitOnDown.layerId)
                                        }
                                    }
                                }

                                if (movedPastSlop && p.positionChanged()) {
                                    val delta = currPos - prevSinglePos
                                    val boundsForDelta = currentBounds ?: activeBounds
                                    when (dragMode) {
                                        DragHandleMode.ROTATE -> {
                                            if (boundsForDelta != null) {
                                                ensureBegun()
                                                val center = Offset(boundsForDelta.centerX, boundsForDelta.centerY)
                                                val prevAngle = atan2(prevSinglePos.y - center.y, prevSinglePos.x - center.x)
                                                val currAngle = atan2(currPos.y - center.y, currPos.x - center.x)
                                                var diffDeg = ((currAngle - prevAngle) * 180f / PI.toFloat())
                                                if (diffDeg > 180f) diffDeg -= 360f
                                                if (diffDeg < -180f) diffDeg += 360f
                                                latestOnApply(0f, 0f, 1f, 1f, 1f, diffDeg)
                                            }
                                        }
                                        DragHandleMode.CORNER_SCALE -> {
                                            if (boundsForDelta != null) {
                                                ensureBegun()
                                                val center = Offset(boundsForDelta.centerX, boundsForDelta.centerY)
                                                val prevDist = (prevSinglePos - center).getDistance().coerceAtLeast(18f)
                                                val currDist = (currPos - center).getDistance().coerceAtLeast(12f)
                                                val factor = (currDist / prevDist).coerceIn(0.75f, 1.35f)
                                                latestOnApply(0f, 0f, factor, 1f, 1f, 0f)
                                            }
                                        }
                                        DragHandleMode.EDGE_WIDTH -> {
                                            if (boundsForDelta != null) {
                                                ensureBegun()
                                                val rad = boundsForDelta.rotationDeg * PI.toFloat() / 180f
                                                val localPrevX = (prevSinglePos.x - boundsForDelta.centerX) * cos(rad) +
                                                    (prevSinglePos.y - boundsForDelta.centerY) * sin(rad)
                                                val localCurrX = (currPos.x - boundsForDelta.centerX) * cos(rad) +
                                                    (currPos.y - boundsForDelta.centerY) * sin(rad)
                                                val prevAbs = abs(localPrevX).coerceAtLeast(14f)
                                                val currAbs = abs(localCurrX).coerceAtLeast(10f)
                                                val factorX = (currAbs / prevAbs).coerceIn(0.75f, 1.35f)
                                                latestOnApply(0f, 0f, 1f, factorX, 1f, 0f)
                                            }
                                        }
                                        DragHandleMode.EDGE_HEIGHT -> {
                                            if (boundsForDelta != null) {
                                                ensureBegun()
                                                val rad = boundsForDelta.rotationDeg * PI.toFloat() / 180f
                                                val localPrevY = -(prevSinglePos.x - boundsForDelta.centerX) * sin(rad) +
                                                    (prevSinglePos.y - boundsForDelta.centerY) * cos(rad)
                                                val localCurrY = -(currPos.x - boundsForDelta.centerX) * sin(rad) +
                                                    (currPos.y - boundsForDelta.centerY) * cos(rad)
                                                val prevAbs = abs(localPrevY).coerceAtLeast(14f)
                                                val currAbs = abs(localCurrY).coerceAtLeast(10f)
                                                val factorY = (currAbs / prevAbs).coerceIn(0.75f, 1.35f)
                                                latestOnApply(0f, 0f, 1f, 1f, factorY, 0f)
                                            }
                                        }
                                        DragHandleMode.MOVE -> {
                                            ensureBegun()
                                            latestOnApply(
                                                delta.x / unitScale,
                                                delta.y / unitScale,
                                                1f,
                                                1f,
                                                1f,
                                                0f
                                            )
                                        }
                                        DragHandleMode.NONE -> Unit
                                    }
                                    p.consume()
                                }
                                prevSinglePos = currPos
                            }
                        }

                        if (gestureBegun) {
                            latestOnEnd()
                        } else if (!movedPastSlop && !hadMultiTouch) {
                            // Tap: select top-most visible layer under tap point
                            val hitLayer = latestBoundsList.lastOrNull { b ->
                                pointInRotatedBox(downPos, b, paddingPx = 14f)
                            }
                            if (hitLayer != null) {
                                latestOnSelect(hitLayer.layerId)
                            }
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
                        project = project,
                        timeMs = playheadMs,
                        fontRegistry = fontRegistry,
                        bitmapLookup = { layer, nowMs -> lookupBitmap(layer, nowMs) },
                        selectedLayerId = selectedLayerId,
                        drawSelectionOutline = showSelectionHandles
                    )
                }

                // Draw crisp fixed-pixel selection box + 4 corner handles + 4 edge handles + rotation handle
                if (showSelectionHandles && selectedBounds != null) {
                    drawSelectionHandlesOverlay(
                        bounds = selectedBounds,
                        rotHandleOffsetPx = rotHandleOffsetPx
                    )
                }
            }

            if (project.layers.isEmpty()) {
                Text(
                    text = "Tap Media or Text below to add a layer",
                    style = MaterialTheme.typography.bodyMedium,
                    color = McSilverMuted,
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            if (previewQuality == PreviewQuality.LOW) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(McBlack.copy(alpha = 0.6f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "FAST",
                        style = MaterialTheme.typography.labelSmall,
                        color = McPurpleVibrant
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawSelectionHandlesOverlay(
    bounds: LayerScreenBounds,
    rotHandleOffsetPx: Float
) {
    val boxColor = Color(0xFFA855F7)
    val handleFill = Color.White
    val handleStroke = Color(0xFF181424)
    val handleRadius = 6f // ~12 px diameter visual size per Fix 1 spec
    val cornerSize = 12f  // ~12 px visual square per Fix 1 spec

    withTransform({
        translate(left = bounds.centerX, top = bounds.centerY)
        rotate(degrees = bounds.rotationDeg, pivot = Offset.Zero)
    }) {
        val hw = bounds.halfWidth
        val hh = bounds.halfHeight

        // Selection outline box
        drawRect(
            color = boxColor,
            topLeft = Offset(-hw, -hh),
            size = Size(hw * 2f, hh * 2f),
            style = Stroke(width = 2.5f)
        )

        // Stem + rotation handle above the top edge
        val rotPos = Offset(0f, -hh - rotHandleOffsetPx)
        drawLine(
            color = boxColor,
            start = Offset(0f, -hh),
            end = rotPos,
            strokeWidth = 2.5f
        )
        drawCircle(color = handleFill, radius = handleRadius, center = rotPos)
        drawCircle(color = boxColor, radius = handleRadius, center = rotPos, style = Stroke(width = 2f))

        // 4 corner handles (~12 px squares)
        val corners = listOf(
            Offset(-hw, -hh),
            Offset(hw, -hh),
            Offset(hw, hh),
            Offset(-hw, hh)
        )
        for (c in corners) {
            val tl = Offset(c.x - cornerSize / 2f, c.y - cornerSize / 2f)
            drawRect(color = handleFill, topLeft = tl, size = Size(cornerSize, cornerSize))
            drawRect(color = handleStroke, topLeft = tl, size = Size(cornerSize, cornerSize), style = Stroke(width = 2f))
        }

        // 4 edge handles (width & height stretch)
        val edges = listOf(
            Offset(0f, -hh),
            Offset(0f, hh),
            Offset(-hw, 0f),
            Offset(hw, 0f)
        )
        for (e in edges) {
            drawCircle(color = handleFill, radius = handleRadius, center = e)
            drawCircle(color = handleStroke, radius = handleRadius, center = e, style = Stroke(width = 2f))
        }
    }
}

private fun toLocalLayerSpace(point: Offset, bounds: LayerScreenBounds): Offset {
    val rad = bounds.rotationDeg * PI.toFloat() / 180f
    val dx = point.x - bounds.centerX
    val dy = point.y - bounds.centerY
    val lx = dx * cos(rad) + dy * sin(rad)
    val ly = -dx * sin(rad) + dy * cos(rad)
    return Offset(lx, ly)
}

private fun pointInRotatedBox(point: Offset, bounds: LayerScreenBounds, paddingPx: Float): Boolean {
    val local = toLocalLayerSpace(point, bounds)
    return abs(local.x) <= bounds.halfWidth + paddingPx &&
        abs(local.y) <= bounds.halfHeight + paddingPx
}

private fun hitTestSelectionHandles(
    point: Offset,
    bounds: LayerScreenBounds,
    rotHandleOffsetPx: Float,
    hitRadiusPx: Float
): DragHandleMode {
    val local = toLocalLayerSpace(point, bounds)
    val hw = bounds.halfWidth
    val hh = bounds.halfHeight

    // 1. Rotation handle above box
    if (hypot(local.x, local.y - (-hh - rotHandleOffsetPx)) <= hitRadiusPx) {
        return DragHandleMode.ROTATE
    }

    // 2. 4 corner handles (proportional scale)
    val corners = listOf(
        Offset(-hw, -hh),
        Offset(hw, -hh),
        Offset(hw, hh),
        Offset(-hw, hh)
    )
    if (corners.any { hypot(local.x - it.x, local.y - it.y) <= hitRadiusPx }) {
        return DragHandleMode.CORNER_SCALE
    }

    // 3. Left / right edge handles (width stretch)
    if (hypot(local.x - (-hw), local.y) <= hitRadiusPx || hypot(local.x - hw, local.y) <= hitRadiusPx) {
        return DragHandleMode.EDGE_WIDTH
    }

    // 4. Top / bottom edge handles (height stretch)
    if (hypot(local.x, local.y - (-hh)) <= hitRadiusPx || hypot(local.x, local.y - hh) <= hitRadiusPx) {
        return DragHandleMode.EDGE_HEIGHT
    }

    return DragHandleMode.NONE
}
