package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.EditorLayer
import com.example.model.LayerType
import com.example.model.MotionProject
import com.example.ui.theme.McClipPurple
import com.example.ui.theme.McClipPurpleDim
import com.example.ui.theme.McClipSilver
import com.example.ui.theme.McClipSlate
import com.example.ui.theme.McObsidian
import com.example.ui.theme.McPurpleLight
import com.example.ui.theme.McPurpleVibrant
import com.example.ui.theme.McSilver
import com.example.ui.theme.McSilverMuted
import com.example.ui.theme.McSurface
import com.example.ui.theme.McSurfaceBorder
import com.example.ui.theme.McWhite
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

private data class TimelineLaneSpec(
    val title: String,
    val types: Set<LayerType>
)

private val namedLanes2D = listOf(
    TimelineLaneSpec("Video", setOf(LayerType.VIDEO, LayerType.IMAGE, LayerType.SHAPE)),
    TimelineLaneSpec("Camera", setOf(LayerType.CAMERA_2D)),
    TimelineLaneSpec("Text", setOf(LayerType.TEXT)),
    TimelineLaneSpec("Effects", setOf(LayerType.EFFECT)),
    TimelineLaneSpec("Audio", setOf(LayerType.AUDIO))
)

private data class TimelineRowModel(
    val label: String,
    val layers: List<EditorLayer>
)

