package com.example.model

import com.squareup.moshi.JsonClass
import java.util.UUID

enum class LayerType {
    VIDEO,
    IMAGE,
    SHAPE,
    TEXT,
    AUDIO,
    CAMERA_3D,
    CAMERA_2D,
    EFFECT
}

enum class EasingType(val label: String) {
    LINEAR("Linear"),
    EASE_IN("Ease in"),
    EASE_OUT("Ease out"),
    SMOOTH("Smooth"),
    BOUNCE("Bounce"),
    ELASTIC("Elastic"),
    OVERSHOOT("Overshoot"),
    CUSTOM("Custom")
}

enum class EffectSection(val title: String, val dotColorHex: Long) {
    TEXT("Text", 0xFFF5B041L),
    THREE_D("3D", 0xFF8338ECL),
    VIDEO("Video", 0xFFEC4899L),
    CAMERA("Camera", 0xFF22D3EEL),
    TRANSITIONS("Transitions", 0xFF22C55EL)
}

enum class ExtrudeQuality(val label: String, val slices: Int) {
    FAST("Fast", 8),
    SMOOTH("Smooth", 16),
    HIGH("High", 28)
}

enum class CameraControlMode(val label: String) {
    MOVE("Move"),
    ROTATE("Rotate"),
    SCALE("Scale"),
    ORBIT("Orbit"),
    PAN("Pan"),
    ZOOM("Zoom"),
    DOLLY("Dolly"),
    TARGET("Target")
}

enum class Camera2DToolMode(val label: String) {
    MOVE("Move"),
    ZOOM("Zoom"),
    ROTATE("Rotate"),
    SHAKE("Shake"),
    ANCHOR("Anchor"),
    RESET("Reset")
}

enum class CameraViewPreset(val label: String) {
    PERSP("Persp"),
    TOP("Top"),
    FRONT("Front"),
    SIDE("Side"),
    CAM("Cam")
}

enum class CameraPathShape(val label: String) {
    LINEAR("Linear"),
    SMOOTH("Smooth Bezier"),
    ORBIT_ARC("Orbit Arc")
}

enum class TextAlignMode {
    START,
    CENTER,
    END
}

enum class ShapeKind(val label: String) {
    ROUNDED_SQUARE("Rounded Box"),
    CIRCLE("Circle"),
    PILL("Pill"),
    DIAMOND("Diamond")
}

enum class PreviewQuality(val label: String, val scaleFactor: Float, val description: String) {
    LOW("Low (Fast)", 0.45f, "Best for smooth editing on phones"),
    MEDIUM("Balanced", 0.70f, "Sharp text with low memory usage"),
    HIGH("Full Preview", 1.0f, "Maximum clarity during playback")
}

enum class ExportResolution(val label: String, val width: Int, val height: Int, val isUltraHd: Boolean = false) {
    HD_720("720p", 720, 1280, false),
    FHD_1080("1080p", 1080, 1920, false),
    QHD_2K("2K", 1440, 2560, true),
    UHD_4K("4K", 2160, 3840, true)
}

enum class ExportCodec(val label: String, val mimeType: String) {
    H264("H.264", "video/avc"),
    H265("H.265", "video/hevc")
}

enum class ExportQuality(val label: String, val bitrateMultiplier: Float) {
    STANDARD("Standard", 0.75f),
    HIGH("High", 1.0f),
    ULTRA("Ultra", 1.5f)
}

enum class SavedLibraryCategory(val label: String, val subtitle: String) {
    ANIMATIONS("Animations", "Full animation"),
    MOTION("Motion", "Camera motion"),
    RECIPES("Recipes", "Recipe"),
    SCENES("Scenes", "Scene")
}

enum class GraphProperty(val label: String) {
    POSITION("Position"),
    SCALE("Scale"),
    ROTATION("Rotation"),
    OPACITY("Opacity"),
    DEPTH_3D("3D depth")
}

enum class MaskShapeType(val label: String) {
    RECT("Rect"),
    CIRCLE("Circle"),
    STAR("Star"),
    PEN("Pen"),
    DRAW("Draw")
}

enum class MaskBlendMode(val label: String) {
    ADD("Add"),
    SUBTRACT("Subtract")
}

@JsonClass(generateAdapter = true)
data class MaskPoint(
    val x: Float, // normalized [-1..1] relative to layer local halfWidth/halfHeight
    val y: Float,
    val handleInX: Float = 0f,
    val handleInY: Float = 0f,
    val handleOutX: Float = 0f,
    val handleOutY: Float = 0f
)

