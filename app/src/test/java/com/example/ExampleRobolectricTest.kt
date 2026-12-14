package com.example

import android.app.Application
import android.content.Context
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.example.ui.MotionCraftViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExampleRobolectricTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `read app name string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Motion Craft", appName)
    }

    @Test
    fun `keyframe button places one diamond per tap at playhead without duplicates`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = MotionCraftViewModel(app)

        var created = false
        vm.createNewProject("Test", includeStarterElement = true) { created = true }
        val start = System.currentTimeMillis()
        while (!created && System.currentTimeMillis() - start < 5000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(20)
        }
        assertTrue(created)

        // Tap Keyframe at 0ms, 2000ms, 4000ms
        vm.seekTo(0L)
        vm.onKeyframeButtonClicked()
        vm.seekTo(2000L)
        vm.onKeyframeButtonClicked()
        // Tapping again at 2000ms should NOT create a duplicate
        vm.onKeyframeButtonClicked()
        vm.seekTo(4000L)
        vm.onKeyframeButtonClicked()

        val layer = vm.currentProject.value!!.layers.first()
        assertEquals(3, layer.keyframes.size)
        assertTrue(vm.isKeyframePanelOpen.value)

        // Tap first diamond -> playhead moves to 0L
        val firstKfId = layer.keyframes.first().id
        vm.selectKeyframeDiamond(layer.id, firstKfId)
        assertEquals(0L, vm.playheadMs.value)
        assertEquals(firstKfId, vm.activeKeyframeId.value)
    }

    @Test
    fun `camera layer, make 3d raster extrude, and context-aware effects routing work`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = MotionCraftViewModel(app)

        var created = false
        vm.createNewProject("Camera 3D Test", includeStarterElement = true) { created = true }
        val start = System.currentTimeMillis()
        while (!created && System.currentTimeMillis() - start < 5000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(20)
        }
        assertTrue(created)

        // Add Camera -> creates exactly one "Camera 1" clip
        vm.add3DCameraLayer()
        val cams = vm.currentProject.value!!.layers.filter { it.type == com.example.model.LayerType.CAMERA_3D }
        assertEquals(1, cams.size)
        assertEquals("Camera 1", cams.first().name)

        // Context-aware Effects when camera selected -> CAMERA section
        vm.prepareEffectsForContext()
        assertEquals(com.example.model.EffectSection.CAMERA, vm.effectsInitialSection.value)

        // Tapping Camera again selects existing instead of adding another
        vm.add3DCameraLayer()
        assertEquals(1, vm.currentProject.value!!.layers.count { it.type == com.example.model.LayerType.CAMERA_3D })

        // Make 3D on shape layer -> creates EFFECT clip with Raster Extrude & opens Effect Settings
        val shapeLayer = vm.currentProject.value!!.layers.first { it.type == com.example.model.LayerType.SHAPE }
        vm.selectLayer(shapeLayer.id)
        vm.make3DQuickAction()
        assertTrue(vm.isEffectSettingsOpen.value)
        val effectClip = vm.currentProject.value!!.layers.firstOrNull { it.type == com.example.model.LayerType.EFFECT }
        assertTrue(effectClip != null && effectClip.name.startsWith("Raster Extrude"))

        // Context-aware Effects when 3D effect clip selected -> THREE_D section
        vm.prepareEffectsForContext()
        assertEquals(com.example.model.EffectSection.THREE_D, vm.effectsInitialSection.value)
    }

    @Test
    fun `layer scale 1 to 1000 percent, edge stretch, undo redo, and reset work`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = MotionCraftViewModel(app)

        var created = false
        vm.createNewProject("Resize Test", includeStarterElement = true) { created = true }
        val start = System.currentTimeMillis()
        while (!created && System.currentTimeMillis() - start < 5000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(20)
        }
        assertTrue(created)

        val shape = vm.currentProject.value!!.layers.first()
        vm.selectLayer(shape.id)

        // Gesture resize & stretch width
        vm.beginLayerTransformGesture()
        vm.applyLayerTransformDelta(
            scaleMultiplier = 2.5f,
            scaleXMultiplier = 1.6f,
            rotationDeltaDeg = 25f
        )
        vm.endLayerTransformGesture()

        val scaled = vm.currentProject.value!!.layers.first()
        assertEquals(2.5f, scaled.baseScale, 0.01f)
        assertEquals(1.6f, scaled.baseScaleX, 0.01f)
        assertEquals(1.0f, scaled.baseScaleY, 0.01f)
        assertEquals(37f, scaled.baseRotation, 0.01f) // 12 + 25
        assertTrue(vm.canUndo.value)

        // Undo & Redo
        vm.undo()
        assertEquals(1.0f, vm.currentProject.value!!.layers.first().baseScale, 0.01f)
        vm.redo()
        assertEquals(2.5f, vm.currentProject.value!!.layers.first().baseScale, 0.01f)

        // Clamping 1% to 1000%
        vm.setSelectedLayerTransform(scale = 20.0f, recordUndo = true)
        assertEquals(10.0f, vm.currentProject.value!!.layers.first().baseScale, 0.001f)
        vm.setSelectedLayerTransform(scale = 0.001f, recordUndo = true)
        assertEquals(0.01f, vm.currentProject.value!!.layers.first().baseScale, 0.001f)

        // Reset restores defaults
        vm.resetSelectedLayerTransform()
        val resetLayer = vm.currentProject.value!!.layers.first()
        assertEquals(1.0f, resetLayer.baseScale, 0.001f)
        assertEquals(1.0f, resetLayer.baseScaleX, 0.001f)
        assertEquals(1.0f, resetLayer.baseScaleY, 0.001f)
        assertEquals(0f, resetLayer.baseRotation, 0.001f)
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun `raster extrude renders transparent PNG logo, shape, and text with 3D rotation and scales properly`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val fontRegistry = com.example.engine.FontRegistry(app)

        // Transparent PNG logo (circle in center, corners transparent)
        val logoBmp = android.graphics.Bitmap.createBitmap(120, 120, android.graphics.Bitmap.Config.ARGB_8888)
        val logoCanvas = android.graphics.Canvas(logoBmp)
        val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.CYAN }
        logoCanvas.drawCircle(60f, 60f, 36f, p)

        val extrudeEffect = com.example.model.AppliedEffect(
            effectId = "3d_convert_raster_extrude_soft",
            extrusionDepth = 22f,
            extrusionAngle = 35f,
            alphaThreshold = 0.25f,
            extrusionQuality = com.example.model.ExtrudeQuality.SMOOTH,
            sideColorHex = 0L, // Auto darkened color
            rotY = 30f
        )

        val imageLayer = com.example.model.EditorLayer(
            id = "logo_layer",
            name = "Logo PNG",
            type = com.example.model.LayerType.IMAGE,
            trackIndex = 0,
            baseScale = 1.4f,
            baseScaleX = 1.2f,
            effects = listOf(extrudeEffect)
        )
        val textLayer = com.example.model.EditorLayer(
            id = "text_layer",
            name = "3D Text",
            type = com.example.model.LayerType.TEXT,
            trackIndex = 1,
            textProps = com.example.model.TextProperties(text = "CRAFT"),
            effects = listOf(extrudeEffect.copy(id = "e2", effectId = "3d_convert_bevel_bold"))
        )
        val project = com.example.model.MotionProject(
            name = "3D Render Test",
            aspectWidth = 540,
            aspectHeight = 540,
            layers = listOf(imageLayer, textLayer)
        )

        val out = android.graphics.Bitmap.createBitmap(540, 540, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(out)
        com.example.engine.FrameCanvasRenderer.drawFrame(
            canvas = canvas,
            width = 540f,
            height = 540f,
            project = project,
            timeMs = 500L,
            fontRegistry = fontRegistry,
            bitmapLookup = { l, _ -> if (l.id == "logo_layer") logoBmp else null }
        )

        // Corner background should stay black (no full-box fill from transparent PNG corners)
        assertEquals(android.graphics.Color.BLACK, out.getPixel(10, 10))
        var nonBlackCount = 0
        var darkenedSidePixels = 0
        for (py in 50 until 490 step 8) {
            for (px in 50 until 490 step 8) {
                val c = out.getPixel(px, py)
                if (c != android.graphics.Color.BLACK) {
                    nonBlackCount++
                    if (c != android.graphics.Color.CYAN && c != android.graphics.Color.WHITE) {
                        darkenedSidePixels++
                    }
                }
            }
        }
        assertTrue("Expected extruded 3D pixels rendered, found $nonBlackCount", nonBlackCount > 20)
        assertTrue("Expected darkened 3D extrusion side shading pixels", darkenedSidePixels > 5)

        // Bounds computation respects scale & stretch
        val bounds = com.example.engine.FrameCanvasRenderer.computeLayerScreenBounds(
            width = 540f,
            height = 540f,
            project = project,
            layer = imageLayer,
            timeMs = 500L,
            fontRegistry = fontRegistry,
            bitmap = logoBmp
        )!!
        assertTrue(bounds.halfWidth > bounds.halfHeight * 1.15f)
    }

    @Test
    fun `3d camera auto-key, target look-at, reset, and graph copy motion work`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = MotionCraftViewModel(app)

        var created = false
        vm.createNewProject("Camera AutoKey Test", includeStarterElement = true) { created = true }
        val start = System.currentTimeMillis()
        while (!created && System.currentTimeMillis() - start < 5000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(20)
        }
        assertTrue(created)

        vm.add3DCameraLayer()
        vm.setCameraAutoKey(true)
        vm.seekTo(1000L)
        vm.updateCameraField("POS_X", 120f)
        vm.seekTo(3000L)
        vm.updateCameraField("POS_X", -80f)
        vm.updateCameraField("TARGET_X", 45f)

        val cam = vm.currentProject.value!!.layers.first { it.type == com.example.model.LayerType.CAMERA_3D }
        assertEquals(2, cam.keyframes.size)
        assertEquals(45f, cam.targetPosX, 0.01f)

        // Graph editor update & copy/paste motion
        vm.selectLayer(cam.id)
        vm.updateLayerKeyframeById(cam.id, cam.keyframes.first().id) {
            it.copy(easing = com.example.model.EasingType.BOUNCE)
        }
        vm.copyMotionFromSelectedLayer()
        assertEquals(2, vm.copiedMotionKeyframes.value.size)

        vm.resetCameraTransform()
        val resetCam = vm.currentProject.value!!.layers.first { it.type == com.example.model.LayerType.CAMERA_3D }
        assertTrue(resetCam.keyframes.isEmpty())
        assertEquals(0f, resetCam.targetPosX, 0.01f)
    }

    @Test
    fun `saved animations export mcanim json and import across projects with conflict handling`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = MotionCraftViewModel(app)

        var created = false
        vm.createNewProject("Project A", includeStarterElement = true) { created = true }
        val start = System.currentTimeMillis()
        while (!created && System.currentTimeMillis() - start < 5000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(20)
        }
        assertTrue(created)

        vm.seekTo(0L)
        vm.onKeyframeButtonClicked()
        vm.seekTo(2000L)
        vm.onKeyframeButtonClicked()
        vm.updateActiveKeyframe { it.copy(posX = 180f, easing = com.example.model.EasingType.OVERSHOOT) }
        vm.saveSelectedLayerAnimation("Logo intro", com.example.model.SavedLibraryCategory.ANIMATIONS)

        val waitStart = System.currentTimeMillis()
        while (vm.savedAnimations.value.none { it.name == "Logo intro" } && System.currentTimeMillis() - waitStart < 3000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(20)
        }
        val saved = vm.savedAnimations.value.first { it.name == "Logo intro" }
        val exportedFile = vm.exportSavedAnimationsToFile(listOf(saved))!!
        assertTrue(exportedFile.exists() && exportedFile.name.endsWith(".mcanim"))
        val rawJson = exportedFile.readText()

        // Duplicate name triggers conflict dialog state -> resolve Keep both
        vm.importMcAnimJsonText(rawJson)
        assertTrue(vm.pendingImportConflict.value != null)
        vm.resolveMcAnimImportConflict(replaceExisting = false)
        val waitImport = System.currentTimeMillis()
        while (vm.recentlyImportedAnimation.value == null && System.currentTimeMillis() - waitImport < 3000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(20)
        }
        assertTrue(vm.recentlyImportedAnimation.value!!.isImported)

        // Apply Fit to clip on another project's layer
        var createdB = false
        vm.createNewProject("Project B", includeStarterElement = true) { createdB = true }
        val waitB = System.currentTimeMillis()
        while (!createdB && System.currentTimeMillis() - waitB < 5000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(20)
        }
        vm.applySavedAnimationToSelectedLayer(saved, fitToClip = true)
        val targetKfs = vm.currentProject.value!!.layers.first().keyframes
        assertEquals(2, targetKfs.size)
        assertEquals(6000L, targetKfs.last().timeMs)
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun `multi-mask Add, Subtract, Invert, and Animate path render cleanly`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = MotionCraftViewModel(app)

        var created = false
        vm.createNewProject("Mask Test", includeStarterElement = true) { created = true }
        val start = System.currentTimeMillis()
        while (!created && System.currentTimeMillis() - start < 5000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(20)
        }
        assertTrue(created)

        val mask1 = vm.addMaskToSelectedLayer(com.example.model.MaskShapeType.RECT)!!
        vm.animateMaskPathAtPlayhead(mask1.id)

        // Add a second Subtract mask in the center to punch a hole out of the center
        val mask2 = vm.addMaskToSelectedLayer(com.example.model.MaskShapeType.CIRCLE)!!
        vm.updateMaskOnSelectedLayer(mask2.id) {
            it.copy(
                mode = com.example.model.MaskBlendMode.SUBTRACT,
                feather = 0f,
                points = com.example.model.defaultMaskPoints(com.example.model.MaskShapeType.CIRCLE).map { p ->
                    p.copy(x = p.x * 0.4f, y = p.y * 0.4f, handleInX = p.handleInX * 0.4f, handleInY = p.handleInY * 0.4f, handleOutX = p.handleOutX * 0.4f, handleOutY = p.handleOutY * 0.4f)
                }
            )
        }

        val maskedLayer = vm.currentProject.value!!.layers.first()
        assertEquals(2, maskedLayer.masks.size)
        assertEquals(1, maskedLayer.masks.first().pathKeyframes.size)

        val out = android.graphics.Bitmap.createBitmap(540, 540, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(out)
        com.example.engine.FrameCanvasRenderer.drawFrame(
            canvas = canvas,
            width = 540f,
            height = 540f,
            project = vm.currentProject.value!!,
            timeMs = 0L,
            fontRegistry = com.example.engine.FontRegistry(app),
            bitmapLookup = { _, _ -> null }
        )

        // Center pixel should be punched out (black) due to Mask 2 Subtract, while outer ring inside Mask 1 has shape color
        assertEquals(android.graphics.Color.BLACK, out.getPixel(270, 270))
        val ringPixel = out.getPixel(330, 270)
        assertTrue("Expected non-black masked layer ring outside hole", ringPixel != android.graphics.Color.BLACK)
    }

    @Test
    fun `dual 2D and 3D workspace isolation, one-tap 3D camera, and Z-cube axis drag work`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = MotionCraftViewModel(app)

        var created = false
        vm.createNewProject("Workspace Isolation", includeStarterElement = true) { created = true }
        val start = System.currentTimeMillis()
        while (!created && System.currentTimeMillis() - start < 5000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(20)
        }
        assertTrue(created)
        assertEquals(false, vm.currentProject.value!!.is3DWorkspace)

        // One-tap 3D Camera automatically switches to 3D workspace, creates Camera 1, and places existing layers at Z=0
        vm.enter3DCameraWorkspaceOneTap()
        val p3d = vm.currentProject.value!!
        assertTrue(p3d.is3DWorkspace)
        val cam3d = p3d.layers.first { it.type == com.example.model.LayerType.CAMERA_3D }
        assertEquals(cam3d.id, vm.selectedLayerId.value)
        val starter = p3d.layers.first { it.type == com.example.model.LayerType.SHAPE }
        assertTrue(starter.inCamera)
        assertEquals(0f, starter.baseDepthZ, 0.01f)

        // Adding a new layer while in 3D marks it as 3D-only
        vm.addShapeLayer(com.example.model.ShapeKind.CIRCLE)
        val addedIn3D = vm.currentProject.value!!.layers.first { it.id == vm.selectedLayerId.value }
        assertTrue(addedIn3D.is3DOnlyLayer)

        // Dragging Z-cube moves the layer along Z depth
        vm.applySelectedLayer3DViewportDrag(addedIn3D.id, "Z", -100f, 50f)
        val movedZ = vm.currentProject.value!!.layers.first { it.id == addedIn3D.id }.baseDepthZ
        assertTrue("Expected Z depth updated by Z-cube drag, got $movedZ", movedZ != 0f)

        // Switching back to 2D keeps 3D camera & 3D layers in project, hides them in 2D, and shows message
        vm.switchWorkspace(to3D = false)
        val p2d = vm.currentProject.value!!
        assertEquals(false, p2d.is3DWorkspace)
        assertTrue(p2d.layers.any { it.type == com.example.model.LayerType.CAMERA_3D })
        assertTrue(p2d.layers.any { it.id == addedIn3D.id && it.is3DOnlyLayer })
        assertEquals("3D camera and 3D layers are hidden in 2D but kept in the project", vm.snackbarMessage.value)

        // 2D bounds should ignore hidden 3D-only layers
        val bounds3DIn2D = com.example.engine.FrameCanvasRenderer.computeLayerScreenBounds(
            width = 540f,
            height = 540f,
            project = p2d,
            layer = addedIn3D,
            timeMs = 0L,
            fontRegistry = com.example.engine.FontRegistry(app),
            bitmap = null
        )
        assertEquals(null, bounds3DIn2D)

        // Switching back to 3D restores them
        vm.switchWorkspace(to3D = true)
        assertTrue(vm.currentProject.value!!.is3DWorkspace)
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun `2D camera zooms cleanly to 150 percent, shakes deterministically, and keeps pinned layers fixed`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = MotionCraftViewModel(app)

        var created = false
        vm.createNewProject("2D Camera Test", includeStarterElement = false) { created = true }
        val start = System.currentTimeMillis()
        while (!created && System.currentTimeMillis() - start < 5000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(20)
        }
        assertTrue(created)

        // Add a title text layer and a pinned corner watermark shape
        vm.addTextLayer(com.example.model.TextProperties(text = "TITLE", fontSizeSp = 48f, colorHex = 0xFFFFFFFF))
        val titleId = vm.selectedLayerId.value!!
        vm.addShapeLayer(com.example.model.ShapeKind.CIRCLE)
        val badgeId = vm.selectedLayerId.value!!
        vm.setSelectedLayerTransform(posX = -320f, posY = -320f, scale = 0.4f, recordUndo = false)
        vm.toggleLayerPinnedIn2DCamera(badgeId)

        // Add 2D Camera, zoom to 150% at 1000ms, add keyframes without duplicates, enable Shake
        val cam2d = vm.addOrSelect2DCameraLayer()!!
        assertEquals(com.example.model.LayerType.CAMERA_2D, cam2d.type)
        vm.seekTo(0L)
        vm.addOrToggleCamera2DKeyframeAtPlayhead()
        vm.seekTo(1000L)
        vm.addOrToggleCamera2DKeyframeAtPlayhead()
        // Calling again at same time should not duplicate
        vm.addOrToggleCamera2DKeyframeAtPlayhead()
        vm.updateCamera2DField("ZOOM", 150f)
        vm.updateCamera2DShake(amount = 0.6f, speed = 1.5f, smoothness = 0.4f)

        val updatedCam = vm.currentProject.value!!.layers.first { it.type == com.example.model.LayerType.CAMERA_2D }
        assertEquals(2, updatedCam.keyframes.size)
        assertEquals(1.5f, updatedCam.keyframes.last().scale, 0.01f)
        assertTrue(vm.currentProject.value!!.layers.first { it.id == badgeId }.pinnedIn2DCamera)
        assertEquals(false, vm.currentProject.value!!.layers.first { it.id == titleId }.pinnedIn2DCamera)

        // Shake produces non-zero deterministic offset
        val pose = com.example.engine.FrameCanvasRenderer.evaluate2DCameraPose(updatedCam, timeMs = 1000L)
        assertTrue(pose.shakeDx != 0f || pose.shakeDy != 0f)

        // Render frame at 150% zoom and confirm title renders crisply near center and pinned badge remains visible
        val out = android.graphics.Bitmap.createBitmap(540, 540, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(out)
        com.example.engine.FrameCanvasRenderer.drawFrame(
            canvas = canvas,
            width = 540f,
            height = 540f,
            project = vm.currentProject.value!!,
            timeMs = 1000L,
            fontRegistry = com.example.engine.FontRegistry(app),
            bitmapLookup = { _, _ -> null }
        )
        var whitePixels = 0
        for (py in 180 until 360 step 4) {
            for (px in 150 until 390 step 4) {
                if (out.getPixel(px, py) != android.graphics.Color.BLACK) whitePixels++
            }
        }
        assertTrue("Expected crisp zoomed title pixels in center frame, got $whitePixels", whitePixels > 10)
    }
}
