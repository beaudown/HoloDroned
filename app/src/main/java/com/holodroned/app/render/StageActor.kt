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

enum class CastMember(
    val displayName: String,
    val defaultDance: DanceStyle,
    val voicePitch: Float,
    val bodyRgb: FloatArray,
    val accentRgb: FloatArray
) {
    PIM("Pim (Robot)", DanceStyle.ROBOT, 1.25f, floatArrayOf(0.84f, 0.89f, 0.96f), floatArrayOf(0.0f, 0.90f, 1.0f)),
    JUNI("Juni (Fox)", DanceStyle.BOUNCE, 1.10f, floatArrayOf(0.94f, 0.44f, 0.20f), floatArrayOf(1.0f, 0.86f, 0.56f)),
    MOSSY("Mossy (Sprite)", DanceStyle.SWAY, 0.90f, floatArrayOf(0.28f, 0.70f, 0.38f), floatArrayOf(0.56f, 1.0f, 0.44f)),
    ODETTE("Odette (Dancer)", DanceStyle.SPIN, 1.35f, floatArrayOf(0.96f, 0.64f, 0.80f), floatArrayOf(1.0f, 0.84f, 0.96f)),
    COSMO("Cosmo (Astro)", DanceStyle.FLOAT, 1.00f, floatArrayOf(0.92f, 0.95f, 1.00f), floatArrayOf(1.0f, 0.50f, 0.14f)),
    TUCK("Tuck (Penguin)", DanceStyle.BOUNCE, 1.50f, floatArrayOf(0.16f, 0.20f, 0.30f), floatArrayOf(1.0f, 0.64f, 0.14f)),
    KUMO("Kumo (Cloud)", DanceStyle.FLOAT, 0.80f, floatArrayOf(0.96f, 0.98f, 1.00f), floatArrayOf(0.42f, 0.82f, 1.0f)),
    LUMEN("Lumen (Lantern)", DanceStyle.SWAY, 1.15f, floatArrayOf(1.00f, 0.76f, 0.32f), floatArrayOf(1.0f, 0.64f, 0.18f))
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
 * High-detail procedural holographic figurine built from beveled boxes, smooth spheres,
 * glossy visor faceplate, articulated glowing eyebrows/eyes/mouth, and custom accessories.
 */
class ProceduralPuppetActor(
    private val engine: Engine,
    private val scene: Scene,
    private val meshFactory: MeshFactory,
    clayMaterial: Material?,
    val member: CastMember = CastMember.PIM,
    private val baseScale: Float = 0.068f
) : StageActor {
    override val name: String = member.displayName
    override val kind: String = "puppet"
    override val headHeight: Float = 0.74f

    private val em = EntityManager.get()
    private val tm = engine.transformManager
    private val ownedEntities = mutableListOf<Int>()

    override val rootEntity: Int = createNode()
    private val moverEntity: Int = createNode()
    private val bodyEntity: Int = createNode()
    private val headEntity: Int = createNode()
    private val armPlusEntity: Int = createNode()
    private val armMinusEntity: Int = createNode()
    private val legPlusEntity: Int = createNode()
    private val legMinusEntity: Int = createNode()
    private val eyeLeftEntity: Int = createNode()
    private val eyeRightEntity: Int = createNode()
    private val browLeftEntity: Int = createNode()
    private val browRightEntity: Int = createNode()
    private val mouthEntity: Int = createNode()

    private var glowMatInstance: MaterialInstance? = null
    private val mat = FloatArray(16)

    init {
        val rootI = tm.getInstance(rootEntity)
        val moverI = tm.getInstance(moverEntity)
        val bodyI = tm.getInstance(bodyEntity)
        val headI = tm.getInstance(headEntity)

        tm.setParent(moverI, rootI)
        tm.setParent(bodyI, moverI)
        tm.setParent(headI, bodyI)
        tm.setParent(tm.getInstance(armPlusEntity), bodyI)
        tm.setParent(tm.getInstance(armMinusEntity), bodyI)
        tm.setParent(tm.getInstance(legPlusEntity), moverI)
        tm.setParent(tm.getInstance(legMinusEntity), moverI)
        tm.setParent(tm.getInstance(eyeLeftEntity), headI)
        tm.setParent(tm.getInstance(eyeRightEntity), headI)
        tm.setParent(tm.getInstance(browLeftEntity), headI)
        tm.setParent(tm.getInstance(browRightEntity), headI)
        tm.setParent(tm.getInstance(mouthEntity), headI)

        if (clayMaterial != null) {
            val bodyMat = clayMaterial.createInstance().apply {
                setParameter("baseColor", member.bodyRgb[0], member.bodyRgb[1], member.bodyRgb[2], 1f)
                setParameter("roughness", 0.28f)
                setParameter("metallic", 0.18f)
                setParameter("emissiveColor", 0f, 0f, 0f, 0f)
            }
            val trimMat = clayMaterial.createInstance().apply {
                setParameter("baseColor", member.bodyRgb[0] * 0.55f, member.bodyRgb[1] * 0.55f, member.bodyRgb[2] * 0.62f, 1f)
                setParameter("roughness", 0.22f)
                setParameter("metallic", 0.55f)
                setParameter("emissiveColor", 0f, 0f, 0f, 0f)
            }
            val visorMat = clayMaterial.createInstance().apply {
                setParameter("baseColor", 0.04f, 0.06f, 0.10f, 1f)
                setParameter("roughness", 0.08f)
                setParameter("metallic", 0.65f)
                setParameter("emissiveColor", 0f, 0f, 0f, 0f)
            }
            val glowMat = clayMaterial.createInstance().apply {
                setParameter("baseColor", member.accentRgb[0], member.accentRgb[1], member.accentRgb[2], 1f)
                setParameter("roughness", 0.18f)
                setParameter("metallic", 0.05f)
                setParameter("emissiveColor", member.accentRgb[0], member.accentRgb[1], member.accentRgb[2], 2.4f)
            }
            glowMatInstance = glowMat

            // Sculpted beveled torso + metallic collar + glowing holographic chest core
            attachMesh(bodyEntity, bodyMat, MeshKind.ROUNDED_BOX, 0f, 0.33f, 0f, 0.33f, 0.32f, 0.24f)
            attachMesh(bodyEntity, trimMat, MeshKind.CYLINDER, 0f, 0.495f, 0f, 0.14f, 0.04f, 0.14f)
            attachMesh(bodyEntity, glowMat, MeshKind.SPHERE, 0f, 0.35f, 0.118f, 0.095f, 0.095f, 0.035f, castShadows = false)

            // Sculpted beveled head + sleek glossy visor face-plate
            attachMesh(headEntity, bodyMat, MeshKind.ROUNDED_BOX, 0f, 0.21f, 0f, 0.38f, 0.33f, 0.33f)
            attachMesh(headEntity, visorMat, MeshKind.ROUNDED_BOX, 0f, 0.215f, 0.135f, 0.30f, 0.19f, 0.085f, castShadows = false)

            // Expressive glowing spherical eyes + articulated holographic eyebrows + mouth bar
            attachMesh(eyeLeftEntity, glowMat, MeshKind.SPHERE, 0f, 0f, 0f, 0.062f, 0.074f, 0.026f, castShadows = false)
            attachMesh(eyeRightEntity, glowMat, MeshKind.SPHERE, 0f, 0f, 0f, 0.062f, 0.074f, 0.026f, castShadows = false)
            attachMesh(browLeftEntity, glowMat, MeshKind.ROUNDED_BOX, 0f, 0f, 0f, 0.068f, 0.014f, 0.018f, castShadows = false)
            attachMesh(browRightEntity, glowMat, MeshKind.ROUNDED_BOX, 0f, 0f, 0f, 0.068f, 0.014f, 0.018f, castShadows = false)
            attachMesh(mouthEntity, glowMat, MeshKind.ROUNDED_BOX, 0f, 0f, 0f, 0.075f, 0.022f, 0.020f, castShadows = false)

            // Articulated spherical shoulder joints + beveled arms + rounded hands
            attachMesh(armPlusEntity, trimMat, MeshKind.SPHERE, 0.01f, 0.01f, 0f, 0.095f, 0.095f, 0.095f)
            attachMesh(armPlusEntity, bodyMat, MeshKind.ROUNDED_BOX, 0.055f, -0.105f, 0f, 0.088f, 0.22f, 0.088f)
            attachMesh(armPlusEntity, trimMat, MeshKind.SPHERE, 0.055f, -0.22f, 0f, 0.078f, 0.078f, 0.078f)

            attachMesh(armMinusEntity, trimMat, MeshKind.SPHERE, -0.01f, 0.01f, 0f, 0.095f, 0.095f, 0.095f)
            attachMesh(armMinusEntity, bodyMat, MeshKind.ROUNDED_BOX, -0.055f, -0.105f, 0f, 0.088f, 0.22f, 0.088f)
            attachMesh(armMinusEntity, trimMat, MeshKind.SPHERE, -0.055f, -0.22f, 0f, 0.078f, 0.078f, 0.078f)

            // Rounded legs + boots
            attachMesh(legPlusEntity, bodyMat, MeshKind.ROUNDED_BOX, 0f, -0.075f, 0f, 0.098f, 0.16f, 0.105f)
            attachMesh(legPlusEntity, trimMat, MeshKind.ROUNDED_BOX, 0f, -0.155f, 0.022f, 0.106f, 0.055f, 0.145f)

            attachMesh(legMinusEntity, bodyMat, MeshKind.ROUNDED_BOX, 0f, -0.075f, 0f, 0.098f, 0.16f, 0.105f)
            attachMesh(legMinusEntity, trimMat, MeshKind.ROUNDED_BOX, 0f, -0.155f, 0.022f, 0.106f, 0.055f, 0.145f)

            // Character-specific signature silhouette accessories
            attachCharacterSignature(bodyMat, trimMat, glowMat)
        }
    }

    override fun setVoiceAura(phase: VoicePhase, energy: Float) {
        val g = glowMatInstance ?: return
        when (phase) {
            VoicePhase.LISTENING -> {
                val r = 0.08f; val gr = 1.0f; val b = 0.72f
                val bloom = 3.2f + energy * 2.4f
                g.setParameter("baseColor", r, gr, b, 1f)
                g.setParameter("emissiveColor", r, gr, b, bloom)
            }
            VoicePhase.THINKING -> {
                val r = 0.64f; val gr = 0.36f; val b = 1.0f
                val bloom = 3.2f + energy * 1.2f
                g.setParameter("baseColor", r, gr, b, 1f)
                g.setParameter("emissiveColor", r, gr, b, bloom)
            }
            VoicePhase.SPEAKING -> {
                val r = member.accentRgb[0]; val gr = member.accentRgb[1]; val b = member.accentRgb[2]
                val bloom = 2.8f + energy * 2.4f
                g.setParameter("baseColor", r, gr, b, 1f)
                g.setParameter("emissiveColor", r, gr, b, bloom)
            }
            VoicePhase.IDLE -> {
                val r = member.accentRgb[0]; val gr = member.accentRgb[1]; val b = member.accentRgb[2]
                g.setParameter("baseColor", r, gr, b, 1f)
                g.setParameter("emissiveColor", r, gr, b, 2.4f)
            }
        }
    }

    private enum class MeshKind { BOX, ROUNDED_BOX, SPHERE, CYLINDER, TORUS }

    private fun attachCharacterSignature(bodyMat: MaterialInstance, trimMat: MaterialInstance, glowMat: MaterialInstance) {
        when (member) {
            CastMember.PIM -> {
                attachMesh(headEntity, trimMat, MeshKind.CYLINDER, 0f, 0.42f, 0f, 0.024f, 0.11f, 0.024f)
                attachMesh(headEntity, glowMat, MeshKind.SPHERE, 0f, 0.49f, 0f, 0.068f, 0.068f, 0.068f, castShadows = false)
                attachMesh(headEntity, trimMat, MeshKind.CYLINDER, 0.20f, 0.22f, 0f, 0.05f, 0.09f, 0.09f)
                attachMesh(headEntity, trimMat, MeshKind.CYLINDER, -0.20f, 0.22f, 0f, 0.05f, 0.09f, 0.09f)
            }
            CastMember.JUNI -> {
                attachMesh(headEntity, bodyMat, MeshKind.ROUNDED_BOX, -0.12f, 0.41f, 0f, 0.085f, 0.15f, 0.075f)
                attachMesh(headEntity, bodyMat, MeshKind.ROUNDED_BOX, 0.12f, 0.41f, 0f, 0.085f, 0.15f, 0.075f)
                attachMesh(headEntity, glowMat, MeshKind.SPHERE, -0.12f, 0.41f, 0.032f, 0.042f, 0.08f, 0.024f, castShadows = false)
                attachMesh(headEntity, glowMat, MeshKind.SPHERE, 0.12f, 0.41f, 0.032f, 0.042f, 0.08f, 0.024f, castShadows = false)
                attachMesh(bodyEntity, bodyMat, MeshKind.SPHERE, 0f, 0.24f, -0.18f, 0.16f, 0.14f, 0.22f)
            }
            CastMember.MOSSY -> {
                attachMesh(headEntity, trimMat, MeshKind.CYLINDER, 0f, 0.41f, 0f, 0.026f, 0.10f, 0.026f)
                attachMesh(headEntity, glowMat, MeshKind.SPHERE, -0.055f, 0.47f, 0f, 0.11f, 0.055f, 0.065f, castShadows = false)
                attachMesh(headEntity, glowMat, MeshKind.SPHERE, 0.055f, 0.48f, 0f, 0.11f, 0.055f, 0.065f, castShadows = false)
            }
            CastMember.ODETTE -> {
                attachMesh(headEntity, glowMat, MeshKind.TORUS, 0f, 0.44f, 0f, 0.34f, 0.34f, 0.34f, castShadows = false)
            }
            CastMember.COSMO -> {
                attachMesh(bodyEntity, trimMat, MeshKind.ROUNDED_BOX, 0f, 0.34f, -0.16f, 0.24f, 0.26f, 0.12f)
                attachMesh(bodyEntity, glowMat, MeshKind.SPHERE, -0.065f, 0.20f, -0.16f, 0.065f, 0.065f, 0.065f, castShadows = false)
                attachMesh(bodyEntity, glowMat, MeshKind.SPHERE, 0.065f, 0.20f, -0.16f, 0.065f, 0.065f, 0.065f, castShadows = false)
            }
            CastMember.TUCK -> {
                attachMesh(headEntity, glowMat, MeshKind.SPHERE, 0f, 0.19f, 0.20f, 0.08f, 0.048f, 0.075f, castShadows = false)
                attachMesh(bodyEntity, glowMat, MeshKind.ROUNDED_BOX, 0f, 0.46f, 0.13f, 0.12f, 0.042f, 0.03f, castShadows = false)
            }
            CastMember.KUMO -> {
                attachMesh(headEntity, bodyMat, MeshKind.SPHERE, -0.10f, 0.40f, 0f, 0.16f, 0.13f, 0.15f)
                attachMesh(headEntity, bodyMat, MeshKind.SPHERE, 0.0f, 0.43f, 0f, 0.19f, 0.15f, 0.17f)
                attachMesh(headEntity, bodyMat, MeshKind.SPHERE, 0.10f, 0.40f, 0f, 0.16f, 0.13f, 0.15f)
            }
            CastMember.LUMEN -> {
                attachMesh(headEntity, glowMat, MeshKind.SPHERE, 0f, 0.45f, 0f, 0.12f, 0.15f, 0.12f, castShadows = false)
                attachMesh(headEntity, glowMat, MeshKind.TORUS, 0f, 0.43f, 0f, 0.30f, 0.30f, 0.30f, castShadows = false)
            }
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
        castShadows: Boolean = true
    ) {
        val e = when (kind) {
            MeshKind.BOX -> meshFactory.createBoxEntity(matInst, castShadows = castShadows)
            MeshKind.ROUNDED_BOX -> meshFactory.createRoundedBoxEntity(matInst, castShadows = castShadows)
            MeshKind.SPHERE -> meshFactory.createSphereEntity(matInst, castShadows = castShadows)
            MeshKind.CYLINDER -> meshFactory.createCylinderEntity(matInst, castShadows = castShadows)
            MeshKind.TORUS -> meshFactory.createTorusEntity(matInst, castShadows = castShadows)
        }
        ownedEntities += e
        tm.setParent(tm.getInstance(e), tm.getInstance(parent))
        Matrix.setIdentityM(mat, 0)
        Matrix.translateM(mat, 0, tx, ty, tz)
        Matrix.scaleM(mat, 0, sx, sy, sz)
        tm.setTransform(tm.getInstance(e), mat)
        scene.addEntity(e)
    }

    override fun animationNames(): List<String> = listOf("wave", "giggle", "cheer", "offer", "appear", "nap")
    override fun playAnimation(clipName: String?, loop: Boolean, speed: Float): Boolean = true

    override fun applyPose(pose: Pose, appearScale: Float, facingRad: Float, dt: Float, offsetX: Float, offsetZ: Float) {
        val s = baseScale * max(0.001f, appearScale)
        setTrs(rootEntity, offsetX * baseScale, 0f, offsetZ * baseScale, 0f, facingRad, 0f, s, s, s)
        setTrs(moverEntity, 0f, pose.hop + pose.floatY, 0f, 0f, pose.spin, 0f, 1f, 1f, 1f)
        setTrs(bodyEntity, 0f, pose.bob, 0f, pose.lean, pose.twist, pose.roll,
            1f + pose.squash * 0.6f, 1f - pose.squash, 1f + pose.squash * 0.6f)
        setTrs(headEntity, 0f, 0.50f, 0f, pose.headPitch, pose.headYaw, pose.headRoll, 1f, 1f, 1f)
        setTrs(armPlusEntity, 0.21f, 0.43f, 0f, pose.swingPlus, 0f, pose.armPlus, 1f, 1f, 1f)
        setTrs(armMinusEntity, -0.21f, 0.43f, 0f, pose.swingMinus, 0f, -pose.armMinus, 1f, 1f, 1f)
        setTrs(legPlusEntity, 0.085f, 0.17f, 0f, pose.legPlus, 0f, 0f, 1f, 1f, 1f)
        setTrs(legMinusEntity, -0.085f, 0.17f, 0f, -pose.legMinus, 0f, 0f, 1f, 1f, 1f)

        val eyeSy = max(0.08f, pose.eyesOpen)
        setTrs(eyeLeftEntity, -0.075f, 0.232f, 0.182f, 0f, 0f, 0f, 1f, eyeSy, 1f)
        setTrs(eyeRightEntity, 0.075f, 0.232f, 0.182f, 0f, 0f, 0f, 1f, eyeSy, 1f)

        // Articulated expressive eyebrows driven by emotion/act
        val browY = 0.285f + pose.browLift
        setTrs(browLeftEntity, -0.075f, browY, 0.184f, 0f, 0f, pose.browTilt, 1f, 1f, 1f)
        setTrs(browRightEntity, 0.075f, browY, 0.184f, 0f, 0f, -pose.browTilt, 1f, 1f, 1f)

        // Audio-reactive + smile-reactive glowing mouth bar
        val mouthSx = 0.85f + pose.smile * 0.45f + pose.talkOpen * 0.45f
        val mouthSy = 0.55f + pose.smile * 0.30f + pose.talkOpen * 1.95f
        setTrs(mouthEntity, 0f, 0.155f + pose.smile * 0.008f, 0.180f, 0f, 0f, 0f, mouthSx, mouthSy, 1f)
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
