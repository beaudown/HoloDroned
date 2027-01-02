package com.holodroned.app.render

import android.opengl.Matrix
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.Material
import com.google.android.filament.MaterialInstance
import com.google.android.filament.Scene
import com.google.android.filament.gltfio.AssetLoader
import com.google.android.filament.gltfio.FilamentAsset
import com.google.android.filament.gltfio.ResourceLoader
import com.holodroned.app.core.DanceStyle
import com.holodroned.app.core.Pose
import java.nio.ByteBuffer
import kotlin.math.max

enum class BodyStyle(val label: String) {
    CHIBI("Chibi"),
    ADULT("Adult"),
    BOXY("Boxy")
}

enum class SkinStyle(val label: String) {
    HOLO("Holo"),
    NATURAL("Natural"),
    ANDROIDY("Androidy"),
    ABSTRACT("Art")
}

enum class CastMember(
    val displayName: String,
    val defaultDance: DanceStyle,
    val voicePitch: Float,
    val bodyRgb: FloatArray,
    val accentRgb: FloatArray,
    val isNew: Boolean = false
) {
    PIM("Pim (Robot)", DanceStyle.ROBOT, 1.25f, floatArrayOf(0.86f, 0.91f, 0.98f), floatArrayOf(0.0f, 0.92f, 1.0f)),
    JUNI("Juni (Fox)", DanceStyle.BOUNCE, 1.10f, floatArrayOf(0.95f, 0.46f, 0.22f), floatArrayOf(1.0f, 0.86f, 0.52f)),
    MOSSY("Mossy (Sprite)", DanceStyle.SWAY, 0.90f, floatArrayOf(0.28f, 0.72f, 0.42f), floatArrayOf(0.56f, 1.0f, 0.48f)),
    ODETTE("Odette (Dancer)", DanceStyle.SPIN, 1.35f, floatArrayOf(0.97f, 0.68f, 0.82f), floatArrayOf(1.0f, 0.86f, 0.98f)),
    COSMO("Cosmo (Astro)", DanceStyle.FLOAT, 1.00f, floatArrayOf(0.93f, 0.96f, 1.00f), floatArrayOf(1.0f, 0.52f, 0.16f)),
    TUCK("Tuck (Penguin)", DanceStyle.BOUNCE, 1.50f, floatArrayOf(0.16f, 0.21f, 0.32f), floatArrayOf(1.0f, 0.66f, 0.16f)),
    KUMO("Kumo (Cloud)", DanceStyle.FLOAT, 0.80f, floatArrayOf(0.96f, 0.98f, 1.00f), floatArrayOf(0.42f, 0.84f, 1.0f)),
    LUMEN("Lumen (Lantern)", DanceStyle.SWAY, 1.15f, floatArrayOf(1.00f, 0.78f, 0.34f), floatArrayOf(1.0f, 0.66f, 0.20f)),
    KAIRO("Kairo (Mecha)", DanceStyle.ROBOT, 0.95f, floatArrayOf(0.18f, 0.23f, 0.34f), floatArrayOf(0.12f, 0.82f, 1.0f), isNew = true),
    NYX("Nyx (Cyber Cat)", DanceStyle.SWAY, 1.28f, floatArrayOf(0.22f, 0.16f, 0.32f), floatArrayOf(1.0f, 0.24f, 0.78f), isNew = true),
    SOLA("Sola (Valkyrie)", DanceStyle.FLOAT, 1.18f, floatArrayOf(0.97f, 0.95f, 0.90f), floatArrayOf(1.0f, 0.80f, 0.24f), isNew = true),
    VEX("Vex (Samurai)", DanceStyle.SPIN, 0.88f, floatArrayOf(0.68f, 0.14f, 0.20f), floatArrayOf(1.0f, 0.74f, 0.22f), isNew = true),
    ORION("Orion (Transformer)", DanceStyle.ROBOT, 0.82f, floatArrayOf(0.84f, 0.14f, 0.18f), floatArrayOf(0.14f, 0.62f, 1.0f), isNew = true),
    PIKA("Pika (Spark)", DanceStyle.BOUNCE, 1.48f, floatArrayOf(1.0f, 0.84f, 0.12f), floatArrayOf(1.0f, 0.22f, 0.24f), isNew = true),
    BUDDY("Buddy (Androidy)", DanceStyle.BOUNCE, 1.32f, floatArrayOf(0.42f, 0.88f, 0.62f), floatArrayOf(1.0f, 0.94f, 0.56f), isNew = true),
    AURA("Aura (Kinetic Art)", DanceStyle.FLOAT, 1.05f, floatArrayOf(0.92f, 0.86f, 0.74f), floatArrayOf(0.22f, 0.86f, 1.0f), isNew = true),
    PRISM("Prism (Origami Art)", DanceStyle.SPIN, 0.96f, floatArrayOf(0.18f, 0.22f, 0.34f), floatArrayOf(1.0f, 0.42f, 0.68f), isNew = true),
    ATLAS("Atlas (Astro Mech)", DanceStyle.ROBOT, 0.88f, floatArrayOf(0.90f, 0.93f, 0.98f), floatArrayOf(0.16f, 0.52f, 1.0f), isNew = true),
    MOCHI("Mochi (Cloud Fox)", DanceStyle.SWAY, 1.32f, floatArrayOf(0.98f, 0.82f, 0.76f), floatArrayOf(1.0f, 0.46f, 0.58f), isNew = true),
    ZEPH("Zeph (Wind Sprite)", DanceStyle.FLOAT, 1.24f, floatArrayOf(0.56f, 0.94f, 0.88f), floatArrayOf(0.20f, 0.98f, 0.78f), isNew = true)
}

interface StageActor {
    val name: String
    val kind: String
    val rootEntity: Int
    val headHeight: Float
    fun animationNames(): List<String>
    fun playAnimation(clipName: String?, loop: Boolean = true, speed: Float = 1f): Boolean
    fun applyPose(pose: Pose, appearScale: Float, facingRad: Float, dt: Float, offsetX: Float = 0f, offsetZ: Float = 0f)
    fun setVoiceAura(phase: VoicePhase, energy: Float) {}
    fun destroy(engine: Engine, scene: Scene)
}

/**
 * v9.2 Sculpted Multi-Joint Holographic & Abstract-Art Companion:
 * Supports 4 distinct Filament PBR skin finishes (Holo, Natural, Androidy, Art)
 * across CHIBI, ADULT, and BOXY silhouettes plus dedicated Kinetic & Origami Art sculptures.
 */
