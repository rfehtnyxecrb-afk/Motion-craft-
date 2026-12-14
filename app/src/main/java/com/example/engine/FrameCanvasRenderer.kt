package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Camera
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.LruCache
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.model.AppliedEffect
import com.example.model.EditorLayer
import com.example.model.EffectSection
import com.example.model.EvaluatedTransform
import com.example.model.LayerMask
import com.example.model.LayerType
import com.example.model.MaskBlendMode
import com.example.model.MaskPoint
import com.example.model.MaskShapeType
import com.example.model.MotionProject
import com.example.model.ShapeKind
import com.example.model.TextAlignMode
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan

class FontRegistry(context: Context) {
    val sans: Typeface = ResourcesCompat.getFont(context, R.font.plus_jakarta_sans) ?: Typeface.DEFAULT
    val mono: Typeface = ResourcesCompat.getFont(context, R.font.jetbrains_mono) ?: Typeface.MONOSPACE
    val arabic: Typeface = ResourcesCompat.getFont(context, R.font.noto_sans_arabic) ?: Typeface.DEFAULT
    val ethiopic: Typeface = ResourcesCompat.getFont(context, R.font.noto_sans_ethiopic) ?: Typeface.DEFAULT

    fun getTypeface(fontId: String, text: String): Typeface {
        return when (fontId) {
            "arabic" -> arabic
            "ethiopic" -> ethiopic
            "mono" -> mono
            else -> {
                when {
                    containsArabic(text) -> arabic
                    containsEthiopic(text) -> ethiopic
                    else -> sans
                }
            }
        }
    }

    companion object {
        fun containsArabic(text: String): Boolean = text.any { ch ->
            val code = ch.code
            (code in 0x0600..0x06FF) || (code in 0x0750..0x077F) || (code in 0xFB50..0xFDFF) || (code in 0xFE70..0xFEFF)
        }

        fun containsEthiopic(text: String): Boolean = text.any { ch ->
            val code = ch.code
            (code in 0x1200..0x137F) || (code in 0x1380..0x139F) || (code in 0x2D80..0x2DDF)
        }
    }
}

data class LayerScreenBounds(
    val layerId: String,
    val centerX: Float,
    val centerY: Float,
    val halfWidth: Float,
    val halfHeight: Float,
    val rotationDeg: Float,
    val scale: Float,
    val scaleX: Float,
    val scaleY: Float
)

object FrameCanvasRenderer {

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shapePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val overlayPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val particlePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val camera3D = Camera()
    private val matrix3D = Matrix()

    private data class CachedTexture(
        val bitmap: Bitmap,
        val autoSideColor: Int
    )

    private val extrudeTextureCache = object : LruCache<String, CachedTexture>(20) {
        override fun entryRemoved(evicted: Boolean, key: String?, oldValue: CachedTexture?, newValue: CachedTexture?) {
            if (evicted && oldValue != null && !oldValue.bitmap.isRecycled) {
                oldValue.bitmap.recycle()
            }
        }
    }

    private var videoScratchBitmap: Bitmap? = null
    private var videoScratchPixels: IntArray? = null

    data class Camera2DPose(
        val posX: Float,
        val posY: Float,
        val zoom: Float,
        val rotation: Float,
        val anchorX: Float,
        val anchorY: Float,
        val shakeDx: Float,
        val shakeDy: Float,
        val shakeRot: Float
    )

    fun evaluate2DCameraPose(
        camera2DLayer: EditorLayer,
        extraEffects: List<AppliedEffect> = emptyList(),
        timeMs: Long
    ): Camera2DPose {
        val eval = KeyframeInterpolator.evaluate(camera2DLayer, timeMs)
        var px = eval.posX
        var py = eval.posY
        val zoom = eval.scale.coerceIn(0.2f, 5.0f)
        var rot = eval.rotation

        val tSec = (timeMs - camera2DLayer.startTimeMs).coerceAtLeast(0L) / 1000f
        var shakeDx = 0f
        var shakeDy = 0f
        var shakeRot = 0f

        val amt = camera2DLayer.shakeAmount.coerceIn(0f, 1f)
        if (amt > 0.005f) {
            val spd = camera2DLayer.shakeSpeed.coerceIn(0.2f, 3.0f)
            val smooth = camera2DLayer.shakeSmoothness.coerceIn(0f, 1f)
            // Smoothness reduces high-frequency harmonics into gentle handheld sway
            val highFreqWeight = (1f - smooth * 0.78f)
            val w1 = tSec * 7.5f * spd
            val w2 = tSec * 19.3f * spd
            val ampPx = amt * 42f
            shakeDx = (sin(w1) * 0.72f + sin(w2) * 0.28f * highFreqWeight) * ampPx
            shakeDy = (cos(w1 * 0.87f + 1.1f) * 0.72f + cos(w2 * 1.09f) * 0.28f * highFreqWeight) * ampPx
            shakeRot = sin(w1 * 0.65f + 0.5f) * amt * 4.5f
        }

        val allEffects = (camera2DLayer.effects + extraEffects).distinctBy { it.id }
        for (eff in allEffects) {
            val def = EffectsCatalog.findById(eff.effectId)
            val s = eff.intensity
            val spd = eff.speed
            when (def?.group) {
                "Handheld" -> {
                    shakeDx += sin(tSec * 20f * spd) * 18f * s
                    shakeDy += cos(tSec * 17f * spd) * 18f * s
                }
                "Dolly" -> {
                    px += sin(tSec * 1.2f * spd) * 60f * s
                }
            }
        }

        return Camera2DPose(
            posX = px,
            posY = py,
            zoom = zoom,
            rotation = rot,
            anchorX = camera2DLayer.anchorX.coerceIn(-0.45f, 0.45f),
            anchorY = camera2DLayer.anchorY.coerceIn(-0.45f, 0.45f),
            shakeDx = shakeDx,
            shakeDy = shakeDy,
            shakeRot = shakeRot
        )
    }