@JsonClass(generateAdapter = true)
data class MaskKeyframe(
    val id: String = UUID.randomUUID().toString(),
    val timeMs: Long,
    val points: List<MaskPoint>
)

@JsonClass(generateAdapter = true)
data class LayerMask(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "Mask 1",
    val shapeType: MaskShapeType = MaskShapeType.RECT,
    val mode: MaskBlendMode = MaskBlendMode.ADD,
    val inverted: Boolean = false,
    val feather: Float = 8f,
    val opacity: Float = 1.0f,
    val expansion: Float = 0f,
    val points: List<MaskPoint> = defaultMaskPoints(MaskShapeType.RECT),
    val pathKeyframes: List<MaskKeyframe> = emptyList()
)

fun defaultMaskPoints(shapeType: MaskShapeType): List<MaskPoint> = when (shapeType) {
    MaskShapeType.RECT -> listOf(
        MaskPoint(-0.78f, -0.78f),
        MaskPoint(0.78f, -0.78f),
        MaskPoint(0.78f, 0.78f),
        MaskPoint(-0.78f, 0.78f)
    )
    MaskShapeType.CIRCLE -> {
        val k = 0.55228f * 0.82f
        val r = 0.82f
        listOf(
            MaskPoint(0f, -r, -k, 0f, k, 0f),
            MaskPoint(r, 0f, 0f, -k, 0f, k),
            MaskPoint(0f, r, k, 0f, -k, 0f),
            MaskPoint(-r, 0f, 0f, k, 0f, -k)
        )
    }
    MaskShapeType.STAR -> {
        val pts = mutableListOf<MaskPoint>()
        for (i in 0 until 10) {
            val angle = -Math.PI / 2.0 + i * Math.PI / 5.0
            val rad = if (i % 2 == 0) 0.9f else 0.42f
            pts.add(MaskPoint((kotlin.math.cos(angle) * rad).toFloat(), (kotlin.math.sin(angle) * rad).toFloat()))
        }
        pts
    }
    MaskShapeType.PEN -> listOf(
        MaskPoint(0f, -0.75f, -0.35f, 0f, 0.35f, 0f),
        MaskPoint(0.72f, 0.1f, 0f, -0.35f, 0f, 0.35f),
        MaskPoint(0f, 0.75f, 0.35f, 0f, -0.35f, 0f),
        MaskPoint(-0.72f, 0.1f, 0f, 0.35f, 0f, -0.35f)
    )
    MaskShapeType.DRAW -> emptyList()
}

@JsonClass(generateAdapter = true)
data class Keyframe(
    val id: String = UUID.randomUUID().toString(),
    val timeMs: Long,
    val posX: Float = 0f,
    val posY: Float = 0f,
    val scale: Float = 1.0f,
    val scaleX: Float = 1.0f,
    val scaleY: Float = 1.0f,
    val rotation: Float = 0f,
    val opacity: Float = 1.0f,
    val colorHex: Long = 0xFF8338ECL,
    val rotX: Float = 0f,
    val rotY: Float = 0f,
    val depthZ: Float = 0f,
    val fov: Float = 50f,
    val easing: EasingType = EasingType.EASE_OUT,
    val outHandleX: Float = 0.25f,
    val outHandleY: Float = 0.1f,
    val inHandleX: Float = 0.25f,
    val inHandleY: Float = 1.0f,
    val speedRamp: Float = 1.0f,
    val speedInfluence: Float = 0.45f
)

@JsonClass(generateAdapter = true)
data class AppliedEffect(
    val id: String = UUID.randomUUID().toString(),
    val effectId: String,
    val intensity: Float = 0.75f,
    val speed: Float = 1.0f,
    val extrusionDepth: Float = 20f,
    val extrusionAngle: Float = 35f,
    val alphaThreshold: Float = 0.15f,
    val extrusionQuality: ExtrudeQuality = ExtrudeQuality.SMOOTH,
    val sideColorHex: Long = 0L, // 0 = Auto
    val rotX: Float = 14f,
    val rotY: Float = -18f,
    val rotZ: Float = 0f
)

@JsonClass(generateAdapter = true)
data class TextProperties(
    val text: String = "Motion Craft",
    val fontId: String = "sans",
    val fontSizeSp: Float = 36f,
    val colorHex: Long = 0xFFFFFFFFL,
    val alignment: TextAlignMode = TextAlignMode.CENTER,
    val isRtl: Boolean = false,
    val strokeWidth: Float = 0f,
    val strokeColorHex: Long = 0xFF000000L,
    val shadowRadius: Float = 4f,
    val shadowColorHex: Long = 0xAA000000L
)

