package com.example

import com.example.engine.EffectsCatalog
import com.example.engine.FontRegistry
import com.example.engine.KeyframeInterpolator
import com.example.model.EasingType
import com.example.model.EditorLayer
import com.example.model.EffectSection
import com.example.model.Keyframe
import com.example.model.LayerType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MotionCraftCoreTest {

    @Test
    fun keyframeInterpolation_linearAndFov_computesExpectedMidpoints() {
        val layer = EditorLayer(
            name = "Camera 1",
            type = LayerType.CAMERA_3D,
            trackIndex = 0,
            startTimeMs = 0L,
            endTimeMs = 4000L,
            keyframes = listOf(
                Keyframe(timeMs = 0L, posX = 0f, scale = 1.0f, scaleX = 1.0f, scaleY = 1.0f, rotation = 0f, fov = 50f, easing = EasingType.LINEAR),
                Keyframe(timeMs = 2000L, posX = 200f, scale = 2.0f, scaleX = 3.0f, scaleY = 0.5f, rotation = 90f, fov = 80f, easing = EasingType.LINEAR)
            )
        )

        val mid = KeyframeInterpolator.evaluate(layer, 1000L)
        assertEquals(100f, mid.posX, 0.01f)
        assertEquals(1.5f, mid.scale, 0.01f)
        assertEquals(2.0f, mid.scaleX, 0.01f)
        assertEquals(0.75f, mid.scaleY, 0.01f)
        assertEquals(45f, mid.rotation, 0.01f)
        assertEquals(65f, mid.fov, 0.01f)
    }

    @Test
    fun effectsCatalog_hasExactly1000EffectsAcrossFiveSections() {
        assertEquals(1000, EffectsCatalog.allEffects.size)
        for (section in EffectSection.entries) {
            val items = EffectsCatalog.bySection(section)
            assertEquals("Section $section must have 200 effects", 200, items.size)
            val groups = EffectsCatalog.groupsForSection(section)
            assertEquals(5, groups.size)
            for (g in groups) {
                assertEquals(40, EffectsCatalog.bySectionAndGroup(section, g).size)
            }
        }
        val first3D = EffectsCatalog.bySection(EffectSection.THREE_D).first()
        assertEquals("Raster Extrude · Soft", first3D.name)
        assertEquals("001", first3D.number)
        assertTrue(first3D.supportsExtrusion)
        assertTrue(first3D.isStaticPreview)
        assertNotNull(EffectsCatalog.findById("3d_make_3d"))

        val convertEffects = EffectsCatalog.bySectionAndGroup(EffectSection.THREE_D, "Convert")
        assertEquals(40, convertEffects.size)
        assertTrue(convertEffects.all { it.supportsExtrusion })
    }

    @Test
    fun fontRegistry_detectsArabicAndEthiopicScripts() {
        assertTrue(FontRegistry.containsArabic("إبداع الحركة"))
        assertFalse(FontRegistry.containsArabic("Motion Craft"))
        assertTrue(FontRegistry.containsEthiopic("ሰላም ለዓለም"))
        assertFalse(FontRegistry.containsEthiopic("Hello"))
    }

    @Test
    fun graphCurves_bounceOvershootAndCustomBezier_evaluateDistinctCurves() {
        val customLayer = EditorLayer(
            name = "Box",
            type = LayerType.SHAPE,
            trackIndex = 0,
            startTimeMs = 0L,
            endTimeMs = 2000L,
            keyframes = listOf(
                Keyframe(
                    timeMs = 0L,
                    posX = 0f,
                    easing = EasingType.CUSTOM,
                    outHandleX = 0.1f,
                    outHandleY = 0.9f
                ),
                Keyframe(
                    timeMs = 1000L,
                    posX = 100f,
                    easing = EasingType.LINEAR,
                    inHandleX = 0.1f,
                    inHandleY = 0.95f
                )
            )
        )
        val bounceLayer = customLayer.copy(
            keyframes = listOf(
                Keyframe(timeMs = 0L, posX = 0f, easing = EasingType.BOUNCE),
                Keyframe(timeMs = 1000L, posX = 100f, easing = EasingType.LINEAR)
            )
        )
        val overshootLayer = customLayer.copy(
            keyframes = listOf(
                Keyframe(timeMs = 0L, posX = 0f, easing = EasingType.OVERSHOOT),
                Keyframe(timeMs = 1000L, posX = 100f, easing = EasingType.LINEAR)
            )
        )

        val customMid = KeyframeInterpolator.evaluate(customLayer, 500L)
        assertTrue("Custom fast-out bezier should exceed 50 at t=0.5, got ${customMid.posX}", customMid.posX > 65f)

        val bounceMid = KeyframeInterpolator.evaluate(bounceLayer, 500L)
        assertTrue(bounceMid.posX in 0f..105f)

        val overshootLate = KeyframeInterpolator.evaluate(overshootLayer, 750L)
        assertTrue("Overshoot curve should exceed 100 before settling, got ${overshootLate.posX}", overshootLate.posX > 100f)
    }
}
