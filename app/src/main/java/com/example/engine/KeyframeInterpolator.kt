package com.example.engine

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import com.example.model.EasingType
import com.example.model.EditorLayer
import com.example.model.EvaluatedTransform
import com.example.model.Keyframe
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin

object KeyframeInterpolator {

    fun evaluate(layer: EditorLayer, timeMs: Long): EvaluatedTransform {
        val sorted = layer.keyframes.sortedBy { it.timeMs }
        if (sorted.isEmpty()) {
            return EvaluatedTransform(
                posX = layer.basePosX,
                posY = layer.basePosY,
                scale = layer.baseScale,
                scaleX = layer.baseScaleX,
                scaleY = layer.baseScaleY,
                rotation = layer.baseRotation,
                opacity = layer.baseOpacity,
                colorHex = layer.baseColorHex,
                rotX = layer.baseRotX,
                rotY = layer.baseRotY,
                depthZ = layer.baseDepthZ,
                fov = layer.fov
            )
        }

        val first = sorted.first()
        if (timeMs <= first.timeMs) return first.toTransform()

        val last = sorted.last()
        if (timeMs >= last.timeMs) return last.toTransform()

        var prev = first
        var next = last
        for (i in 0 until sorted.size - 1) {
            if (timeMs >= sorted[i].timeMs && timeMs <= sorted[i + 1].timeMs) {
                prev = sorted[i]
                next = sorted[i + 1]
                break
            }
        }

        val span = (next.timeMs - prev.timeMs).coerceAtLeast(1L)
        val rawT = ((timeMs - prev.timeMs).toFloat() / span.toFloat()).coerceIn(0f, 1f)
        val rampedT = applySpeedRamp(rawT, next.speedRamp, next.speedInfluence)
        val easedT = applyEasingForSegment(rampedT, prev, next)

        val lerpedColor = lerp(
            Color(prev.colorHex.toInt()),
            Color(next.colorHex.toInt()),
            easedT.coerceIn(0f, 1f)
        ).toArgb().toLong() and 0xFFFFFFFFL

        return EvaluatedTransform(
            posX = lerpFloat(prev.posX, next.posX, easedT),
            posY = lerpFloat(prev.posY, next.posY, easedT),
            scale = lerpFloat(prev.scale, next.scale, easedT).coerceIn(0.01f, 10.0f),
            scaleX = lerpFloat(prev.scaleX, next.scaleX, easedT).coerceIn(0.05f, 10.0f),
            scaleY = lerpFloat(prev.scaleY, next.scaleY, easedT).coerceIn(0.05f, 10.0f),
            rotation = lerpFloat(prev.rotation, next.rotation, easedT),
            opacity = lerpFloat(prev.opacity, next.opacity, easedT).coerceIn(0f, 1f),
            colorHex = lerpedColor,
            rotX = lerpFloat(prev.rotX, next.rotX, easedT),
            rotY = lerpFloat(prev.rotY, next.rotY, easedT),
            depthZ = lerpFloat(prev.depthZ, next.depthZ, easedT),
            fov = lerpFloat(prev.fov, next.fov, easedT).coerceIn(18f, 110f)
        )
    }

    private fun applySpeedRamp(t: Float, speedRamp: Float, influence: Float): Float {
        if (kotlin.math.abs(speedRamp - 1.0f) < 0.02f || influence <= 0.01f) return t
        val exponent = (1f / speedRamp.coerceIn(0.25f, 3.0f)).coerceIn(0.33f, 4.0f)
        val warped = t.coerceIn(0f, 1f).pow(exponent)
        return lerpFloat(t, warped, influence.coerceIn(0f, 1f))
    }

    fun applyEasingForSegment(t: Float, prev: Keyframe, next: Keyframe): Float {
        val x = t.coerceIn(0f, 1f)
        if (prev.easing == EasingType.CUSTOM || next.easing == EasingType.CUSTOM) {
            return solveCubicBezier(
                xTarget = x,
                p1x = prev.outHandleX.coerceIn(0.01f, 0.99f),
                p1y = prev.outHandleY,
                p2x = (1f - next.inHandleX).coerceIn(0.01f, 0.99f),
                p2y = next.inHandleY
            )
        }
        val segEasing = if (prev.easing != EasingType.EASE_OUT && prev.easing != EasingType.LINEAR) {
            prev.easing
        } else {
            next.easing
        }
        return applyEasing(x, segEasing)
    }