class ProceduralPuppetActor(
    private val engine: Engine,
    private val scene: Scene,
    private val meshFactory: MeshFactory,
    clayMaterial: Material?,
    val member: CastMember = CastMember.PIM,
    private val baseScale: Float = 0.068f,
    val bodyStyle: BodyStyle = BodyStyle.CHIBI,
    val skinStyle: SkinStyle = SkinStyle.HOLO
) : StageActor {
    override val name: String = member.displayName
    override val kind: String = "puppet_${bodyStyle.name.lowercase()}_${skinStyle.name.lowercase()}"
    override val headHeight: Float = when (bodyStyle) {
        BodyStyle.ADULT -> 1.14f
        BodyStyle.CHIBI -> 0.84f
        BodyStyle.BOXY -> 0.76f
    }

    private val em = EntityManager.get()
    private val tm = engine.transformManager
    private val ownedEntities = mutableListOf<Int>()

    override val rootEntity: Int = createNode()
    private val moverEntity: Int = createNode()
    private val pelvisEntity: Int = createNode()
    private val bodyEntity: Int = createNode()
    private val headEntity: Int = createNode()
    private val armPlusEntity: Int = createNode()
    private val armMinusEntity: Int = createNode()
    private val forearmPlusEntity: Int = createNode()
    private val forearmMinusEntity: Int = createNode()
    private val legPlusEntity: Int = createNode()
    private val legMinusEntity: Int = createNode()
    private val shinPlusEntity: Int = createNode()
    private val shinMinusEntity: Int = createNode()
    private val eyeLeftEntity: Int = createNode()
    private val eyeRightEntity: Int = createNode()
    private val browLeftEntity: Int = createNode()
    private val browRightEntity: Int = createNode()
    private val mouthEntity: Int = createNode()

    private var glowMatInstance: MaterialInstance? = null
    private val mat = FloatArray(16)

    // Style-specific joint anchor metrics
    private val hipY: Float
    private val hipX: Float
    private val upperLegLen: Float
    private val shoulderX: Float
    private val shoulderY: Float
    private val upperArmLen: Float
    private val headPivotY: Float
    private val eyeX: Float
    private val eyeY: Float
    private val eyeZ: Float
    private val browBaseY: Float
    private val mouthY: Float

    init {
        when (bodyStyle) {
            BodyStyle.ADULT -> {
                hipY = 0.45f; hipX = 0.068f; upperLegLen = 0.225f
                shoulderX = 0.148f; shoulderY = 0.375f; upperArmLen = 0.175f
                headPivotY = 0.435f
                eyeX = 0.044f; eyeY = 0.142f; eyeZ = 0.104f
                browBaseY = 0.175f; mouthY = 0.092f
            }
            BodyStyle.CHIBI -> {
                hipY = 0.25f; hipX = 0.062f; upperLegLen = 0.125f
                shoulderX = 0.142f; shoulderY = 0.275f; upperArmLen = 0.128f
                headPivotY = 0.335f
                eyeX = 0.064f; eyeY = 0.190f; eyeZ = 0.145f
                browBaseY = 0.236f; mouthY = 0.122f
            }
            BodyStyle.BOXY -> {
                hipY = 0.175f; hipX = 0.086f; upperLegLen = 0.088f
                shoulderX = 0.212f; shoulderY = 0.435f; upperArmLen = 0.118f
                headPivotY = 0.505f
                eyeX = 0.075f; eyeY = 0.235f; eyeZ = 0.180f
                browBaseY = 0.288f; mouthY = 0.156f
            }
        }

        val rootI = tm.getInstance(rootEntity)
        val moverI = tm.getInstance(moverEntity)
        val pelvisI = tm.getInstance(pelvisEntity)
        val bodyI = tm.getInstance(bodyEntity)
        val headI = tm.getInstance(headEntity)

        tm.setParent(moverI, rootI)
        tm.setParent(pelvisI, moverI)
        tm.setParent(bodyI, pelvisI)
        tm.setParent(headI, bodyI)
        tm.setParent(tm.getInstance(armPlusEntity), bodyI)
        tm.setParent(tm.getInstance(armMinusEntity), bodyI)
        tm.setParent(tm.getInstance(forearmPlusEntity), tm.getInstance(armPlusEntity))
        tm.setParent(tm.getInstance(forearmMinusEntity), tm.getInstance(armMinusEntity))
        tm.setParent(tm.getInstance(legPlusEntity), pelvisI)
        tm.setParent(tm.getInstance(legMinusEntity), pelvisI)
        tm.setParent(tm.getInstance(shinPlusEntity), tm.getInstance(legPlusEntity))
        tm.setParent(tm.getInstance(shinMinusEntity), tm.getInstance(legMinusEntity))
        tm.setParent(tm.getInstance(eyeLeftEntity), headI)
        tm.setParent(tm.getInstance(eyeRightEntity), headI)
        tm.setParent(tm.getInstance(browLeftEntity), headI)
        tm.setParent(tm.getInstance(browRightEntity), headI)
        tm.setParent(tm.getInstance(mouthEntity), headI)

        if (clayMaterial != null) {
            val r = member.bodyRgb[0]
            val g = member.bodyRgb[1]
            val b = member.bodyRgb[2]
            val ar = member.accentRgb[0]
            val ag = member.accentRgb[1]
            val ab = member.accentRgb[2]

            val bodyMat: MaterialInstance
            val headMat: MaterialInstance
            val trimMat: MaterialInstance
            val visorMat: MaterialInstance?
            val eyeMat: MaterialInstance
            val mouthMat: MaterialInstance
            val glowMat: MaterialInstance

            when (skinStyle) {
                SkinStyle.HOLO -> {
                    bodyMat = clayMaterial.createInstance().apply {
                        setParameter("baseColor", r, g, b, 1f)
                        setParameter("roughness", 0.21f)
                        setParameter("metallic", 0.26f)
                        setParameter("clearCoat", 0.35f)
                        setParameter("clearCoatRoughness", 0.18f)
                        setParameter("emissiveColor", r * 0.04f, g * 0.04f, b * 0.05f, 0.25f)
                    }
                    headMat = bodyMat
                    trimMat = clayMaterial.createInstance().apply {
                        setParameter("baseColor", r * 0.42f + 0.06f, g * 0.44f + 0.07f, b * 0.50f + 0.10f, 1f)
                        setParameter("roughness", 0.18f)
                        setParameter("metallic", 0.72f)
                        setParameter("clearCoat", 0.20f)
                        setParameter("clearCoatRoughness", 0.22f)
                        setParameter("emissiveColor", 0f, 0f, 0f, 0f)
                    }
                    visorMat = clayMaterial.createInstance().apply {
                        setParameter("baseColor", 0.03f, 0.05f, 0.09f, 1f)
                        setParameter("roughness", 0.05f)
                        setParameter("metallic", 0.80f)
                        setParameter("clearCoat", 1.0f)
                        setParameter("clearCoatRoughness", 0.05f)
                        setParameter("emissiveColor", 0f, 0f, 0f, 0f)
                    }
                    glowMat = clayMaterial.createInstance().apply {
                        setParameter("baseColor", ar, ag, ab, 1f)
                        setParameter("roughness", 0.14f)
                        setParameter("metallic", 0.10f)
                        setParameter("clearCoat", 0.4f)
                        setParameter("clearCoatRoughness", 0.12f)
                        setParameter("emissiveColor", ar, ag, ab, 2.75f)
                    }
                    eyeMat = glowMat
                    mouthMat = glowMat
                }
                SkinStyle.NATURAL -> {
                    // Organic woven matte fabric torso & limbs (softened natural hues, no neon bleed)
                    val nr = r * 0.72f + 0.14f
                    val ng = g * 0.72f + 0.13f
                    val nb = b * 0.70f + 0.12f
                    bodyMat = clayMaterial.createInstance().apply {
                        setParameter("baseColor", nr, ng, nb, 1f)
                        setParameter("roughness", 0.84f)
                        setParameter("metallic", 0.02f)
                        setParameter("clearCoat", 0.0f)
                        setParameter("clearCoatRoughness", 0.6f)
                        setParameter("emissiveColor", 0f, 0f, 0f, 0f)
                    }
                    // Warm natural matte skin tone for the sculpted head
                    headMat = clayMaterial.createInstance().apply {
                        setParameter("baseColor", 0.88f * 0.82f + r * 0.18f, 0.71f * 0.82f + g * 0.18f, 0.59f * 0.82f + b * 0.18f, 1f)
                        setParameter("roughness", 0.68f)
                        setParameter("metallic", 0.0f)
                        setParameter("clearCoat", 0.10f)
                        setParameter("clearCoatRoughness", 0.42f)
                        setParameter("emissiveColor", 0f, 0f, 0f, 0f)
                    }
                    // Brushed warm matte leather / bronze trim
                    trimMat = clayMaterial.createInstance().apply {
                        setParameter("baseColor", 0.24f, 0.22f, 0.20f, 1f)
                        setParameter("roughness", 0.62f)
                        setParameter("metallic", 0.18f)
                        setParameter("clearCoat", 0.05f)
                        setParameter("clearCoatRoughness", 0.5f)
                        setParameter("emissiveColor", 0f, 0f, 0f, 0f)
                    }
                    // No visor mask in Natural skin so the realistic face is visible
                    visorMat = null
                    // Glossy dark espresso eyes with corneal clearcoat catchlight
                    eyeMat = clayMaterial.createInstance().apply {
                        setParameter("baseColor", 0.08f, 0.06f, 0.05f, 1f)
                        setParameter("roughness", 0.08f)
                        setParameter("metallic", 0.05f)
                        setParameter("clearCoat", 1.0f)
                        setParameter("clearCoatRoughness", 0.05f)
                        setParameter("emissiveColor", 0.04f, 0.03f, 0.02f, 0.15f)
                    }
                    // Natural warm coral-rose mouth
                    mouthMat = clayMaterial.createInstance().apply {
                        setParameter("baseColor", 0.76f, 0.36f, 0.34f, 1f)
                        setParameter("roughness", 0.46f)
                        setParameter("metallic", 0.0f)
                        setParameter("clearCoat", 0.25f)
                        setParameter("clearCoatRoughness", 0.30f)
                        setParameter("emissiveColor", 0f, 0f, 0f, 0f)
                    }
                    // Gentle warm accent glow (subtle, never harsh neon)
                    glowMat = clayMaterial.createInstance().apply {
                        setParameter("baseColor", ar * 0.85f + 0.15f, ag * 0.85f + 0.12f, ab * 0.85f + 0.10f, 1f)
                        setParameter("roughness", 0.36f)
                        setParameter("metallic", 0.15f)
                        setParameter("clearCoat", 0.30f)
                        setParameter("clearCoatRoughness", 0.25f)
                        setParameter("emissiveColor", ar, ag, ab, 0.55f)
                    }
                }
                SkinStyle.ANDROIDY -> {
                    // Playful glossy kid-friendly vinyl-toy / friendly-bot lacquer
                    val kr = (r * 0.82f + 0.18f).coerceAtMost(1f)
                    val kg = (g * 0.84f + 0.16f).coerceAtMost(1f)
                    val kb = (b * 0.82f + 0.18f).coerceAtMost(1f)
                    bodyMat = clayMaterial.createInstance().apply {
                        setParameter("baseColor", kr, kg, kb, 1f)
                        setParameter("roughness", 0.18f)
                        setParameter("metallic", 0.04f)
                        setParameter("clearCoat", 1.0f)
                        setParameter("clearCoatRoughness", 0.06f)
                        setParameter("emissiveColor", kr * 0.03f, kg * 0.03f, kb * 0.03f, 0.18f)
                    }
                    headMat = bodyMat
                    // Clean glossy cream-white toy joints & collar
                    trimMat = clayMaterial.createInstance().apply {
                        setParameter("baseColor", 0.94f, 0.96f, 0.99f, 1f)
                        setParameter("roughness", 0.22f)
                        setParameter("metallic", 0.02f)
                        setParameter("clearCoat", 0.92f)
                        setParameter("clearCoatRoughness", 0.08f)
                        setParameter("emissiveColor", 0f, 0f, 0f, 0f)
                    }
                    // Cheerful deep-sky glossy bot screen face
                    visorMat = clayMaterial.createInstance().apply {
                        setParameter("baseColor", 0.06f, 0.14f, 0.28f, 1f)
                        setParameter("roughness", 0.06f)
                        setParameter("metallic", 0.25f)
                        setParameter("clearCoat", 1.0f)
                        setParameter("clearCoatRoughness", 0.04f)
                        setParameter("emissiveColor", 0.02f, 0.06f, 0.14f, 0.30f)
                    }
                    glowMat = clayMaterial.createInstance().apply {
                        setParameter("baseColor", ar * 0.7f + 0.3f, ag * 0.7f + 0.3f, ab * 0.7f + 0.3f, 1f)
                        setParameter("roughness", 0.12f)
                        setParameter("metallic", 0.02f)
                        setParameter("clearCoat", 1.0f)
                        setParameter("clearCoatRoughness", 0.06f)
                        setParameter("emissiveColor", ar * 0.75f + 0.25f, ag * 0.75f + 0.25f, ab * 0.75f + 0.25f, 2.35f)
                    }
                    eyeMat = glowMat
                    mouthMat = glowMat
                }
                SkinStyle.ABSTRACT -> {
                    // Museum-grade sculptural chrome / anodized bronze-obsidian gallery art finish
                    bodyMat = clayMaterial.createInstance().apply {
                        setParameter("baseColor", r * 0.65f + 0.28f, g * 0.65f + 0.28f, b * 0.68f + 0.28f, 1f)
                        setParameter("roughness", 0.08f)
                        setParameter("metallic", 0.94f)
                        setParameter("clearCoat", 1.0f)
                        setParameter("clearCoatRoughness", 0.04f)
                        setParameter("emissiveColor", ar * 0.04f, ag * 0.04f, ab * 0.05f, 0.22f)
                    }
                    headMat = bodyMat
                    trimMat = clayMaterial.createInstance().apply {
                        setParameter("baseColor", 0.12f, 0.11f, 0.14f, 1f)
                        setParameter("roughness", 0.14f)
                        setParameter("metallic", 0.90f)
                        setParameter("clearCoat", 0.85f)
                        setParameter("clearCoatRoughness", 0.08f)
                        setParameter("emissiveColor", 0f, 0f, 0f, 0f)
                    }
                    visorMat = clayMaterial.createInstance().apply {
                        setParameter("baseColor", 0.04f, 0.04f, 0.06f, 1f)
                        setParameter("roughness", 0.04f)
                        setParameter("metallic", 0.96f)
                        setParameter("clearCoat", 1.0f)
                        setParameter("clearCoatRoughness", 0.04f)
                        setParameter("emissiveColor", 0f, 0f, 0f, 0f)
                    }
                    glowMat = clayMaterial.createInstance().apply {
                        setParameter("baseColor", ar, ag, ab, 1f)
                        setParameter("roughness", 0.10f)
                        setParameter("metallic", 0.35f)
                        setParameter("clearCoat", 1.0f)
                        setParameter("clearCoatRoughness", 0.05f)
                        setParameter("emissiveColor", ar, ag, ab, 3.10f)
                    }
                    eyeMat = glowMat
                    mouthMat = glowMat
                }
            }
            glowMatInstance = glowMat

            when (member) {
                CastMember.AURA -> buildKineticArtGeometry(bodyMat, headMat, trimMat, eyeMat, mouthMat, glowMat)
                CastMember.PRISM -> buildOrigamiArtGeometry(bodyMat, headMat, trimMat, eyeMat, mouthMat, glowMat)
                else -> {
                    when (bodyStyle) {
                        BodyStyle.ADULT -> buildAdultGeometry(bodyMat, headMat, trimMat, visorMat, eyeMat, mouthMat, glowMat)
                        BodyStyle.CHIBI -> buildChibiGeometry(bodyMat, headMat, trimMat, visorMat, eyeMat, mouthMat, glowMat)
                        BodyStyle.BOXY -> buildBoxyGeometry(bodyMat, headMat, trimMat, visorMat, eyeMat, mouthMat, glowMat)
                    }
                    attachCharacterSignature(bodyMat, trimMat, glowMat)
                }
            }
        }
    }

    /**
     * Abstract Design Art Companion #1 (Aura):
     * Floating Calder / Bauhaus kinetic art sculpture with nested gyroscopic rings,
     * levitating crystal core, orbiting satellite spheres, and minimalist gallery head-orb.
     */
    private fun buildKineticArtGeometry(
        bodyMat: MaterialInstance,
        headMat: MaterialInstance,
        trimMat: MaterialInstance,
        eyeMat: MaterialInstance,
        mouthMat: MaterialInstance,
        glowMat: MaterialInstance
    ) {
        // Floating pedestal ring at pelvis
        attachMesh(pelvisEntity, trimMat, MeshKind.TORUS, 0f, 0.03f, 0f, 0.22f, 0.22f, 0.22f, rxDeg = 8f)
        attachMesh(pelvisEntity, glowMat, MeshKind.SPHERE, 0f, 0.04f, 0f, 0.065f, 0.065f, 0.065f, castShadows = false)

        // Interlocking kinetic gyro-rings + suspended faceted diamond core at torso
        attachMesh(bodyEntity, glowMat, MeshKind.BLADE, 0f, 0.21f, 0f, 0.14f, 0.24f, 0.14f, castShadows = false)
        attachMesh(bodyEntity, bodyMat, MeshKind.TORUS, 0f, 0.21f, 0f, 0.34f, 0.34f, 0.34f, rxDeg = 68f, rzDeg = 22f)
        attachMesh(bodyEntity, trimMat, MeshKind.TORUS, 0f, 0.21f, 0f, 0.28f, 0.28f, 0.28f, rxDeg = -54f, rzDeg = -34f)
        attachMesh(bodyEntity, glowMat, MeshKind.TORUS, 0f, 0.21f, 0f, 0.40f, 0.40f, 0.40f, rxDeg = 18f, rzDeg = 12f, castShadows = false)

        // Minimalist floating gallery sphere head + tilted halo ring + expressive eyes/mouth
        attachMesh(headEntity, headMat, MeshKind.SPHERE, 0f, eyeY, 0f, 0.24f, 0.24f, 0.24f)
        attachMesh(headEntity, trimMat, MeshKind.TORUS, 0f, eyeY + 0.03f, 0f, 0.33f, 0.33f, 0.33f, rxDeg = 24f, rzDeg = -18f)
        attachMesh(eyeLeftEntity, eyeMat, MeshKind.SPHERE, 0f, 0f, 0f, 0.038f, 0.052f, 0.020f, castShadows = false)
        attachMesh(eyeRightEntity, eyeMat, MeshKind.SPHERE, 0f, 0f, 0f, 0.038f, 0.052f, 0.020f, castShadows = false)
        attachMesh(browLeftEntity, eyeMat, MeshKind.CAPSULE, 0f, 0f, 0f, 0.044f, 0.010f, 0.012f, rzDeg = 90f, castShadows = false)
        attachMesh(browRightEntity, eyeMat, MeshKind.CAPSULE, 0f, 0f, 0f, 0.044f, 0.010f, 0.012f, rzDeg = 90f, castShadows = false)
        attachMesh(mouthEntity, mouthMat, MeshKind.CAPSULE, 0f, 0f, 0f, 0.052f, 0.014f, 0.012f, rzDeg = 90f, castShadows = false)

        // Floating geometric satellite spheres + orbit rings as expressive kinetic arms
        for (sign in floatArrayOf(1f, -1f)) {
            val armE = if (sign > 0f) armPlusEntity else armMinusEntity
            val foreE = if (sign > 0f) forearmPlusEntity else forearmMinusEntity
            attachMesh(armE, bodyMat, MeshKind.SPHERE, sign * 0.04f, -0.02f, 0f, 0.072f, 0.072f, 0.072f)
            attachMesh(armE, glowMat, MeshKind.TORUS, sign * 0.04f, -0.02f, 0f, 0.11f, 0.11f, 0.11f, rxDeg = 72f, castShadows = false)
            attachMesh(foreE, trimMat, MeshKind.BLADE, sign * 0.03f, -0.06f, 0f, 0.055f, 0.11f, 0.055f)
            attachMesh(foreE, glowMat, MeshKind.SPHERE, sign * 0.03f, -0.12f, 0f, 0.048f, 0.048f, 0.048f, castShadows = false)
        }

        // Levitating geometric teardrop counterweights at legs
        for (sign in floatArrayOf(1f, -1f)) {
            val legE = if (sign > 0f) legPlusEntity else legMinusEntity
            val shinE = if (sign > 0f) shinPlusEntity else shinMinusEntity
            attachMesh(legE, bodyMat, MeshKind.SPHERE, 0f, -0.05f, 0f, 0.054f, 0.054f, 0.054f)
            attachMesh(shinE, trimMat, MeshKind.BLADE, 0f, -0.07f, 0f, 0.046f, 0.10f, 0.046f, rxDeg = 180f)
        }
    }

    /**
     * Abstract Design Art Companion #2 (Prism):
     * Architectural origami / modern-art geometric sculpture made of interlocking beveled monoliths,
     * floating crystalline diamond planes, and cantilevered prism wings.
     */
    private fun buildOrigamiArtGeometry(
        bodyMat: MaterialInstance,
        headMat: MaterialInstance,
        trimMat: MaterialInstance,
        eyeMat: MaterialInstance,
        mouthMat: MaterialInstance,
        glowMat: MaterialInstance
    ) {
        // Faceted inverted pyramid pelvis + luminous horizon plane
        attachMesh(pelvisEntity, trimMat, MeshKind.BLADE, 0f, 0.02f, 0f, 0.18f, 0.13f, 0.14f, rxDeg = 180f)
        attachMesh(pelvisEntity, glowMat, MeshKind.ROUNDED_BOX, 0f, 0.06f, 0f, 0.19f, 0.014f, 0.14f, castShadows = false)

        // Stacked cantilevered geometric prism torso + floating origami art-wings
        attachMesh(bodyEntity, bodyMat, MeshKind.BLADE, 0f, 0.21f, 0f, 0.24f, 0.28f, 0.18f)
        attachMesh(bodyEntity, trimMat, MeshKind.ROUNDED_BOX, 0f, 0.22f, 0f, 0.17f, 0.17f, 0.17f, ryDeg = 45f, rzDeg = 45f)
        attachMesh(bodyEntity, glowMat, MeshKind.BLADE, 0f, 0.23f, 0.085f, 0.075f, 0.12f, 0.04f, castShadows = false)
        attachMesh(bodyEntity, bodyMat, MeshKind.BLADE, -0.19f, 0.25f, -0.09f, 0.11f, 0.34f, 0.045f, rxDeg = -14f, rzDeg = 32f)
        attachMesh(bodyEntity, bodyMat, MeshKind.BLADE, 0.19f, 0.25f, -0.09f, 0.11f, 0.34f, 0.045f, rxDeg = -14f, rzDeg = -32f)
        attachMesh(bodyEntity, glowMat, MeshKind.BLADE, -0.24f, 0.16f, -0.11f, 0.06f, 0.22f, 0.03f, rxDeg = -14f, rzDeg = 52f, castShadows = false)
        attachMesh(bodyEntity, glowMat, MeshKind.BLADE, 0.24f, 0.16f, -0.11f, 0.06f, 0.22f, 0.03f, rxDeg = -14f, rzDeg = -52f, castShadows = false)

        // Sculptural faceted prism head + floating crown diamond
        attachMesh(headEntity, headMat, MeshKind.ROUNDED_BOX, 0f, eyeY, 0f, 0.24f, 0.24f, 0.22f, ryDeg = 45f)
        attachMesh(headEntity, glowMat, MeshKind.BLADE, 0f, eyeY + 0.17f, 0f, 0.075f, 0.13f, 0.075f, castShadows = false)
        attachMesh(eyeLeftEntity, eyeMat, MeshKind.BLADE, 0f, 0f, 0f, 0.044f, 0.052f, 0.022f, castShadows = false)
        attachMesh(eyeRightEntity, eyeMat, MeshKind.BLADE, 0f, 0f, 0f, 0.044f, 0.052f, 0.022f, castShadows = false)
        attachMesh(browLeftEntity, eyeMat, MeshKind.BOX, 0f, 0f, 0f, 0.050f, 0.010f, 0.012f, castShadows = false)
        attachMesh(browRightEntity, eyeMat, MeshKind.BOX, 0f, 0f, 0f, 0.050f, 0.010f, 0.012f, castShadows = false)
        attachMesh(mouthEntity, mouthMat, MeshKind.BLADE, 0f, 0f, 0f, 0.058f, 0.018f, 0.014f, rzDeg = 90f, castShadows = false)

        // Geometric faceted shard arms & legs
        for (sign in floatArrayOf(1f, -1f)) {
            val armE = if (sign > 0f) armPlusEntity else armMinusEntity
            val foreE = if (sign > 0f) forearmPlusEntity else forearmMinusEntity
            attachMesh(armE, trimMat, MeshKind.BLADE, sign * 0.02f, -0.04f, 0f, 0.068f, 0.14f, 0.068f)
            attachMesh(foreE, bodyMat, MeshKind.BLADE, sign * 0.02f, -0.06f, 0f, 0.058f, 0.14f, 0.058f, rxDeg = 180f)
            attachMesh(foreE, glowMat, MeshKind.ROUNDED_BOX, sign * 0.02f, -0.12f, 0f, 0.044f, 0.044f, 0.044f, ryDeg = 45f, castShadows = false)
        }
        for (sign in floatArrayOf(1f, -1f)) {
            val legE = if (sign > 0f) legPlusEntity else legMinusEntity
            val shinE = if (sign > 0f) shinPlusEntity else shinMinusEntity
            attachMesh(legE, bodyMat, MeshKind.BLADE, 0f, -0.06f, 0f, 0.072f, 0.14f, 0.072f)
            attachMesh(shinE, trimMat, MeshKind.BLADE, 0f, -0.06f, 0f, 0.062f, 0.13f, 0.062f, rxDeg = 180f)
        }
    }

    private fun buildAdultGeometry(
        bodyMat: MaterialInstance,
        headMat: MaterialInstance,
        trimMat: MaterialInstance,
        visorMat: MaterialInstance?,
        eyeMat: MaterialInstance,
        mouthMat: MaterialInstance,
        glowMat: MaterialInstance
    ) {
        // Sculpted athletic pelvis + glowing belt trim + tapered capsule waist + chest armor + collar ring
        attachMesh(pelvisEntity, trimMat, MeshKind.CAPSULE, 0f, 0.015f, 0f, 0.172f, 0.105f, 0.128f)
        attachMesh(pelvisEntity, glowMat, MeshKind.TORUS, 0f, 0.048f, 0f, 0.155f, 0.12f, 0.122f, castShadows = false)
        attachMesh(bodyEntity, bodyMat, MeshKind.CAPSULE, 0f, 0.15f, 0f, 0.148f, 0.23f, 0.115f)
        attachMesh(bodyEntity, bodyMat, MeshKind.CAPSULE, 0f, 0.29f, 0f, 0.228f, 0.215f, 0.150f)
        attachMesh(bodyEntity, trimMat, MeshKind.TORUS, 0f, 0.392f, 0f, 0.115f, 0.18f, 0.105f)
        attachMesh(bodyEntity, trimMat, MeshKind.CAPSULE, 0f, 0.415f, 0f, 0.068f, 0.075f, 0.068f)
        // Core arc reactor ring + center jewel
        attachMesh(bodyEntity, glowMat, MeshKind.SPHERE, 0f, 0.295f, 0.076f, 0.052f, 0.052f, 0.022f, castShadows = false)
        attachMesh(bodyEntity, trimMat, MeshKind.TORUS, 0f, 0.295f, 0.072f, 0.074f, 0.074f, 0.074f, rxDeg = 90f, castShadows = false)

        // Sculpted jaw-contoured head + optional glossy visor
        attachMesh(headEntity, headMat, MeshKind.CONTOURED_HEAD, 0f, 0.142f, 0f, 0.198f, 0.235f, 0.195f)
        if (visorMat != null) {
            attachMesh(headEntity, visorMat, MeshKind.CONTOURED_HEAD, 0f, 0.142f, 0.050f, 0.162f, 0.128f, 0.105f, castShadows = false)
        }

        // Facial features
        attachMesh(eyeLeftEntity, eyeMat, MeshKind.CAPSULE, 0f, 0f, 0f, 0.030f, 0.048f, 0.018f, castShadows = false)
        attachMesh(eyeRightEntity, eyeMat, MeshKind.CAPSULE, 0f, 0f, 0f, 0.030f, 0.048f, 0.018f, castShadows = false)
        attachMesh(browLeftEntity, eyeMat, MeshKind.CAPSULE, 0f, 0f, 0f, 0.042f, 0.011f, 0.012f, rzDeg = 90f, castShadows = false)
        attachMesh(browRightEntity, eyeMat, MeshKind.CAPSULE, 0f, 0f, 0f, 0.042f, 0.011f, 0.012f, rzDeg = 90f, castShadows = false)
        attachMesh(mouthEntity, mouthMat, MeshKind.CAPSULE, 0f, 0f, 0f, 0.046f, 0.014f, 0.012f, rzDeg = 90f, castShadows = false)

        // Articulated sculpted shoulders, tapered upper arms, forearms, wrist rings & hands
        for (sign in floatArrayOf(1f, -1f)) {
            val armE = if (sign > 0f) armPlusEntity else armMinusEntity
            val foreE = if (sign > 0f) forearmPlusEntity else forearmMinusEntity
            attachMesh(armE, trimMat, MeshKind.CAPSULE, sign * 0.006f, 0.005f, 0f, 0.072f, 0.068f, 0.068f, rzDeg = sign * -18f)
            attachMesh(armE, bodyMat, MeshKind.TAPERED_LIMB, sign * 0.010f, -0.090f, 0f, 0.058f, 0.180f, 0.058f)
            attachMesh(foreE, trimMat, MeshKind.SPHERE, 0f, 0f, 0f, 0.048f, 0.048f, 0.048f)
            attachMesh(foreE, bodyMat, MeshKind.TAPERED_LIMB, 0f, -0.084f, 0f, 0.048f, 0.168f, 0.048f)
            attachMesh(foreE, glowMat, MeshKind.TORUS, 0f, -0.145f, 0f, 0.044f, 0.044f, 0.044f, castShadows = false)
            attachMesh(foreE, headMat, MeshKind.CAPSULE, 0f, -0.175f, 0f, 0.044f, 0.056f, 0.040f)
        }

        // Articulated tapered thighs, knee guards, tapered shins & sleek glowing-sole boots
        for (sign in floatArrayOf(1f, -1f)) {
            val legE = if (sign > 0f) legPlusEntity else legMinusEntity
            val shinE = if (sign > 0f) shinPlusEntity else shinMinusEntity
            attachMesh(legE, bodyMat, MeshKind.TAPERED_LIMB, 0f, -0.112f, 0f, 0.082f, 0.228f, 0.082f)
            attachMesh(shinE, trimMat, MeshKind.CAPSULE, 0f, 0.004f, 0.008f, 0.060f, 0.064f, 0.062f)
            attachMesh(shinE, bodyMat, MeshKind.TAPERED_LIMB, 0f, -0.102f, 0f, 0.064f, 0.208f, 0.066f)
            attachMesh(shinE, trimMat, MeshKind.CAPSULE, 0f, -0.208f, 0.022f, 0.068f, 0.044f, 0.122f)
            attachMesh(shinE, glowMat, MeshKind.ROUNDED_BOX, 0f, -0.228f, 0.022f, 0.064f, 0.011f, 0.114f, castShadows = false)
        }
    }

    private fun buildChibiGeometry(
        bodyMat: MaterialInstance,
        headMat: MaterialInstance,
        trimMat: MaterialInstance,
        visorMat: MaterialInstance?,
        eyeMat: MaterialInstance,
        mouthMat: MaterialInstance,
        glowMat: MaterialInstance
    ) {
        // Sleek sculpted chibi capsule torso + metallic collar + waist ring + glowing core
        attachMesh(pelvisEntity, trimMat, MeshKind.CAPSULE, 0f, 0.012f, 0f, 0.165f, 0.088f, 0.132f)
        attachMesh(bodyEntity, bodyMat, MeshKind.CAPSULE, 0f, 0.158f, 0f, 0.202f, 0.275f, 0.160f)
        attachMesh(bodyEntity, trimMat, MeshKind.TORUS, 0f, 0.305f, 0f, 0.125f, 0.18f, 0.118f)
        attachMesh(bodyEntity, trimMat, MeshKind.CAPSULE, 0f, 0.320f, 0f, 0.086f, 0.048f, 0.086f)
        attachMesh(bodyEntity, glowMat, MeshKind.SPHERE, 0f, 0.195f, 0.082f, 0.062f, 0.062f, 0.026f, castShadows = false)
        attachMesh(bodyEntity, trimMat, MeshKind.TORUS, 0f, 0.195f, 0.078f, 0.086f, 0.086f, 0.086f, rxDeg = 90f, castShadows = false)

        // Expressive contoured oval chibi head + optional curved glossy visor
        attachMesh(headEntity, headMat, MeshKind.CONTOURED_HEAD, 0f, 0.190f, 0f, 0.318f, 0.305f, 0.280f)
        if (visorMat != null) {
            attachMesh(headEntity, visorMat, MeshKind.CONTOURED_HEAD, 0f, 0.190f, 0.074f, 0.248f, 0.172f, 0.130f, castShadows = false)
        }

        attachMesh(eyeLeftEntity, eyeMat, MeshKind.CAPSULE, 0f, 0f, 0f, 0.046f, 0.066f, 0.024f, castShadows = false)
        attachMesh(eyeRightEntity, eyeMat, MeshKind.CAPSULE, 0f, 0f, 0f, 0.046f, 0.066f, 0.024f, castShadows = false)
        attachMesh(browLeftEntity, eyeMat, MeshKind.CAPSULE, 0f, 0f, 0f, 0.056f, 0.013f, 0.015f, rzDeg = 90f, castShadows = false)
        attachMesh(browRightEntity, eyeMat, MeshKind.CAPSULE, 0f, 0f, 0f, 0.056f, 0.013f, 0.015f, rzDeg = 90f, castShadows = false)
        attachMesh(mouthEntity, mouthMat, MeshKind.CAPSULE, 0f, 0f, 0f, 0.064f, 0.019f, 0.016f, rzDeg = 90f, castShadows = false)

        for (sign in floatArrayOf(1f, -1f)) {
            val armE = if (sign > 0f) armPlusEntity else armMinusEntity
            val foreE = if (sign > 0f) forearmPlusEntity else forearmMinusEntity
            attachMesh(armE, trimMat, MeshKind.CAPSULE, 0f, 0f, 0f, 0.072f, 0.070f, 0.070f)
            attachMesh(armE, bodyMat, MeshKind.TAPERED_LIMB, sign * 0.014f, -0.064f, 0f, 0.062f, 0.130f, 0.062f)
            attachMesh(foreE, trimMat, MeshKind.SPHERE, 0f, 0f, 0f, 0.052f, 0.052f, 0.052f)
            attachMesh(foreE, bodyMat, MeshKind.TAPERED_LIMB, 0f, -0.056f, 0f, 0.054f, 0.114f, 0.054f)
            attachMesh(foreE, glowMat, MeshKind.TORUS, 0f, -0.095f, 0f, 0.048f, 0.048f, 0.048f, castShadows = false)
            attachMesh(foreE, headMat, MeshKind.SPHERE, 0f, -0.118f, 0f, 0.056f, 0.056f, 0.056f)
        }

        for (sign in floatArrayOf(1f, -1f)) {
            val legE = if (sign > 0f) legPlusEntity else legMinusEntity
            val shinE = if (sign > 0f) shinPlusEntity else shinMinusEntity
            attachMesh(legE, bodyMat, MeshKind.TAPERED_LIMB, 0f, -0.062f, 0f, 0.074f, 0.128f, 0.074f)
            attachMesh(shinE, trimMat, MeshKind.SPHERE, 0f, 0f, 0f, 0.058f, 0.058f, 0.058f)
            attachMesh(shinE, bodyMat, MeshKind.TAPERED_LIMB, 0f, -0.054f, 0f, 0.064f, 0.110f, 0.064f)
            attachMesh(shinE, trimMat, MeshKind.CAPSULE, 0f, -0.110f, 0.020f, 0.078f, 0.046f, 0.118f)
            attachMesh(shinE, glowMat, MeshKind.ROUNDED_BOX, 0f, -0.130f, 0.020f, 0.072f, 0.011f, 0.108f, castShadows = false)
        }
    }

    private fun buildBoxyGeometry(
        bodyMat: MaterialInstance,
        headMat: MaterialInstance,
        trimMat: MaterialInstance,
        visorMat: MaterialInstance?,
        eyeMat: MaterialInstance,
        mouthMat: MaterialInstance,
        glowMat: MaterialInstance
    ) {
        // Upgraded designer vinyl-toy beveled figurine
        attachMesh(bodyEntity, bodyMat, MeshKind.ROUNDED_BOX, 0f, 0.33f, 0f, 0.33f, 0.32f, 0.24f)
        attachMesh(bodyEntity, trimMat, MeshKind.TORUS, 0f, 0.49f, 0f, 0.16f, 0.20f, 0.16f)
        attachMesh(bodyEntity, glowMat, MeshKind.SPHERE, 0f, 0.35f, 0.118f, 0.090f, 0.090f, 0.035f, castShadows = false)

        attachMesh(headEntity, headMat, MeshKind.ROUNDED_BOX, 0f, 0.21f, 0f, 0.38f, 0.33f, 0.33f)
        if (visorMat != null) {
            attachMesh(headEntity, visorMat, MeshKind.ROUNDED_BOX, 0f, 0.215f, 0.135f, 0.30f, 0.19f, 0.085f, castShadows = false)
        }

        attachMesh(eyeLeftEntity, eyeMat, MeshKind.CAPSULE, 0f, 0f, 0f, 0.058f, 0.074f, 0.026f, castShadows = false)
        attachMesh(eyeRightEntity, eyeMat, MeshKind.CAPSULE, 0f, 0f, 0f, 0.058f, 0.074f, 0.026f, castShadows = false)
        attachMesh(browLeftEntity, eyeMat, MeshKind.ROUNDED_BOX, 0f, 0f, 0f, 0.068f, 0.014f, 0.018f, castShadows = false)
        attachMesh(browRightEntity, eyeMat, MeshKind.ROUNDED_BOX, 0f, 0f, 0f, 0.068f, 0.014f, 0.018f, castShadows = false)
        attachMesh(mouthEntity, mouthMat, MeshKind.ROUNDED_BOX, 0f, 0f, 0f, 0.075f, 0.022f, 0.020f, castShadows = false)

        for (sign in floatArrayOf(1f, -1f)) {
            val armE = if (sign > 0f) armPlusEntity else armMinusEntity
            val foreE = if (sign > 0f) forearmPlusEntity else forearmMinusEntity
            attachMesh(armE, trimMat, MeshKind.SPHERE, sign * 0.01f, 0.01f, 0f, 0.095f, 0.095f, 0.095f)
            attachMesh(armE, bodyMat, MeshKind.ROUNDED_BOX, sign * 0.055f, -0.055f, 0f, 0.088f, 0.115f, 0.088f)
            attachMesh(foreE, bodyMat, MeshKind.ROUNDED_BOX, sign * 0.055f, -0.052f, 0f, 0.082f, 0.105f, 0.082f)
            attachMesh(foreE, headMat, MeshKind.SPHERE, sign * 0.055f, -0.105f, 0f, 0.078f, 0.078f, 0.078f)
        }

        for (sign in floatArrayOf(1f, -1f)) {
            val legE = if (sign > 0f) legPlusEntity else legMinusEntity
            val shinE = if (sign > 0f) shinPlusEntity else shinMinusEntity
            attachMesh(legE, bodyMat, MeshKind.ROUNDED_BOX, 0f, -0.042f, 0f, 0.098f, 0.085f, 0.105f)
            attachMesh(shinE, bodyMat, MeshKind.ROUNDED_BOX, 0f, -0.040f, 0f, 0.092f, 0.080f, 0.100f)
            attachMesh(shinE, trimMat, MeshKind.ROUNDED_BOX, 0f, -0.070f, 0.022f, 0.106f, 0.055f, 0.145f)
        }
    }

    override fun setVoiceAura(phase: VoicePhase, energy: Float) {
        val g = glowMatInstance ?: return
        val intensityScale = if (skinStyle == SkinStyle.NATURAL) 0.38f else 1.0f
        when (phase) {
            VoicePhase.LISTENING -> {
                val r = 0.08f; val gr = 1.0f; val b = 0.72f
                val bloom = (3.2f + energy * 2.4f) * intensityScale
                g.setParameter("baseColor", r, gr, b, 1f)
                g.setParameter("emissiveColor", r, gr, b, bloom)
            }
            VoicePhase.THINKING -> {
                val r = 0.64f; val gr = 0.36f; val b = 1.0f
                val bloom = (3.2f + energy * 1.2f) * intensityScale
                g.setParameter("baseColor", r, gr, b, 1f)
                g.setParameter("emissiveColor", r, gr, b, bloom)
            }
            VoicePhase.SPEAKING -> {
                val r = member.accentRgb[0]; val gr = member.accentRgb[1]; val b = member.accentRgb[2]
                val bloom = (2.9f + energy * 2.4f) * intensityScale
                g.setParameter("baseColor", r, gr, b, 1f)
                g.setParameter("emissiveColor", r, gr, b, bloom)
            }
            VoicePhase.IDLE -> {
                val r = member.accentRgb[0]; val gr = member.accentRgb[1]; val b = member.accentRgb[2]
                val baseBloom = when (skinStyle) {
                    SkinStyle.NATURAL -> 0.55f
                    SkinStyle.ANDROIDY -> 2.35f
                    SkinStyle.ABSTRACT -> 3.10f
                    SkinStyle.HOLO -> 2.75f
                }
                g.setParameter("baseColor", r, gr, b, 1f)
                g.setParameter("emissiveColor", r, gr, b, baseBloom)
            }
        }
    }

    private enum class MeshKind { BOX, ROUNDED_BOX, SPHERE, CYLINDER, TORUS, CAPSULE, TAPERED_LIMB, CONTOURED_HEAD, BLADE }

    private fun attachCharacterSignature(bodyMat: MaterialInstance, trimMat: MaterialInstance, glowMat: MaterialInstance) {
        val hScale = when (bodyStyle) {
            BodyStyle.ADULT -> 0.68f
            BodyStyle.CHIBI -> 0.88f
            BodyStyle.BOXY -> 1.0f
        }
        val headTopY = when (bodyStyle) {
            BodyStyle.ADULT -> 0.262f
            BodyStyle.CHIBI -> 0.342f
            BodyStyle.BOXY -> 0.388f
        }
        val torsoBackZ = when (bodyStyle) {
            BodyStyle.ADULT -> -0.10f
            BodyStyle.CHIBI -> -0.11f
            BodyStyle.BOXY -> -0.16f
        }
        val torsoMidY = when (bodyStyle) {
            BodyStyle.ADULT -> 0.26f
            BodyStyle.CHIBI -> 0.20f
            BodyStyle.BOXY -> 0.34f
        }

        when (member) {
            CastMember.PIM -> {
                // Sleek dual-ear audio pods + holographic antenna beacon
                attachMesh(headEntity, trimMat, MeshKind.CAPSULE, 0f, headTopY + 0.035f * hScale, 0f, 0.022f * hScale, 0.10f * hScale, 0.022f * hScale)
                attachMesh(headEntity, glowMat, MeshKind.SPHERE, 0f, headTopY + 0.095f * hScale, 0f, 0.058f * hScale, 0.058f * hScale, 0.058f * hScale, castShadows = false)
                attachMesh(headEntity, trimMat, MeshKind.CAPSULE, 0.172f * hScale, eyeY, 0f, 0.048f * hScale, 0.095f * hScale, 0.088f * hScale)
                attachMesh(headEntity, trimMat, MeshKind.CAPSULE, -0.172f * hScale, eyeY, 0f, 0.048f * hScale, 0.095f * hScale, 0.088f * hScale)
                attachMesh(headEntity, glowMat, MeshKind.TORUS, 0.194f * hScale, eyeY, 0f, 0.068f * hScale, 0.068f * hScale, 0.068f * hScale, rzDeg = 90f, castShadows = false)
                attachMesh(headEntity, glowMat, MeshKind.TORUS, -0.194f * hScale, eyeY, 0f, 0.068f * hScale, 0.068f * hScale, 0.068f * hScale, rzDeg = 90f, castShadows = false)
            }
            CastMember.JUNI -> {
                // Sculpted pointed fox ears + glowing inner ear + plush curved tail
                attachMesh(headEntity, bodyMat, MeshKind.BLADE, -0.105f * hScale, headTopY + 0.045f * hScale, 0f, 0.090f * hScale, 0.165f * hScale, 0.085f * hScale, rzDeg = 16f)
                attachMesh(headEntity, bodyMat, MeshKind.BLADE, 0.105f * hScale, headTopY + 0.045f * hScale, 0f, 0.090f * hScale, 0.165f * hScale, 0.085f * hScale, rzDeg = -16f)
                attachMesh(headEntity, glowMat, MeshKind.BLADE, -0.105f * hScale, headTopY + 0.040f * hScale, 0.025f * hScale, 0.046f * hScale, 0.095f * hScale, 0.032f * hScale, rzDeg = 16f, castShadows = false)
                attachMesh(headEntity, glowMat, MeshKind.BLADE, 0.105f * hScale, headTopY + 0.040f * hScale, 0.025f * hScale, 0.046f * hScale, 0.095f * hScale, 0.032f * hScale, rzDeg = -16f, castShadows = false)
                attachMesh(bodyEntity, bodyMat, MeshKind.CAPSULE, 0f, torsoMidY - 0.11f, torsoBackZ - 0.05f, 0.115f * hScale, 0.21f * hScale, 0.115f * hScale, rxDeg = -58f)
                attachMesh(bodyEntity, glowMat, MeshKind.SPHERE, 0f, torsoMidY - 0.04f, torsoBackZ - 0.14f, 0.078f * hScale, 0.078f * hScale, 0.078f * hScale, castShadows = false)
            }
            CastMember.MOSSY -> {
                // Sculpted twin botanical leaf-blades + glowing dewdrop sprout
                attachMesh(headEntity, trimMat, MeshKind.CAPSULE, 0f, headTopY + 0.03f * hScale, 0f, 0.022f * hScale, 0.095f * hScale, 0.022f * hScale)
                attachMesh(headEntity, glowMat, MeshKind.BLADE, -0.062f * hScale, headTopY + 0.082f * hScale, 0f, 0.075f * hScale, 0.135f * hScale, 0.055f * hScale, rzDeg = 58f, castShadows = false)
                attachMesh(headEntity, glowMat, MeshKind.BLADE, 0.062f * hScale, headTopY + 0.088f * hScale, 0f, 0.075f * hScale, 0.135f * hScale, 0.055f * hScale, rzDeg = -58f, castShadows = false)
            }
            CastMember.ODETTE -> {
                // Tilted luminescent tiara halo + sculpted ribbon wing accents
                attachMesh(headEntity, glowMat, MeshKind.TORUS, 0f, headTopY + 0.052f * hScale, 0f, 0.29f * hScale, 0.29f * hScale, 0.29f * hScale, rxDeg = -12f, castShadows = false)
                attachMesh(bodyEntity, glowMat, MeshKind.BLADE, -0.14f * hScale, torsoMidY + 0.04f, torsoBackZ - 0.02f, 0.07f * hScale, 0.18f * hScale, 0.04f * hScale, rzDeg = 42f, castShadows = false)
                attachMesh(bodyEntity, glowMat, MeshKind.BLADE, 0.14f * hScale, torsoMidY + 0.04f, torsoBackZ - 0.02f, 0.07f * hScale, 0.18f * hScale, 0.04f * hScale, rzDeg = -42f, castShadows = false)
            }
            CastMember.COSMO -> {
                // Sculpted aerospace jetpack + twin plasma thruster bells
                attachMesh(bodyEntity, trimMat, MeshKind.CAPSULE, -0.052f * hScale, torsoMidY, torsoBackZ - 0.01f, 0.082f * hScale, 0.22f * hScale, 0.082f * hScale)
                attachMesh(bodyEntity, trimMat, MeshKind.CAPSULE, 0.052f * hScale, torsoMidY, torsoBackZ - 0.01f, 0.082f * hScale, 0.22f * hScale, 0.082f * hScale)
                attachMesh(bodyEntity, glowMat, MeshKind.SPHERE, -0.052f * hScale, torsoMidY - 0.125f * hScale, torsoBackZ - 0.01f, 0.058f * hScale, 0.068f * hScale, 0.058f * hScale, castShadows = false)
                attachMesh(bodyEntity, glowMat, MeshKind.SPHERE, 0.052f * hScale, torsoMidY - 0.125f * hScale, torsoBackZ - 0.01f, 0.058f * hScale, 0.068f * hScale, 0.058f * hScale, castShadows = false)
            }
            CastMember.TUCK -> {
                // Sleek sculpted beak + glowing bow-tie + flipper accents
                attachMesh(headEntity, glowMat, MeshKind.BLADE, 0f, mouthY + 0.022f * hScale, eyeZ + 0.025f, 0.065f * hScale, 0.075f * hScale, 0.055f * hScale, rxDeg = 90f, castShadows = false)
                attachMesh(bodyEntity, glowMat, MeshKind.BLADE, -0.042f * hScale, headPivotY - 0.042f, -torsoBackZ - 0.015f, 0.045f * hScale, 0.072f * hScale, 0.028f * hScale, rzDeg = 90f, castShadows = false)
                attachMesh(bodyEntity, glowMat, MeshKind.BLADE, 0.042f * hScale, headPivotY - 0.042f, -torsoBackZ - 0.015f, 0.045f * hScale, 0.072f * hScale, 0.028f * hScale, rzDeg = -90f, castShadows = false)
            }
            CastMember.KUMO -> {
                // Sculpted cumulus cloud crown + floating raindrop halo
                attachMesh(headEntity, bodyMat, MeshKind.SPHERE, -0.088f * hScale, headTopY + 0.022f * hScale, 0f, 0.14f * hScale, 0.115f * hScale, 0.13f * hScale)
                attachMesh(headEntity, bodyMat, MeshKind.SPHERE, 0.0f, headTopY + 0.050f * hScale, 0f, 0.17f * hScale, 0.135f * hScale, 0.15f * hScale)
                attachMesh(headEntity, bodyMat, MeshKind.SPHERE, 0.088f * hScale, headTopY + 0.022f * hScale, 0f, 0.14f * hScale, 0.115f * hScale, 0.13f * hScale)
                attachMesh(headEntity, glowMat, MeshKind.TORUS, 0f, headTopY + 0.03f * hScale, 0f, 0.28f * hScale, 0.28f * hScale, 0.28f * hScale, castShadows = false)
            }
            CastMember.LUMEN -> {
                // Floating crystal flame + concentric sacred rings
                attachMesh(headEntity, glowMat, MeshKind.BLADE, 0f, headTopY + 0.070f * hScale, 0f, 0.095f * hScale, 0.155f * hScale, 0.095f * hScale, castShadows = false)
                attachMesh(headEntity, glowMat, MeshKind.TORUS, 0f, headTopY + 0.050f * hScale, 0f, 0.26f * hScale, 0.26f * hScale, 0.26f * hScale, rxDeg = 18f, castShadows = false)
            }
            CastMember.KAIRO -> {
                // Mecha Striker: Iconic V-crest fin + dual swept cyber-wing thrusters
                attachMesh(headEntity, glowMat, MeshKind.BLADE, -0.068f * hScale, headTopY + 0.032f * hScale, 0.055f * hScale, 0.042f * hScale, 0.17f * hScale, 0.035f * hScale, rzDeg = 54f, castShadows = false)
                attachMesh(headEntity, glowMat, MeshKind.BLADE, 0.068f * hScale, headTopY + 0.032f * hScale, 0.055f * hScale, 0.042f * hScale, 0.17f * hScale, 0.035f * hScale, rzDeg = -54f, castShadows = false)
                attachMesh(bodyEntity, trimMat, MeshKind.BLADE, -0.17f * hScale, torsoMidY + 0.09f, torsoBackZ - 0.03f, 0.08f * hScale, 0.34f * hScale, 0.05f * hScale, rxDeg = -18f, rzDeg = 34f)
                attachMesh(bodyEntity, trimMat, MeshKind.BLADE, 0.17f * hScale, torsoMidY + 0.09f, torsoBackZ - 0.03f, 0.08f * hScale, 0.34f * hScale, 0.05f * hScale, rxDeg = -18f, rzDeg = -34f)
                attachMesh(bodyEntity, glowMat, MeshKind.BLADE, -0.21f * hScale, torsoMidY + 0.02f, torsoBackZ - 0.04f, 0.045f * hScale, 0.24f * hScale, 0.03f * hScale, rxDeg = -18f, rzDeg = 48f, castShadows = false)
                attachMesh(bodyEntity, glowMat, MeshKind.BLADE, 0.21f * hScale, torsoMidY + 0.02f, torsoBackZ - 0.04f, 0.045f * hScale, 0.24f * hScale, 0.03f * hScale, rxDeg = -18f, rzDeg = -48f, castShadows = false)
            }
            CastMember.NYX -> {
                // Cyber Cat: Tall holographic neon cat ears + sleek glowing cheek whisker bars + cyber tail
                attachMesh(headEntity, trimMat, MeshKind.BLADE, -0.11f * hScale, headTopY + 0.048f * hScale, 0.01f, 0.088f * hScale, 0.175f * hScale, 0.072f * hScale, rzDeg = 18f)
                attachMesh(headEntity, trimMat, MeshKind.BLADE, 0.11f * hScale, headTopY + 0.048f * hScale, 0.01f, 0.088f * hScale, 0.175f * hScale, 0.072f * hScale, rzDeg = -18f)
                attachMesh(headEntity, glowMat, MeshKind.BLADE, -0.11f * hScale, headTopY + 0.044f * hScale, 0.028f * hScale, 0.044f * hScale, 0.105f * hScale, 0.028f * hScale, rzDeg = 18f, castShadows = false)
                attachMesh(headEntity, glowMat, MeshKind.BLADE, 0.11f * hScale, headTopY + 0.044f * hScale, 0.028f * hScale, 0.044f * hScale, 0.105f * hScale, 0.028f * hScale, rzDeg = -18f, castShadows = false)
                attachMesh(bodyEntity, trimMat, MeshKind.CAPSULE, 0f, torsoMidY - 0.12f, torsoBackZ - 0.06f, 0.048f * hScale, 0.26f * hScale, 0.048f * hScale, rxDeg = -52f)
                attachMesh(bodyEntity, glowMat, MeshKind.SPHERE, 0f, torsoMidY - 0.02f, torsoBackZ - 0.16f, 0.056f * hScale, 0.056f * hScale, 0.056f * hScale, castShadows = false)
            }
            CastMember.SOLA -> {
                // Celestial Valkyrie: Radiant double halo + twin golden energy feather-wings
                attachMesh(headEntity, glowMat, MeshKind.TORUS, 0f, headTopY + 0.060f * hScale, -0.02f, 0.32f * hScale, 0.32f * hScale, 0.32f * hScale, rxDeg = -22f, castShadows = false)
                attachMesh(bodyEntity, glowMat, MeshKind.BLADE, -0.16f * hScale, torsoMidY + 0.09f, torsoBackZ - 0.02f, 0.085f * hScale, 0.36f * hScale, 0.04f * hScale, rxDeg = -12f, rzDeg = 38f, castShadows = false)
                attachMesh(bodyEntity, glowMat, MeshKind.BLADE, 0.16f * hScale, torsoMidY + 0.09f, torsoBackZ - 0.02f, 0.085f * hScale, 0.36f * hScale, 0.04f * hScale, rxDeg = -12f, rzDeg = -38f, castShadows = false)
                attachMesh(bodyEntity, bodyMat, MeshKind.BLADE, -0.22f * hScale, torsoMidY + 0.01f, torsoBackZ - 0.03f, 0.068f * hScale, 0.26f * hScale, 0.035f * hScale, rxDeg = -12f, rzDeg = 54f)
                attachMesh(bodyEntity, bodyMat, MeshKind.BLADE, 0.22f * hScale, torsoMidY + 0.01f, torsoBackZ - 0.03f, 0.068f * hScale, 0.26f * hScale, 0.035f * hScale, rxDeg = -12f, rzDeg = -54f)
            }
            CastMember.VEX -> {
                // Neo-Ronin Samurai: Gold crescent kabuto crest + horned shoulder pauldrons + back katana scabbard
                attachMesh(headEntity, glowMat, MeshKind.BLADE, -0.082f * hScale, headTopY + 0.052f * hScale, 0.048f * hScale, 0.046f * hScale, 0.19f * hScale, 0.036f * hScale, rzDeg = 38f, castShadows = false)
                attachMesh(headEntity, glowMat, MeshKind.BLADE, 0.082f * hScale, headTopY + 0.052f * hScale, 0.048f * hScale, 0.046f * hScale, 0.19f * hScale, 0.036f * hScale, rzDeg = -38f, castShadows = false)
                attachMesh(headEntity, glowMat, MeshKind.SPHERE, 0f, headTopY + 0.022f * hScale, 0.062f * hScale, 0.052f * hScale, 0.052f * hScale, 0.036f * hScale, castShadows = false)
                attachMesh(armPlusEntity, glowMat, MeshKind.BLADE, 0.025f * hScale, 0.028f * hScale, 0f, 0.078f * hScale, 0.095f * hScale, 0.078f * hScale, rzDeg = -45f, castShadows = false)
                attachMesh(armMinusEntity, glowMat, MeshKind.BLADE, -0.025f * hScale, 0.028f * hScale, 0f, 0.078f * hScale, 0.095f * hScale, 0.078f * hScale, rzDeg = 45f, castShadows = false)
                attachMesh(bodyEntity, trimMat, MeshKind.CAPSULE, 0.02f * hScale, torsoMidY + 0.02f, torsoBackZ - 0.025f, 0.032f * hScale, 0.44f * hScale, 0.032f * hScale, rzDeg = -32f)
                attachMesh(bodyEntity, glowMat, MeshKind.CAPSULE, 0.13f * hScale, torsoMidY + 0.18f, torsoBackZ - 0.025f, 0.038f * hScale, 0.10f * hScale, 0.038f * hScale, rzDeg = -32f, castShadows = false)
            }
            CastMember.ORION -> {
                // Transforming Cyber-Commander: Helmet ear antennae + center crest + twin shoulder smokestacks + dual chest windshield plates
                attachMesh(headEntity, glowMat, MeshKind.BLADE, 0f, headTopY + 0.048f * hScale, 0.04f * hScale, 0.034f * hScale, 0.12f * hScale, 0.085f * hScale, castShadows = false)
                attachMesh(headEntity, trimMat, MeshKind.CAPSULE, -0.155f * hScale, headTopY - 0.02f * hScale, 0f, 0.026f * hScale, 0.165f * hScale, 0.028f * hScale)
                attachMesh(headEntity, trimMat, MeshKind.CAPSULE, 0.155f * hScale, headTopY - 0.02f * hScale, 0f, 0.026f * hScale, 0.165f * hScale, 0.028f * hScale)
                attachMesh(armPlusEntity, trimMat, MeshKind.CYLINDER, 0.032f * hScale, 0.085f * hScale, -0.015f * hScale, 0.032f * hScale, 0.21f * hScale, 0.032f * hScale)
                attachMesh(armMinusEntity, trimMat, MeshKind.CYLINDER, -0.032f * hScale, 0.085f * hScale, -0.015f * hScale, 0.032f * hScale, 0.21f * hScale, 0.032f * hScale)
                attachMesh(bodyEntity, glowMat, MeshKind.ROUNDED_BOX, -0.056f * hScale, torsoMidY + 0.055f, -torsoBackZ - 0.01f, 0.072f * hScale, 0.078f * hScale, 0.025f * hScale, castShadows = false)
                attachMesh(bodyEntity, glowMat, MeshKind.ROUNDED_BOX, 0.056f * hScale, torsoMidY + 0.055f, -torsoBackZ - 0.01f, 0.072f * hScale, 0.078f * hScale, 0.025f * hScale, castShadows = false)
            }
            CastMember.PIKA -> {
                // Electric Pocket-Creature: Tall black-tipped ears + glowing crimson cheek sparks + zigzag lightning-bolt tail
                attachMesh(headEntity, bodyMat, MeshKind.CAPSULE, -0.105f * hScale, headTopY + 0.068f * hScale, 0f, 0.052f * hScale, 0.21f * hScale, 0.048f * hScale, rzDeg = 24f)
                attachMesh(headEntity, bodyMat, MeshKind.CAPSULE, 0.105f * hScale, headTopY + 0.068f * hScale, 0f, 0.052f * hScale, 0.21f * hScale, 0.048f * hScale, rzDeg = -24f)
                attachMesh(headEntity, trimMat, MeshKind.BLADE, -0.142f * hScale, headTopY + 0.148f * hScale, 0f, 0.050f * hScale, 0.085f * hScale, 0.046f * hScale, rzDeg = 24f)
                attachMesh(headEntity, trimMat, MeshKind.BLADE, 0.142f * hScale, headTopY + 0.148f * hScale, 0f, 0.050f * hScale, 0.085f * hScale, 0.046f * hScale, rzDeg = -24f)
                attachMesh(headEntity, glowMat, MeshKind.SPHERE, -eyeX * 1.48f, mouthY + 0.018f * hScale, eyeZ - 0.014f, 0.040f * hScale, 0.036f * hScale, 0.020f * hScale, castShadows = false)
                attachMesh(headEntity, glowMat, MeshKind.SPHERE, eyeX * 1.48f, mouthY + 0.018f * hScale, eyeZ - 0.014f, 0.040f * hScale, 0.036f * hScale, 0.020f * hScale, castShadows = false)
                attachMesh(bodyEntity, bodyMat, MeshKind.ROUNDED_BOX, 0f, torsoMidY - 0.08f, torsoBackZ - 0.04f, 0.028f * hScale, 0.14f * hScale, 0.058f * hScale, rxDeg = -42f)
                attachMesh(bodyEntity, bodyMat, MeshKind.BLADE, 0f, torsoMidY + 0.02f, torsoBackZ - 0.12f, 0.032f * hScale, 0.22f * hScale, 0.105f * hScale, rxDeg = -24f)
            }
            CastMember.BUDDY -> {
                // Kid-friendly Androidy Bot: Twin tilted bobble antennae + chunky rounded headphone ears + cheerful belly badge
                attachMesh(headEntity, bodyMat, MeshKind.CAPSULE, -0.078f * hScale, headTopY + 0.042f * hScale, 0f, 0.024f * hScale, 0.12f * hScale, 0.024f * hScale, rzDeg = 22f)
                attachMesh(headEntity, bodyMat, MeshKind.CAPSULE, 0.078f * hScale, headTopY + 0.042f * hScale, 0f, 0.024f * hScale, 0.12f * hScale, 0.024f * hScale, rzDeg = -22f)
                attachMesh(headEntity, glowMat, MeshKind.SPHERE, -0.105f * hScale, headTopY + 0.098f * hScale, 0f, 0.052f * hScale, 0.052f * hScale, 0.052f * hScale, castShadows = false)
                attachMesh(headEntity, glowMat, MeshKind.SPHERE, 0.105f * hScale, headTopY + 0.098f * hScale, 0f, 0.052f * hScale, 0.052f * hScale, 0.052f * hScale, castShadows = false)
                attachMesh(headEntity, trimMat, MeshKind.SPHERE, -0.175f * hScale, eyeY, 0f, 0.078f * hScale, 0.095f * hScale, 0.082f * hScale)
                attachMesh(headEntity, trimMat, MeshKind.SPHERE, 0.175f * hScale, eyeY, 0f, 0.078f * hScale, 0.095f * hScale, 0.082f * hScale)
            }
            CastMember.ATLAS -> {
                // Orbital Astro-Mech: Swept radar crest + twin cobalt shoulder thrusters + backpack comms fin
                attachMesh(headEntity, glowMat, MeshKind.BLADE, 0f, headTopY + 0.055f * hScale, 0.01f, 0.036f * hScale, 0.145f * hScale, 0.095f * hScale, castShadows = false)
                attachMesh(armPlusEntity, trimMat, MeshKind.ROUNDED_BOX, 0.036f * hScale, 0.045f * hScale, 0f, 0.095f * hScale, 0.085f * hScale, 0.095f * hScale)
                attachMesh(armMinusEntity, trimMat, MeshKind.ROUNDED_BOX, -0.036f * hScale, 0.045f * hScale, 0f, 0.095f * hScale, 0.085f * hScale, 0.095f * hScale)
                attachMesh(bodyEntity, trimMat, MeshKind.ROUNDED_BOX, 0f, torsoMidY + 0.02f, torsoBackZ - 0.025f, 0.18f * hScale, 0.22f * hScale, 0.09f * hScale)
                attachMesh(bodyEntity, glowMat, MeshKind.TORUS, 0f, torsoMidY + 0.02f, torsoBackZ - 0.075f, 0.12f * hScale, 0.12f * hScale, 0.12f * hScale, rxDeg = 90f, castShadows = false)
            }
            CastMember.MOCHI -> {
                // Pastel Cloud Fox: Plush rounded fox ears + fluffy collar puff + oversized cloud tail
                attachMesh(headEntity, bodyMat, MeshKind.CAPSULE, -0.105f * hScale, headTopY + 0.045f * hScale, 0f, 0.072f * hScale, 0.155f * hScale, 0.068f * hScale, rzDeg = 20f)
                attachMesh(headEntity, bodyMat, MeshKind.CAPSULE, 0.105f * hScale, headTopY + 0.045f * hScale, 0f, 0.072f * hScale, 0.155f * hScale, 0.068f * hScale, rzDeg = -20f)
                attachMesh(headEntity, glowMat, MeshKind.SPHERE, -0.105f * hScale, headTopY + 0.042f * hScale, 0.028f * hScale, 0.042f * hScale, 0.062f * hScale, 0.025f * hScale, castShadows = false)
                attachMesh(headEntity, glowMat, MeshKind.SPHERE, 0.105f * hScale, headTopY + 0.042f * hScale, 0.028f * hScale, 0.042f * hScale, 0.062f * hScale, 0.025f * hScale, castShadows = false)
                attachMesh(bodyEntity, bodyMat, MeshKind.SPHERE, 0f, torsoMidY - 0.10f, torsoBackZ - 0.08f, 0.16f * hScale, 0.14f * hScale, 0.16f * hScale)
                attachMesh(bodyEntity, glowMat, MeshKind.SPHERE, 0f, torsoMidY - 0.04f, torsoBackZ - 0.16f, 0.11f * hScale, 0.10f * hScale, 0.11f * hScale, castShadows = false)
            }
            CastMember.ZEPH -> {
                // Mint Wind Sprite: Swept breezy ribbon fins + tilted aero-halo + floating wind-scroll scarf
                attachMesh(headEntity, glowMat, MeshKind.TORUS, 0f, headTopY + 0.055f * hScale, 0f, 0.28f * hScale, 0.28f * hScale, 0.28f * hScale, rxDeg = 22f, rzDeg = -14f, castShadows = false)
                attachMesh(headEntity, bodyMat, MeshKind.BLADE, -0.135f * hScale, headTopY + 0.025f * hScale, -0.02f, 0.055f * hScale, 0.165f * hScale, 0.032f * hScale, rzDeg = 46f)
                attachMesh(headEntity, bodyMat, MeshKind.BLADE, 0.135f * hScale, headTopY + 0.025f * hScale, -0.02f, 0.055f * hScale, 0.165f * hScale, 0.032f * hScale, rzDeg = -46f)
                attachMesh(bodyEntity, glowMat, MeshKind.TORUS, 0f, torsoMidY + 0.06f, 0f, 0.26f * hScale, 0.26f * hScale, 0.26f * hScale, rxDeg = -18f, castShadows = false)
            }
            CastMember.AURA, CastMember.PRISM -> Unit
        }
    }

    private fun createNode(): Int {
        val e = em.create()
        tm.create(e)
        ownedEntities += e
        return e
    }

    private fun attachMesh(
        parent: Int,
        matInst: MaterialInstance,
        kind: MeshKind,
        tx: Float,
        ty: Float,
        tz: Float,
        sx: Float,
        sy: Float,
        sz: Float,
        rxDeg: Float = 0f,
        ryDeg: Float = 0f,
        rzDeg: Float = 0f,
        castShadows: Boolean = true
    ) {
        val e = when (kind) {
            MeshKind.BOX -> meshFactory.createBoxEntity(matInst, castShadows = castShadows)
            MeshKind.ROUNDED_BOX -> meshFactory.createRoundedBoxEntity(matInst, castShadows = castShadows)
            MeshKind.SPHERE -> meshFactory.createSphereEntity(matInst, castShadows = castShadows)
            MeshKind.CYLINDER -> meshFactory.createCylinderEntity(matInst, castShadows = castShadows)
            MeshKind.TORUS -> meshFactory.createTorusEntity(matInst, castShadows = castShadows)
            MeshKind.CAPSULE -> meshFactory.createCapsuleEntity(matInst, castShadows = castShadows)
            MeshKind.TAPERED_LIMB -> meshFactory.createTaperedLimbEntity(matInst, castShadows = castShadows)
            MeshKind.CONTOURED_HEAD -> meshFactory.createContouredHeadEntity(matInst, castShadows = castShadows)
            MeshKind.BLADE -> meshFactory.createBladeEntity(matInst, castShadows = castShadows)
        }
        ownedEntities += e
        tm.setParent(tm.getInstance(e), tm.getInstance(parent))
        Matrix.setIdentityM(mat, 0)
        Matrix.translateM(mat, 0, tx, ty, tz)
        if (ryDeg != 0f) Matrix.rotateM(mat, 0, ryDeg, 0f, 1f, 0f)
        if (rxDeg != 0f) Matrix.rotateM(mat, 0, rxDeg, 1f, 0f, 0f)
        if (rzDeg != 0f) Matrix.rotateM(mat, 0, rzDeg, 0f, 0f, 1f)
        Matrix.scaleM(mat, 0, sx, sy, sz)
        tm.setTransform(tm.getInstance(e), mat)
        scene.addEntity(e)
    }

    override fun animationNames(): List<String> = listOf("wave", "giggle", "cheer", "offer", "appear", "nap")
    override fun playAnimation(clipName: String?, loop: Boolean, speed: Float): Boolean = true

    override fun applyPose(pose: Pose, appearScale: Float, facingRad: Float, dt: Float, offsetX: Float, offsetZ: Float) {
        val styleScale = when (bodyStyle) {
            BodyStyle.ADULT -> baseScale * 0.90f
            BodyStyle.CHIBI -> baseScale * 1.02f
            BodyStyle.BOXY -> baseScale
        }
        val s = styleScale * max(0.001f, appearScale)
        setTrs(rootEntity, offsetX * baseScale, 0f, offsetZ * baseScale, 0f, facingRad, 0f, s, s, s)
        setTrs(moverEntity, pose.hipShift, pose.hop + pose.floatY, 0f, 0f, pose.spin, 0f, 1f, 1f, 1f)
        val pelvisBaseY = if (bodyStyle == BodyStyle.BOXY) 0f else hipY
        setTrs(pelvisEntity, 0f, pelvisBaseY + pose.bob, 0f, 0f, pose.pelvisYaw, pose.pelvisTilt, 1f, 1f, 1f)
        setTrs(bodyEntity, 0f, 0f, 0f, pose.lean, pose.twist, pose.roll,
            1f + pose.squash * 0.42f, 1f - pose.squash * 0.80f, 1f + pose.squash * 0.42f)
        setTrs(headEntity, 0f, headPivotY, 0f, pose.headPitch, pose.headYaw, pose.headRoll, 1f, 1f, 1f)

        // Articulated arms + elbows
        setTrs(armPlusEntity, shoulderX, shoulderY, 0f, pose.swingPlus, 0f, pose.armPlus, 1f, 1f, 1f)
        setTrs(forearmPlusEntity, 0f, -upperArmLen, 0f, -pose.elbowPlus, 0f, 0f, 1f, 1f, 1f)
        setTrs(armMinusEntity, -shoulderX, shoulderY, 0f, pose.swingMinus, 0f, -pose.armMinus, 1f, 1f, 1f)
        setTrs(forearmMinusEntity, 0f, -upperArmLen, 0f, -pose.elbowMinus, 0f, 0f, 1f, 1f, 1f)

        // Articulated legs + knees
        val legAttachY = if (bodyStyle == BodyStyle.BOXY) hipY else 0f
        setTrs(legPlusEntity, hipX, legAttachY, 0f, pose.legPlus, 0f, 0f, 1f, 1f, 1f)
        setTrs(shinPlusEntity, 0f, -upperLegLen, 0f, pose.kneePlus, 0f, 0f, 1f, 1f, 1f)
        setTrs(legMinusEntity, -hipX, legAttachY, 0f, -pose.legMinus, 0f, 0f, 1f, 1f, 1f)
        setTrs(shinMinusEntity, 0f, -upperLegLen, 0f, pose.kneeMinus, 0f, 0f, 1f, 1f, 1f)

        val eyeLeftSy = max(0.08f, pose.eyeLeftOpen)
        val eyeRightSy = max(0.08f, pose.eyeRightOpen)
        val gazeDx = pose.eyeGazeX * (eyeX * 0.28f)
        val gazeDy = pose.eyeGazeY * (eyeX * 0.18f)
        val naturalEyeOffsetZ = if (skinStyle == SkinStyle.NATURAL && member != CastMember.AURA && member != CastMember.PRISM) -0.008f else 0f
        setTrs(eyeLeftEntity, -eyeX + gazeDx, eyeY + gazeDy, eyeZ + naturalEyeOffsetZ, 0f, 0f, 0f, 1f, eyeLeftSy, 1f)
        setTrs(eyeRightEntity, eyeX + gazeDx, eyeY + gazeDy, eyeZ + naturalEyeOffsetZ, 0f, 0f, 0f, 1f, eyeRightSy, 1f)

        setTrs(browLeftEntity, -eyeX + gazeDx * 0.4f, browBaseY + pose.browLeftLift, eyeZ + 0.002f + naturalEyeOffsetZ, 0f, 0f, pose.browLeftTilt, 1f, 1f, 1f)
        setTrs(browRightEntity, eyeX + gazeDx * 0.4f, browBaseY + pose.browRightLift, eyeZ + 0.002f + naturalEyeOffsetZ, 0f, 0f, -pose.browRightTilt, 1f, 1f, 1f)

        val mouthSx = 0.85f + pose.smile * 0.45f + pose.talkOpen * 0.45f
        val mouthSy = 0.55f + pose.smile * 0.30f + pose.talkOpen * 1.95f
        setTrs(mouthEntity, 0f, mouthY + pose.smile * 0.006f, eyeZ - 0.002f + naturalEyeOffsetZ, 0f, 0f, 0f, mouthSx, mouthSy, 1f)
    }

    private fun setTrs(e: Int, tx: Float, ty: Float, tz: Float, rx: Float, ry: Float, rz: Float, sx: Float, sy: Float, sz: Float) {
        Matrix.setIdentityM(mat, 0)
        Matrix.translateM(mat, 0, tx, ty, tz)
        Matrix.rotateM(mat, 0, Math.toDegrees(ry.toDouble()).toFloat(), 0f, 1f, 0f)
        Matrix.rotateM(mat, 0, Math.toDegrees(rx.toDouble()).toFloat(), 1f, 0f, 0f)
        Matrix.rotateM(mat, 0, Math.toDegrees(rz.toDouble()).toFloat(), 0f, 0f, 1f)
        Matrix.scaleM(mat, 0, sx, sy, sz)
        tm.setTransform(tm.getInstance(e), mat)
    }

    override fun destroy(engine: Engine, scene: Scene) {
        ownedEntities.reversed().forEach {
            scene.removeEntities(intArrayOf(it))
            engine.destroyEntity(it)
            em.destroy(it)
        }
        ownedEntities.clear()
    }
}

