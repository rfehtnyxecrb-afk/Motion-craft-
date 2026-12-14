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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.engine.EffectsCatalog
import com.example.model.AppliedEffect
import com.example.model.EditorLayer
import com.example.model.EffectSection
import com.example.model.ExtrudeQuality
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

private val sideColorPresets = listOf(
    "Auto" to 0L,
    "Purple" to 0xFF5E17EBL,
    "Cyan" to 0xFF0891B2L,
    "Gold" to 0xFFD97706L,
    "Silver" to 0xFF94A3B8L,
    "Obsidian" to 0xFF1E1B2EL
)

@Composable
fun EffectSettingsPanel(
    effectLayer: EditorLayer,
    targetLayer: EditorLayer?,
    onUpdateEffect: ((AppliedEffect) -> AppliedEffect) -> Unit,
    onUpdateDurationMs: (Long) -> Unit,
    onTogglePlaceInCamera: (Boolean) -> Unit,
    onChangeEffect: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val applied = effectLayer.effects.firstOrNull() ?: return
    val def = EffectsCatalog.findById(applied.effectId)
    val isExtrudeOr3D = def?.section == EffectSection.THREE_D || applied.extrusionDepth > 0f
    val accent = def?.let { Color(it.section.dotColorHex) } ?: McPurpleVibrant

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            .background(McObsidian)
            .border(1.dp, McSurfaceBorder, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = def?.name ?: effectLayer.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = McWhite
                )
                if (!def?.description.isNullOrBlank()) {
                    Text(
                        text = def?.description.orEmpty(),
                        style = MaterialTheme.typography.labelSmall,
                        color = McSilverMuted
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(McSurface)
                        .border(1.dp, McSurfaceBorder, RoundedCornerShape(8.dp))
                        .clickable(onClick = onChangeEffect)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text("Change", style = MaterialTheme.typography.labelMedium, color = accent)
                }
                IconButton(onClick = onClose, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Default.Close, "Close effect settings", tint = McSilver)
                }
            }
        }

        if (isExtrudeOr3D) {
            SettingSliderRow(
                label = "Depth",
                valueText = "${applied.extrusionDepth.roundToInt()} px",
                value = applied.extrusionDepth,
                range = 4f..48f
            ) { v -> onUpdateEffect { it.copy(extrusionDepth = v) } }

            SettingSliderRow(
                label = "Angle",
                valueText = "${applied.extrusionAngle.roundToInt()}°",
                value = applied.extrusionAngle,
                range = 0f..360f
            ) { v -> onUpdateEffect { it.copy(extrusionAngle = v) } }

            SettingSliderRow(
                label = "Alpha threshold",
                valueText = "${(applied.alphaThreshold * 100).roundToInt()}%",
                value = applied.alphaThreshold,
                range = 0.02f..0.85f
            ) { v -> onUpdateEffect { it.copy(alphaThreshold = v) } }

            // Quality selector: Fast, Smooth, High
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Quality", style = MaterialTheme.typography.labelMedium, color = McSilver)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ExtrudeQuality.entries.forEach { q ->
                        val selected = applied.extrusionQuality == q
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) McPurpleVibrant else McSurface)
                                .border(1.dp, if (selected) McPurpleVibrant else McSurfaceBorder, RoundedCornerShape(8.dp))
                                .clickable { onUpdateEffect { it.copy(extrusionQuality = q) } }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(q.label, style = MaterialTheme.typography.labelMedium, color = McWhite)
                        }
                    }
                }
            }

            // Side color with Auto
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Side color", style = MaterialTheme.typography.labelMedium, color = McSilver)
                Spacer(modifier = Modifier.width(10.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    sideColorPresets.forEach { (label, hex) ->
                        val selected = applied.sideColorHex == hex
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) McPurpleVibrant.copy(alpha = 0.25f) else McSurface)
                                .border(1.dp, if (selected) McPurpleVibrant else McSurfaceBorder, RoundedCornerShape(8.dp))
                                .clickable { onUpdateEffect { it.copy(sideColorHex = hex) } }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            if (hex != 0L) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(Color(hex))
                                )
                            }
                            Text(label, style = MaterialTheme.typography.labelSmall, color = McWhite)
                        }
                    }
                }
            }

            SettingSliderRow(
                label = "Rotation X",
                valueText = "${applied.rotX.roundToInt()}°",
                value = applied.rotX,
                range = -65f..65f
            ) { v -> onUpdateEffect { it.copy(rotX = v) } }

            SettingSliderRow(
                label = "Rotation Y",
                valueText = "${applied.rotY.roundToInt()}°",
                value = applied.rotY,
                range = -65f..65f
            ) { v -> onUpdateEffect { it.copy(rotY = v) } }

            SettingSliderRow(
                label = "Rotation Z",
                valueText = "${applied.rotZ.roundToInt()}°",
                value = applied.rotZ,
                range = -180f..180f
            ) { v -> onUpdateEffect { it.copy(rotZ = v) } }

            if (targetLayer != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(McSurface)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Place in 3D camera", style = MaterialTheme.typography.labelLarge, color = McWhite)
                        Text(
                            "Enter ${targetLayer.name} into the 3D scene camera",
                            style = MaterialTheme.typography.labelSmall,
                            color = McSilverMuted
                        )
                    }
                    Switch(
                        checked = targetLayer.inCamera,
                        onCheckedChange = onTogglePlaceInCamera,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = McWhite,
                            checkedTrackColor = McPurpleVibrant
                        )
                    )
                }
            }
        } else {
            SettingSliderRow(
                label = "Intensity",
                valueText = "${(applied.intensity * 100).roundToInt()}%",
                value = applied.intensity,
                range = 0.05f..1.0f
            ) { v -> onUpdateEffect { it.copy(intensity = v) } }

            SettingSliderRow(
                label = "Speed",
                valueText = String.format("%.2fx", applied.speed),
                value = applied.speed,
                range = 0.25f..3.0f
            ) { v -> onUpdateEffect { it.copy(speed = v) } }

            val durSec = ((effectLayer.endTimeMs - effectLayer.startTimeMs).coerceAtLeast(400L) / 1000f)
            SettingSliderRow(
                label = "Duration",
                valueText = String.format("%.1fs", durSec),
                value = durSec,
                range = 0.4f..6.0f
            ) { sec -> onUpdateDurationMs((sec * 1000L).toLong()) }
        }
    }
}

@Composable
private fun SettingSliderRow(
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
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = McSilver,
            modifier = Modifier.weight(0.32f)
        )
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = McWhite,
                activeTrackColor = McPurpleVibrant,
                inactiveTrackColor = McSurfaceElevated
            ),
            modifier = Modifier
                .weight(0.50f)
                .height(28.dp)
        )
        Text(
            text = valueText,
            style = MaterialTheme.typography.labelSmall,
            color = McPurpleLight,
            modifier = Modifier.weight(0.18f)
        )
    }
}