    fun applyEasing(t: Float, keyframe: Keyframe): Float {
        return when (keyframe.easing) {
            EasingType.CUSTOM -> solveCubicBezier(
                xTarget = t.coerceIn(0f, 1f),
                p1x = keyframe.outHandleX.coerceIn(0.01f, 0.99f),
                p1y = keyframe.outHandleY,
                p2x = (1f - keyframe.inHandleX).coerceIn(0.01f, 0.99f),
                p2y = keyframe.inHandleY
            )
            else -> applyEasing(t, keyframe.easing)
        }
    }

    fun applyEasing(t: Float, easing: EasingType): Float {
        val x = t.coerceIn(0f, 1f)
        return when (easing) {
            EasingType.LINEAR -> x
            EasingType.EASE_IN -> x * x * x
            EasingType.EASE_OUT -> 1f - (1f - x).pow(3)
            EasingType.SMOOTH -> {
                if (x < 0.5f) 4f * x * x * x else 1f - (-2f * x + 2f).pow(3) / 2f
            }
            EasingType.BOUNCE -> bounceOut(x)
            EasingType.ELASTIC -> elasticOut(x)
            EasingType.OVERSHOOT -> {
                val c1 = 1.70158f
                val c3 = c1 + 1f
                1f + c3 * (x - 1f).pow(3) + c1 * (x - 1f).pow(2)
            }
            EasingType.CUSTOM -> {
                solveCubicBezier(x, 0.25f, 0.1f, 0.25f, 1.0f)
            }
        }
    }

    fun solveCubicBezier(
        xTarget: Float,
        p1x: Float,
        p1y: Float,
        p2x: Float,
        p2y: Float
    ): Float {
        if (xTarget <= 0f) return 0f
        if (xTarget >= 1f) return 1f
        var low = 0f
        var high = 1f
        var u = xTarget
        for (i in 0 until 14) {
            u = (low + high) * 0.5f
            val xVal = cubicCoord(u, p1x, p2x)
            if (xVal < xTarget) low = u else high = u
        }
        return cubicCoord((low + high) * 0.5f, p1y, p2y)
    }

    private fun cubicCoord(t: Float, p1: Float, p2: Float): Float {
        val omt = 1f - t
        return 3f * omt * omt * t * p1 + 3f * omt * t * t * p2 + t * t * t
    }

    private fun bounceOut(x: Float): Float {
        val n1 = 7.5625f
        val d1 = 2.75f
        return when {
            x < 1f / d1 -> n1 * x * x
            x < 2f / d1 -> {
                val k = x - 1.5f / d1
                n1 * k * k + 0.75f
            }
            x < 2.5f / d1 -> {
                val k = x - 2.25f / d1
                n1 * k * k + 0.9375f
            }
            else -> {
                val k = x - 2.625f / d1
                n1 * k * k + 0.984375f
            }
        }
    }

    private fun elasticOut(x: Float): Float {
        if (x <= 0f) return 0f
        if (x >= 1f) return 1f
        val c4 = (2f * PI.toFloat()) / 3f
        return 2f.pow(-10f * x) * sin((x * 10f - 0.75f) * c4) + 1f
    }

    private fun lerpFloat(a: Float, b: Float, t: Float): Float = a + (b - a) * t

    private fun Keyframe.toTransform(): EvaluatedTransform = EvaluatedTransform(
        posX = posX,
        posY = posY,
        scale = scale,
        scaleX = scaleX,
        scaleY = scaleY,
        rotation = rotation,
        opacity = opacity,
        colorHex = colorHex,
        rotX = rotX,
        rotY = rotY,
        depthZ = depthZ,
        fov = fov
    )
}