    fun drawFrame(
        canvas: Canvas,
        width: Float,
        height: Float,
        project: MotionProject,
        timeMs: Long,
        fontRegistry: FontRegistry,
        bitmapLookup: (EditorLayer, Long) -> Bitmap?,
        selectedLayerId: String? = null,
        drawSelectionOutline: Boolean = false,
        apply2DCamera: Boolean = true
    ) {
        bgPaint.color = Color.BLACK
        canvas.drawRect(0f, 0f, width, height, bgPaint)

        val unitScale = minOf(width, height) / 1080f

        val activeEffectClips = project.layers.filter {
            it.type == LayerType.EFFECT &&
                timeMs in it.startTimeMs..it.endTimeMs &&
                (project.is3DWorkspace || !it.is3DOnlyLayer)
        }

        if (project.is3DWorkspace) {
            val cameraLayer = project.layers.firstOrNull {
                it.type == LayerType.CAMERA_3D && timeMs in it.startTimeMs..it.endTimeMs
            }
            val camExtraEffects = if (cameraLayer != null) {
                activeEffectClips
                    .filter { it.targetLayerId == cameraLayer.id }
                    .flatMap { it.effects }
            } else emptyList()

            val camPose = if (cameraLayer != null) {
                evaluateCameraPose(cameraLayer, camExtraEffects, timeMs)
            } else null

            val visibleLayers = project.layers
                .filter {
                    it.type != LayerType.AUDIO &&
                        it.type != LayerType.CAMERA_3D &&
                        it.type != LayerType.CAMERA_2D &&
                        it.type != LayerType.EFFECT &&
                        timeMs in it.startTimeMs..it.endTimeMs
                }
                .sortedBy { it.trackIndex }

            val inCameraLayers = mutableListOf<Pair<EditorLayer, Float>>()
            val screenLayers = mutableListOf<EditorLayer>()

            for (layer in visibleLayers) {
                if (camPose != null && layer.inCamera) {
                    inCameraLayers.add(layer to layer.baseDepthZ)
                } else {
                    screenLayers.add(layer)
                }
            }

            if (camPose != null && inCameraLayers.isNotEmpty()) {
                val sorted3D = inCameraLayers.sortedBy { (layer, zDepth) ->
                    val t = KeyframeInterpolator.evaluate(layer, timeMs)
                    val layerZ = zDepth + t.depthZ
                    val radY = camPose.rotY * PI.toFloat() / 180f
                    val zRel = (layerZ - camPose.depthZ) * cos(radY) - (t.posX - camPose.posX) * sin(radY)
                    -zRel
                }

                for ((layer, layerZDepth) in sorted3D) {
                    val matchingClips = activeEffectClips.filter {
                        it.targetLayerId == layer.id || it.secondaryLayerId == layer.id
                    }
                    val layerEffects = layer.effects + matchingClips.flatMap { it.effects }
                    val clipWindows = matchingClips.associate { clip ->
                        (clip.effects.firstOrNull()?.id ?: clip.id) to (clip.startTimeMs to clip.endTimeMs)
                    }

                    val save = canvas.save()
                    applyPerspectiveCameraToLayer(
                        canvas = canvas,
                        width = width,
                        height = height,
                        unitScale = unitScale,
                        camPose = camPose,
                        layerZ = layerZDepth
                    )
                    drawSingleLayer(
                        canvas = canvas,
                        width = width,
                        height = height,
                        unitScale = unitScale,
                        layer = layer,
                        extraEffects = layerEffects,
                        effectWindows = clipWindows,
                        timeMs = timeMs,
                        fontRegistry = fontRegistry,
                        bitmap = bitmapLookup(layer, timeMs)
                    )
                    canvas.restoreToCount(save)
                }
            }

            for (layer in screenLayers) {
                val matchingClips = activeEffectClips.filter {
                    it.targetLayerId == layer.id || it.secondaryLayerId == layer.id
                }
                val layerEffects = layer.effects + matchingClips.flatMap { it.effects }
                val clipWindows = matchingClips.associate { clip ->
                    (clip.effects.firstOrNull()?.id ?: clip.id) to (clip.startTimeMs to clip.endTimeMs)
                }

                drawSingleLayer(
                    canvas = canvas,
                    width = width,
                    height = height,
                    unitScale = unitScale,
                    layer = layer,
                    extraEffects = layerEffects,
                    effectWindows = clipWindows,
                    timeMs = timeMs,
                    fontRegistry = fontRegistry,
                    bitmap = bitmapLookup(layer, timeMs)
                )
            }

            if (drawSelectionOutline && cameraLayer != null && cameraLayer.id == selectedLayerId) {
                overlayPaint.style = Paint.Style.STROKE
                overlayPaint.strokeWidth = 3f
                overlayPaint.color = Color.argb(185, 34, 211, 238)
                canvas.drawRect(14f, 14f, width - 14f, height - 14f, overlayPaint)
            }
            return
        }

        // 2D Workspace: 3D Camera & 3D-only layers are hidden; 2D Camera renders here.
        val camera2DLayer = if (apply2DCamera) {
            project.layers.firstOrNull {
                it.type == LayerType.CAMERA_2D && timeMs in it.startTimeMs..it.endTimeMs
            }
        } else null

        val cam2DEffects = if (camera2DLayer != null) {
            activeEffectClips
                .filter { it.targetLayerId == camera2DLayer.id }
                .flatMap { it.effects }
        } else emptyList()

        val cam2DPose = if (camera2DLayer != null) {
            evaluate2DCameraPose(camera2DLayer, cam2DEffects, timeMs)
        } else null

        val visible2DLayers = project.layers
            .filter {
                !it.is3DOnlyLayer &&
                    it.type != LayerType.AUDIO &&
                    it.type != LayerType.CAMERA_3D &&
                    it.type != LayerType.CAMERA_2D &&
                    it.type != LayerType.EFFECT &&
                    timeMs in it.startTimeMs..it.endTimeMs
            }
            .sortedBy { it.trackIndex }

        val cameraFollowedLayers = if (cam2DPose != null) {
            visible2DLayers.filter { !it.pinnedIn2DCamera }
        } else visible2DLayers

        val pinned2DLayers = if (cam2DPose != null) {
            visible2DLayers.filter { it.pinnedIn2DCamera }
        } else emptyList()

        if (cam2DPose != null && cameraFollowedLayers.isNotEmpty()) {
            val cam2DSave = canvas.save()
            val pivotX = width * (0.5f + cam2DPose.anchorX)
            val pivotY = height * (0.5f + cam2DPose.anchorY)
            canvas.translate(pivotX, pivotY)
            canvas.scale(cam2DPose.zoom, cam2DPose.zoom)
            canvas.rotate(-(cam2DPose.rotation + cam2DPose.shakeRot))
            canvas.translate(
                -(pivotX + (cam2DPose.posX + cam2DPose.shakeDx) * unitScale),
                -(pivotY + (cam2DPose.posY + cam2DPose.shakeDy) * unitScale)
            )
            for (layer in cameraFollowedLayers) {
                val matchingClips = activeEffectClips.filter {
                    it.targetLayerId == layer.id || it.secondaryLayerId == layer.id
                }
                val layerEffects = layer.effects + matchingClips.flatMap { it.effects }
                val clipWindows = matchingClips.associate { clip ->
                    (clip.effects.firstOrNull()?.id ?: clip.id) to (clip.startTimeMs to clip.endTimeMs)
                }
                drawSingleLayer(
                    canvas = canvas,
                    width = width,
                    height = height,
                    unitScale = unitScale,
                    layer = layer,
                    extraEffects = layerEffects,
                    effectWindows = clipWindows,
                    timeMs = timeMs,
                    fontRegistry = fontRegistry,
                    bitmap = bitmapLookup(layer, timeMs)
                )
            }
            canvas.restoreToCount(cam2DSave)
        } else {
            for (layer in cameraFollowedLayers) {
                val matchingClips = activeEffectClips.filter {
                    it.targetLayerId == layer.id || it.secondaryLayerId == layer.id
                }
                val layerEffects = layer.effects + matchingClips.flatMap { it.effects }
                val clipWindows = matchingClips.associate { clip ->
                    (clip.effects.firstOrNull()?.id ?: clip.id) to (clip.startTimeMs to clip.endTimeMs)
                }
                drawSingleLayer(
                    canvas = canvas,
                    width = width,
                    height = height,
                    unitScale = unitScale,
                    layer = layer,
                    extraEffects = layerEffects,
                    effectWindows = clipWindows,
                    timeMs = timeMs,
                    fontRegistry = fontRegistry,
                    bitmap = bitmapLookup(layer, timeMs)
                )
            }
        }

        for (layer in pinned2DLayers) {
            val matchingClips = activeEffectClips.filter {
                it.targetLayerId == layer.id || it.secondaryLayerId == layer.id
            }
            val layerEffects = layer.effects + matchingClips.flatMap { it.effects }
            val clipWindows = matchingClips.associate { clip ->
                (clip.effects.firstOrNull()?.id ?: clip.id) to (clip.startTimeMs to clip.endTimeMs)
            }
            drawSingleLayer(
                canvas = canvas,
                width = width,
                height = height,
                unitScale = unitScale,
                layer = layer,
                extraEffects = layerEffects,
                effectWindows = clipWindows,
                timeMs = timeMs,
                fontRegistry = fontRegistry,
                bitmap = bitmapLookup(layer, timeMs)
            )
        }
    }

    /**
     * Computes exact screen-space bounding box (halfW, halfH, center, rotation, scales)
     * matching the rendered layer for interactive hit-testing and handle placement.
     */
    fun computeLayerScreenBounds(
        width: Float,
        height: Float,
        project: MotionProject,
        layer: EditorLayer,
        timeMs: Long,
        fontRegistry: FontRegistry,
        bitmap: Bitmap?
    ): LayerScreenBounds? {
        if (layer.type == LayerType.AUDIO || layer.type == LayerType.CAMERA_3D ||
            layer.type == LayerType.CAMERA_2D || layer.type == LayerType.EFFECT
        ) {
            return null
        }
        if (!project.is3DWorkspace && layer.is3DOnlyLayer) return null

        val unitScale = minOf(width, height) / 1080f
        val base = KeyframeInterpolator.evaluate(layer, timeMs)
        val matchingClips = project.layers.filter {
            it.type == LayerType.EFFECT && timeMs in it.startTimeMs..it.endTimeMs &&
                (it.targetLayerId == layer.id || it.secondaryLayerId == layer.id)
        }
        val allEffects = (layer.effects + matchingClips.flatMap { it.effects }).distinctBy { it.id }
        val clipWindows = matchingClips.associate { clip ->
            (clip.effects.firstOrNull()?.id ?: clip.id) to (clip.startTimeMs to clip.endTimeMs)
        }
        val clipDuration = (layer.endTimeMs - layer.startTimeMs).coerceAtLeast(1L)
        val localMs = (timeMs - layer.startTimeMs).coerceAtLeast(0L)
        val progress = (localMs.toFloat() / clipDuration.toFloat()).coerceIn(0f, 1f)
        val mod = computeEffectsModifier(allEffects, clipWindows, timeMs, localMs, progress, unitScale)

        var cx = width / 2f + (base.posX + mod.dx) * unitScale
        var cy = height / 2f + (base.posY + mod.dy) * unitScale
        var effScaleX = (base.scale * base.scaleX * mod.scale * mod.scaleX).coerceIn(0.01f, 10f)
        var effScaleY = (base.scale * base.scaleY * mod.scale * mod.scaleY).coerceIn(0.01f, 10f)
        val threeDEffect = allEffects.firstOrNull { isThreeDEffect(it) }
        var rotZ = base.rotation + mod.rotation + (threeDEffect?.rotZ ?: 0f)

        // Transform screen bounds through active 2D Camera when in 2D workspace & layer isn't pinned
        if (!project.is3DWorkspace && !layer.pinnedIn2DCamera) {
            val cam2D = project.layers.firstOrNull {
                it.type == LayerType.CAMERA_2D && timeMs in it.startTimeMs..it.endTimeMs
            }
            if (cam2D != null) {
                val pose = evaluate2DCameraPose(cam2D, emptyList(), timeMs)
                val pivotX = width * (0.5f + pose.anchorX)
                val pivotY = height * (0.5f + pose.anchorY)
                val dx = cx - (pivotX + (pose.posX + pose.shakeDx) * unitScale)
                val dy = cy - (pivotY + (pose.posY + pose.shakeDy) * unitScale)
                val camRotRad = -(pose.rotation + pose.shakeRot) * PI.toFloat() / 180f
                val rx = dx * cos(camRotRad) - dy * sin(camRotRad)
                val ry = dx * sin(camRotRad) + dy * cos(camRotRad)
                cx = pivotX + rx * pose.zoom
                cy = pivotY + ry * pose.zoom
                effScaleX *= pose.zoom
                effScaleY *= pose.zoom
                rotZ -= (pose.rotation + pose.shakeRot)
            }
        }

        val (localHalfW, localHalfH) = measureLayerLocalHalfSize(layer, unitScale, fontRegistry, bitmap)
        return LayerScreenBounds(
            layerId = layer.id,
            centerX = cx,
            centerY = cy,
            halfWidth = (localHalfW * effScaleX).coerceAtLeast(14f),
            halfHeight = (localHalfH * effScaleY).coerceAtLeast(14f),
            rotationDeg = rotZ,
            scale = base.scale,
            scaleX = base.scaleX,
            scaleY = base.scaleY
        )
    }

