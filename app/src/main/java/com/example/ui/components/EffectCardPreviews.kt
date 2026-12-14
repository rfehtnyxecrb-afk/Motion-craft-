package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.EffectDefinition
import com.example.model.EffectSection
import com.example.ui.theme.McBlack
import com.example.ui.theme.McPurpleDeep
import com.example.ui.theme.McPurpleLight
import com.example.ui.theme.McPurpleVibrant
import com.example.ui.theme.McWhite
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun EffectCardPreviewBox(
    effect: EffectDefinition,
    phase: Float,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF1B1C26), Color(0xFF0A0B10))
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        when (effect.section) {
            EffectSection.TEXT -> TextEffectPreview(effect, phase)
            EffectSection.THREE_D -> ThreeDEffectPreview(effect, phase)
            EffectSection.VIDEO -> VideoEffectPreview(effect, phase)
            EffectSection.CAMERA -> Camera3DEffectPreview(effect, phase)
            EffectSection.TRANSITIONS -> TransitionEffectPreview(effect, phase)
        }
    }
}

@Composable
private fun TextEffectPreview(effect: EffectDefinition, phase: Float) {
    val speedMult = when (effect.variant) {
        "Snappy" -> 1.8f
        "Bold" -> 1.3f
        "Elastic" -> 1.5f
        "Cinematic" -> 0.7f
        else -> 1f
    }
    val p = (phase * speedMult) % 1f
    val rad = p * 2f * PI.toFloat()

    var tx = 0f
    var ty = 0f
    var scX = 1f
    var scY = 1f
    var rotZ = 0f
    var rotY = 0f
    var al = 1f
    var sample = "Aa"

    when (effect.family) {
        "Fade", "Dissolve" -> al = 0.25f + 0.75f * ((sin(rad) + 1f) * 0.5f)
        "Slide" -> {
            tx = sin(rad) * 14f
            al = 0.55f + 0.45f * cos(rad * 0.5f)
        }
        "Bounce", "Pop", "Drop", "Swell" -> {
            val b = abs(sin(rad))
            scX = 0.78f + b * 0.36f
            scY = 0.78f + b * 0.36f
            ty = -b * 5f
        }
        "Type on", "Typewriter", "Ticker" -> {
            sample = if (p < 0.45f) "A" else "Aa"
        }
        "Blur" -> {
            al = 0.35f + 0.65f * abs(cos(rad))
            scX = 1f + 0.08f * sin(rad)
        }
        "Rise", "Float" -> ty = sin(rad) * -6f
        "Flip" -> rotY = sin(rad) * 55f
        "Shrink" -> {
            val s = 1.1f - p * 0.5f
            scX = s; scY = s
        }
        "Fly", "Scatter", "Split" -> {
            tx = sin(rad) * 9f
            ty = cos(rad) * 4f
        }
        "Fold", "Roll" -> rotZ = sin(rad) * 22f
        "Pulse", "Breathe", "Word zoom" -> {
            val s = 0.88f + 0.28f * ((sin(rad) + 1f) * 0.5f)
            scX = s; scY = s
        }
        "Shake", "Glitch" -> {
            tx = sin(rad * 5f) * 4f
            ty = cos(rad * 4f) * 2.5f
        }
        "Wobble", "Swing", "Orbit" -> rotZ = sin(rad) * 16f
        "Spin" -> rotZ = p * 360f
        "Stretch" -> {
            scX = 1f + 0.25f * sin(rad)
            scY = 1f - 0.12f * sin(rad)
        }
        else -> ty = sin(rad) * 4f
    }

    val tint = when (effect.variant) {
        "Snappy", "Elastic" -> Color(0xFFF6C28B)
        "Bold" -> Color(0xFFF5B041)
        "Cinematic" -> Color(0xFFD6B89C)
        else -> Color(0xFFEBD0B5)
    }

    Text(
        text = sample,
        color = tint,
        fontWeight = FontWeight.Bold,
        fontSize = 18.sp,
        modifier = Modifier.graphicsLayer {
            translationX = tx * density
            translationY = ty * density
            scaleX = scX
            scaleY = scY
            rotationZ = rotZ
            rotationY = rotY
            alpha = al
        }
    )
}

