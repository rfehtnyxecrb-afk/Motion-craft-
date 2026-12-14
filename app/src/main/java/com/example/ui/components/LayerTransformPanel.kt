package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.engine.KeyframeInterpolator
import com.example.model.EditorLayer
import com.example.ui.theme.McObsidian
import com.example.ui.theme.McPurpleLight
import com.example.ui.theme.McPurpleVibrant
import com.example.ui.theme.McSilver
import com.example.ui.theme.McSilverMuted
import com.example.ui.theme.McSurface
import com.example.ui.theme.McSurfaceBorder
import com.example.ui.theme.McSurfaceElevated
import com.example.ui.theme.McWhite
import kotlin.math.roundToInt

@Composable
fun LayerTransformPanel(
    layer: EditorLayer,
    playheadMs: Long,
    onBeginTransform: () -> Unit,
    onEndTransform: () -> Unit,
    onSetTransform: (
        scale: Float?,
        scaleX: Float?,
        scaleY: Float?,
        posX: Float?,
        posY: Float?,
        rotation: Float?,
        recordUndo: Boolean
    ) -> Unit,
    onReset: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val current = KeyframeInterpolator.evaluate(layer, playheadMs)
    val scalePctInt = (current.scale * 100f).roundToInt().coerceIn(1, 1000)
    var scaleFieldText by remember(layer.id) { mutableStateOf(scalePctInt.toString()) }
    val focusManager = LocalFocusManager.current

    LaunchedEffect(scalePctInt) {
        if (scaleFieldText.toIntOrNull() != scalePctInt) {
            scaleFieldText = scalePctInt.toString()
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            .background(McObsidian)
            .border(1.dp, McSurfaceBorder, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(Icons.Default.AspectRatio, null, tint = McPurpleLight, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "${layer.name} · Transform",
                        style = MaterialTheme.typography.titleMedium,
                        color = McWhite
                    )
                    Text(
                        text = "Scale 1%–1000%, stretch X/Y, position & rotation",
                        style = MaterialTheme.typography.labelSmall,
                        color = McSilverMuted
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(McSurface)
                        .border(1.dp, McSurfaceBorder, RoundedCornerShape(8.dp))
                        .clickable { onReset() }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .testTag("layer_reset_transform_btn"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.Default.RestartAlt, "Reset", tint = McPurpleLight, modifier = Modifier.size(15.dp))
                    Text("Reset", style = MaterialTheme.typography.labelMedium, color = McWhite)
                }

                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .size(34.dp)
                        .testTag("close_layer_properties_btn")
                ) {
                    Icon(Icons.Default.Close, "Close layer properties", tint = McSilver)
                }
            }
        }

        // Scale field + slider (1% to 1000%)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Scale",
                style = MaterialTheme.typography.labelMedium,
                color = McSilver,
                modifier = Modifier.width(56.dp)
            )
            Slider(
                value = current.scale.coerceIn(0.01f, 10.0f),
                onValueChange = { v ->
                    onBeginTransform()
                    onSetTransform(v, null, null, null, null, null, false)
                },
                onValueChangeFinished = { onEndTransform() },
                valueRange = 0.01f..10.0f,
                colors = SliderDefaults.colors(
                    thumbColor = McWhite,
                    activeTrackColor = McPurpleVibrant,
                    inactiveTrackColor = McSurfaceElevated
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(30.dp)
                    .testTag("layer_scale_slider")
            )
            OutlinedTextField(
                value = scaleFieldText,
                onValueChange = { input ->
                    val filtered = input.filter { it.isDigit() }.take(4)
                    scaleFieldText = filtered
                    val parsed = filtered.toIntOrNull()
                    if (parsed != null && parsed in 1..1000) {
                        onSetTransform(parsed / 100f, null, null, null, null, null, true)
                    }
                },
                singleLine = true,
                suffix = { Text("%", color = McSilverMuted, style = MaterialTheme.typography.labelSmall) },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(onDone = {
                    val parsed = (scaleFieldText.toIntOrNull() ?: 100).coerceIn(1, 1000)
                    scaleFieldText = parsed.toString()
                    onSetTransform(parsed / 100f, null, null, null, null, null, true)
                    focusManager.clearFocus()
                }),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = McPurpleVibrant,
                    unfocusedBorderColor = McSurfaceBorder,
                    focusedTextColor = McWhite,
                    unfocusedTextColor = McWhite,
                    focusedContainerColor = McSurface,
                    unfocusedContainerColor = McSurface
                ),
                textStyle = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                modifier = Modifier
                    .width(90.dp)
                    .testTag("layer_scale_field")
            )
        }

        TransformSliderRow(
            label = "Width X",
            valueText = "${(current.scaleX * 100f).roundToInt()}%",
            value = current.scaleX,
            range = 0.05f..5.0f,
            onValueChange = { v ->
                onBeginTransform()
                onSetTransform(null, v, null, null, null, null, false)
            },
            onValueChangeFinished = onEndTransform
        )

        TransformSliderRow(
            label = "Height Y",
            valueText = "${(current.scaleY * 100f).roundToInt()}%",
            value = current.scaleY,
            range = 0.05f..5.0f,
            onValueChange = { v ->
                onBeginTransform()
                onSetTransform(null, null, v, null, null, null, false)
            },
            onValueChangeFinished = onEndTransform
        )

        TransformSliderRow(
            label = "Rotation",
            valueText = "${current.rotation.roundToInt()}°",
            value = current.rotation,
            range = -360f..360f,
            onValueChange = { v ->
                onBeginTransform()
                onSetTransform(null, null, null, null, null, v, false)
            },
            onValueChangeFinished = onEndTransform
        )

        TransformSliderRow(
            label = "Pos X",
            valueText = "${current.posX.roundToInt()}",
            value = current.posX,
            range = -600f..600f,
            onValueChange = { v ->
                onBeginTransform()
                onSetTransform(null, null, null, v, null, null, false)
            },
            onValueChangeFinished = onEndTransform
        )

        TransformSliderRow(
            label = "Pos Y",
            valueText = "${current.posY.roundToInt()}",
            value = current.posY,
            range = -800f..800f,
            onValueChange = { v ->
                onBeginTransform()
                onSetTransform(null, null, null, null, v, null, false)
            },
            onValueChangeFinished = onEndTransform
        )
    }
}

@Composable
private fun TransformSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = McSilver,
            modifier = Modifier.width(62.dp)
        )
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = McWhite,
                activeTrackColor = McPurpleVibrant,
                inactiveTrackColor = McSurfaceElevated
            ),
            modifier = Modifier
                .weight(1f)
                .height(26.dp)
        )
        Text(
            text = valueText,
            style = MaterialTheme.typography.labelSmall,
            color = McPurpleLight,
            modifier = Modifier.width(52.dp)
        )
    }
}