@JsonClass(generateAdapter = true)
data class ShapeProperties(
    val shapeKind: ShapeKind = ShapeKind.ROUNDED_SQUARE,
    val colorHex: Long = 0xFF9D4EDDL,
    val secondaryColorHex: Long = 0xFF6E24E5L,
    val cornerRadiusDp: Float = 24f
)

@JsonClass(generateAdapter = true)
data class EditorLayer(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val type: LayerType,
    val trackIndex: Int,
    val startTimeMs: Long = 0L,
    val endTimeMs: Long = 5000L,
    val mediaTrimStartMs: Long = 0L,
    val mediaUri: String? = null,
    val mediaDurationMs: Long = 0L,
    val basePosX: Float = 0f,
    val basePosY: Float = 0f,
    val baseScale: Float = 1.0f,
    val baseScaleX: Float = 1.0f,
    val baseScaleY: Float = 1.0f,
    val baseRotation: Float = 0f,
    val baseOpacity: Float = 1.0f,
    val baseColorHex: Long = 0xFF8338ECL,
    val baseRotX: Float = 0f,
    val baseRotY: Float = 0f,
    val baseDepthZ: Float = 0f,
    val fov: Float = 50f,
    val targetPosX: Float = 0f,
    val targetPosY: Float = 0f,
    val targetPosZ: Float = 0f,
    val focusDistance: Float = 450f,
    val depthOfField: Float = 0.25f,
    val nearClip: Float = 0.1f,
    val farClip: Float = 100f,
    val pathSmoothing: Float = 0.6f,
    val pathShape: CameraPathShape = CameraPathShape.SMOOTH,
    val cameraMode: CameraControlMode = CameraControlMode.ORBIT,
    val camera2DMode: Camera2DToolMode = Camera2DToolMode.MOVE,
    val inCamera: Boolean = true,
    val is3DOnlyLayer: Boolean = false,
    val pinnedIn2DCamera: Boolean = false,
    val anchorX: Float = 0f,
    val anchorY: Float = 0f,
    val shakeAmount: Float = 0f,
    val shakeSpeed: Float = 1.0f,
    val shakeSmoothness: Float = 0.5f,
    val targetLayerId: String? = null,
    val secondaryLayerId: String? = null,
    val keyframes: List<Keyframe> = emptyList(),
    val effects: List<AppliedEffect> = emptyList(),
    val masks: List<LayerMask> = emptyList(),
    val textProps: TextProperties? = null,
    val shapeProps: ShapeProperties? = null,
    val volume: Float = 1.0f
)

@JsonClass(generateAdapter = true)
data class MotionProject(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "Untitled Project",
    val durationMs: Long = 15000L,
    val aspectWidth: Int = 1080,
    val aspectHeight: Int = 1920,
    val updatedAt: Long = System.currentTimeMillis(),
    val is3DWorkspace: Boolean = false,
    val layers: List<EditorLayer> = emptyList()
)

@JsonClass(generateAdapter = true)
data class SavedAnimation(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val createdAt: Long = System.currentTimeMillis(),
    val keyframes: List<Keyframe>,
    val category: SavedLibraryCategory = SavedLibraryCategory.ANIMATIONS,
    val isImported: Boolean = false,
    val effects: List<AppliedEffect> = emptyList(),
    val durationMs: Long = 3000L,
    val sourceLayerType: LayerType? = null
)

@JsonClass(generateAdapter = true)
data class McAnimFile(
    val formatVersion: Int = 1,
    val appName: String = "Motion Craft",
    val items: List<SavedAnimation>
)

@JsonClass(generateAdapter = true)
data class EffectRecipe(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val effectIds: List<String>,
    val createdAt: Long = System.currentTimeMillis()
)

data class SoundFolder(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val createdAt: Long = System.currentTimeMillis()
)

data class SoundClip(
    val id: String = UUID.randomUUID().toString(),
    val folderId: String,
    val name: String,
    val uri: String,
    val durationMs: Long,
    val createdAt: Long = System.currentTimeMillis()
)

data class PerformanceSettings(
    val previewQuality: PreviewQuality = PreviewQuality.LOW,
    val frameCacheLimitMb: Int = 96,
    val gpuAcceleration: Boolean = true
)

data class EvaluatedTransform(
    val posX: Float,
    val posY: Float,
    val scale: Float,
    val scaleX: Float = 1.0f,
    val scaleY: Float = 1.0f,
    val rotation: Float,
    val opacity: Float,
    val colorHex: Long,
    val rotX: Float,
    val rotY: Float,
    val depthZ: Float,
    val fov: Float = 50f
)
