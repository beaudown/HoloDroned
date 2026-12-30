package com.holodroned.app.render

import android.opengl.Matrix
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.Material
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
    PIM("Pim (Robot)", DanceStyle.ROBOT, 1.25f, floatArrayOf(0.86f, 0.90f, 0.95f), floatArrayOf(0.0f, 0.90f, 1.0f)),
    JUNI("Juni (Fox)", DanceStyle.BOUNCE, 1.10f, floatArrayOf(0.92f, 0.45f, 0.22f), floatArrayOf(0.98f, 0.93f, 0.84f)),
    MOSSY("Mossy (Sprite)", DanceStyle.SWAY, 0.90f, floatArrayOf(0.32f, 0.68f, 0.36f), floatArrayOf(0.65f, 0.90f, 0.45f)),
    ODETTE("Odette (Dancer)", DanceStyle.SPIN, 1.35f, floatArrayOf(0.95f, 0.66f, 0.78f), floatArrayOf(1.0f, 0.88f, 0.92f)),
    COSMO("Cosmo (Astro)", DanceStyle.FLOAT, 1.00f, floatArrayOf(0.92f, 0.94f, 0.98f), floatArrayOf(1.0f, 0.52f, 0.15f)),
    TUCK("Tuck (Penguin)", DanceStyle.BOUNCE, 1.50f, floatArrayOf(0.18f, 0.22f, 0.30f), floatArrayOf(1.0f, 0.64f, 0.14f)),
    KUMO("Kumo (Cloud)", DanceStyle.FLOAT, 0.80f, floatArrayOf(0.96f, 0.98f, 1.00f), floatArrayOf(0.55f, 0.82f, 1.0f)),
    LUMEN("Lumen (Lantern)", DanceStyle.SWAY, 1.15f, floatArrayOf(1.00f, 0.78f, 0.36f), floatArrayOf(1.0f, 0.68f, 0.22f))
}

interface StageActor {
    val name: String
    val kind: String
    val rootEntity: Int
    val headHeight: Float
    fun animationNames(): List<String>
    fun playAnimation(clipName: String?, loop: Boolean = true, speed: Float = 1f): Boolean
    fun applyPose(pose: Pose, appearScale: Float, facingRad: Float, dt: Float, offsetX: Float = 0f, offsetZ: Float = 0f)
    fun destroy(engine: Engine, scene: Scene)
}

/**
 * Tinyfolk's 8-node procedural puppet with real Filament geometry attached to every limb.
 */
class ProceduralPuppetActor(
    private val engine: Engine,
    private val scene: Scene,
    private val meshFactory: MeshFactory,
    clayMaterial: Material?,
    val member: CastMember = CastMember.PIM,
    private val baseScale: Float = 0.064f
) : StageActor {
    override val name: String = member.displayName
    override val kind: String = "puppet"
    override val headHeight: Float = 0.72f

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

        if (clayMaterial != null) {
            val bodyMat = clayMaterial.createInstance().apply {
                setParameter("baseColor", member.bodyRgb[0], member.bodyRgb[1], member.bodyRgb[2], 1f)
                setParameter("roughness", 0.55f)
                setParameter("metallic", 0.08f)
                setParameter("emissiveColor", 0f, 0f, 0f, 0f)
            }
            val accentMat = clayMaterial.createInstance().apply {
                setParameter("baseColor", member.accentRgb[0], member.accentRgb[1], member.accentRgb[2], 1f)
                setParameter("roughness", 0.35f)
                setParameter("metallic", 0.1f)
                setParameter("emissiveColor", member.accentRgb[0] * 0.4f, member.accentRgb[1] * 0.4f, member.accentRgb[2] * 0.4f, 1f)
            }
            attachBox(bodyEntity, bodyMat, 0f, 0.33f, 0f, 0.32f, 0.32f, 0.24f)
            attachBox(headEntity, bodyMat, 0f, 0.20f, 0f, 0.36f, 0.32f, 0.32f)
            attachBox(eyeLeftEntity, accentMat, -0.08f, 0.22f, 0.165f, 0.06f, 0.07f, 0.03f, castShadows = false)
            attachBox(eyeRightEntity, accentMat, 0.08f, 0.22f, 0.165f, 0.06f, 0.07f, 0.03f, castShadows = false)
            attachBox(armPlusEntity, bodyMat, 0.06f, -0.10f, 0f, 0.09f, 0.24f, 0.09f)
            attachBox(armMinusEntity, bodyMat, -0.06f, -0.10f, 0f, 0.09f, 0.24f, 0.09f)
            attachBox(legPlusEntity, bodyMat, 0f, -0.08f, 0f, 0.10f, 0.17f, 0.11f)
            attachBox(legMinusEntity, bodyMat, 0f, -0.08f, 0f, 0.10f, 0.17f, 0.11f)
        }
    }

    private fun createNode(): Int {
        val e = em.create()
        tm.create(e)
        ownedEntities += e
        return e
    }

    private fun attachBox(parent: Int, matInst: com.google.android.filament.MaterialInstance, tx: Float, ty: Float, tz: Float, sx: Float, sy: Float, sz: Float, castShadows: Boolean = true) {
        val e = meshFactory.createBoxEntity(matInst, castShadows = castShadows)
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
        setTrs(armPlusEntity, 0.20f, 0.43f, 0f, pose.swingPlus, 0f, pose.armPlus, 1f, 1f, 1f)
        setTrs(armMinusEntity, -0.20f, 0.43f, 0f, pose.swingMinus, 0f, -pose.armMinus, 1f, 1f, 1f)
        setTrs(legPlusEntity, 0.085f, 0.17f, 0f, pose.legPlus, 0f, 0f, 1f, 1f, 1f)
        setTrs(legMinusEntity, -0.085f, 0.17f, 0f, -pose.legMinus, 0f, 0f, 1f, 1f, 1f)
        val eyeSy = max(0.08f, pose.eyesOpen)
        setTrs(eyeLeftEntity, 0f, 0f, 0f, 0f, 0f, 0f, 1f, eyeSy, 1f)
        setTrs(eyeRightEntity, 0f, 0f, 0f, 0f, 0f, 0f, 1f, eyeSy, 1f)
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
    private val targetHeightMeters: Float = 0.064f
) : StageActor {
    override val kind: String = "glb"
    override val headHeight: Float = 0.72f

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
