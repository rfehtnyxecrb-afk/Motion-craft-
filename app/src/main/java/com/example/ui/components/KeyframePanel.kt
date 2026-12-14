package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.EasingType
import com.example.model.EditorLayer
import com.example.model.Keyframe
import com.example.ui.screens.RenameDialog
import com.example.ui.screens.formatTimeShort
import com.example.ui.theme.McObsidian
import com.example.ui.theme.McPurpleDeep
import com.example.ui.theme.McPurpleVibrant
import com.example.ui.theme.McSilver
import com.example.ui.theme.McSilverMuted
import com.example.ui.theme.McSurface
import com.example.ui.theme.McSurfaceBorder
import com.example.ui.theme.McSurfaceElevated
import com.example.ui.theme.McWhite
import kotlin.math.roundToInt

@Composable
fun KeyframePanel(
    layer: EditorLayer,
    keyframe: Keyframe,
    onUpdateKeyframe: ((Keyframe) -> Keyframe) -> Unit,
    onPrevKeyframe: () -> Unit,
    onNextKeyframe: () -> Unit,
    onDeleteKeyframe: () -> Unit,
    onClose: () -> Unit,
    onSaveAnimation: (String) -> Unit,
    onOpenGraph: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var showSaveDialog by remember { mutableStateOf(false) }
    var showExtraControls by remember { mutableStateOf(false) }

    val has3D = layer.effects.any { it.effectId.startsWith("3d_") } ||
        layer.type == com.example.model.LayerType.CAMERA_3D

    val sortedKeyframes = remember(layer.keyframes) { layer.keyframes.sortedBy { it.timeMs } }
    val keyframeNumber = (sortedKeyframes.indexOfFirst { it.id == keyframe.id }.takeIf { it >= 0 } ?: 0) + 1

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(McObsidian)
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .verticalScroll(rememberScrollState())
    ) {
        // Header Row matching Reference Screen 2b (page 4): Purple diamond w/ white outline + Keyframe N at MM:SS
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(13.dp)
                        .rotate(45f)
                        .background(McPurpleVibrant, RoundedCornerShape(2.dp))
                        .border(1.5.dp, McWhite, RoundedCornerShape(2.dp))
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Keyframe $keyframeNumber at ${formatTimeShort(keyframe.timeMs)}",
                    style = MaterialTheme.typography.titleMedium,
                    color = McWhite
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SmallSquareButton(
                    onClick = onPrevKeyframe,
                    contentDescription = "Previous keyframe"
                ) {
                    Icon(Icons.Default.ChevronLeft, null, tint = McSilver, modifier = Modifier.size(18.dp))
                }
                SmallSquareButton(
                    onClick = onNextKeyframe,
                    contentDescription = "Next keyframe"
                ) {
                    Icon(Icons.Default.ChevronRight, null, tint = McSilver, modifier = Modifier.size(18.dp))
                }
                SmallSquareButton(
                    onClick = onDeleteKeyframe,
                    contentDescription = "Delete keyframe"
                ) {
                    Icon(Icons.Default.DeleteOutline, null, tint = McSilverMuted, modifier = Modifier.size(17.dp))
                }
                SmallSquareButton(
                    onClick = onClose,
                    contentDescription = "Close keyframe panel",
                    modifier = Modifier.testTag("close_keyframe_panel_btn")
                ) {
                    Icon(Icons.Default.Close, null, tint = McSilver, modifier = Modifier.size(17.dp))
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Core 4 sliders matching Reference Screen 2b: Position X, Position Y, Scale (1%-1000%), Rotation
        KeyframeSliderRow(
            label = "Position X",
            valueText = "${keyframe.posX.roundToInt()}",
            value = keyframe.posX,
            range = -600f..600f,
            onValueChange = { v -> onUpdateKeyframe { it.copy(posX = v) } }
        )
        KeyframeSliderRow(
            label = "Position Y",
            valueText = "${keyframe.posY.roundToInt()}",
            value = keyframe.posY,
            range = -800f..800f,
            onValueChange = { v -> onUpdateKeyframe { it.copy(posY = v) } }
        )
        KeyframeSliderRow(
            label = "Scale",
            valueText = "${(keyframe.scale * 100f).roundToInt()}%",
            value = keyframe.scale,
            range = 0.01f..10.0f,
            onValueChange = { v -> onUpdateKeyframe { it.copy(scale = v) } }
        )
        KeyframeSliderRow(
            label = "Rotation",
            valueText = "${keyframe.rotation.roundToInt()}°",
            value = keyframe.rotation,
            range = -360f..360f,
            onValueChange = { v -> onUpdateKeyframe { it.copy(rotation = v) } }
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Reset transform",
                style = MaterialTheme.typography.labelMedium,
                color = McSilverMuted,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable {
                        onUpdateKeyframe {
                            it.copy(posX = 0f, posY = 0f, scale = 1.0f, scaleX = 1.0f, scaleY = 1.0f, rotation = 0f)
                        }
                    }
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            )
            Text(
                text = if (showExtraControls) "Hide Stretch & 3D" else if (has3D) "Show 3D & Stretch" else "More (Stretch, Opacity, 3D)",
                style = MaterialTheme.typography.labelMedium,
                color = McPurpleVibrant,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { showExtraControls = !showExtraControls }
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            )
        }

        if (showExtraControls) {
            KeyframeSliderRow(
                label = "Width Scale X",
                valueText = "${(keyframe.scaleX * 100f).roundToInt()}%",
                value = keyframe.scaleX,
                range = 0.05f..5.0f,
                onValueChange = { v -> onUpdateKeyframe { it.copy(scaleX = v) } }
            )
            KeyframeSliderRow(
                label = "Height Scale Y",
                valueText = "${(keyframe.scaleY * 100f).roundToInt()}%",
                value = keyframe.scaleY,
                range = 0.05f..5.0f,
                onValueChange = { v -> onUpdateKeyframe { it.copy(scaleY = v) } }
            )
            KeyframeSliderRow(
                label = "Opacity",
                valueText = "${(keyframe.opacity * 100f).roundToInt()}%",
                value = keyframe.opacity,
                range = 0f..1f,
                onValueChange = { v -> onUpdateKeyframe { it.copy(opacity = v) } }
            )
            KeyframeSliderRow(
                label = "3D Tilt X",
                valueText = "${keyframe.rotX.roundToInt()}°",
                value = keyframe.rotX,
                range = -65f..65f,
                onValueChange = { v -> onUpdateKeyframe { it.copy(rotX = v) } }
            )
            KeyframeSliderRow(
                label = "3D Turn Y",
                valueText = "${keyframe.rotY.roundToInt()}°",
                value = keyframe.rotY,
                range = -65f..65f,
                onValueChange = { v -> onUpdateKeyframe { it.copy(rotY = v) } }
            )
            if (layer.type == com.example.model.LayerType.CAMERA_3D) {
                KeyframeSliderRow(
                    label = "Camera Depth",
                    valueText = "${keyframe.depthZ.roundToInt()}",
                    value = keyframe.depthZ,
                    range = -250f..250f,
                    onValueChange = { v -> onUpdateKeyframe { it.copy(depthZ = v) } }
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Scrollable Easing Chips for all 8 easing presets
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            EasingType.entries.forEach { easing ->
                val selected = keyframe.easing == easing
                Box(
                    modifier = Modifier
                        .height(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) McPurpleVibrant else McSurface)
                        .border(
                            1.dp,
                            if (selected) McPurpleVibrant else McSurfaceBorder,
                            RoundedCornerShape(10.dp)
                        )
                        .clickable { onUpdateKeyframe { it.copy(easing = easing) } }
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = easing.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected) McWhite else McSilver,
                        maxLines = 1
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Graph button + Save animation CTA
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .height(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(McSurface)
                    .border(1.dp, McSurfaceBorder, RoundedCornerShape(14.dp))
                    .clickable(onClick = onOpenGraph)
                    .padding(horizontal = 16.dp)
                    .testTag("keyframe_open_graph_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Default.Timeline, "Graph editor", tint = McPurpleVibrant, modifier = Modifier.size(18.dp))
                Text(
                    text = "Graph",
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
                    color = McWhite
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Brush.horizontalGradient(listOf(McPurpleVibrant, McPurpleDeep)))
                    .clickable { showSaveDialog = true }
                    .testTag("save_animation_button"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Save animation",
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
                    color = McWhite
                )
            }
        }
    }

    if (showSaveDialog) {
        RenameDialog(
            title = "Save animation",
            initialName = "${layer.name} Motion",
            onDismiss = { showSaveDialog = false },
            onConfirm = { name ->
                onSaveAnimation(name)
                showSaveDialog = false
            }
        )
    }
}

@Composable
private fun SmallSquareButton(
    onClick: () -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier
            .size(34.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(McSurfaceElevated)
            .border(1.dp, McSurfaceBorder, RoundedCornerShape(9.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
private fun KeyframeSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = label, style = MaterialTheme.typography.bodyMedium, color = McSilver)
            Text(text = valueText, style = MaterialTheme.typography.labelMedium, color = McWhite)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = McWhite,
                activeTrackColor = McPurpleVibrant,
                inactiveTrackColor = McSurfaceElevated
            ),
            modifier = Modifier.height(28.dp)
        )
    }
}
