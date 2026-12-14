package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas as NativeCanvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.MediaStorageHelper
import com.example.engine.FontRegistry
import com.example.engine.FrameCanvasRenderer
import com.example.engine.KeyframeInterpolator
import com.example.model.CameraControlMode
import com.example.model.CameraViewPreset
import com.example.model.EditorLayer
import com.example.model.LayerType
import com.example.model.MotionProject
import com.example.ui.theme.McObsidian
import com.example.ui.theme.McPurpleDeep
import com.example.ui.theme.McPurpleLight
import com.example.ui.theme.McPurpleVibrant
import com.example.ui.theme.McSilver
import com.example.ui.theme.McSurface
import com.example.ui.theme.McSurfaceBorder
import com.example.ui.theme.McWhite
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.tan

private enum class GizmoAxisLock { NONE, X, Y, Z, FREE }

private data class ProjectedPlaneInfo(
    val layer: EditorLayer,
    val center: Offset,
    val corners: List<Offset>, // TL, TR, BR, BL
    val depthOrder: Float,
    val yCube: Offset,
    val xCube: Offset,
    val zCube: Offset,
    val freeCube: Offset
)

@Composable
fun Camera3DViewport(
    project: MotionProject,
    cameraLayer: EditorLayer,
    playheadMs: Long,
    mediaHelper: MediaStorageHelper,
    viewPreset: CameraViewPreset,
    throughCam: Boolean,
    selectedLayerId: String? = cameraLayer.id,
    subtitleLabel: String = "3D workspace",
    onSelectViewPreset: (CameraViewPreset) -> Unit,
    onSelectMode: (CameraControlMode) -> Unit,
    onToggleThroughCam: () -> Unit,
    onSelectSceneLayer: (String) -> Unit = {},
    onTapCamera: () -> Unit = {},
    onDragLayerAxis: (layerId: String, axis: String, dx: Float, dy: Float) -> Unit = { _, _, _, _ -> },
    onDragViewport: (CameraControlMode, Float, Float) -> Unit,
    onUpdateField: (String, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val fontRegistry = remember(context) { FontRegistry(context) }
    val bitmapCache = remember(project.id) { mutableStateMapOf<String, Bitmap>() }
    val planeTextureCache = remember(project.id) { mutableStateMapOf<String, Bitmap>() }

    // Interactive observer angles & zoom for inspecting scene from any side
    var viewYawOffset by remember(viewPreset) {
        mutableFloatStateOf(
            when (viewPreset) {
                CameraViewPreset.PERSP -> -32f
                CameraViewPreset.TOP -> 0f
                CameraViewPreset.FRONT -> 0f
                CameraViewPreset.SIDE -> 90f
                CameraViewPreset.CAM -> 0f
            }
        )
    }
    var viewPitchOffset by remember(viewPreset) {
        mutableFloatStateOf(
            when (viewPreset) {
                CameraViewPreset.PERSP -> 18f
                CameraViewPreset.TOP -> 82f
                CameraViewPreset.FRONT -> 4f
                CameraViewPreset.SIDE -> 6f
                CameraViewPreset.CAM -> 0f
            }
        )
    }
    var viewZoom by remember(viewPreset) { mutableFloatStateOf(1.0f) }
    var viewPanX by remember(viewPreset) { mutableFloatStateOf(0f) }
    var viewPanY by remember(viewPreset) { mutableFloatStateOf(0f) }

    val eval = KeyframeInterpolator.evaluate(cameraLayer, playheadMs)
    val sceneLayers = project.layers.filter {
        it.type != LayerType.AUDIO &&
            it.type != LayerType.CAMERA_3D &&
            it.type != LayerType.CAMERA_2D &&
            it.type != LayerType.EFFECT &&
            playheadMs in it.startTimeMs..it.endTimeMs
    }

    val quantizedBucket = (playheadMs / 120L) * 120L
    LaunchedEffect(sceneLayers.map { it.id }, quantizedBucket) {
        for (layer in sceneLayers) {
            val path = layer.mediaUri ?: continue
            if (layer.type == LayerType.IMAGE) {
                val key = "cam_img:$path"
                if (!bitmapCache.containsKey(key)) {
                    mediaHelper.loadImageBitmap(path, 360)?.let { bitmapCache[key] = it }
                }
            } else if (layer.type == LayerType.VIDEO) {
                val mediaTime = (playheadMs - layer.startTimeMs + layer.mediaTrimStartMs).coerceAtLeast(0L)
                val q = (mediaTime / 120L) * 120L
                val key = "cam_vid:$path:$q"
                if (!bitmapCache.containsKey(key)) {
                    mediaHelper.loadVideoFrame(path, q, 360)?.let {
                        bitmapCache["cam_vid_latest:${layer.id}"] = it
                        bitmapCache[key] = it
                    }
                }
            }
        }
    }

    fun lookupBitmap(layer: EditorLayer, nowMs: Long): Bitmap? {
        val path = layer.mediaUri ?: return null
        return if (layer.type == LayerType.IMAGE) {
            bitmapCache["cam_img:$path"]
        } else {
            val mediaTime = (nowMs - layer.startTimeMs + layer.mediaTrimStartMs).coerceAtLeast(0L)
            val q = (mediaTime / 120L) * 120L
            bitmapCache["cam_vid:$path:$q"] ?: bitmapCache["cam_vid_latest:${layer.id}"]
        }
    }

    fun getOrRenderLayerPlaneTexture(layer: EditorLayer): Bitmap {
        val texW = 220
        val texH = 260
        val textSig = layer.textProps?.let { "${it.text}:${it.colorHex}" }.orEmpty()
        val shapeSig = layer.shapeProps?.let { "${it.shapeKind}:${it.colorHex}" }.orEmpty()
        val bmp = lookupBitmap(layer, playheadMs)
        val mediaSig = if (bmp != null && !bmp.isRecycled) "${bmp.generationId}" else "none"
        val key = "plane:${layer.id}:$textSig:$shapeSig:$mediaSig"
        planeTextureCache[key]?.takeIf { !it.isRecycled }?.let { return it }

        val out = Bitmap.createBitmap(texW, texH, Bitmap.Config.ARGB_8888)
        val c = NativeCanvas(out)
        val singleProj = MotionProject(
            id = project.id,
            name = project.name,
            durationMs = project.durationMs,
            aspectWidth = texW,
            aspectHeight = texH,
            is3DWorkspace = false,
            layers = listOf(
                layer.copy(
                    basePosX = 0f,
                    basePosY = 0f,
                    baseScale = 1f,
                    baseScaleX = 1f,
                    baseScaleY = 1f,
                    baseRotation = 0f,
                    baseDepthZ = 0f,
                    keyframes = emptyList(),
                    is3DOnlyLayer = false
                )
            )
        )
        FrameCanvasRenderer.drawFrame(
            canvas = c,
            width = texW.toFloat(),
            height = texH.toFloat(),
            project = singleProj,
            timeMs = layer.startTimeMs,
            fontRegistry = fontRegistry,
            bitmapLookup = { _, _ -> bmp },
            apply2DCamera = false
        )
        planeTextureCache[key] = out
        return out
    }

    val isLookingThroughCamera = throughCam || viewPreset == CameraViewPreset.CAM
    val latestMode by rememberUpdatedState(cameraLayer.cameraMode)
    val latestEval by rememberUpdatedState(eval)
    val latestSelectedId by rememberUpdatedState(selectedLayerId)
    val latestOnDrag by rememberUpdatedState(onDragViewport)
    val latestOnUpdateField by rememberUpdatedState(onUpdateField)
    val latestOnSelectLayer by rememberUpdatedState(onSelectSceneLayer)
    val latestOnTapCamera by rememberUpdatedState(onTapCamera)
    val latestOnDragLayerAxis by rememberUpdatedState(onDragLayerAxis)

    var gizmoOriginScreen by remember { mutableStateOf(Offset.Zero) }
    var projectedPlanes by remember { mutableStateOf<List<ProjectedPlaneInfo>>(emptyList()) }
    val latestPlanes by rememberUpdatedState(projectedPlanes)
    val polyMatrix = remember { Matrix() }
    val planePaint = remember { Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG) }
    val labelPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(230, 226, 232, 240)
            textSize = 24f
            textAlign = Paint.Align.CENTER
        }
    }

    // Dark gray DaVinci Resolve background (NO floor grid)
    val davinciBg = Color(0xFF1A1A1E)

    Column(modifier = modifier.fillMaxWidth().background(davinciBg)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .pointerInput(isLookingThroughCamera, cameraLayer.id) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val downPos = down.position
                        var prevPos = downPos
                        var multiTouch = false
                        var movedPastSlop = false
                        val touchSlop = viewConfiguration.touchSlop

                        // 1. Check 4 cube handles on currently selected 3D layer plane (touch target >= 44px)
                        val selPlane = latestPlanes.firstOrNull { it.layer.id == latestSelectedId }
                        var lockedLayerId: String? = null
                        var layerCubeLock = GizmoAxisLock.NONE
                        if (!isLookingThroughCamera && selPlane != null) {
                            layerCubeLock = when {
                                hypot(downPos.x - selPlane.yCube.x, downPos.y - selPlane.yCube.y) <= 44f -> GizmoAxisLock.Y
                                hypot(downPos.x - selPlane.xCube.x, downPos.y - selPlane.xCube.y) <= 44f -> GizmoAxisLock.X
                                hypot(downPos.x - selPlane.zCube.x, downPos.y - selPlane.zCube.y) <= 44f -> GizmoAxisLock.Z
                                hypot(downPos.x - selPlane.freeCube.x, downPos.y - selPlane.freeCube.y) <= 44f -> GizmoAxisLock.FREE
                                else -> GizmoAxisLock.NONE
                            }
                            if (layerCubeLock != GizmoAxisLock.NONE) {
                                lockedLayerId = selPlane.layer.id
                            }
                        }

                        // 2. Otherwise check camera axis gizmos when Move/Rotate active on camera
                        val camAxisLock = if (lockedLayerId == null && !isLookingThroughCamera &&
                            (latestMode == CameraControlMode.MOVE || latestMode == CameraControlMode.ROTATE)
                        ) {
                            val o = gizmoOriginScreen
                            when {
                                hypot(downPos.x - (o.x + 54f), downPos.y - o.y) <= 44f -> GizmoAxisLock.X
                                hypot(downPos.x - o.x, downPos.y - (o.y - 54f)) <= 44f -> GizmoAxisLock.Y
                                hypot(downPos.x - (o.x - 32f), downPos.y - (o.y + 32f)) <= 44f -> GizmoAxisLock.Z
                                else -> GizmoAxisLock.NONE
                            }
                        } else GizmoAxisLock.NONE

                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.isEmpty()) break
                            if (pressed.size >= 2) {
                                multiTouch = true
                                movedPastSlop = true
                                val zoom = event.calculateZoom()
                                val pan = event.calculatePan()
                                if (isLookingThroughCamera) {
                                    latestOnDrag(CameraControlMode.ZOOM, 0f, -(zoom - 1f) * 180f)
                                } else {
                                    viewZoom = (viewZoom * zoom).coerceIn(0.45f, 2.4f)
                                    viewPanX += pan.x
                                    viewPanY += pan.y
                                }
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            } else if (!multiTouch) {
                                val p = pressed.first()
                                if ((p.position - downPos).getDistance() > touchSlop) {
                                    movedPastSlop = true
                                }
                                if (movedPastSlop && p.positionChanged()) {
                                    val delta = p.position - prevPos
                                    prevPos = p.position
                                    if (lockedLayerId != null && layerCubeLock != GizmoAxisLock.NONE) {
                                        latestOnDragLayerAxis(lockedLayerId, layerCubeLock.name, delta.x, delta.y)
                                    } else if (camAxisLock != GizmoAxisLock.NONE) {
                                        when (camAxisLock) {
                                            GizmoAxisLock.X -> latestOnUpdateField("POS_X", latestEval.posX + delta.x * 1.1f)
                                            GizmoAxisLock.Y -> latestOnUpdateField("POS_Y", latestEval.posY + delta.y * 1.1f)
                                            GizmoAxisLock.Z -> latestOnUpdateField("POS_Z", latestEval.depthZ - (delta.x - delta.y) * 1.2f)
                                            else -> Unit
                                        }
                                    } else if (!isLookingThroughCamera && latestMode == CameraControlMode.ORBIT) {
                                        viewYawOffset = (viewYawOffset + delta.x * 0.35f).coerceIn(-180f, 180f)
                                        viewPitchOffset = (viewPitchOffset + delta.y * 0.35f).coerceIn(-10f, 88f)
                                    } else if (!isLookingThroughCamera && latestMode == CameraControlMode.PAN) {
                                        viewPanX += delta.x
                                        viewPanY += delta.y
                                    } else if (!isLookingThroughCamera && latestMode == CameraControlMode.ZOOM) {
                                        viewZoom = (viewZoom * (1f - delta.y * 0.004f)).coerceIn(0.45f, 2.4f)
                                    } else {
                                        latestOnDrag(latestMode, delta.x, delta.y)
                                    }
                                    p.consume()
                                }
                            }
                        }

                        // Handle tap selection (layer plane vs camera wireframe)
                        if (!movedPastSlop && !multiTouch && !isLookingThroughCamera) {
                            val camHit = hypot(downPos.x - gizmoOriginScreen.x, downPos.y - gizmoOriginScreen.y) <= 52f
                            if (camHit) {
                                latestOnTapCamera()
                            } else {
                                val hitPlane = latestPlanes.lastOrNull { plane ->
                                    pointInQuad(downPos, plane.corners) ||
                                        hypot(downPos.x - plane.center.x, downPos.y - plane.center.y) <= 54f
                                }
                                if (hitPlane != null) {
                                    latestOnSelectLayer(hitPlane.layer.id)
                                }
                            }
                        }
                    }
                }
        ) {
            if (isLookingThroughCamera) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawIntoCanvas { composeCanvas ->
                        FrameCanvasRenderer.drawFrame(
                            canvas = composeCanvas.nativeCanvas,
                            width = size.width,
                            height = size.height,
                            project = project,
                            timeMs = playheadMs,
                            fontRegistry = fontRegistry,
                            bitmapLookup = { layer, nowMs -> lookupBitmap(layer, nowMs) }
                        )
                    }
                }
            } else {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    // Pure dark gray DaVinci Resolve background (no floor grid)
                    drawRect(davinciBg)

                    val cx = size.width * 0.48f + viewPanX
                    val cy = size.height * 0.56f + viewPanY
                    val yawRad = viewYawOffset * PI.toFloat() / 180f
                    val pitchRad = viewPitchOffset * PI.toFloat() / 180f

                    fun proj(wx: Float, wy: Float, wz: Float): Pair<Offset, Float> {
                        val rx = wx * cos(yawRad) - wz * sin(yawRad)
                        val rz = wx * sin(yawRad) + wz * cos(yawRad)
                        val ry = wy * cos(pitchRad) - rz * sin(pitchRad)
                        val depth = (rz * cos(pitchRad) + wy * sin(pitchRad) + 460f).coerceAtLeast(90f)
                        val s = (460f / depth) * viewZoom
                        return Offset(cx + rx * s, cy + ry * s) to depth
                    }

                    fun pPt(wx: Float, wy: Float, wz: Float): Offset = proj(wx, wy, wz).first

                    // Camera world position
                    val camWx = eval.posX * 0.35f - 125f
                    val camWy = eval.posY * 0.25f + 12f
                    val camWz = eval.depthZ * 0.35f - 40f

                    // Compute 3D projected layer planes at different Z depths
                    val planes = sceneLayers.mapIndexed { idx, layer ->
                        val tEval = KeyframeInterpolator.evaluate(layer, playheadMs)
                        val layerZ = if (layer.baseDepthZ != 0f || tEval.depthZ != 0f) {
                            (layer.baseDepthZ + tEval.depthZ) * 0.32f
                        } else {
                            idx * 55f
                        }
                        val lx = tEval.posX * 0.22f + 45f
                        val ly = tEval.posY * 0.22f - 10f
                        val halfW = (52f * tEval.scale * tEval.scaleX).coerceIn(28f, 110f)
                        val halfH = (64f * tEval.scale * tEval.scaleY).coerceIn(32f, 125f)

                        val tl = proj(lx - halfW, ly - halfH, layerZ)
                        val tr = proj(lx + halfW, ly - halfH, layerZ)
                        val br = proj(lx + halfW, ly + halfH, layerZ)
                        val bl = proj(lx - halfW, ly + halfH, layerZ)
                        val centerPair = proj(lx, ly, layerZ)

                        val yCube = pPt(lx, ly - halfH - 4f, layerZ)
                        val xCube = pPt(lx + halfW * 0.65f, ly + 8f, layerZ)
                        val zCube = pPt(lx - halfW * 0.65f, ly + 8f, layerZ)

                        ProjectedPlaneInfo(
                            layer = layer,
                            center = centerPair.first,
                            corners = listOf(tl.first, tr.first, br.first, bl.first),
                            depthOrder = centerPair.second,
                            yCube = yCube,
                            xCube = xCube,
                            zCube = zCube,
                            freeCube = centerPair.first
                        )
                    }.sortedByDescending { it.depthOrder }

                    projectedPlanes = planes.sortedBy { it.layer.trackIndex }

                    // Light-blue frustum rays fanning from camera lens through the scene planes
                    val lightBlue = Color(0xFF7DD3FC)
                    val lensOrigin = pPt(camWx + 30f, camWy, camWz)
                    val farX = camWx + 340f
                    val spread = tan((eval.fov.coerceIn(20f, 100f) * 0.5f) * PI.toFloat() / 180f) * 210f
                    val frustumFarCorners = listOf(
                        pPt(farX, camWy - spread * 0.85f, camWz - spread),
                        pPt(farX, camWy - spread * 0.85f, camWz + spread),
                        pPt(farX, camWy + spread * 0.85f, camWz + spread),
                        pPt(farX, camWy + spread * 0.85f, camWz - spread)
                    )
                    frustumFarCorners.forEach { fc ->
                        drawLine(
                            color = lightBlue.copy(alpha = 0.65f),
                            start = lensOrigin,
                            end = fc,
                            strokeWidth = 1.6f
                        )
                    }

                    // Dashed camera path with keyframe diamonds
                    if (cameraLayer.keyframes.size >= 2) {
                        val path = Path()
                        val sorted = cameraLayer.keyframes.sortedBy { it.timeMs }
                        sorted.forEachIndexed { idx, kf ->
                            val pt = pPt(kf.posX * 0.35f - 125f, kf.posY * 0.25f + 12f, kf.depthZ * 0.35f - 40f)
                            if (idx == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
                        }
                        drawPath(
                            path = path,
                            color = lightBlue.copy(alpha = 0.6f),
                            style = Stroke(width = 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f))
                        )
                    }

                    // Draw real-content 3D planes back-to-front
                    planes.forEach { plane ->
                        val tex = getOrRenderLayerPlaneTexture(plane.layer)
                        val pts = plane.corners
                        val quadPath = Path().apply {
                            moveTo(pts[0].x, pts[0].y)
                            lineTo(pts[1].x, pts[1].y)
                            lineTo(pts[2].x, pts[2].y)
                            lineTo(pts[3].x, pts[3].y)
                            close()
                        }

                        // Subtle backing so semi-transparent layers show depth edge clearly
                        drawPath(quadPath, color = Color(0xFF27272E).copy(alpha = 0.6f))

                        // Warp layer bitmap onto the 4 projected 3D corners
                        val srcPts = floatArrayOf(
                            0f, 0f,
                            tex.width.toFloat(), 0f,
                            tex.width.toFloat(), tex.height.toFloat(),
                            0f, tex.height.toFloat()
                        )
                        val dstPts = floatArrayOf(
                            pts[0].x, pts[0].y,
                            pts[1].x, pts[1].y,
                            pts[2].x, pts[2].y,
                            pts[3].x, pts[3].y
                        )
                        drawIntoCanvas { c ->
                            polyMatrix.reset()
                            if (polyMatrix.setPolyToPoly(srcPts, 0, dstPts, 0, 4)) {
                                c.nativeCanvas.save()
                                c.nativeCanvas.concat(polyMatrix)
                                planePaint.alpha = if (plane.layer.inCamera) 235 else 130
                                c.nativeCanvas.drawBitmap(tex, 0f, 0f, planePaint)
                                c.nativeCanvas.restore()
                            }
                            // Label under plane ("Video", "Title", "Logo")
                            val bottomMidX = (pts[2].x + pts[3].x) * 0.5f
                            val bottomMidY = maxOf(pts[2].y, pts[3].y) + 22f
                            c.nativeCanvas.drawText(plane.layer.name.take(10), bottomMidX, bottomMidY, labelPaint)
                        }

                        val isSel = plane.layer.id == selectedLayerId
                        if (isSel) {
                            // Red dashed outline around selected layer plane (Page 7)
                            drawPath(
                                path = quadPath,
                                color = Color(0xFFEF4444),
                                style = Stroke(
                                    width = 3f,
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                                )
                            )
                            // Lines connecting center cube to axis cubes
                            drawLine(Color(0xFF4ADE80), plane.freeCube, plane.yCube, strokeWidth = 2.4f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f))
                            drawLine(Color(0xFFEF4444), plane.freeCube, plane.xCube, strokeWidth = 2.2f)
                            drawLine(Color(0xFF3B82F6), plane.freeCube, plane.zCube, strokeWidth = 2.2f)

                            // 4 Cube handles: Green (top Y), Red (right X), Blue (left Z), Light-blue (center free)
                            drawCubeHandle(plane.yCube, Color(0xFF22C55E), 18f)
                            drawCubeHandle(plane.xCube, Color(0xFFEF4444), 18f)
                            drawCubeHandle(plane.zCube, Color(0xFF2563EB), 18f)
                            drawCubeHandle(plane.freeCube, Color(0xFF67E8F9), 18f)
                        } else {
                            drawPath(
                                path = quadPath,
                                color = McPurpleLight.copy(alpha = 0.45f),
                                style = Stroke(width = 1.6f)
                            )
                        }
                    }

                    // Draw DaVinci Resolve light-blue wireframe camera (box body + two film reels + lens cone + green Y up arrow)
                    val camCenter = pPt(camWx, camWy, camWz)
                    gizmoOriginScreen = camCenter
                    drawDaVinciWireframeCamera(
                        proj = ::pPt,
                        camWx = camWx,
                        camWy = camWy,
                        camWz = camWz,
                        isCameraSelected = selectedLayerId == cameraLayer.id,
                        mode = cameraLayer.cameraMode
                    )
                }
            }

            // View Switcher Chips Row at Top Left
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CameraViewPreset.entries.forEach { preset ->
                    val selected = viewPreset == preset && !(throughCam && preset != CameraViewPreset.CAM)
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selected) McPurpleVibrant else McObsidian.copy(alpha = 0.85f))
                            .border(1.dp, if (selected) McPurpleVibrant else McSurfaceBorder, RoundedCornerShape(8.dp))
                            .clickable { onSelectViewPreset(preset) }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                            .testTag("camera_view_${preset.name.lowercase()}")
                    ) {
                        Text(preset.label, style = MaterialTheme.typography.labelSmall, color = McWhite)
                    }
                }
            }

            // "3D workspace" / "3D workspace · Camera 1" badge
            Text(
                text = subtitleLabel,
                style = MaterialTheme.typography.labelSmall,
                color = McPurpleLight,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 12.dp, top = 44.dp)
            )

            // Corner View Cube
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
                    .size(44.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Brush.linearGradient(listOf(McPurpleLight, McPurpleDeep)))
                    .border(1.dp, McWhite.copy(alpha = 0.3f), RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (isLookingThroughCamera) "CAM" else viewPreset.label.uppercase(),
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = McWhite
                )
            }

            // Bottom-left X Y Z Axis Indicator
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 12.dp, bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("X", color = Color(0xFFF87171), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text("Y", color = Color(0xFF4ADE80), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text("Z", color = Color(0xFF60A5FA), fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }

        // Floating Tool Bar at bottom of viewport: Move, Rotate, Scale, Orbit, Pan, Zoom, Through cam
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(McObsidian)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val tools = listOf(
                CameraControlMode.MOVE,
                CameraControlMode.ROTATE,
                CameraControlMode.SCALE,
                CameraControlMode.ORBIT,
                CameraControlMode.PAN,
                CameraControlMode.ZOOM
            )
            tools.forEach { mode ->
                val selected = cameraLayer.cameraMode == mode && !isLookingThroughCamera
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) McPurpleVibrant.copy(alpha = 0.28f) else McSurface)
                        .border(1.dp, if (selected) McPurpleVibrant else McSurfaceBorder, RoundedCornerShape(8.dp))
                        .clickable { onSelectMode(mode) }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                        .testTag("camera_tool_${mode.name.lowercase()}"),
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

            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (isLookingThroughCamera) McPurpleVibrant else McSurface)
                    .border(1.dp, if (isLookingThroughCamera) McPurpleVibrant else McSurfaceBorder, RoundedCornerShape(8.dp))
                    .clickable { onToggleThroughCam() }
                    .padding(horizontal = 10.dp, vertical = 5.dp)
                    .testTag("camera_through_cam_btn"),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .border(1.5.dp, McWhite, RoundedCornerShape(8.dp))
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text("Through cam", style = MaterialTheme.typography.labelSmall, color = McWhite)
            }
        }
    }
}

