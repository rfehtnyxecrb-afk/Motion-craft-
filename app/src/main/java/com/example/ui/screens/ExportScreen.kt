package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.ExportCodec
import com.example.model.ExportQuality
import com.example.model.ExportResolution
import com.example.ui.ExportStatus
import com.example.ui.MotionCraftViewModel
import com.example.ui.theme.McBlack
import com.example.ui.theme.McGreen
import com.example.ui.theme.McObsidian
import com.example.ui.theme.McPurpleDeep
import com.example.ui.theme.McPurpleLight
import com.example.ui.theme.McPurpleVibrant
import com.example.ui.theme.McRed
import com.example.ui.theme.McSilver
import com.example.ui.theme.McSilverMuted
import com.example.ui.theme.McSurface
import com.example.ui.theme.McSurfaceBorder
import com.example.ui.theme.McSurfaceElevated
import com.example.ui.theme.McWhite
import kotlin.math.roundToInt

@Composable
fun ExportScreen(
    viewModel: MotionCraftViewModel,
    onBack: () -> Unit
) {
    val project by viewModel.currentProject.collectAsStateWithLifecycle()
    val exportStatus by viewModel.exportStatus.collectAsStateWithLifecycle()
    val caps = viewModel.deviceCapabilities

    var selectedResolution by remember { mutableStateOf(ExportResolution.FHD_1080) }
    var selectedFps by remember { mutableStateOf(30) }
    var selectedCodec by remember { mutableStateOf(ExportCodec.H264) }
    var selectedQuality by remember { mutableStateOf(ExportQuality.HIGH) }

    BackHandler {
        if (exportStatus is ExportStatus.Exporting) {
            viewModel.cancelExport()
        }
        viewModel.resetExportStatus()
        onBack()
    }

    val isExporting = exportStatus is ExportStatus.Exporting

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
                .padding(horizontal = 20.dp)
        ) {
            Spacer(modifier = Modifier.height(10.dp))

            // Top Bar matching Reference Screen 3 (page 6)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(McSurface)
                        .border(1.dp, McSurfaceBorder, RoundedCornerShape(10.dp))
                        .clickable {
                            if (isExporting) viewModel.cancelExport()
                            viewModel.resetExportStatus()
                            onBack()
                        }
                        .testTag("export_back_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.ChevronLeft, "Back to Editor", tint = McSilver)
                }
                Spacer(modifier = Modifier.width(14.dp))
                Text("Export", style = MaterialTheme.typography.titleLarge, color = McWhite)
            }

            Spacer(modifier = Modifier.height(18.dp))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                // Dark Preview Card with purple "M" logo badge matching Reference Screen 3
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(McObsidian)
                        .border(1.dp, McSurfaceBorder.copy(alpha = 0.6f), RoundedCornerShape(18.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(76.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(
                                    Brush.linearGradient(listOf(McPurpleLight, McPurpleDeep))
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "M",
                                color = McWhite,
                                fontSize = 36.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "${project?.name ?: "Project"} • ${formatTimeShort(project?.durationMs ?: 12000L)} • No watermark",
                            style = MaterialTheme.typography.labelMedium,
                            color = McSilverMuted
                        )
                    }
                }

                // RESOLUTION (720p, 1080p, plus 2K/4K only if device supports them)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "RESOLUTION",
                        style = MaterialTheme.typography.labelMedium,
                        color = McSilverMuted
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OptionPill(
                            label = "720p",
                            selected = selectedResolution == ExportResolution.HD_720,
                            enabled = !isExporting,
                            modifier = Modifier.weight(1f)
                        ) { selectedResolution = ExportResolution.HD_720 }

                        OptionPill(
                            label = "1080p",
                            selected = selectedResolution == ExportResolution.FHD_1080,
                            enabled = !isExporting,
                            modifier = Modifier.weight(1f)
                        ) { selectedResolution = ExportResolution.FHD_1080 }
                    }

                    if (caps.supports2K || caps.supports4K) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (caps.supports2K) {
                                OptionPill(
                                    label = "2K",
                                    selected = selectedResolution == ExportResolution.QHD_2K,
                                    enabled = !isExporting,
                                    modifier = Modifier.weight(1f)
                                ) { selectedResolution = ExportResolution.QHD_2K }
                            }
                            if (caps.supports4K) {
                                OptionPill(
                                    label = "4K",
                                    selected = selectedResolution == ExportResolution.UHD_4K,
                                    enabled = !isExporting,
                                    modifier = Modifier.weight(1f)
                                ) { selectedResolution = ExportResolution.UHD_4K }
                            }
                        }
                    }
                }

                // FRAME RATE (24, 30, 60)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "FRAME RATE",
                        style = MaterialTheme.typography.labelMedium,
                        color = McSilverMuted
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        listOf(24, 30, 60).forEach { fps ->
                            OptionPill(
                                label = "$fps",
                                selected = selectedFps == fps,
                                enabled = !isExporting,
                                modifier = Modifier.weight(1f)
                            ) { selectedFps = fps }
                        }
                    }
                }

                // CODEC & QUALITY
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "CODEC & QUALITY",
                        style = MaterialTheme.typography.labelMedium,
                        color = McSilverMuted
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OptionPill(
                            label = "H.264",
                            selected = selectedCodec == ExportCodec.H264,
                            enabled = !isExporting,
                            modifier = Modifier.weight(1f)
                        ) { selectedCodec = ExportCodec.H264 }

                        if (caps.supportsHevc) {
                            OptionPill(
                                label = "H.265",
                                selected = selectedCodec == ExportCodec.H265,
                                enabled = !isExporting,
                                modifier = Modifier.weight(1f)
                            ) { selectedCodec = ExportCodec.H265 }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ExportQuality.entries.forEach { q ->
                            OptionPill(
                                label = q.label,
                                selected = selectedQuality == q,
                                enabled = !isExporting,
                                modifier = Modifier.weight(1f)
                            ) { selectedQuality = q }
                        }
                    }
                }

                // Export Status Feedback
                when (val status = exportStatus) {
                    is ExportStatus.Exporting -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(McSurface)
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(status.statusText, style = MaterialTheme.typography.bodyMedium, color = McWhite)
                                Text("${(status.progress * 100).roundToInt()}%", style = MaterialTheme.typography.labelLarge, color = McPurpleLight)
                            }
                            LinearProgressIndicator(
                                progress = { status.progress },
                                color = McPurpleVibrant,
                                trackColor = McSurfaceElevated,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp))
                            )
                        }
                    }
                    is ExportStatus.Success -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(McGreen.copy(alpha = 0.15f))
                                .border(1.dp, McGreen.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.CheckCircle, null, tint = McGreen)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text("Saved to Movies / Motion Craft", style = MaterialTheme.typography.titleMedium, color = McWhite)
                                Text(status.fileName, style = MaterialTheme.typography.labelMedium, color = McSilver)
                            }
                        }
                    }
                    is ExportStatus.Error -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(McRed.copy(alpha = 0.15f))
                                .border(1.dp, McRed.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.ErrorOutline, null, tint = McRed)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(status.message, style = MaterialTheme.typography.bodyMedium, color = McWhite)
                        }
                    }
                    ExportStatus.Idle -> Unit
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (isExporting) {
                OutlinedButton(
                    onClick = { viewModel.cancelExport() },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("cancel_export_button")
                ) {
                    Text("Cancel export", color = McWhite, style = MaterialTheme.typography.titleMedium)
                }
            } else {
                Button(
                    onClick = {
                        viewModel.startExport(
                            resolution = selectedResolution,
                            fps = selectedFps,
                            codec = selectedCodec,
                            quality = selectedQuality
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = McPurpleVibrant),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .testTag("export_video_button")
                ) {
                    Text("Export video", style = MaterialTheme.typography.titleMedium, color = McWhite)
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun OptionPill(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) McPurpleVibrant else McSurface)
            .border(
                1.dp,
                if (selected) McPurpleVibrant else McSurfaceBorder,
                RoundedCornerShape(12.dp)
            )
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            color = if (selected) McWhite else McSilver
        )
    }
}