    fun measureLayerLocalHalfSize(
        layer: EditorLayer,
        unitScale: Float,
        fontRegistry: FontRegistry,
        bitmap: Bitmap?
    ): Pair<Float, Float> {
        return when (layer.type) {
            LayerType.SHAPE -> {
                val half = 210f * unitScale
                when (layer.shapeProps?.shapeKind ?: ShapeKind.ROUNDED_SQUARE) {
                    ShapeKind.PILL -> (half * 1.3f) to (half * 0.6f)
                    else -> half to half
                }
            }
            LayerType.IMAGE, LayerType.VIDEO -> {
                if (bitmap != null && !bitmap.isRecycled && bitmap.width > 0 && bitmap.height > 0) {
                    val maxDim = 760f * unitScale
                    val ratio = minOf(maxDim / bitmap.width, maxDim / bitmap.height)
                    (bitmap.width * ratio * 0.5f) to (bitmap.height * ratio * 0.5f)
                } else {
                    (180f * unitScale) to (180f * unitScale)
                }
            }
            LayerType.TEXT -> {
                val tp = layer.textProps
                if (tp == null || tp.text.isEmpty()) {
                    (180f * unitScale) to (70f * unitScale)
                } else {
                    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                        typeface = fontRegistry.getTypeface(tp.fontId, tp.text)
                        textSize = tp.fontSizeSp * 2.3f * unitScale
                    }
                    val maxW = (920f * unitScale).roundToInt().coerceAtLeast(100)
                    val layout = StaticLayout.Builder.obtain(tp.text, 0, tp.text.length, paint, maxW)
                        .setAlignment(Layout.Alignment.ALIGN_CENTER)
                        .setIncludePad(false)
                        .build()
                    val lineMaxW = (0 until layout.lineCount).maxOfOrNull { layout.getLineWidth(it) } ?: layout.width.toFloat()
                    (lineMaxW * 0.5f + 20f * unitScale) to (layout.height * 0.5f + 16f * unitScale)
                }
            }
            else -> (180f * unitScale) to (180f * unitScale)
        }
    }

    private fun isThreeDEffect(eff: AppliedEffect): Boolean {
        val def = EffectsCatalog.findById(eff.effectId)
        return def?.section == EffectSection.THREE_D ||
            eff.effectId.startsWith("3d_") ||
            eff.effectId.startsWith("trn_3d_")
    }

    private fun applyPerspectiveCameraToLayer(
        canvas: Canvas,
        width: Float,
        height: Float,
        unitScale: Float,
        camPose: EvaluatedTransform,
        layerZ: Float
    ) {
        val fovRad = (camPose.fov.coerceIn(18f, 110f) * PI.toFloat() / 180f)
        val focalPx = (height * 0.5f) / tan(fovRad * 0.5f)
        val cameraLocationZ = -(focalPx / 72f).coerceIn(6f, 48f)

        camera3D.save()
        camera3D.setLocation(0f, 0f, cameraLocationZ)

        val worldZ = (layerZ - camPose.depthZ) * unitScale * 0.9f
        camera3D.translate(-camPose.posX * unitScale, camPose.posY * unitScale, worldZ)
        camera3D.rotateX(-camPose.rotX)
        camera3D.rotateY(-camPose.rotY)
        camera3D.rotateZ(-camPose.rotation)
        camera3D.getMatrix(matrix3D)
        camera3D.restore()

        matrix3D.preTranslate(-width / 2f, -height / 2f)
        matrix3D.postTranslate(width / 2f, height / 2f)
        canvas.concat(matrix3D)
        canvas.scale(camPose.scale, camPose.scale, width / 2f, height / 2f)
    }

    private fun drawSingleLayer(
        canvas: Canvas,
        width: Float,
        height: Float,
        unitScale: Float,
        layer: EditorLayer,
        extraEffects: List<AppliedEffect>,
        effectWindows: Map<String, Pair<Long, Long>>,
        timeMs: Long,
        fontRegistry: FontRegistry,
        bitmap: Bitmap?
    ) {
        val base = KeyframeInterpolator.evaluate(layer, timeMs)
        val allEffects = (layer.effects + extraEffects).distinctBy { it.id }
        val clipDuration = (layer.endTimeMs - layer.startTimeMs).coerceAtLeast(1L)
        val localMs = (timeMs - layer.startTimeMs).coerceAtLeast(0L)
        val progress = (localMs.toFloat() / clipDuration.toFloat()).coerceIn(0f, 1f)

        val mod = computeEffectsModifier(allEffects, effectWindows, timeMs, localMs, progress, unitScale)
        val cx = width / 2f + (base.posX + mod.dx) * unitScale
        val cy = height / 2f + (base.posY + mod.dy) * unitScale
        val effScaleX = (base.scale * base.scaleX * mod.scale * mod.scaleX).coerceIn(0.01f, 10f)
        val effScaleY = (base.scale * base.scaleY * mod.scale * mod.scaleY).coerceIn(0.01f, 10f)
        val rot = base.rotation + mod.rotation
        val alpha = (base.opacity * mod.alpha).coerceIn(0f, 1f)
        if (alpha <= 0.01f) return

        val threeDEffect = allEffects.firstOrNull { isThreeDEffect(it) }
        val rotX = base.rotX + (threeDEffect?.rotX ?: 0f) + mod.rotX
        val rotY = base.rotY + (threeDEffect?.rotY ?: 0f) + mod.rotY
        val rotZ = rot + (threeDEffect?.rotZ ?: 0f)

        val saveCount = canvas.save()
        canvas.translate(cx, cy)
        canvas.scale(effScaleX, effScaleY)
        canvas.rotate(rotZ)
        if (mod.skewX != 0f) {
            canvas.skew(mod.skewX, 0f)
        }

        val activeMasks = layer.masks.filter { it.opacity > 0.01f && it.points.size >= 2 }
        val (halfW, halfH) = measureLayerLocalHalfSize(layer, unitScale, fontRegistry, bitmap)

        fun renderCoreContent() {
            if (threeDEffect != null) {
                drawExtruded3DLayer(
                    canvas = canvas,
                    layer = layer,
                    threeDEffect = threeDEffect,
                    unitScale = unitScale,
                    base = base,
                    alpha = alpha,
                    rotX = rotX,
                    rotY = rotY,
                    fontRegistry = fontRegistry,
                    bitmap = bitmap,
                    mod = mod
                )
            } else {
                if (rotX != 0f || rotY != 0f) {
                    apply3DTransform(canvas, rotX, rotY, 0f, 0f, 0f)
                }
                drawLayerContent(
                    canvas = canvas,
                    layer = layer,
                    unitScale = unitScale,
                    baseTransform = base,
                    alphaInt = (alpha * 255).toInt().coerceIn(0, 255),
                    fontRegistry = fontRegistry,
                    bitmap = bitmap,
                    mod = mod,
                    overrideTintColor = null,
                    isExtrusionSlice = false
                )
            }
        }

        if (activeMasks.isNotEmpty()) {
            drawWithMasks(
                canvas = canvas,
                masks = activeMasks,
                halfW = halfW,
                halfH = halfH,
                timeMs = timeMs,
                unitScale = unitScale,
                renderContent = ::renderCoreContent
            )
        } else {
            renderCoreContent()
        }

        if (mod.particleMode != null) {
            drawParticlesOverlay(canvas, width * 0.45f, height * 0.45f, timeMs, mod.particleMode, unitScale)
        }

        canvas.restoreToCount(saveCount)
    }

    private fun drawWithMasks(
        canvas: Canvas,
        masks: List<LayerMask>,
        halfW: Float,
        halfH: Float,
        timeMs: Long,
        unitScale: Float,
        renderContent: () -> Unit
    ) {
        val combinedPath = buildCombinedMaskPath(masks, halfW, halfH, timeMs)
        val maxFeather = masks.maxOfOrNull { it.feather } ?: 0f
        val avgOpacity = (masks.map { it.opacity }.average().toFloat()).coerceIn(0f, 1f)

        if (maxFeather <= 0.5f && avgOpacity >= 0.99f) {
            val clipSave = canvas.save()
            canvas.clipPath(combinedPath)
            renderContent()
            canvas.restoreToCount(clipSave)
        } else {
            val pad = (maxFeather * 2.5f * unitScale).coerceAtLeast(24f) + maxOf(halfW, halfH) * 0.9f
            val layerBounds = RectF(-halfW - pad, -halfH - pad, halfW + pad, halfH + pad)
            val offSave = canvas.saveLayer(layerBounds, null)
            renderContent()
            val dstInPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
            }
            val maskSave = canvas.saveLayer(layerBounds, dstInPaint)
            val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                alpha = (avgOpacity * 255f).roundToInt().coerceIn(0, 255)
                if (maxFeather > 0.5f) {
                    maskFilter = BlurMaskFilter((maxFeather * 1.4f * unitScale).coerceAtLeast(1f), BlurMaskFilter.Blur.NORMAL)
                }
            }
            canvas.drawPath(combinedPath, maskPaint)
            canvas.restoreToCount(maskSave)
            canvas.restoreToCount(offSave)
        }
    }

    fun evaluateMaskPoints(mask: LayerMask, timeMs: Long): List<MaskPoint> {
        val sorted = mask.pathKeyframes.sortedBy { it.timeMs }
        if (sorted.isEmpty()) return mask.points
        if (timeMs <= sorted.first().timeMs) return sorted.first().points
        if (timeMs >= sorted.last().timeMs) return sorted.last().points
        var prev = sorted.first()
        var next = sorted.last()
        for (i in 0 until sorted.size - 1) {
            if (timeMs >= sorted[i].timeMs && timeMs <= sorted[i + 1].timeMs) {
                prev = sorted[i]
                next = sorted[i + 1]
                break
            }
        }
        if (prev.points.size != next.points.size) return prev.points
        val span = (next.timeMs - prev.timeMs).coerceAtLeast(1L)
        val t = ((timeMs - prev.timeMs).toFloat() / span.toFloat()).coerceIn(0f, 1f)
        return prev.points.indices.map { idx ->
            val a = prev.points[idx]
            val b = next.points[idx]
            MaskPoint(
                x = a.x + (b.x - a.x) * t,
                y = a.y + (b.y - a.y) * t,
                handleInX = a.handleInX + (b.handleInX - a.handleInX) * t,
                handleInY = a.handleInY + (b.handleInY - a.handleInY) * t,
                handleOutX = a.handleOutX + (b.handleOutX - a.handleOutX) * t,
                handleOutY = a.handleOutY + (b.handleOutY - a.handleOutY) * t
            )
        }
    }

    fun buildCombinedMaskPath(
        masks: List<LayerMask>,
        halfW: Float,
        halfH: Float,
        timeMs: Long
    ): Path {
        var acc: Path? = null
        for (mask in masks) {
            val single = buildSingleMaskPath(mask, halfW, halfH, timeMs)
            acc = if (acc == null) {
                single
            } else {
                val res = Path()
                val op = if (mask.mode == MaskBlendMode.SUBTRACT) Path.Op.DIFFERENCE else Path.Op.UNION
                res.op(acc, single, op)
                res
            }
        }
        return acc ?: Path()
    }

    fun buildSingleMaskPath(
        mask: LayerMask,
        halfW: Float,
        halfH: Float,
        timeMs: Long
    ): Path {
        val pts = evaluateMaskPoints(mask, timeMs)
        val rawPath = Path()
        val expScale = (1f + mask.expansion * 0.01f).coerceIn(0.15f, 2.5f)
        fun px(pt: MaskPoint) = pt.x * expScale * halfW
        fun py(pt: MaskPoint) = pt.y * expScale * halfH

        if (pts.size >= 2) {
            rawPath.moveTo(px(pts.first()), py(pts.first()))
            val usesBezier = mask.shapeType == MaskShapeType.PEN || mask.shapeType == MaskShapeType.CIRCLE
            if (usesBezier) {
                for (i in pts.indices) {
                    val curr = pts[i]
                    val next = pts[(i + 1) % pts.size]
                    val c1x = (curr.x + curr.handleOutX) * expScale * halfW
                    val c1y = (curr.y + curr.handleOutY) * expScale * halfH
                    val c2x = (next.x + next.handleInX) * expScale * halfW
                    val c2y = (next.y + next.handleInY) * expScale * halfH
                    rawPath.cubicTo(c1x, c1y, c2x, c2y, px(next), py(next))
                }
            } else {
                for (i in 1 until pts.size) {
                    rawPath.lineTo(px(pts[i]), py(pts[i]))
                }
            }
            rawPath.close()
        }

        if (!mask.inverted) return rawPath

        val outer = Path().apply {
            addRect(
                RectF(-halfW * 2.5f, -halfH * 2.5f, halfW * 2.5f, halfH * 2.5f),
                Path.Direction.CW
            )
        }
        val invertedPath = Path()
        invertedPath.op(outer, rawPath, Path.Op.DIFFERENCE)
        return invertedPath
    }

    /**
     * Unified 3D Layer Extrusion Renderer (Step B + Step C):
     * Works for IMAGE (incl. transparent PNG logos), live VIDEO, TEXT, and SHAPE.
     * Renders a true 3D perspective slice stack along Z + Angle with Alpha Threshold test
     * and Auto darkened side color from the layer's own colors.
     */
    private fun drawExtruded3DLayer(
        canvas: Canvas,
        layer: EditorLayer,
        threeDEffect: AppliedEffect,
        unitScale: Float,
        base: EvaluatedTransform,
        alpha: Float,
        rotX: Float,
        rotY: Float,
        fontRegistry: FontRegistry,
        bitmap: Bitmap?,
        mod: EffectModifier
    ) {
        val def = EffectsCatalog.findById(threeDEffect.effectId)
        val family = def?.family ?: "Raster Extrude"
        val variant = def?.variant ?: "Soft"

        // Variant presets for Convert & 3D effects (depth, lighting contrast)
        val variantDepthMult = when (variant) {
            "Bold" -> 1.4f
            "Cinematic" -> 1.25f
            "Snappy" -> 1.05f
            "Elastic" -> 1.15f
            else -> 0.95f
        }
        val familyDepthMult = when (family) {
            "Extrude" -> 1.25f
            "Bevel" -> 1.05f
            "Hollow" -> 1.1f
            "Emboss" -> 0.65f
            else -> 1.0f
        }

        val depthPx = (threeDEffect.extrusionDepth * unitScale * 2.8f * variantDepthMult * familyDepthMult)
            .coerceIn(8f * unitScale, 220f * unitScale)

        // Ensure enough dense slices for solid continuous sides without gaps at 30-70 deg rotation
        val minSlices = threeDEffect.extrusionQuality.slices.coerceIn(10, 40)
        val slices = maxOf(minSlices, (depthPx / (3.2f * unitScale.coerceAtLeast(0.3f))).roundToInt())
            .coerceIn(10, 56)
        val angleRad = threeDEffect.extrusionAngle * PI.toFloat() / 180f

        // Obtain alpha-tested texture + Auto side color for ANY layer type
        val cachedTex: CachedTexture? = when (layer.type) {
            LayerType.VIDEO -> {
                bitmap?.takeIf { !it.isRecycled }?.let { bmp ->
                    val autoColor = sampleDominantColor(bmp)
                    val thresholded = applyVideoAlphaThreshold(bmp, threeDEffect.alphaThreshold)
                    CachedTexture(thresholded, autoColor)
                }
            }
            LayerType.IMAGE -> {
                bitmap?.takeIf { !it.isRecycled }?.let { bmp ->
                    getOrBuildBitmapExtrudeTexture(layer.id, bmp, threeDEffect.alphaThreshold)
                }
            }
            LayerType.SHAPE, LayerType.TEXT -> {
                getOrBuildVectorExtrudeTexture(layer, unitScale, base, fontRegistry, threeDEffect.alphaThreshold, family == "Hollow")
            }
            else -> null
        }

        // Resolve Auto side color from layer's own color when sideColorHex == 0L
        val rawAutoColor = cachedTex?.autoSideColor ?: when (layer.type) {
            LayerType.TEXT -> layer.textProps?.colorHex?.toInt() ?: Color.WHITE
            LayerType.SHAPE -> layer.shapeProps?.colorHex?.toInt() ?: base.colorHex.toInt()
            else -> Color.rgb(120, 90, 180)
        }
        val baseSideColor = if (threeDEffect.sideColorHex != 0L) {
            threeDEffect.sideColorHex.toInt()
        } else {
            when (family) {
                "Neon", "Glow edge" -> Color.rgb(168, 85, 247)
                "Metal", "Chrome", "Rim light" -> Color.rgb(176, 184, 198)
                "Gold", "Sunrise" -> Color.rgb(212, 152, 34)
                "Glass", "Holo" -> Color.argb(190, 96, 165, 250)
                else -> darkenColor(rawAutoColor, 0.72f)
            }
        }

        val lightingContrast = when (variant) {
            "Bold", "Cinematic" -> 0.72f
            "Soft" -> 0.45f
            else -> 0.58f
        }

        // Subtle directional offset along extrusionAngle so thickness shows even near 0-deg rotation
        val baseAngleShift = depthPx * 0.24f

        // Back-to-front slice stack
        for (step in slices downTo 1) {
            val frac = step.toFloat() / slices.toFloat()
            val zOffset = frac * depthPx // +Z moves deeper away from camera in android.graphics.Camera
            val dxSlice = cos(angleRad) * frac * baseAngleShift
            val dySlice = sin(angleRad) * frac * baseAngleShift

            // Convert family geometry variations
            val sliceScale = when (family) {
                "Bevel" -> 1f - frac * 0.14f
                "Inflate" -> 1f + sin(frac * PI.toFloat()) * 0.08f
                "Fold" -> 1f - frac * 0.04f
                else -> 1f
            }

            // Progressively darker toward the back for realistic 3D lit sides
            val shadeBrightness = (1f - frac * lightingContrast).coerceIn(0.18f, 1f)
            val litSideColor = darkenColor(baseSideColor, shadeBrightness)
            val sliceAlpha = (alpha * 255).toInt().coerceIn(0, 255)

            val stepSave = canvas.save()
            apply3DTransform(canvas, rotX, rotY, zOffset, dxSlice, dySlice)
            if (sliceScale != 1f) {
                canvas.scale(sliceScale, sliceScale)
            }

            if (cachedTex != null && !cachedTex.bitmap.isRecycled) {
                val (localHalfW, localHalfH) = measureLayerLocalHalfSize(layer, unitScale, fontRegistry, bitmap)
                val dst = RectF(-localHalfW, -localHalfH, localHalfW, localHalfH)
                bitmapPaint.reset()
                bitmapPaint.isAntiAlias = true
                bitmapPaint.isFilterBitmap = true
                bitmapPaint.alpha = sliceAlpha
                bitmapPaint.colorFilter = PorterDuffColorFilter(litSideColor, PorterDuff.Mode.SRC_ATOP)
                canvas.drawBitmap(cachedTex.bitmap, null, dst, bitmapPaint)
            } else {
                drawLayerContent(
                    canvas = canvas,
                    layer = layer,
                    unitScale = unitScale,
                    baseTransform = base,
                    alphaInt = sliceAlpha,
                    fontRegistry = fontRegistry,
                    bitmap = bitmap,
                    mod = mod,
                    overrideTintColor = litSideColor,
                    isExtrusionSlice = true
                )
            }
            canvas.restoreToCount(stepSave)
        }

        // Front face slice (original crisp layer) at Z = 0
        val frontSave = canvas.save()
        apply3DTransform(canvas, rotX, rotY, 0f, 0f, 0f)
        drawLayerContent(
            canvas = canvas,
            layer = layer,
            unitScale = unitScale,
            baseTransform = base,
            alphaInt = (alpha * 255).toInt().coerceIn(0, 255),
            fontRegistry = fontRegistry,
            bitmap = bitmap,
            mod = mod,
            overrideTintColor = null,
            isExtrusionSlice = false
        )
        canvas.restoreToCount(frontSave)
    }

    private fun getOrBuildBitmapExtrudeTexture(
        layerId: String,
        src: Bitmap,
        threshold: Float
    ): CachedTexture {
        val qThresh = (threshold * 100).roundToInt()
        val key = "img:$layerId:${src.generationId}:$qThresh"
        extrudeTextureCache.get(key)?.let { if (!it.bitmap.isRecycled) return it }

        val w = src.width.coerceAtMost(360)
        val h = src.height.coerceAtMost(360)
        val scaled = if (src.width != w || src.height != h) {
            Bitmap.createScaledBitmap(src, w, h, true)
        } else {
            src.copy(Bitmap.Config.ARGB_8888, true)
        }
        val pixels = IntArray(w * h)
        scaled.getPixels(pixels, 0, w, 0, 0, w, h)
        val cutoff = (threshold.coerceIn(0f, 0.95f) * 255f).toInt()
        var sumR = 0L
        var sumG = 0L
        var sumB = 0L
        var count = 0L

        for (i in pixels.indices) {
            val c = pixels[i]
            val a = Color.alpha(c)
            if (a < cutoff) {
                pixels[i] = Color.TRANSPARENT
            } else {
                // Make slice edge pixel fully solid opaque so side wall renders cleanly without murky semi-alpha
                pixels[i] = Color.argb(255, Color.red(c), Color.green(c), Color.blue(c))
                if (i % 7 == 0) {
                    sumR += Color.red(c)
                    sumG += Color.green(c)
                    sumB += Color.blue(c)
                    count++
                }
            }
        }
        scaled.setPixels(pixels, 0, w, 0, 0, w, h)
        val avgColor = if (count > 0) {
            Color.rgb((sumR / count).toInt(), (sumG / count).toInt(), (sumB / count).toInt())
        } else {
            Color.rgb(120, 90, 180)
        }
        val cached = CachedTexture(scaled, avgColor)
        extrudeTextureCache.put(key, cached)
        return cached
    }

    private fun getOrBuildVectorExtrudeTexture(
        layer: EditorLayer,
        unitScale: Float,
        base: EvaluatedTransform,
        fontRegistry: FontRegistry,
        threshold: Float,
        hollow: Boolean
    ): CachedTexture? {
        val (halfW, halfH) = measureLayerLocalHalfSize(layer, unitScale, fontRegistry, null)
        val texW = (halfW * 2f).roundToInt().coerceIn(32, 420)
        val texH = (halfH * 2f).roundToInt().coerceIn(32, 420)
        val textSig = layer.textProps?.let { "${it.text}:${it.fontId}:${it.fontSizeSp}:${it.colorHex}" }.orEmpty()
        val shapeSig = layer.shapeProps?.let { "${it.shapeKind}:${it.colorHex}:${it.cornerRadiusDp}" }.orEmpty()
        val key = "vec:${layer.id}:${texW}x${texH}:$textSig:$shapeSig:$hollow:${(threshold * 100).roundToInt()}"

        extrudeTextureCache.get(key)?.let { if (!it.bitmap.isRecycled) return it }

        val bmp = Bitmap.createBitmap(texW, texH, Bitmap.Config.ARGB_8888)
        val offCanvas = Canvas(bmp)
        val localScale = texW / (halfW * 2f).coerceAtLeast(1f)
        offCanvas.translate(texW / 2f, texH / 2f)
        offCanvas.scale(localScale, localScale)

        drawLayerContent(
            canvas = offCanvas,
            layer = layer,
            unitScale = unitScale,
            baseTransform = base,
            alphaInt = 255,
            fontRegistry = fontRegistry,
            bitmap = null,
            mod = EffectModifier(),
            overrideTintColor = null,
            isExtrusionSlice = false
        )

        val autoColor = when (layer.type) {
            LayerType.TEXT -> layer.textProps?.colorHex?.toInt() ?: Color.WHITE
            LayerType.SHAPE -> layer.shapeProps?.colorHex?.toInt() ?: base.colorHex.toInt()
            else -> sampleDominantColor(bmp)
        }

        // Apply alpha threshold test + optional Hollow cutout
        val cutoff = (threshold.coerceIn(0f, 0.95f) * 255f).toInt()
        val pixels = IntArray(texW * texH)
        bmp.getPixels(pixels, 0, texW, 0, 0, texW, texH)
        if (hollow) {
            val copy = pixels.clone()
            for (y in 2 until texH - 2) {
                for (x in 2 until texW - 2) {
                    val idx = y * texW + x
                    val inside = Color.alpha(copy[idx]) >= cutoff &&
                        Color.alpha(copy[idx - 2]) >= cutoff &&
                        Color.alpha(copy[idx + 2]) >= cutoff &&
                        Color.alpha(copy[idx - 2 * texW]) >= cutoff &&
                        Color.alpha(copy[idx + 2 * texW]) >= cutoff
                    if (inside) {
                        pixels[idx] = Color.TRANSPARENT
                    } else if (Color.alpha(copy[idx]) < cutoff) {
                        pixels[idx] = Color.TRANSPARENT
                    }
                }
            }
        } else {
            for (i in pixels.indices) {
                if (Color.alpha(pixels[i]) < cutoff) {
                    pixels[i] = Color.TRANSPARENT
                }
            }
        }
        bmp.setPixels(pixels, 0, texW, 0, 0, texW, texH)

        val cached = CachedTexture(bmp, autoColor)
        extrudeTextureCache.put(key, cached)
        return cached
    }

    private fun applyVideoAlphaThreshold(src: Bitmap, threshold: Float): Bitmap {
        if (threshold <= 0.02f) return src
        val w = src.width.coerceAtMost(320)
        val h = src.height.coerceAtMost(320)
        val scratch = videoScratchBitmap?.takeIf { !it.isRecycled && it.width == w && it.height == h }
            ?: Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { videoScratchBitmap = it }
        val needed = w * h
        val pixels = videoScratchPixels?.takeIf { it.size == needed }
            ?: IntArray(needed).also { videoScratchPixels = it }

        val scaled = if (src.width == w && src.height == h) src else Bitmap.createScaledBitmap(src, w, h, true)
        scaled.getPixels(pixels, 0, w, 0, 0, w, h)
        if (scaled !== src) scaled.recycle()

        val cutoff = (threshold.coerceIn(0f, 0.95f) * 255f).toInt()
        for (i in pixels.indices) {
            if (Color.alpha(pixels[i]) < cutoff) {
                pixels[i] = Color.TRANSPARENT
            }
        }
        scratch.setPixels(pixels, 0, w, 0, 0, w, h)
        return scratch
    }

    private fun sampleDominantColor(bmp: Bitmap): Int {
        if (bmp.isRecycled || bmp.width <= 0 || bmp.height <= 0) return Color.rgb(120, 90, 180)
        var sumR = 0L
        var sumG = 0L
        var sumB = 0L
        var count = 0L
        val stepX = (bmp.width / 8).coerceAtLeast(1)
        val stepY = (bmp.height / 8).coerceAtLeast(1)
        var y = stepY / 2
        while (y < bmp.height) {
            var x = stepX / 2
            while (x < bmp.width) {
                val c = bmp.getPixel(x, y)
                if (Color.alpha(c) > 40) {
                    sumR += Color.red(c)
                    sumG += Color.green(c)
                    sumB += Color.blue(c)
                    count++
                }
                x += stepX
            }
            y += stepY
        }
        return if (count > 0) {
            Color.rgb((sumR / count).toInt(), (sumG / count).toInt(), (sumB / count).toInt())
        } else {
            Color.rgb(120, 90, 180)
        }
    }

    private fun darkenColor(color: Int, factor: Float): Int {
        val f = factor.coerceIn(0.05f, 1.0f)
        val a = Color.alpha(color)
        val r = (Color.red(color) * f).roundToInt().coerceIn(0, 255)
        val g = (Color.green(color) * f).roundToInt().coerceIn(0, 255)
        val b = (Color.blue(color) * f).roundToInt().coerceIn(0, 255)
        return Color.argb(a, r, g, b)
    }

    private fun apply3DTransform(
        canvas: Canvas,
        rotX: Float,
        rotY: Float,
        zDepth: Float,
        dxLocal: Float,
        dyLocal: Float
    ) {
        camera3D.save()
        camera3D.setLocation(0f, 0f, -14f)
        camera3D.rotateX(rotX)
        camera3D.rotateY(rotY)
        camera3D.translate(dxLocal, dyLocal, zDepth)
        camera3D.getMatrix(matrix3D)
        camera3D.restore()
        canvas.concat(matrix3D)
    }

    private fun drawLayerContent(
        canvas: Canvas,
        layer: EditorLayer,
        unitScale: Float,
        baseTransform: EvaluatedTransform,
        alphaInt: Int,
        fontRegistry: FontRegistry,
        bitmap: Bitmap?,
        mod: EffectModifier,
        overrideTintColor: Int?,
        isExtrusionSlice: Boolean
    ) {
        when (layer.type) {
            LayerType.SHAPE -> {
                val props = layer.shapeProps
                val boxSize = 420f * unitScale
                val half = boxSize / 2f
                val rect = RectF(-half, -half, half, half)
                val corner = (props?.cornerRadiusDp ?: 28f) * 2.2f * unitScale

                shapePaint.reset()
                shapePaint.isAntiAlias = true
                shapePaint.style = Paint.Style.FILL
                shapePaint.alpha = alphaInt

                if (overrideTintColor != null) {
                    shapePaint.color = overrideTintColor
                    shapePaint.alpha = alphaInt
                } else {
                    val primary = props?.colorHex?.toInt() ?: baseTransform.colorHex.toInt()
                    val secondary = props?.secondaryColorHex?.toInt() ?: Color.rgb(110, 36, 229)
                    shapePaint.shader = LinearGradient(
                        -half, -half, half, half,
                        primary, secondary, Shader.TileMode.CLAMP
                    )
                }

                when (props?.shapeKind ?: ShapeKind.ROUNDED_SQUARE) {
                    ShapeKind.ROUNDED_SQUARE -> canvas.drawRoundRect(rect, corner, corner, shapePaint)
                    ShapeKind.CIRCLE -> canvas.drawCircle(0f, 0f, half, shapePaint)
                    ShapeKind.PILL -> {
                        val pillRect = RectF(-half * 1.3f, -half * 0.6f, half * 1.3f, half * 0.6f)
                        canvas.drawRoundRect(pillRect, half * 0.6f, half * 0.6f, shapePaint)
                    }
                    ShapeKind.DIAMOND -> {
                        val path = Path().apply {
                            moveTo(0f, -half)
                            lineTo(half, 0f)
                            lineTo(0f, half)
                            lineTo(-half, 0f)
                            close()
                        }
                        canvas.drawPath(path, shapePaint)
                    }
                }
            }

            LayerType.IMAGE, LayerType.VIDEO -> {
                if (bitmap != null && !bitmap.isRecycled) {
                    val maxRenderW = 760f * unitScale
                    val maxRenderH = 760f * unitScale
                    val ratio = minOf(maxRenderW / bitmap.width, maxRenderH / bitmap.height)
                    val rw = bitmap.width * ratio
                    val rh = bitmap.height * ratio
                    val dst = RectF(-rw / 2f, -rh / 2f, rw / 2f, rh / 2f)

                    bitmapPaint.reset()
                    bitmapPaint.isAntiAlias = true
                    bitmapPaint.isFilterBitmap = true
                    bitmapPaint.alpha = alphaInt

                    if (overrideTintColor != null) {
                        bitmapPaint.colorFilter = PorterDuffColorFilter(overrideTintColor, PorterDuff.Mode.SRC_ATOP)
                    } else if (mod.colorMatrix != null) {
                        bitmapPaint.colorFilter = ColorMatrixColorFilter(mod.colorMatrix)
                    }

                    if (!isExtrusionSlice && mod.rgbSplitPx > 0.5f) {
                        val splitPaint = Paint(bitmapPaint).apply {
                            alpha = (alphaInt * 0.55f).toInt()
                            colorFilter = PorterDuffColorFilter(Color.CYAN, PorterDuff.Mode.MULTIPLY)
                        }
                        canvas.drawBitmap(bitmap, null, RectF(dst.left - mod.rgbSplitPx, dst.top, dst.right - mod.rgbSplitPx, dst.bottom), splitPaint)
                        splitPaint.colorFilter = PorterDuffColorFilter(Color.MAGENTA, PorterDuff.Mode.MULTIPLY)
                        canvas.drawBitmap(bitmap, null, RectF(dst.left + mod.rgbSplitPx, dst.top, dst.right + mod.rgbSplitPx, dst.bottom), splitPaint)
                    }

                    canvas.drawBitmap(bitmap, null, dst, bitmapPaint)

                    if (!isExtrusionSlice && mod.hasVhsScanlines) {
                        overlayPaint.style = Paint.Style.FILL
                        overlayPaint.color = Color.argb((75 * mod.effectStrength).toInt(), 0, 0, 0)
                        var y = dst.top
                        while (y < dst.bottom) {
                            canvas.drawRect(dst.left, y, dst.right, y + 3f * unitScale, overlayPaint)
                            y += 9f * unitScale
                        }
                    }
                    if (!isExtrusionSlice && mod.hasVignette) {
                        val vigPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            shader = RadialGradient(
                                0f, 0f, maxOf(rw, rh) * 0.7f,
                                intArrayOf(Color.TRANSPARENT, Color.argb((190 * mod.effectStrength).toInt(), 0, 0, 0)),
                                floatArrayOf(0.45f, 1f),
                                Shader.TileMode.CLAMP
                            )
                        }
                        canvas.drawRect(dst, vigPaint)
                    }
                    if (!isExtrusionSlice && mod.flashAlpha > 0.02f) {
                        overlayPaint.style = Paint.Style.FILL
                        overlayPaint.color = Color.argb((mod.flashAlpha * 255).toInt().coerceIn(0, 255), 255, 255, 255)
                        canvas.drawRect(dst, overlayPaint)
                    }
                } else {
                    shapePaint.reset()
                    shapePaint.color = overrideTintColor ?: Color.rgb(34, 34, 46)
                    shapePaint.alpha = alphaInt
                    val half = 180f * unitScale
                    canvas.drawRoundRect(RectF(-half, -half, half, half), 24f * unitScale, 24f * unitScale, shapePaint)
                }
            }

            LayerType.TEXT -> {
                val tp = layer.textProps ?: return
                val rawText = if (mod.typewriterFraction < 0.999f) {
                    if (FontRegistry.containsArabic(tp.text)) {
                        val words = tp.text.split(" ")
                        val count = (words.size * mod.typewriterFraction).roundToInt().coerceIn(1, words.size)
                        words.take(count).joinToString(" ")
                    } else {
                        val count = (tp.text.length * mod.typewriterFraction).roundToInt().coerceIn(0, tp.text.length)
                        tp.text.take(count)
                    }
                } else tp.text

                if (rawText.isEmpty()) return

                val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG).apply {
                    typeface = fontRegistry.getTypeface(tp.fontId, rawText)
                    textSize = tp.fontSizeSp * 2.3f * unitScale
                    color = overrideTintColor ?: tp.colorHex.toInt()
                    alpha = alphaInt
                    letterSpacing = if (FontRegistry.containsArabic(rawText)) 0f else mod.letterSpacing
                    if (!isExtrusionSlice && tp.shadowRadius > 0f) {
                        setShadowLayer(tp.shadowRadius * unitScale * 2f, 2f * unitScale, 4f * unitScale, tp.shadowColorHex.toInt())
                    }
                    if (!isExtrusionSlice && mod.neonGlow) {
                        setShadowLayer(22f * unitScale, 0f, 0f, Color.rgb(168, 85, 247))
                    }
                }

                val maxLayoutWidth = (920f * unitScale).roundToInt().coerceAtLeast(100)
                val align = when (tp.alignment) {
                    TextAlignMode.START -> if (tp.isRtl || FontRegistry.containsArabic(rawText)) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL
                    TextAlignMode.CENTER -> Layout.Alignment.ALIGN_CENTER
                    TextAlignMode.END -> if (tp.isRtl || FontRegistry.containsArabic(rawText)) Layout.Alignment.ALIGN_NORMAL else Layout.Alignment.ALIGN_OPPOSITE
                }

                val layout = StaticLayout.Builder.obtain(rawText, 0, rawText.length, textPaint, maxLayoutWidth)
                    .setAlignment(align)
                    .setIncludePad(false)
                    .build()

                val lw = layout.width.toFloat()
                val lh = layout.height.toFloat()
                canvas.save()
                canvas.translate(-lw / 2f, -lh / 2f)

                if (!isExtrusionSlice && tp.strokeWidth > 0f) {
                    val strokePaint = TextPaint(textPaint).apply {
                        style = Paint.Style.STROKE
                        strokeWidth = tp.strokeWidth * 2.5f * unitScale
                        color = tp.strokeColorHex.toInt()
                        clearShadowLayer()
                    }
                    val strokeLayout = StaticLayout.Builder.obtain(rawText, 0, rawText.length, strokePaint, maxLayoutWidth)
                        .setAlignment(align)
                        .setIncludePad(false)
                        .build()
                    strokeLayout.draw(canvas)
                }

                if (!isExtrusionSlice && mod.rgbSplitPx > 0.5f) {
                    val cyanPaint = TextPaint(textPaint).apply { color = Color.CYAN; alpha = (alphaInt * 0.6f).toInt() }
                    val cyanLayout = StaticLayout.Builder.obtain(rawText, 0, rawText.length, cyanPaint, maxLayoutWidth)
                        .setAlignment(align).setIncludePad(false).build()
                    canvas.save()
                    canvas.translate(-mod.rgbSplitPx, 0f)
                    cyanLayout.draw(canvas)
                    canvas.restore()
                }

                layout.draw(canvas)
                canvas.restore()
            }

            LayerType.AUDIO, LayerType.CAMERA_3D, LayerType.CAMERA_2D, LayerType.EFFECT -> Unit
        }
    }

    private fun drawParticlesOverlay(
        canvas: Canvas,
        halfW: Float,
        halfH: Float,
        timeMs: Long,
        mode: String,
        unitScale: Float
    ) {
        val t = timeMs / 1000f
        particlePaint.style = Paint.Style.FILL
        val color = when (mode) {
            "Sparks", "Embers" -> Color.rgb(251, 191, 36)
            "Stars" -> Color.rgb(192, 132, 252)
            "Snow", "Dust", "Bubbles" -> Color.rgb(226, 232, 240)
            "Confetti" -> Color.rgb(236, 72, 153)
            else -> Color.rgb(168, 85, 247)
        }
        particlePaint.color = color
        for (i in 0 until 18) {
            val seed = (i * 73 + 19).toFloat()
            val px = sin(seed + t * (0.8f + (i % 4) * 0.2f)) * halfW * 0.9f
            val py = ((cos(seed * 0.7f) * halfH + t * 80f * unitScale * (if (mode == "Embers") -1 else 1)) % (halfH * 2f)) - halfH
            val r = (3f + (i % 4) * 2f) * unitScale
            particlePaint.alpha = (130 + (i % 5) * 24).coerceIn(0, 255)
            canvas.drawCircle(px, py, r, particlePaint)
        }
    }

    private data class EffectModifier(
        val dx: Float = 0f,
        val dy: Float = 0f,
        val scale: Float = 1f,
        val scaleX: Float = 1f,
        val scaleY: Float = 1f,
        val rotation: Float = 0f,
        val rotX: Float = 0f,
        val rotY: Float = 0f,
        val alpha: Float = 1f,
        val skewX: Float = 0f,
        val letterSpacing: Float = 0f,
        val typewriterFraction: Float = 1f,
        val rgbSplitPx: Float = 0f,
        val neonGlow: Boolean = false,
        val hasVhsScanlines: Boolean = false,
        val hasVignette: Boolean = false,
        val flashAlpha: Float = 0f,
        val effectStrength: Float = 1f,
        val colorMatrix: ColorMatrix? = null,
        val particleMode: String? = null
    )

    private fun computeEffectsModifier(
        effects: List<AppliedEffect>,
        effectWindows: Map<String, Pair<Long, Long>>,
        globalTimeMs: Long,
        localMs: Long,
        clipProgress: Float,
        unitScale: Float
    ): EffectModifier {
        if (effects.isEmpty()) return EffectModifier()
        var dx = 0f
        var dy = 0f
        var scale = 1f
        var scaleX = 1f
        var scaleY = 1f
        var rotation = 0f
        var rotX = 0f
        var rotY = 0f
        var alpha = 1f
        var skewX = 0f
        var letterSpacing = 0f
        var typewriter = 1f
        var rgbSplit = 0f
        var neon = false
        var vhs = false
        var vignette = false
        var flash = 0f
        var cm: ColorMatrix? = null
        var particleMode: String? = null

        for (eff in effects) {
            val def = EffectsCatalog.findById(eff.effectId)
            val s = eff.intensity.coerceIn(0.1f, 1f)
            val spd = eff.speed.coerceIn(0.2f, 3f)
            val win = effectWindows[eff.id]
            val effLocalMs = if (win != null) (globalTimeMs - win.first).coerceAtLeast(0L) else localMs
            val effSpan = if (win != null) (win.second - win.first).coerceAtLeast(1L) else 0L
            val p = if (effSpan > 0L) (effLocalMs.toFloat() / effSpan.toFloat()).coerceIn(0f, 1f) else clipProgress
            val tSec = effLocalMs / 1000f

            val family = def?.family ?: eff.effectId
            val variant = def?.variant ?: "Soft"

            val dirX = when (variant) {
                "Left" -> -1f
                "Right" -> 1f
                else -> 0f
            }
            val dirY = when (variant) {
                "Up" -> -1f
                "Down" -> 1f
                else -> 0f
            }

            when (def?.section) {
                EffectSection.TEXT -> {
                    when (family) {
                        "Fade", "Dissolve" -> alpha *= (p * 3.5f * spd).coerceIn(0f, 1f)
                        "Slide", "Rise", "Fly" -> {
                            val k = (p * 3f * spd).coerceIn(0f, 1f)
                            dy += (1f - k) * 180f * s
                        }
                        "Drop" -> {
                            val k = (p * 3f * spd).coerceIn(0f, 1f)
                            dy -= (1f - k) * 220f * s
                        }
                        "Bounce", "Pop", "Word zoom" -> {
                            val k = (p * 3.5f * spd).coerceIn(0f, 1f)
                            scale *= (0.4f + 0.6f * sin(k * PI.toFloat() * 0.65f) / sin(PI.toFloat() * 0.65f))
                        }
                        "Type on", "Typewriter" -> typewriter = (p * 1.3f * spd).coerceIn(0f, 1f)
                        "Flip", "Fold" -> {
                            val k = (p * 2.5f * spd).coerceIn(0f, 1f)
                            rotX += (1f - k) * 90f
                        }
                        "Shrink" -> scale *= (1f - p * 0.6f * s).coerceAtLeast(0.15f)
                        "Pulse", "Breathe", "Swell" -> scale *= 1f + 0.14f * s * sin(tSec * 5.5f * spd)
                        "Glow", "Highlight" -> neon = true
                        "Shake", "Glitch" -> {
                            dx += sin(tSec * 28f * spd) * 14f * s
                            rgbSplit += 10f * s * unitScale
                        }
                        "Wobble", "Swing" -> rotation += sin(tSec * 4.5f * spd) * 14f * s
                        "Wave", "Float" -> dy += sin(tSec * 4f * spd) * 26f * s
                        "Spin", "Roll" -> rotation += tSec * 120f * spd * s
                        "Orbit" -> {
                            dx += cos(tSec * 2.5f * spd) * 45f * s
                            dy += sin(tSec * 2.5f * spd) * 45f * s
                        }
                        "Flicker", "Flash" -> if (sin(tSec * 18f * spd) > 0.3f) alpha *= 0.3f
                        "Ticker" -> dx += sin(tSec * 1.5f * spd) * 120f * s
                        "Split", "Stretch" -> letterSpacing += 0.25f * s * abs(sin(tSec * 2f * spd))
                        else -> dy += sin(tSec * 3f * spd) * 15f * s
                    }
                }

                EffectSection.THREE_D -> {
                    when (family) {
                        "Spin", "Orbit" -> rotY += tSec * 75f * spd
                        "Tumble" -> {
                            rotX += tSec * 55f * spd
                            rotY += tSec * 70f * spd
                        }
                        "Flip" -> rotX += (p * 360f * spd)
                        "Swing" -> rotY += sin(tSec * 3f * spd) * 35f * s
                        "Hover" -> dy += sin(tSec * 2.5f * spd) * 22f * s
                        "Roll" -> rotation += tSec * 65f * spd
                        "Drop" -> dy -= (1f - (p * 3f).coerceIn(0f, 1f)) * 220f
                        "Fold" -> rotY += 18f * s
                        "Emboss", "Bevel" -> {
                            rotX += 6f * s
                            rotY += -8f * s
                        }
                        else -> Unit // Use user's explicit Rot X / Rot Y / Rot Z controls cleanly
                    }
                }

                EffectSection.VIDEO -> {
                    when (family) {
                        "Bloom", "Glow", "Haze", "Halation" -> neon = true
                        "Vignette" -> vignette = true
                        "Duotone", "Sharpen" -> cm = ColorMatrix().apply { setSaturation(1.35f) }
                        "RGB split", "Datamosh", "Tear", "Jitter" -> {
                            rgbSplit += 14f * s * unitScale * (0.6f + 0.4f * sin(tSec * 14f * spd))
                            dx += sin(tSec * 24f * spd) * 10f * s
                        }
                        "Scanlines", "VHS", "Static" -> vhs = true
                        "Shake", "Motion blur" -> {
                            dx += sin(tSec * 22f * spd) * 18f * s
                            dy += cos(tSec * 19f * spd) * 18f * s
                        }
                        "Zoom punch", "Radial" -> scale *= 1f + 0.16f * s * sin(tSec * 6f * spd)
                        "Sparks", "Smoke", "Dust", "Stars", "Bubbles", "Snow", "Embers", "Confetti" -> {
                            particleMode = family
                        }
                        "Trail", "Trails", "Echo" -> rgbSplit += 9f * s * unitScale
                    }
                }

                EffectSection.TRANSITIONS -> {
                    val ease = KeyframeInterpolator.applyEasing((p * 1.4f).coerceIn(0f, 1f), com.example.model.EasingType.EASE_OUT)
                    val inv = 1f - ease
                    when (family) {
                        "Fade", "Dissolve" -> alpha *= ease
                        "Slide", "Push", "Wipe", "Whip pan" -> {
                            dx += inv * (if (dirX != 0f) dirX else 1f) * 520f * s
                            dy += inv * dirY * 520f * s
                        }
                        "Zoom", "Zoom through", "Dolly cut" -> scale *= (0.35f + 0.65f * ease)
                        "Flash" -> flash = inv * 0.85f * s
                        "Cube", "Page curl", "Flip", "Door", "Gate", "Fold" -> {
                            rotY += inv * 95f * (if (dirX != 0f) dirX else 1f)
                            rotX += inv * 65f * dirY
                        }
                        "Spin", "Rotate", "Sphere", "Swoosh", "Warp" -> rotation += inv * 180f * s
                        "Glitch", "RGB", "VHS", "Scan", "Tear", "Jitter" -> {
                            rgbSplit += inv * 24f * unitScale
                            vhs = inv > 0.15f
                        }
                        else -> scale *= (0.4f + 0.6f * ease)
                    }
                }

                EffectSection.CAMERA, null -> Unit
            }
        }

        return EffectModifier(
            dx = dx,
            dy = dy,
            scale = scale,
            scaleX = scaleX,
            scaleY = scaleY,
            rotation = rotation,
            rotX = rotX,
            rotY = rotY,
            alpha = alpha,
            skewX = skewX,
            letterSpacing = letterSpacing,
            typewriterFraction = typewriter,
            rgbSplitPx = rgbSplit,
            neonGlow = neon,
            hasVhsScanlines = vhs,
            hasVignette = vignette,
            flashAlpha = flash,
            effectStrength = effects.firstOrNull()?.intensity ?: 0.75f,
            colorMatrix = cm,
            particleMode = particleMode
        )
    }

    fun evaluateCameraPose(
        cameraLayer: EditorLayer,
        extraEffects: List<AppliedEffect>,
        timeMs: Long
    ): EvaluatedTransform {
        val base = KeyframeInterpolator.evaluate(cameraLayer, timeMs)
        val allEffects = (cameraLayer.effects + extraEffects).distinctBy { it.id }

        // Incorporate look-at Target offset gently into effective yaw/pitch when Target != 0
        val dxTarget = cameraLayer.targetPosX - base.posX
        val dyTarget = cameraLayer.targetPosY - base.posY
        val dzTarget = (cameraLayer.targetPosZ - base.depthZ).coerceAtLeast(120f)
        val targetYawBonus = if (abs(cameraLayer.targetPosX) > 1f) (atan2(dxTarget, dzTarget) * 180f / PI.toFloat()) * 0.35f else 0f
        val targetPitchBonus = if (abs(cameraLayer.targetPosY) > 1f) (-atan2(dyTarget, dzTarget) * 180f / PI.toFloat()) * 0.35f else 0f

        if (allEffects.isEmpty()) {
            return base.copy(rotX = base.rotX + targetPitchBonus, rotY = base.rotY + targetYawBonus)
        }

        val tSec = (timeMs - cameraLayer.startTimeMs).coerceAtLeast(0L) / 1000f
        var px = base.posX
        var py = base.posY
        val sc = base.scale
        var rot = base.rotation
        var rx = base.rotX + targetPitchBonus
        var ry = base.rotY + targetYawBonus
        var dz = base.depthZ
        var fov = base.fov

        for (eff in allEffects) {
            val def = EffectsCatalog.findById(eff.effectId)
            val s = eff.intensity
            val spd = eff.speed
            val family = def?.family ?: eff.effectId
            val variant = def?.variant ?: "Slow"
            val tiltBonus = if (variant == "Tilted") 8f else 0f
            val distBonus = when (variant) {
                "Wide" -> -140f
                "Close" -> 110f
                else -> 0f
            }
            dz += distBonus
            rot += tiltBonus

            when (def?.group) {
                "Orbit" -> {
                    when (family) {
                        "Full orbit" -> {
                            ry += tSec * 36f * spd * s
                            rx += sin(tSec * 0.8f * spd) * 10f * s
                        }
                        "Half orbit" -> ry += sin(tSec * 1.1f * spd) * 55f * s
                        "Spiral in" -> {
                            ry += tSec * 42f * spd * s
                            dz += tSec * 38f * spd * s
                        }
                        "Spiral out" -> {
                            ry += tSec * 42f * spd * s
                            dz -= tSec * 38f * spd * s
                        }
                        "Pendulum" -> {
                            ry += sin(tSec * 1.5f * spd) * 32f * s
                            rot += sin(tSec * 1.5f * spd) * 8f * s
                        }
                        "Figure eight" -> {
                            ry += sin(tSec * 1.4f * spd) * 35f * s
                            rx += sin(tSec * 2.8f * spd) * 16f * s
                        }
                        else -> {
                            ry += sin(tSec * 1.3f * spd) * 28f * s
                            rx += cos(tSec * 1.3f * spd) * 12f * s
                        }
                    }
                }
                "Dolly" -> {
                    when (family) {
                        "Push in" -> dz += tSec * 65f * spd * s
                        "Pull out" -> dz -= tSec * 65f * spd * s
                        "Dolly zoom" -> {
                            dz += sin(tSec * 1.2f * spd) * 120f * s
                            fov = (fov - sin(tSec * 1.2f * spd) * 16f * s).coerceIn(22f, 95f)
                        }
                        "Track left" -> px -= tSec * 55f * spd * s
                        "Track right" -> px += tSec * 55f * spd * s
                        else -> px += sin(tSec * 1.2f * spd) * 110f * s
                    }
                }
                "Crane" -> {
                    when (family) {
                        "Crane up", "Rise", "Lift" -> {
                            py -= tSec * 55f * spd * s
                            rx += tSec * 6f * spd * s
                        }
                        "Crane down", "Descend", "Drop" -> {
                            py += tSec * 55f * spd * s
                            rx -= tSec * 6f * spd * s
                        }
                        else -> py += sin(tSec * 1.2f * spd) * 90f * s
                    }
                }
                "Fly" -> {
                    dz += tSec * 70f * spd * s
                    px += sin(tSec * 1.4f * spd) * 85f * s
                    py += cos(tSec * 1.1f * spd) * 55f * s
                    ry += sin(tSec * 1.0f * spd) * 18f * s
                }
                "Handheld" -> {
                    when (family) {
                        "Shake", "Impact" -> {
                            px += sin(tSec * 24f * spd) * 22f * s
                            py += cos(tSec * 20f * spd) * 22f * s
                        }
                        "Whip pan" -> ry += sin(tSec * 3.5f * spd) * 45f * s
                        "Tilt" -> rx += sin(tSec * 1.6f * spd) * 20f * s
                        "Roll" -> rot += sin(tSec * 1.4f * spd) * 16f * s
                        else -> {
                            px += sin(tSec * 2.1f * spd) * 24f * s
                            py += cos(tSec * 1.7f * spd) * 18f * s
                        }
                    }
                }
            }
        }
        return EvaluatedTransform(px, py, sc, 1f, 1f, rot, 1f, 0L, rx, ry, dz, fov)
    }
}