private fun DrawScope.drawCubeHandle(center: Offset, fillColor: Color, sizePx: Float) {
    val half = sizePx / 2f
    drawRect(
        color = fillColor,
        topLeft = Offset(center.x - half, center.y - half),
        size = Size(sizePx, sizePx)
    )
    drawRect(
        color = Color.Black.copy(alpha = 0.5f),
        topLeft = Offset(center.x - half, center.y - half),
        size = Size(sizePx, sizePx),
        style = Stroke(width = 1.6f)
    )
}

private fun DrawScope.drawDaVinciWireframeCamera(
    proj: (Float, Float, Float) -> Offset,
    camWx: Float,
    camWy: Float,
    camWz: Float,
    isCameraSelected: Boolean,
    mode: CameraControlMode
) {
    val wireColor = Color(0xFF7DD3FC) // Light blue DaVinci wireframe
    val strokeW = if (isCameraSelected) 2.4f else 1.8f

    // Camera box body vertices (32 x 20 x 22)
    val bx0 = camWx - 22f
    val bx1 = camWx + 14f
    val by0 = camWy - 11f
    val by1 = camWy + 11f
    val bz0 = camWz - 11f
    val bz1 = camWz + 11f

    val fTL = proj(bx1, by0, bz0)
    val fTR = proj(bx1, by0, bz1)
    val fBR = proj(bx1, by1, bz1)
    val fBL = proj(bx1, by1, bz0)
    val bTL = proj(bx0, by0, bz0)
    val bTR = proj(bx0, by0, bz1)
    val bBR = proj(bx0, by1, bz1)
    val bBL = proj(bx0, by1, bz0)

    val boxEdges = listOf(
        fTL to fTR, fTR to fBR, fBR to fBL, fBL to fTL,
        bTL to bTR, bTR to bBR, bBR to bBL, bBL to bTL,
        fTL to bTL, fTR to bTR, fBR to bBR, fBL to bBL
    )
    boxEdges.forEach { (a, b) -> drawLine(wireColor, a, b, strokeWidth = strokeW) }

    // Two film reels on top of the camera body (Page 4, 6, 7)
    val reel1Center = proj(camWx - 11f, camWy - 22f, camWz)
    val reel2Center = proj(camWx + 5f, camWy - 22f, camWz)
    drawCircle(wireColor, radius = 11f, center = reel1Center, style = Stroke(width = strokeW))
    drawCircle(wireColor, radius = 4f, center = reel1Center, style = Stroke(width = 1.4f))
    drawCircle(wireColor, radius = 11f, center = reel2Center, style = Stroke(width = strokeW))
    drawCircle(wireColor, radius = 4f, center = reel2Center, style = Stroke(width = 1.4f))

    // Lens cone pointing forward (+X)
    val lensBaseTL = proj(bx1, camWy - 6f, camWz - 6f)
    val lensBaseTR = proj(bx1, camWy - 6f, camWz + 6f)
    val lensBaseBR = proj(bx1, camWy + 6f, camWz + 6f)
    val lensBaseBL = proj(bx1, camWy + 6f, camWz - 6f)

    val lxTip = camWx + 30f
    val lensTipTL = proj(lxTip, camWy - 11f, camWz - 11f)
    val lensTipTR = proj(lxTip, camWy - 11f, camWz + 11f)
    val lensTipBR = proj(lxTip, camWy + 11f, camWz + 11f)
    val lensTipBL = proj(lxTip, camWy + 11f, camWz - 11f)

    listOf(
        lensTipTL to lensTipTR, lensTipTR to lensTipBR, lensTipBR to lensTipBL, lensTipBL to lensTipTL,
        lensBaseTL to lensTipTL, lensBaseTR to lensTipTR, lensBaseBR to lensTipBR, lensBaseBL to lensTipBL
    ).forEach { (a, b) -> drawLine(wireColor, a, b, strokeWidth = strokeW) }

    // Green arrow on the camera pointing UP (Page 7)
    val camPt = proj(camWx, camWy, camWz)
    val yTip = proj(camWx, camWy - 64f, camWz)
    val green = Color(0xFF22C55E)
    drawLine(green, camPt, yTip, strokeWidth = 3.5f)
    // Arrowhead
    drawLine(green, yTip, Offset(yTip.x - 6f, yTip.y + 10f), strokeWidth = 3f)
    drawLine(green, yTip, Offset(yTip.x + 6f, yTip.y + 10f), strokeWidth = 3f)

    // Light-blue / axis gizmos when camera is active
    if (isCameraSelected) {
        if (mode == CameraControlMode.ROTATE) {
            drawCircle(Color(0xFFF87171).copy(alpha = 0.75f), radius = 38f, center = camPt, style = Stroke(width = 2.2f))
        }
        val xEnd = Offset(camPt.x + 54f, camPt.y)
        drawLine(Color(0xFFEF4444), camPt, xEnd, strokeWidth = 3f)
        drawCircle(Color(0xFFEF4444), radius = 4.5f, center = xEnd)

        val zEnd = Offset(camPt.x - 32f, camPt.y + 32f)
        drawLine(Color(0xFF3B82F6), camPt, zEnd, strokeWidth = 3f)
        drawCircle(Color(0xFF3B82F6), radius = 4.5f, center = zEnd)
    }
}

private fun pointInQuad(p: Offset, quad: List<Offset>): Boolean {
    if (quad.size != 4) return false
    val xs = quad.map { it.x }
    val ys = quad.map { it.y }
    val minX = xs.minOrNull() ?: return false
    val maxX = xs.maxOrNull() ?: return false
    val minY = ys.minOrNull() ?: return false
    val maxY = ys.maxOrNull() ?: return false
    return p.x in (minX - 10f)..(maxX + 10f) && p.y in (minY - 10f)..(maxY + 10f)
}