class GltfModelActor(
    private val engine: Engine,
    private val assetLoader: AssetLoader,
    private val resourceLoader: ResourceLoader,
    private val scene: Scene,
    override val name: String,
    glbBytes: ByteBuffer,
    private val targetHeightMeters: Float = 0.068f
) : StageActor {
    override val kind: String = "glb"
    override val headHeight: Float = 0.74f

    private val em = EntityManager.get()
    private val tm = engine.transformManager
    override val rootEntity: Int = em.create()
    private val moverEntity: Int = em.create()
    private val bodyEntity: Int = em.create()
    private val asset: FilamentAsset = requireNotNull(assetLoader.createAsset(glbBytes)) { "Invalid GLB/glTF: $name" }

    private val mat = FloatArray(16)
    private var activeClipIndex: Int = if (asset.instance.animator.animationCount > 0) 0 else -1
    private var clipTimeSec: Float = 0f
    private var clipLoop: Boolean = true
    private var clipSpeed: Float = 1f
    private var normalizedScale: Float = 1f

    init {
        resourceLoader.loadResources(asset)
        asset.releaseSourceData()
        scene.addEntities(asset.entities)

        val bb = asset.boundingBox
        val h = (bb.halfExtent[1] * 2f).coerceAtLeast(1e-4f)
        normalizedScale = targetHeightMeters / h

        listOf(rootEntity, moverEntity, bodyEntity).forEach { tm.create(it) }
        tm.setParent(tm.getInstance(moverEntity), tm.getInstance(rootEntity))
        tm.setParent(tm.getInstance(bodyEntity), tm.getInstance(moverEntity))
        tm.setParent(tm.getInstance(asset.root), tm.getInstance(bodyEntity))

        Matrix.setIdentityM(mat, 0)
        Matrix.translateM(mat, 0, -bb.center[0], -(bb.center[1] - bb.halfExtent[1]), -bb.center[2])
        tm.setTransform(tm.getInstance(asset.root), mat)
    }

    override fun animationNames(): List<String> {
        val anim = asset.instance.animator
        return (0 until anim.animationCount).map { anim.getAnimationName(it).ifBlank { "clip_$it" } }
    }

    override fun playAnimation(clipName: String?, loop: Boolean, speed: Float): Boolean {
        val anim = asset.instance.animator
        if (anim.animationCount == 0) return false
        val idx = when {
            clipName == null -> 0
            clipName.toIntOrNull() != null -> clipName.toInt().coerceIn(0, anim.animationCount - 1)
            else -> (0 until anim.animationCount).firstOrNull {
                anim.getAnimationName(it).contains(clipName, ignoreCase = true)
            } ?: return false
        }
        activeClipIndex = idx; clipTimeSec = 0f; clipLoop = loop; clipSpeed = speed
        return true
    }

    override fun applyPose(pose: Pose, appearScale: Float, facingRad: Float, dt: Float, offsetX: Float, offsetZ: Float) {
        val s = normalizedScale * max(0.001f, appearScale)
        Matrix.setIdentityM(mat, 0)
        Matrix.translateM(mat, 0, offsetX * targetHeightMeters, 0f, offsetZ * targetHeightMeters)
        Matrix.rotateM(mat, 0, Math.toDegrees(facingRad.toDouble()).toFloat(), 0f, 1f, 0f)
        Matrix.scaleM(mat, 0, s, s, s)
        tm.setTransform(tm.getInstance(rootEntity), mat)

        Matrix.setIdentityM(mat, 0)
        Matrix.translateM(mat, 0, 0f, (pose.hop + pose.floatY) / normalizedScale * targetHeightMeters, 0f)
        Matrix.rotateM(mat, 0, Math.toDegrees(pose.spin.toDouble()).toFloat(), 0f, 1f, 0f)
        tm.setTransform(tm.getInstance(moverEntity), mat)

        Matrix.setIdentityM(mat, 0)
        Matrix.rotateM(mat, 0, Math.toDegrees(pose.twist.toDouble()).toFloat(), 0f, 1f, 0f)
        Matrix.rotateM(mat, 0, Math.toDegrees(pose.lean.toDouble()).toFloat(), 1f, 0f, 0f)
        Matrix.rotateM(mat, 0, Math.toDegrees(pose.roll.toDouble()).toFloat(), 0f, 0f, 1f)
        Matrix.scaleM(mat, 0, 1f + pose.squash * 0.6f, 1f - pose.squash, 1f + pose.squash * 0.6f)
        tm.setTransform(tm.getInstance(bodyEntity), mat)

        val anim = asset.instance.animator
        if (activeClipIndex in 0 until anim.animationCount) {
            val dur = anim.getAnimationDuration(activeClipIndex).coerceAtLeast(1e-3f)
            clipTimeSec += dt * clipSpeed
            val t = if (clipLoop) clipTimeSec % dur else clipTimeSec.coerceAtMost(dur)
            anim.applyAnimation(activeClipIndex, t)
            anim.updateBoneMatrices()
        }
    }

    override fun destroy(engine: Engine, scene: Scene) {
        scene.removeEntities(asset.entities)
        assetLoader.destroyAsset(asset)
        listOf(bodyEntity, moverEntity, rootEntity).forEach { engine.destroyEntity(it); em.destroy(it) }
    }
}