@Composable
private fun ThreeDEffectPreview(effect: EffectDefinition, phase: Float) {
    // Raster Extrude cards (001-005) MUST be static (no motion) per Step 8C spec
    if (effect.isStaticPreview) {
        val depthOffset = when (effect.variant) {
            "Soft" -> 5f
            "Snappy" -> 6f
            "Bold" -> 8f
            "Elastic" -> 7f
            else -> 9f
        }
        val faceGradient = when (effect.variant) {
            "Bold" -> listOf(Color(0xFFA855F7), Color(0xFF6366F1))
            "Cinematic" -> listOf(Color(0xFF818CF8), Color(0xFF4F46E5))
            else -> listOf(Color(0xFF8B5CF6), Color(0xFF5E17EB))
        }
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val boxSize = 28.dp.toPx()
                val slices = 5
                for (i in slices downTo 1) {
                    val f = i / slices.toFloat()
                    drawRoundRect(
                        color = Color(0xFF3B1D8F).copy(alpha = 0.45f + (1f - f) * 0.35f),
                        topLeft = Offset(cx - boxSize / 2f - f * depthOffset, cy - boxSize / 2f + f * depthOffset),
                        size = Size(boxSize, boxSize),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                    )
                }
                drawRoundRect(
                    brush = Brush.linearGradient(faceGradient),
                    topLeft = Offset(cx - boxSize / 2f, cy - boxSize / 2f),
                    size = Size(boxSize, boxSize),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                )
            }
            Text(
                text = "M",
                color = McWhite,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 13.sp
            )
        }
        return
    }

    // Other 3D effects: small shaded 3D shape matching Page 24
    val rad = phase * 2f * PI.toFloat()
    val angle = if (effect.group == "Motion") rad else 0.4f
    val primary = when (effect.family) {
        "Metal", "Chrome" -> Color(0xFF9CA3AF)
        "Gold", "Sunrise" -> Color(0xFFF59E0B)
        "Neon", "Holo" -> Color(0xFF22D3EE)
        "Glass" -> Color(0xFF60A5FA)
        else -> McPurpleVibrant
    }
    val secondary = when (effect.family) {
        "Metal", "Chrome" -> Color(0xFF4B5563)
        "Gold", "Sunrise" -> Color(0xFFB45309)
        "Neon", "Holo" -> Color(0xFFA855F7)
        "Glass" -> Color(0xFF3B82F6)
        else -> Color(0xFF3B82F6)
    }

    Canvas(modifier = Modifier.fillMaxSize()) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val r = 13.dp.toPx()

        when (effect.family) {
            "Bevel", "Hollow" -> {
                val w = 30.dp.toPx()
                val h = if (effect.variant == "Cinematic") 10.dp.toPx() else 16.dp.toPx()
                drawRoundRect(
                    color = secondary,
                    topLeft = Offset(cx - w / 2f + 2f, cy - h / 2f + 3f),
                    size = Size(w, h),
                    cornerRadius = CornerRadius(h / 2f, h / 2f)
                )
                drawRoundRect(
                    brush = Brush.linearGradient(listOf(primary, secondary)),
                    topLeft = Offset(cx - w / 2f, cy - h / 2f),
                    size = Size(w, h),
                    cornerRadius = CornerRadius(h / 2f, h / 2f)
                )
            }
            "Inflate" -> {
                val heart = Path().apply {
                    moveTo(cx, cy + r * 0.7f)
                    cubicTo(cx - r * 1.4f, cy, cx - r * 0.9f, cy - r * 0.9f, cx, cy - r * 0.25f)
                    cubicTo(cx + r * 0.9f, cy - r * 0.9f, cx + r * 1.4f, cy, cx, cy + r * 0.7f)
                    close()
                }
                drawPath(heart, brush = Brush.radialGradient(listOf(primary, secondary)))
            }
            "Fold", "Lathe" -> {
                val crescent = Path().apply {
                    addOval(androidx.compose.ui.geometry.Rect(cx - r, cy - r, cx + r, cy + r))
                }
                drawPath(crescent, color = primary)
                drawCircle(Color(0xFF101119), radius = r * 0.75f, center = Offset(cx + r * 0.42f, cy - r * 0.2f))
            }
            else -> {
                val rotDeg = when (effect.variant) {
                    "Bold" -> 32f
                    "Elastic" -> 18f
                    "Cinematic" -> 52f
                    else -> 45f
                } + if (effect.group == "Motion") (sin(angle) * 25f) else 0f
                rotate(rotDeg, pivot = Offset(cx, cy)) {
                    val side = r * 1.45f
                    drawRoundRect(
                        color = secondary.copy(alpha = 0.65f),
                        topLeft = Offset(cx - side / 2f + 3f, cy - side / 2f + 3f),
                        size = Size(side, side),
                        cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                    )
                    drawRoundRect(
                        brush = Brush.linearGradient(listOf(primary, secondary)),
                        topLeft = Offset(cx - side / 2f, cy - side / 2f),
                        size = Size(side, side),
                        cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                    )
                }
            }
        }
    }
}

