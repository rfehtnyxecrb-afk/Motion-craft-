package com.example.engine

import com.example.model.EffectSection
import java.util.Locale

data class EffectDefinition(
    val id: String,
    val section: EffectSection,
    val group: String,
    val family: String,
    val variant: String,
    val name: String,
    val number: String,
    val description: String,
    val defaultIntensity: Float = 0.75f,
    val defaultSpeed: Float = 1.0f,
    val defaultExtrusionDepth: Float = 20f,
    val supportsExtrusion: Boolean = false,
    val isStaticPreview: Boolean = false
)

object EffectsCatalog {

    private data class GroupSpec(
        val group: String,
        val families: List<String>,
        val variants: List<String>
    )

    private val standardVariants = listOf("Soft", "Snappy", "Bold", "Elastic", "Cinematic")
    private val cameraVariants = listOf("Slow", "Fast", "Wide", "Close", "Tilted")
    private val transitionVariants = listOf("Left", "Right", "Up", "Down", "Center")

    private val textSpecs = listOf(
        GroupSpec("In", listOf("Fade", "Slide", "Bounce", "Type on", "Blur", "Pop", "Rise", "Flip"), standardVariants),
        GroupSpec("Out", listOf("Fade", "Slide", "Shrink", "Dissolve", "Blur", "Drop", "Fly", "Fold"), standardVariants),
        GroupSpec("Emphasis", listOf("Pulse", "Glow", "Shake", "Wobble", "Highlight", "Underline", "Flash", "Swell"), standardVariants),
        GroupSpec("Loop", listOf("Wave", "Float", "Spin", "Breathe", "Flicker", "Swing", "Orbit", "Ticker"), standardVariants),
        GroupSpec("Kinetic", listOf("Split", "Scatter", "Stack", "Word zoom", "Typewriter", "Glitch", "Roll", "Stretch"), standardVariants)
    )

    private val threeDSpecs = listOf(
        GroupSpec("Convert", listOf("Raster Extrude", "Extrude", "Bevel", "Inflate", "Fold", "Lathe", "Emboss", "Hollow"), standardVariants),
        GroupSpec("Motion", listOf("Spin", "Tumble", "Flip", "Swing", "Hover", "Roll", "Orbit", "Drop"), standardVariants),
        GroupSpec("Material", listOf("Metal", "Glass", "Neon", "Gold", "Chrome", "Plastic", "Marble", "Holo"), standardVariants),
        GroupSpec("Break", listOf("Shatter", "Crumble", "Explode", "Melt", "Slice", "Dissolve", "Fragment", "Burst"), standardVariants),
        GroupSpec("Light", listOf("Rim light", "Spotlight", "Sweep", "Glow edge", "Shadow", "Reflect", "Sunrise", "Strobe"), standardVariants)
    )

    private val videoSpecs = listOf(
        GroupSpec("Look", listOf("Bloom", "Glow", "Vignette", "Grain", "Haze", "Halation", "Sharpen", "Duotone"), standardVariants),
        GroupSpec("Blur", listOf("Depth blur", "Radial", "Zoom blur", "Motion blur", "Tilt shift", "Gaussian", "Lens", "Ghost"), standardVariants),
        GroupSpec("Particles", listOf("Sparks", "Smoke", "Dust", "Stars", "Bubbles", "Snow", "Embers", "Confetti"), standardVariants),
        GroupSpec("Glitch", listOf("RGB split", "Scanlines", "Pixelate", "Datamosh", "Static", "VHS", "Jitter", "Tear"), standardVariants),
        GroupSpec("Motion", listOf("Speed ramp", "Trails", "Echo", "Freeze", "Shake", "Parallax", "Zoom punch", "Rewind"), standardVariants)
    )

    private val cameraSpecs = listOf(
        GroupSpec("Orbit", listOf("Full orbit", "Half orbit", "Spiral in", "Spiral out", "Arc", "Pendulum", "Around target", "Figure eight"), cameraVariants),
        GroupSpec("Dolly", listOf("Push in", "Pull out", "Dolly zoom", "Track left", "Track right", "Slide", "Glide", "Creep"), cameraVariants),
        GroupSpec("Crane", listOf("Crane up", "Crane down", "Rise", "Descend", "Boom", "Jib", "Lift", "Drop"), cameraVariants),
        GroupSpec("Fly", listOf("Fly-through", "Flyover", "Dive", "Swoop", "Zip", "Weave", "Tunnel", "Corridor"), cameraVariants),
        GroupSpec("Handheld", listOf("Handheld", "Shake", "Whip pan", "Tilt", "Roll", "Rack focus", "Breathing", "Impact"), cameraVariants)
    )