@Composable
fun TimelineSection(
    project: MotionProject,
    selectedLayerId: String?,
    playheadMs: Long,
    timelineZoom: Float,
    focusedLayerOnly: Boolean = false,
    onSelectLayer: (String) -> Unit,
    onOpenCamera3D: () -> Unit = {},
    onOpenCamera2D: () -> Unit = {},
    onSelectCutPoint: (String, String) -> Unit = { _, _ -> },
    onTapDiamond: (String, String) -> Unit,
    onSeek: (Long) -> Unit,
    onAdjustZoom: (Float) -> Unit,
    onMoveOrTrimLayer: (String, Long, Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val baseDpPerSec = 40.dp * timelineZoom
    val pxPerMs = with(density) { (baseDpPerSec.toPx() / 1000f).coerceAtLeast(0.01f) }
    val totalSeconds = ((project.durationMs / 1000L).toInt() + 2).coerceAtLeast(12)
    val timelineWidthDp = baseDpPerSec * totalSeconds
    val hScrollState = rememberScrollState()
    val vScrollState = rememberScrollState()
    val labelColWidth = if (focusedLayerOnly) 0.dp else 56.dp

    val focusedLayers = remember(project.layers, selectedLayerId, focusedLayerOnly) {
        if (focusedLayerOnly && selectedLayerId != null) {
            project.layers.filter { it.id == selectedLayerId }
        } else {
            emptyList()
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(McObsidian)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Ruler + Zoom Row (tappable & draggable to seek playhead)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(24.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!focusedLayerOnly) {
                    Spacer(modifier = Modifier.width(labelColWidth))
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .horizontalScroll(hScrollState)
                        .pointerInput(project.durationMs, pxPerMs) {
                            detectTapGestures { offset ->
                                val targetMs = ((offset.x - 10.dp.toPx()) / pxPerMs).toLong()
                                onSeek(targetMs)
                            }
                        }
                        .pointerInput(project.durationMs, pxPerMs) {
                            detectDragGestures { change, _ ->
                                change.consume()
                                val targetMs = ((change.position.x - 10.dp.toPx()) / pxPerMs).toLong()
                                onSeek(targetMs)
                            }
                        }
                ) {
                    Row(
                        modifier = Modifier
                            .width(timelineWidthDp)
                            .fillMaxHeight()
                            .padding(start = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val stepSec = when {
                            timelineZoom >= 1.5f -> 1
                            timelineZoom >= 0.9f -> 3
                            else -> 4
                        }
                        for (sec in 0..totalSeconds step stepSec) {
                            val secWidth = baseDpPerSec * stepSec
                            Text(
                                text = "${sec}s",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = McSilverMuted,
                                modifier = Modifier.width(secWidth)
                            )
                        }
                    }
                }

                if (!focusedLayerOnly) {
                    IconButton(onClick = { onAdjustZoom(-0.25f) }, modifier = Modifier.size(26.dp)) {
                        Icon(Icons.Default.ZoomOut, "Zoom out timeline", tint = McSilverMuted, modifier = Modifier.size(15.dp))
                    }
                    IconButton(onClick = { onAdjustZoom(0.25f) }, modifier = Modifier.size(26.dp)) {
                        Icon(Icons.Default.ZoomIn, "Zoom in timeline", tint = McSilverMuted, modifier = Modifier.size(15.dp))
                    }
                }
            }

            // Tracks area
            if (focusedLayerOnly) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .horizontalScroll(hScrollState)
                        .padding(horizontal = 14.dp, vertical = 4.dp)
                ) {
                    Box(modifier = Modifier.width(timelineWidthDp)) {
                        focusedLayers.forEach { layer ->
                            TimelineLaneClipsRow(
                                layers = listOf(layer),
                                is3DWorkspace = project.is3DWorkspace,
                                selectedLayerId = selectedLayerId,
                                focusedKeyframeMode = true,
                                playheadMs = playheadMs,
                                pxPerMs = pxPerMs,
                                rowHeight = 44.dp,
                                onSelectLayer = onSelectLayer,
                                onOpenCamera3D = onOpenCamera3D,
                                onOpenCamera2D = onOpenCamera2D,
                                onSelectCutPoint = onSelectCutPoint,
                                onTapDiamond = onTapDiamond,
                                onMoveOrTrimLayer = onMoveOrTrimLayer
                            )
                        }
                        val playheadOffsetPx = (playheadMs * pxPerMs).roundToInt()
                        PlayheadLineOverlay(offsetPx = playheadOffsetPx, height = 54.dp)
                    }
                }
            } else {
                val trackRows: List<TimelineRowModel> = remember(project.is3DWorkspace, project.layers) {
                    if (project.is3DWorkspace) {
                        val camLayers = project.layers.filter { it.type == LayerType.CAMERA_3D }
                        val scene3DLayers = project.layers
                            .filter { it.type != LayerType.CAMERA_3D && it.type != LayerType.CAMERA_2D }
                            .sortedBy { it.trackIndex }
                        buildList {
                            add(TimelineRowModel("Camera", camLayers))
                            scene3DLayers.forEach { layer ->
                                val shortLabel = when (layer.type) {
                                    LayerType.VIDEO -> "Video"
                                    LayerType.IMAGE -> "Image"
                                    LayerType.SHAPE -> "Shape"
                                    LayerType.TEXT -> "Text"
                                    LayerType.EFFECT -> "Effect"
                                    LayerType.AUDIO -> "Audio"
                                    else -> layer.name.take(6)
                                }
                                add(TimelineRowModel(shortLabel, listOf(layer)))
                            }
                        }
                    } else {
                        namedLanes2D.map { lane ->
                            val laneLayers = project.layers
                                .filter { it.type in lane.types && !it.is3DOnlyLayer }
                                .sortedBy { it.startTimeMs }
                            TimelineRowModel(lane.title, laneLayers)
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(vScrollState)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    // Left Track Labels
                    Column(
                        modifier = Modifier.width(labelColWidth),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        trackRows.forEach { row ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(30.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Text(
                                    text = row.label,
                                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp),
                                    color = McSilverMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    // Horizontally Scrollable Tracks + Continuous White Playhead w/ Purple Knob
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(hScrollState)
                    ) {
                        Box(modifier = Modifier.width(timelineWidthDp)) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                trackRows.forEach { row ->
                                    TimelineLaneClipsRow(
                                        layers = row.layers,
                                        is3DWorkspace = project.is3DWorkspace,
                                        selectedLayerId = selectedLayerId,
                                        focusedKeyframeMode = false,
                                        playheadMs = playheadMs,
                                        pxPerMs = pxPerMs,
                                        rowHeight = 30.dp,
                                        onSelectLayer = onSelectLayer,
                                        onOpenCamera3D = onOpenCamera3D,
                                        onOpenCamera2D = onOpenCamera2D,
                                        onSelectCutPoint = onSelectCutPoint,
                                        onTapDiamond = onTapDiamond,
                                        onMoveOrTrimLayer = onMoveOrTrimLayer
                                    )
                                }
                            }

                            val playheadOffsetPx = (playheadMs * pxPerMs).roundToInt()
                            val playheadHeight = ((trackRows.size * 36) + 8).dp.coerceAtLeast(186.dp)
                            PlayheadLineOverlay(offsetPx = playheadOffsetPx, height = playheadHeight)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayheadLineOverlay(offsetPx: Int, height: Dp) {
    Column(
        modifier = Modifier.offset { IntOffset((offsetPx - 4).coerceAtLeast(0), -2) },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .clip(CircleShape)
                .background(McPurpleVibrant)
        )
        Box(
            modifier = Modifier
                .width(2.dp)
                .height(height)
                .background(McWhite)
        )
    }
}

@Composable
private fun TimelineLaneClipsRow(
    layers: List<EditorLayer>,
    is3DWorkspace: Boolean,
    selectedLayerId: String?,
    focusedKeyframeMode: Boolean,
    playheadMs: Long,
    pxPerMs: Float,
    rowHeight: Dp,
    onSelectLayer: (String) -> Unit,
    onOpenCamera3D: () -> Unit,
    onOpenCamera2D: () -> Unit,
    onSelectCutPoint: (String, String) -> Unit,
    onTapDiamond: (String, String) -> Unit,
    onMoveOrTrimLayer: (String, Long, Long) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(rowHeight)
            .clip(RoundedCornerShape(8.dp))
            .background(if (focusedKeyframeMode) Color.Transparent else McSurface.copy(alpha = 0.35f))
    ) {
        layers.forEach { layer ->
            TimelineTrackClip(
                layer = layer,
                is3DWorkspace = is3DWorkspace,
                isSelected = layer.id == selectedLayerId,
                focusedKeyframeMode = focusedKeyframeMode,
                playheadMs = playheadMs,
                pxPerMs = pxPerMs,
                clipHeight = rowHeight,
                onSelect = {
                    onSelectLayer(layer.id)
                    if (!focusedKeyframeMode) {
                        if (layer.type == LayerType.CAMERA_3D) onOpenCamera3D()
                        else if (layer.type == LayerType.CAMERA_2D) onOpenCamera2D()
                    }
                },
                onTapDiamond = { kfId -> onTapDiamond(layer.id, kfId) },
                onMoveOrTrim = { newStart, newEnd ->
                    onMoveOrTrimLayer(layer.id, newStart, newEnd)
                }
            )
        }

        // Render cut-point Transition indicators between adjacent clips on the same visual track
        if (!focusedKeyframeMode && layers.size >= 2) {
            val density = LocalDensity.current
            for (i in 0 until layers.lastIndex) {
                val c1 = layers[i]
                val c2 = layers[i + 1]
                if (abs(c2.startTimeMs - c1.endTimeMs) <= 350L) {
                    val midMs = (c1.endTimeMs + c2.startTimeMs) / 2L
                    val hitPx = with(density) { 20.dp.toPx() }
                    val xPx = (midMs * pxPerMs - hitPx / 2f).roundToInt().coerceAtLeast(0)
                    Box(
                        modifier = Modifier
                            .offset { IntOffset(xPx, 0) }
                            .size(width = 20.dp, height = rowHeight)
                            .clickable { onSelectCutPoint(c1.id, c2.id) }
                            .testTag("cut_point_${c1.id}_${c2.id}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(McWhite)
                                .border(1.dp, McPurpleVibrant, RoundedCornerShape(3.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("+", fontSize = 8.sp, fontWeight = FontWeight.Bold, color = McPurpleVibrant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TimelineTrackClip(
    layer: EditorLayer,
    is3DWorkspace: Boolean,
    isSelected: Boolean,
    focusedKeyframeMode: Boolean,
    playheadMs: Long,
    pxPerMs: Float,
    clipHeight: Dp,
    onSelect: () -> Unit,
    onTapDiamond: (String) -> Unit,
    onMoveOrTrim: (Long, Long) -> Unit
) {
    val density = LocalDensity.current
    var dragStartOffsetMs by remember(layer.id, layer.startTimeMs) { mutableStateOf(layer.startTimeMs) }
    var dragEndOffsetMs by remember(layer.id, layer.endTimeMs) { mutableStateOf(layer.endTimeMs) }

    val startX = (dragStartOffsetMs * pxPerMs).roundToInt()
    val widthPx = ((dragEndOffsetMs - dragStartOffsetMs).coerceAtLeast(400L) * pxPerMs)
    val widthDp = with(density) { widthPx.toDp() }

    val clipBrush: Brush? = when {
        focusedKeyframeMode -> null
        layer.type == LayerType.CAMERA_3D || layer.type == LayerType.CAMERA_2D ->
            Brush.horizontalGradient(listOf(McPurpleVibrant, Color(0xFF9333EA)))
        layer.type == LayerType.EFFECT -> Brush.horizontalGradient(listOf(Color(0xFF9333EA), Color(0xFF3B82F6)))
        layer.type == LayerType.VIDEO || layer.type == LayerType.IMAGE || layer.type == LayerType.SHAPE ->
            Brush.horizontalGradient(
                if (isSelected) listOf(McClipPurple, McPurpleVibrant) else listOf(McClipPurpleDim, McClipPurple)
            )
        else -> null
    }
    val clipBg = when {
        focusedKeyframeMode -> McSurface
        layer.type == LayerType.TEXT -> Color(0xFF4F46E5)
        layer.type == LayerType.AUDIO -> Color.Transparent
        else -> McClipSlate
    }

    Box(
        modifier = Modifier
            .offset { IntOffset(startX, 0) }
            .width(widthDp)
            .height(clipHeight)
            .clip(RoundedCornerShape(8.dp))
            .then(
                if (clipBrush != null) Modifier.background(clipBrush) else Modifier.background(clipBg)
            )
            .then(
                if (isSelected) {
                    Modifier.border(
                        if (focusedKeyframeMode) 1.5.dp else 1.8.dp,
                        if (focusedKeyframeMode) McSurfaceBorder.copy(alpha = 0.9f) else McWhite,
                        RoundedCornerShape(8.dp)
                    )
                } else Modifier
            )
            .clickable { onSelect() }
            .pointerInput(layer.id, pxPerMs, layer.startTimeMs, layer.endTimeMs) {
                if (!focusedKeyframeMode) {
                    detectDragGestures(
                        onDragEnd = { onMoveOrTrim(dragStartOffsetMs, dragEndOffsetMs) }
                    ) { change, dragAmount ->
                        change.consume()
                        val deltaMs = (dragAmount.x / pxPerMs).toLong()
                        val dur = (dragEndOffsetMs - dragStartOffsetMs).coerceAtLeast(400L)
                        val nextStart = (dragStartOffsetMs + deltaMs).coerceAtLeast(0L)
                        dragStartOffsetMs = nextStart
                        dragEndOffsetMs = nextStart + dur
                    }
                }
            }
            .testTag("timeline_clip_${layer.id}")
    ) {
        if (!focusedKeyframeMode) {
            if (layer.type == LayerType.AUDIO) {
                // Waveform bars matching Page 6
                Canvas(modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp, vertical = 3.dp)) {
                    val barW = 2.5.dp.toPx()
                    val gap = 3.5.dp.toPx()
                    val count = (size.width / (barW + gap)).toInt().coerceAtLeast(4)
                    for (i in 0 until count) {
                        val amp = 0.25f + 0.7f * abs(sin(i * 0.72f + layer.id.hashCode() * 0.1f))
                        val h = size.height * amp
                        drawLine(
                            color = McPurpleLight,
                            start = Offset(i * (barW + gap), (size.height - h) / 2f),
                            end = Offset(i * (barW + gap), (size.height + h) / 2f),
                            strokeWidth = barW
                        )
                    }
                }
            } else {
                // Left Trim Handle
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .width(10.dp)
                        .fillMaxHeight()
                        .pointerInput(layer.id, pxPerMs, layer.startTimeMs, layer.endTimeMs) {
                            detectDragGestures(
                                onDragEnd = { onMoveOrTrim(dragStartOffsetMs, dragEndOffsetMs) }
                            ) { change, dragAmount ->
                                change.consume()
                                val deltaMs = (dragAmount.x / pxPerMs).toLong()
                                dragStartOffsetMs = (dragStartOffsetMs + deltaMs)
                                    .coerceIn(0L, dragEndOffsetMs - 400L)
                            }
                        }
                )

                val clipLabel = if (is3DWorkspace &&
                    layer.type != LayerType.CAMERA_3D &&
                    layer.type != LayerType.CAMERA_2D &&
                    layer.type != LayerType.AUDIO &&
                    layer.type != LayerType.EFFECT
                ) {
                    "${layer.name} · Z ${layer.baseDepthZ.roundToInt()}"
                } else {
                    layer.name
                }
                Text(
                    text = clipLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                    color = McWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(horizontal = 10.dp)
                )

                // Right Trim Handle
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .width(10.dp)
                        .fillMaxHeight()
                        .pointerInput(layer.id, pxPerMs, layer.startTimeMs, layer.endTimeMs) {
                            detectDragGestures(
                                onDragEnd = { onMoveOrTrim(dragStartOffsetMs, dragEndOffsetMs) }
                            ) { change, dragAmount ->
                                change.consume()
                                val deltaMs = (dragAmount.x / pxPerMs).toLong()
                                dragEndOffsetMs = (dragEndOffsetMs + deltaMs)
                                    .coerceAtLeast(dragStartOffsetMs + 400L)
                            }
                        }
                )
            }
        }

        // Keyframe Diamond Markers
        if (layer.keyframes.isNotEmpty()) {
            val clipSpan = (dragEndOffsetMs - dragStartOffsetMs).coerceAtLeast(1L)
            val edgePadPx = with(density) { 10.dp.toPx() }
            val usableWidthPx = (widthPx - edgePadPx * 2f).coerceAtLeast(1f)

            Canvas(modifier = Modifier.fillMaxSize()) {
                val r = (if (focusedKeyframeMode) 7.5.dp else 5.dp).toPx()
                val cPad = 10.dp.toPx()
                val cUsable = (size.width - cPad * 2f).coerceAtLeast(1f)
                for (kf in layer.keyframes) {
                    val frac = ((kf.timeMs - dragStartOffsetMs).toFloat() / clipSpan.toFloat()).coerceIn(0f, 1f)
                    val x = cPad + frac * cUsable
                    val y = size.height / 2f
                    val isAtPlayhead = abs(kf.timeMs - playheadMs) <= 80L
                    val path = Path().apply {
                        moveTo(x, y - r)
                        lineTo(x + r, y)
                        lineTo(x, y + r)
                        lineTo(x - r, y)
                        close()
                    }
                    if (isAtPlayhead) {
                        drawPath(path, color = McPurpleVibrant)
                        drawPath(path, color = McWhite, style = Stroke(width = 2.dp.toPx()))
                    } else {
                        drawPath(path, color = McWhite)
                    }
                }
            }

            val hitSizePx = with(density) { 28.dp.toPx() }
            for (kf in layer.keyframes) {
                val frac = ((kf.timeMs - dragStartOffsetMs).toFloat() / clipSpan.toFloat()).coerceIn(0f, 1f)
                val centerX = edgePadPx + frac * usableWidthPx
                val xPx = (centerX - hitSizePx / 2f).roundToInt().coerceIn(0, (widthPx - hitSizePx).roundToInt().coerceAtLeast(0))
                Box(
                    modifier = Modifier
                        .offset { IntOffset(xPx, 0) }
                        .width(28.dp)
                        .fillMaxHeight()
                        .clickable { onTapDiamond(kf.id) }
                        .testTag("keyframe_diamond_${kf.id}")
                )
            }
        }
    }
}