@Composable
private fun VideoEffectPreview(effect: EffectDefinition, phase: Float) {
    val rad = phase * 2f * PI.toFloat()
    val pulse = 0.9f + 0.14f * sin(rad)
    Canvas(modifier = Modifier.fillMaxSize()) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val r = 15.dp.toPx() * pulse
        val tintA = when (effect.group) {
            "Look" -> when (effect.family) {
                "Grain" -> Color(0xFFB45309)
                "Vignette" -> Color(0xFF4C1D95)
                "Duotone" -> Color(0xFF10B981)
                else -> Color(0xFFEC4899)
            }
            "Blur" -> Color(0xFF8B5CF6)
            "Particles" -> Color(0xFFF59E0B)
            "Glitch" -> Color(0xFF22D3EE)
            else -> Color(0xFFA855F7)
        }
        val tintB = when (effect.variant) {
            "Snappy" -> Color(0xFF10B981)
            "Bold" -> Color(0xFF6D28D9)
            "Cinematic" -> Color(0xFFD97706)
            else -> Color(0xFF4C1D95)
        }

        when (effect.group) {
            "Particles" -> {
                drawCircle(tintA.copy(alpha = 0.25f), radius = r * 1.15f, center = Offset(cx, cy))
                for (i in 0..7) {
                    val ang = rad + i * 0.8f
                    val px = cx + cos(ang) * r * 0.95f
                    val py = cy + sin(ang * 1.3f) * r * 0.7f
                    drawCircle(McWhite.copy(alpha = 0.85f), radius = 2.dp.toPx(), center = Offset(px, py))
                }
            }
            "Glitch" -> {
                val shift = sin(rad * 4f) * 3.dp.toPx()
                drawRoundRect(
                    color = Color(0xFF22D3EE).copy(alpha = 0.7f),
                    topLeft = Offset(cx - r + shift, cy - r * 0.7f),
                    size = Size(r * 2f, r * 1.4f),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )
                drawRoundRect(
                    color = Color(0xFFEC4899).copy(alpha = 0.75f),
                    topLeft = Offset(cx - r - shift, cy - r * 0.7f),
                    size = Size(r * 2f, r * 1.4f),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )
            }
            else -> {
                when (effect.family) {
                    "Glow", "Sharpen", "Zoom punch" -> {
                        rotate(45f, pivot = Offset(cx, cy)) {
                            drawRoundRect(
                                brush = Brush.linearGradient(listOf(tintA, tintB)),
                                topLeft = Offset(cx - r * 0.85f, cy - r * 0.85f),
                                size = Size(r * 1.7f, r * 1.7f),
                                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                            )
                        }
                    }
                    "Vignette" -> {
                        val hex = Path().apply {
                            for (i in 0 until 6) {
                                val a = (i * 60f) * PI.toFloat() / 180f
                                val x = cx + cos(a) * r
                                val y = cy + sin(a) * r
                                if (i == 0) moveTo(x, y) else lineTo(x, y)
                            }
                            close()
                        }
                        drawPath(hex, brush = Brush.radialGradient(listOf(tintA, Color(0xFF0A0614))))
                    }
                    "Haze", "Halation" -> {
                        val tri = Path().apply {
                            moveTo(cx, cy - r)
                            lineTo(cx + r, cy + r * 0.85f)
                            lineTo(cx - r, cy + r * 0.85f)
                            close()
                        }
                        drawPath(tri, brush = Brush.linearGradient(listOf(tintA, tintB)))
                    }
                    else -> {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(tintA.copy(alpha = 0.9f), tintB.copy(alpha = 0.4f)),
                                center = Offset(cx - r * 0.2f, cy - r * 0.2f),
                                radius = r * 1.4f
                            ),
                            radius = r,
                            center = Offset(cx, cy)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Tiny looping 3D scene for EVERY Camera effect card (Pages 10, 18, 19, 28):
 * - Dark radial background
 * - Tilted perspective 3D floor grid in group tint
 * - Small white cube at center
 * - White camera icon moving along that effect's true path (Orbit, Dolly, Crane, Fly, Handheld)
 * - Slow/Fast speed, Wide smaller, Close larger, Tilted grid angle (~8 deg)
 */
@Composable
private fun Camera3DEffectPreview(effect: EffectDefinition, phase: Float) {
    val speedFactor = when (effect.variant) {
        "Fast" -> 2f
        "Slow" -> 0.55f
        else -> 1f
    }
    val p = (phase * speedFactor) % 1f
    val rad = p * 2f * PI.toFloat()

    val sceneZoom = when (effect.variant) {
        "Wide" -> 0.72f
        "Close" -> 1.28f
        else -> 1.0f
    }
    val gridRollDeg = if (effect.variant == "Tilted") 8.5f else 0f

    val groupTint = when (effect.group) {
        "Orbit" -> Color(0xFF2DD4BF)
        "Dolly" -> Color(0xFF38BDF8)
        "Crane" -> Color(0xFFA78BFA)
        "Fly" -> Color(0xFF34D399)
        else -> Color(0xFFFBBF24)
    }

    Canvas(modifier = Modifier.fillMaxSize()) {
        val cx = size.width / 2f
        val cy = size.height * 0.6f
        val gridHalf = size.minDimension * 0.42f * sceneZoom
        val rollRad = gridRollDeg * PI.toFloat() / 180f

        fun projectFloor(x: Float, y: Float, z: Float): Offset {
            val rx = x * cos(rollRad) - y * sin(rollRad)
            val ry = x * sin(rollRad) + y * cos(rollRad)
            val tilt = 0.56f
            val persp = (180f / (180f + z)).coerceIn(0.45f, 1.5f)
            return Offset(
                cx + rx * persp,
                cy + (ry + z * tilt) * persp
            )
        }

        // Perspective 3D floor grid (5x5 lines)
        val gridColor = groupTint.copy(alpha = 0.55f)
        val step = (gridHalf * 2f) / 4f
        for (i in 0..4) {
            val pos = -gridHalf + i * step
            drawLine(gridColor, projectFloor(-gridHalf, 6f, pos * 0.65f), projectFloor(gridHalf, 6f, pos * 0.65f), strokeWidth = 1.2f)
            drawLine(gridColor, projectFloor(pos, 6f, -gridHalf * 0.65f), projectFloor(pos, 6f, gridHalf * 0.65f), strokeWidth = 1.2f)
        }

        // Small white center 3D cube
        val cubeS = 6.5.dp.toPx() * sceneZoom
        val cubeCenter = projectFloor(0f, -cubeS * 0.55f, 0f)
        drawRoundRect(
            color = McWhite,
            topLeft = Offset(cubeCenter.x - cubeS / 2f, cubeCenter.y - cubeS / 2f),
            size = Size(cubeS, cubeS),
            cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
        )

        // Camera position along group path
        val camOffset: Offset = when (effect.group) {
            "Orbit" -> {
                val ox = cos(rad) * gridHalf * 0.85f
                val oz = sin(rad) * gridHalf * 0.45f
                projectFloor(ox, -10f, oz)
            }
            "Dolly" -> {
                val t = sin(rad)
                when {
                    effect.family.contains("Track") || effect.family.contains("Slide") ->
                        projectFloor(t * gridHalf * 0.85f, -6f, gridHalf * 0.3f)
                    else ->
                        projectFloor(gridHalf * 0.15f, -6f, t * gridHalf * 0.7f)
                }
            }
            "Crane" -> {
                val rise = sin(rad) * 16.dp.toPx() * sceneZoom
                Offset(cx + gridHalf * 0.35f, cy - 8.dp.toPx() + rise)
            }
            "Fly" -> {
                val fx = sin(rad) * gridHalf * 0.9f
                val fy = -10.dp.toPx() - cos(rad * 2f) * 8.dp.toPx()
                val fz = cos(rad) * gridHalf * 0.4f
                projectFloor(fx, fy, fz)
            }
            else -> { // Handheld
                val hx = sin(rad * 4f) * 5.dp.toPx()
                val hy = cos(rad * 3f) * 3.5.dp.toPx()
                Offset(cx + gridHalf * 0.4f + hx, cy - 4.dp.toPx() + hy)
            }
        }

        // Crisp white camera icon (body + lens triangle) pointing toward cube
        val bodyW = 8.5.dp.toPx()
        val bodyH = 6.dp.toPx()
        drawRoundRect(
            color = groupTint,
            topLeft = Offset(camOffset.x - bodyW / 2f - 1.5f, camOffset.y - bodyH / 2f - 1.5f),
            size = Size(bodyW + 3f, bodyH + 3f),
            cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
        )
        drawRoundRect(
            color = McWhite,
            topLeft = Offset(camOffset.x - bodyW / 2f, camOffset.y - bodyH / 2f),
            size = Size(bodyW, bodyH),
            cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx())
        )
        val facingRight = camOffset.x <= cubeCenter.x
        val lensDir = if (facingRight) 1f else -1f
        val lensX = camOffset.x + lensDir * (bodyW / 2f)
        val lensPath = Path().apply {
            moveTo(lensX, camOffset.y - bodyH * 0.25f)
            lineTo(lensX + lensDir * 4.dp.toPx(), camOffset.y - bodyH * 0.55f)
            lineTo(lensX + lensDir * 4.dp.toPx(), camOffset.y + bodyH * 0.55f)
            lineTo(lensX, camOffset.y + bodyH * 0.25f)
            close()
        }
        drawPath(lensPath, color = McWhite)
    }
}

@Composable
private fun TransitionEffectPreview(effect: EffectDefinition, phase: Float) {
    val dir = effect.variant // Left, Right, Up, Down, Center
    val green = Color(0xFF4ADE80)
    val greenDark = Color(0xFF16A34A)
    val rad = phase * 2f * PI.toFloat()
    val shift = sin(rad)

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val boxW = 34.dp
        val boxH = 26.dp
        val corner = when {
            effect.group == "Shapes" && effect.family in listOf("Circle", "Heart", "Stars") -> 13.dp
            effect.family == "Slide" && dir == "Left" -> 13.dp
            effect.family == "Slide" && dir == "Center" -> 13.dp
            else -> 6.dp
        }
        val offsetX = when (dir) {
            "Left" -> (-3f + shift * 2f)
            "Right" -> (3f - shift * 2f)
            else -> 0f
        }
        val offsetY = when (dir) {
            "Up" -> (-2f + shift * 1.5f)
            "Down" -> (2f - shift * 1.5f)
            else -> 0f
        }
        val scale = if (dir == "Center") (0.85f + 0.22f * ((sin(rad) + 1f) * 0.5f)) else 1f

        Box(
            modifier = Modifier
                .offset { IntOffset((offsetX * density).roundToInt(), (offsetY * density).roundToInt()) }
                .size(boxW, boxH)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    rotationY = if (effect.group == "3D") shift * 25f else 0f
                }
                .clip(RoundedCornerShape(corner))
                .background(Brush.linearGradient(listOf(green, greenDark))),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "B",
                color = Color(0xFF052E16),
                fontWeight = FontWeight.ExtraBold,
                fontSize = 13.sp
            )
        }
    }
}
