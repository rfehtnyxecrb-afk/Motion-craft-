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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.engine.FontRegistry
import com.example.model.TextAlignMode
import com.example.model.TextProperties
import com.example.ui.theme.McAmber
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
fun TextEditorSheetContent(
    initialProps: TextProperties?,
    isEditingExisting: Boolean,
    onConfirm: (TextProperties) -> Unit
) {
    var text by remember { mutableStateOf(initialProps?.text ?: "Motion Craft") }
    var fontId by remember { mutableStateOf(initialProps?.fontId ?: "sans") }
    var fontSizeSp by remember { mutableStateOf(initialProps?.fontSizeSp ?: 38f) }
    var colorHex by remember { mutableStateOf(initialProps?.colorHex ?: 0xFFFFFFFFL) }
    var alignment by remember { mutableStateOf(initialProps?.alignment ?: TextAlignMode.CENTER) }
    var isRtl by remember { mutableStateOf(initialProps?.isRtl ?: false) }
    var strokeWidth by remember { mutableStateOf(initialProps?.strokeWidth ?: 0f) }
    var shadowRadius by remember { mutableStateOf(initialProps?.shadowRadius ?: 4f) }

    val colorSwatches = listOf(
        0xFFFFFFFFL, 0xFFA855F7L, 0xFF8338ECL, 0xFFF5B041L,
        0xFF2DD4BFL, 0xFFEF4444L, 0xFF38BDF8L, 0xFFC0C0D0L
    )

    val fonts = listOf(
        "sans" to "Plus Jakarta",
        "arabic" to "Arabic (العربية)",
        "ethiopic" to "Amharic (አማርኛ)",
        "mono" to "Mono"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 10.dp)
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = if (isEditingExisting) "Edit text layer" else "Add text layer",
            style = MaterialTheme.typography.titleLarge,
            color = McWhite
        )

        OutlinedTextField(
            value = text,
            onValueChange = { newVal ->
                text = newVal
                if (FontRegistry.containsArabic(newVal)) {
                    isRtl = true
                    if (fontId == "sans") fontId = "arabic"
                } else if (FontRegistry.containsEthiopic(newVal)) {
                    if (fontId == "sans") fontId = "ethiopic"
                }
            },
            label = { Text("Enter text (Latin, العربية, አማርኛ)") },
            minLines = 2,
            maxLines = 4,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = McPurpleVibrant,
                unfocusedBorderColor = McSurfaceBorder,
                focusedTextColor = McWhite,
                unfocusedTextColor = McWhite,
                focusedLabelColor = McPurpleLight,
                unfocusedLabelColor = McSilverMuted
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("text_layer_input")
        )

        // Quick script test chips for Arabic, Amharic, and mixed-language
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val samples = listOf(
                "عربي" to "إبداع الحركة",
                "አማርኛ" to "ሰላም ለዓለም",
                "Mixed" to "Motion • إبداع • ሰላም"
            )
            samples.forEach { (label, sample) ->
                FilterChip(
                    selected = false,
                    onClick = {
                        text = sample
                        isRtl = FontRegistry.containsArabic(sample)
                        if (FontRegistry.containsArabic(sample)) fontId = "arabic"
                        else if (FontRegistry.containsEthiopic(sample)) fontId = "ethiopic"
                    },
                    label = { Text(label) },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = McSurfaceElevated,
                        labelColor = McSilver
                    )
                )
            }
        }

        // Font Picker
        Text("Font", style = MaterialTheme.typography.labelMedium, color = McSilver)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            fonts.forEach { (id, label) ->
                val selected = fontId == id
                FilterChip(
                    selected = selected,
                    onClick = { fontId = id },
                    label = { Text(label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = McPurpleVibrant,
                        selectedLabelColor = McWhite,
                        containerColor = McSurface,
                        labelColor = McSilver
                    )
                )
            }
        }

        // Alignment + RTL Switch
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextAlignMode.entries.forEach { mode ->
                    val selected = alignment == mode
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selected) McPurpleVibrant else McSurface)
                            .clickable { alignment = mode }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = mode.name.lowercase().replaceFirstChar { it.uppercase() },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) McWhite else McSilver
                        )
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("RTL", style = MaterialTheme.typography.labelMedium, color = McSilver)
                Switch(
                    checked = isRtl,
                    onCheckedChange = { isRtl = it },
                    colors = SwitchDefaults.colors(checkedThumbColor = McWhite, checkedTrackColor = McPurpleVibrant)
                )
            }
        }

        // Color Swatches
        Text("Color", style = MaterialTheme.typography.labelMedium, color = McSilver)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            colorSwatches.forEach { hex ->
                val selected = colorHex == hex
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(Color(hex.toInt()))
                        .then(
                            if (selected) Modifier.border(2.5.dp, McAmber, CircleShape)
                            else Modifier.border(1.dp, McSurfaceBorder, CircleShape)
                        )
                        .clickable { colorHex = hex }
                )
            }
        }

        // Size, Stroke, Shadow Sliders
        SliderSettingRow("Size", "${fontSizeSp.roundToInt()}sp", fontSizeSp, 18f..88f) { fontSizeSp = it }
        SliderSettingRow("Stroke", "${strokeWidth.roundToInt()}px", strokeWidth, 0f..8f) { strokeWidth = it }
        SliderSettingRow("Shadow", "${shadowRadius.roundToInt()}px", shadowRadius, 0f..16f) { shadowRadius = it }

        Spacer(modifier = Modifier.height(4.dp))
        Button(
            onClick = {
                onConfirm(
                    TextProperties(
                        text = text.ifBlank { "Motion Craft" },
                        fontId = fontId,
                        fontSizeSp = fontSizeSp,
                        colorHex = colorHex,
                        alignment = alignment,
                        isRtl = isRtl,
                        strokeWidth = strokeWidth,
                        shadowRadius = shadowRadius
                    )
                )
            },
            colors = ButtonDefaults.buttonColors(containerColor = McPurpleVibrant),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("confirm_text_layer_btn")
        ) {
            Text(if (isEditingExisting) "Update text" else "Add text", style = MaterialTheme.typography.titleMedium)
        }
        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
private fun SliderSettingRow(
    label: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = McSilver)
            Text(valueLabel, style = MaterialTheme.typography.labelMedium, color = McWhite)
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = McWhite,
                activeTrackColor = McPurpleVibrant,
                inactiveTrackColor = McSurfaceElevated
            ),
            modifier = Modifier.height(30.dp)
        )
    }
}