    private val transitionSpecs = listOf(
        GroupSpec("Basic", listOf("Fade", "Slide", "Push", "Wipe", "Zoom", "Dissolve", "Blur", "Flash"), transitionVariants),
        GroupSpec("3D", listOf("Cube", "Page curl", "Sphere", "Flip", "Gate", "Fold", "Rotate", "Door"), transitionVariants),
        GroupSpec("Camera", listOf("Whip pan", "Zoom through", "Orbit cut", "Dolly cut", "Spin", "Swoosh", "Tilt", "Warp"), transitionVariants),
        GroupSpec("Glitch", listOf("Glitch", "Pixel", "Static", "RGB", "Scan", "Tear", "VHS", "Jitter"), transitionVariants),
        GroupSpec("Shapes", listOf("Circle", "Diamond", "Stripes", "Stars", "Hex", "Heart", "Blinds", "Ink"), transitionVariants)
    )

    val allEffects: List<EffectDefinition> by lazy {
        buildList(1000) {
            addAll(generateSection(EffectSection.TEXT, "txt", textSpecs))
            addAll(generateSection(EffectSection.THREE_D, "3d", threeDSpecs))
            addAll(generateSection(EffectSection.VIDEO, "vid", videoSpecs))
            addAll(generateSection(EffectSection.CAMERA, "cam", cameraSpecs))
            addAll(generateSection(EffectSection.TRANSITIONS, "trn", transitionSpecs))
        }
    }

    private val byIdMap: Map<String, EffectDefinition> by lazy {
        allEffects.associateBy { it.id }
    }

    private fun generateSection(
        section: EffectSection,
        prefix: String,
        specs: List<GroupSpec>
    ): List<EffectDefinition> {
        val result = ArrayList<EffectDefinition>(200)
        var counter = 1
        for (spec in specs) {
            for (family in spec.families) {
                for (variant in spec.variants) {
                    val slugGroup = spec.group.slug()
                    val slugFam = family.slug()
                    val slugVar = variant.slug()
                    val id = "${prefix}_${slugGroup}_${slugFam}_${slugVar}"
                    val numStr = String.format(Locale.US, "%03d", counter++)

                    val speed = when (variant) {
                        "Fast", "Snappy" -> 1.65f
                        "Slow", "Soft" -> 0.65f
                        "Cinematic" -> 0.8f
                        "Elastic", "Bold" -> 1.25f
                        else -> 1.0f
                    }
                    val intensity = when (variant) {
                        "Bold", "Close" -> 0.95f
                        "Soft", "Wide" -> 0.55f
                        else -> 0.78f
                    }
                    val isRasterExtrude = section == EffectSection.THREE_D && family == "Raster Extrude"
                    val is3DConvertOrAll = section == EffectSection.THREE_D
                    val desc = if (isRasterExtrude) {
                        "Renders a faux-3D raster extrusion of the layer based on the opaque and transparent pixels within the layer."
                    } else {
                        "${spec.group} · $family ($variant)"
                    }

                    result.add(
                        EffectDefinition(
                            id = id,
                            section = section,
                            group = spec.group,
                            family = family,
                            variant = variant,
                            name = "$family · $variant",
                            number = numStr,
                            description = desc,
                            defaultIntensity = intensity,
                            defaultSpeed = speed,
                            defaultExtrusionDepth = if (isRasterExtrude) 24f else if (is3DConvertOrAll) 18f else 0f,
                            supportsExtrusion = is3DConvertOrAll,
                            isStaticPreview = isRasterExtrude
                        )
                    )
                }
            }
        }
        return result
    }

    fun groupsForSection(section: EffectSection): List<String> = when (section) {
        EffectSection.TEXT -> textSpecs.map { it.group }
        EffectSection.THREE_D -> threeDSpecs.map { it.group }
        EffectSection.VIDEO -> videoSpecs.map { it.group }
        EffectSection.CAMERA -> cameraSpecs.map { it.group }
        EffectSection.TRANSITIONS -> transitionSpecs.map { it.group }
    }

    fun bySection(section: EffectSection): List<EffectDefinition> =
        allEffects.filter { it.section == section }

    fun bySectionAndGroup(section: EffectSection, group: String): List<EffectDefinition> =
        allEffects.filter { it.section == section && it.group == group }

    fun findById(id: String): EffectDefinition? {
        byIdMap[id]?.let { return it }
        // Legacy ID fallback mapping
        val legacyMapped = when (id) {
            "3d_make_3d" -> "3d_convert_raster_extrude_soft"
            "cam_dolly_in" -> "cam_dolly_push_in_slow"
            "cam_orbit" -> "cam_orbit_full_orbit_slow"
            "txt_wave" -> "txt_loop_wave_soft"
            "vid_vignette" -> "vid_look_vignette_soft"
            "trn_dissolve" -> "trn_basic_dissolve_center"
            else -> null
        }
        return legacyMapped?.let { byIdMap[it] }
    }

    private fun String.slug(): String =
        lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), "_").trim('_')
}
