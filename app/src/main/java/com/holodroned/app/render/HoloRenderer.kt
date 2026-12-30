package com.holodroned.app.render

import android.content.Context
import android.opengl.Matrix
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.VibratorManager
import android.view.Choreographer
import android.view.SurfaceView
import com.google.android.filament.Camera
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.IndirectLight
import com.google.android.filament.LightManager
import com.google.android.filament.Material
import com.google.android.filament.Renderer
import com.google.android.filament.Scene
import com.google.android.filament.Skybox
import com.google.android.filament.SwapChain
import com.google.android.filament.View
import com.google.android.filament.Viewport
import com.google.android.filament.android.DisplayHelper
import com.google.android.filament.android.UiHelper
import com.google.android.filament.gltfio.AssetLoader
import com.google.android.filament.gltfio.ResourceLoader
import com.google.android.filament.gltfio.UbershaderProvider
import com.holodroned.app.audio.VoiceAudioEngine
import com.holodroned.app.core.Act
import com.holodroned.app.core.Brain
import com.holodroned.app.core.DanceStyle
import com.holodroned.app.core.DisplayLayout
import com.holodroned.app.core.EyeBlender
import com.holodroned.app.core.LookTarget
import com.holodroned.app.core.OffAxis
import com.holodroned.app.core.Presentation
import com.holodroned.app.core.TrackingSource
import com.holodroned.app.core.Vec2
import com.holodroned.app.core.Vec3
import com.holodroned.app.core.ViewerTracker
import com.holodroned.app.fold.HingeState
import java.nio.ByteBuffer
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

enum class StageMode(val label: String) {
    COMPANION("Companion"),
    REAL_OBJECT("Real-Object"),
    FOCUS("Desk & Focus"),
    MODEL_VIEWER("Model Viewer")
}

enum class TravelDirection(val label: String) { LEFT("Left"), RIGHT("Right"), AWAY("Away"), TOWARD("Toward") }

data class Lantern(val entity: Int, var x: Float, var y: Float, var z: Float, var vy: Float, var age: Float, val seed: Float, var knocked: Boolean = false)

class HoloRenderer(
    private val context: Context,
    private val surfaceView: SurfaceView,
    private val hingeStateProvider: () -> HingeState,
    private val tiltEyeProvider: (Vec3) -> Vec3,
    private val voiceAudio: VoiceAudioEngine
) : Choreographer.FrameCallback {

    private val engine: Engine = Engine.create()
    private val renderer: Renderer = engine.createRenderer()
    private val scene: Scene = engine.createScene()
    private val upperView: View = engine.createView()
    private val lowerView: View = engine.createView()
    private val upperCamera: Camera = engine.createCamera(EntityManager.get().create())
    private val lowerCamera: Camera = engine.createCamera(EntityManager.get().create())

    private val materialProvider = UbershaderProvider(engine)
    private val assetLoader = AssetLoader(engine, materialProvider, EntityManager.get())
    private val resourceLoader = ResourceLoader(engine)
    private val meshFactory = MeshFactory(engine)

    private val clayMaterial: Material? = loadCompiledMaterial("materials/clay_lit.filamat")
    private val uiHelper = UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK)
    private val displayHelper = DisplayHelper(context)
    private var swapChain: SwapChain? = null

    val viewerTracker = ViewerTracker()
    private val eyeBlender = EyeBlender()
    val brain = Brain()

    @Volatile var stageMode: StageMode = StageMode.COMPANION
    @Volatile var trackingSource: TrackingSource = TrackingSource.CAMERA
    @Volatile var danceStyle: DanceStyle = DanceStyle.NONE
    @Volatile var danceBpm: Float = 108f
    @Volatile var turntableEnabled: Boolean = false
    @Volatile var toonShading: Boolean = false
    @Volatile var duetEnabled: Boolean = false
    @Volatile var nightLightEnabled: Boolean = false
    @Volatile var lowerTouchLockout: Boolean = false
    @Volatile var realObjectSpeedKmh: Float = 40f
    @Volatile var travelDirection: TravelDirection = TravelDirection.RIGHT
    @Volatile var weatherIntensity: Float = 0f
    @Volatile var headlightsOn: Boolean = false
    @Volatile var focusTimerRunning: Boolean = false
    @Volatile var dragYaw: Float = 0f
    @Volatile var dragPitch: Float = 0.25f

    var activeActor: StageActor = ProceduralPuppetActor(engine, scene, meshFactory, clayMaterial, CastMember.PIM)
        private set
    private var partnerActor: ProceduralPuppetActor? = null

    private val lanterns = mutableListOf<Lantern>()
    private val lanternMat = floatArrayOf(1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f)
    private var lastFrameNanos: Long = 0L
    private var beatPhase: Float = 0f
    private var turntableAngle: Float = 0f
    private var running: Boolean = false
    private var screenWidthMeters: Float = 0.1541f
    private var screenHeightMeters: Float = 0.1163f

    private val vibrator = (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
    private val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    private val keyLightEntity = EntityManager.get().create()
    private val skybox: Skybox = Skybox.Builder().color(0.02f, 0.025f, 0.045f, 1.0f).build(engine)
    private val indirectLight: IndirectLight = IndirectLight.Builder()
        .irradiance(3, floatArrayOf(
            0.65f, 0.68f, 0.76f,
            0.18f, 0.22f, 0.30f,
            0.00f, 0.00f, 0.00f,
            0.00f, 0.00f, 0.00f,
            0.00f, 0.00f, 0.00f,
            0.00f, 0.00f, 0.00f,
            0.00f, 0.00f, 0.00f,
            0.00f, 0.00f, 0.00f,
            0.00f, 0.00f, 0.00f
        ))
        .intensity(28_000f)
        .build(engine)
    private val stageEntities = mutableListOf<Int>()

    init {
        renderer.clearOptions = renderer.clearOptions.apply {
            clear = true
            clearColor = floatArrayOf(0.02f, 0.025f, 0.045f, 1.0f)
        }
        scene.skybox = skybox
        scene.indirectLight = indirectLight
        upperView.scene = scene; upperView.camera = upperCamera
        lowerView.scene = scene; lowerView.camera = lowerCamera
        setupLighting()
        setupStageFloor()
        setupSurface()
    }

    private fun setupStageFloor() {
        val mat = clayMaterial ?: return
        val tm = engine.transformManager
        val m = FloatArray(16)

        val floorMat = mat.createInstance().apply {
            setParameter("baseColor", 0.07f, 0.09f, 0.14f, 1f)
            setParameter("roughness", 0.42f)
            setParameter("metallic", 0.20f)
            setParameter("emissiveColor", 0f, 0f, 0f, 0f)
        }
        val floorEntity = meshFactory.createBoxEntity(floorMat, castShadows = false, receiveShadows = true)
        Matrix.setIdentityM(m, 0)
        Matrix.translateM(m, 0, 0f, -0.003f, 0.055f)
        Matrix.scaleM(m, 0, 0.22f, 0.004f, 0.16f)
        tm.setTransform(tm.getInstance(floorEntity), m)
        scene.addEntity(floorEntity)
        stageEntities += floorEntity

        val padMat = mat.createInstance().apply {
            setParameter("baseColor", 0.12f, 0.16f, 0.24f, 1f)
            setParameter("roughness", 0.30f)
            setParameter("metallic", 0.35f)
            setParameter("emissiveColor", 0.02f, 0.14f, 0.22f, 0.45f)
        }
        val padEntity = meshFactory.createBoxEntity(padMat, castShadows = false, receiveShadows = true)
        Matrix.setIdentityM(m, 0)
        Matrix.translateM(m, 0, 0f, -0.0008f, 0.032f)
        Matrix.scaleM(m, 0, 0.088f, 0.0016f, 0.088f)
        tm.setTransform(tm.getInstance(padEntity), m)
        scene.addEntity(padEntity)
        stageEntities += padEntity
    }

    private fun loadCompiledMaterial(assetPath: String): Material? = runCatching {
        val bytes = context.assets.open(assetPath).use { it.readBytes() }
        val buf = ByteBuffer.allocateDirect(bytes.size).apply { put(bytes); rewind() }
        Material.Builder().payload(buf, buf.remaining()).build(engine)
    }.getOrNull()

    private fun setupLighting() {
        LightManager.Builder(LightManager.Type.DIRECTIONAL)
            .color(1.0f, 0.96f, 0.90f)
            .intensity(95_000f)
            .direction(-0.25f, -0.85f, -0.45f)
            .castShadows(true)
            .build(engine, keyLightEntity)
        scene.addEntity(keyLightEntity)

        val rimLight = EntityManager.get().create()
        LightManager.Builder(LightManager.Type.DIRECTIONAL)
            .color(0.45f, 0.72f, 1.0f)
            .intensity(35_000f)
            .direction(0.30f, -0.40f, 0.85f)
            .build(engine, rimLight)
        scene.addEntity(rimLight)
    }

    private fun setupSurface() {
        uiHelper.renderCallback = object : UiHelper.RendererCallback {
            override fun onNativeWindowChanged(surface: android.view.Surface) {
                swapChain?.let { engine.destroySwapChain(it) }
                swapChain = engine.createSwapChain(surface)
                displayHelper.attach(renderer, surfaceView.display)
            }
            override fun onDetachedFromSurface() {
                displayHelper.detach()
                swapChain?.let { engine.destroySwapChain(it); engine.flushAndWait(); swapChain = null }
            }
            override fun onResized(width: Int, height: Int) {
                val dm = context.resources.displayMetrics
                if (dm.xdpi > 50f && dm.ydpi > 50f) {
                    screenWidthMeters = (width / dm.xdpi) * 0.0254f
                    screenHeightMeters = (height / dm.ydpi) * 0.0254f
                }
            }
        }
        uiHelper.attachTo(surfaceView)
    }

    fun start() {
        if (running) return
        running = true; lastFrameNanos = 0L
        Choreographer.getInstance().postFrameCallback(this)
    }

    fun stop() {
        running = false
        Choreographer.getInstance().removeFrameCallback(this)
    }

    fun selectCastMember(member: CastMember) {
        activeActor.destroy(engine, scene)
        activeActor = ProceduralPuppetActor(engine, scene, meshFactory, clayMaterial, member)
        brain.trigger(Act.APPEAR, System.nanoTime() / 1e9)
        voiceAudio.playChirp(member.voicePitch)
    }

    fun setDuet(enabled: Boolean) {
        duetEnabled = enabled
        partnerActor?.destroy(engine, scene)
        partnerActor = if (enabled) {
            ProceduralPuppetActor(engine, scene, meshFactory, clayMaterial, CastMember.JUNI, 0.052f)
        } else null
    }

    fun loadGlb(name: String, bytes: ByteBuffer) {
        activeActor.destroy(engine, scene)
        activeActor = GltfModelActor(engine, assetLoader, resourceLoader, scene, name, bytes)
        stageMode = StageMode.MODEL_VIEWER
        brain.trigger(Act.APPEAR, System.nanoTime() / 1e9)
    }

    fun spawnLantern() {
        if (lanterns.size >= 7 || clayMaterial == null) return
        val mi = clayMaterial.createInstance().apply {
            setParameter("baseColor", 1.0f, 0.77f, 0.42f, 1f)
            setParameter("roughness", 0.4f)
            setParameter("metallic", 0.0f)
            setParameter("emissiveColor", 1.0f, 0.68f, 0.25f, 2.0f)
        }
        val e = meshFactory.createBoxEntity(mi, castShadows = false)
        scene.addEntity(e)
        lanterns += Lantern(e, 0f, -0.04f, 0.01f, 0.025f, 0f, lanterns.size * 1.7f)
        brain.trigger(Act.OFFER, System.nanoTime() / 1e9)
    }

    fun triggerKnockHaptic(heavy: Boolean = false) {
        vibrator.vibrate(VibrationEffect.createPredefined(if (heavy) VibrationEffect.EFFECT_CLICK else VibrationEffect.EFFECT_TICK))
        voiceAudio.playKnock(if (heavy) 0.9f else 0.5f)
    }

    fun onStageTapped() {
        if (stageMode == StageMode.REAL_OBJECT && lowerTouchLockout) return
        brain.trigger(Act.GIGGLE, System.nanoTime() / 1e9)
        voiceAudio.playChirp(1.2f)
        // Ripple repulsion on active lanterns
        lanterns.forEach { it.vy -= 0.015f; it.knocked = false }
    }

    override fun doFrame(frameTimeNanos: Long) {
        if (!running) return
        Choreographer.getInstance().postFrameCallback(this)

        val dt = if (lastFrameNanos == 0L) 1f / 60f
        else ((frameTimeNanos - lastFrameNanos) / 1e9).toFloat().coerceIn(0.001f, 0.1f)
        lastFrameNanos = frameTimeNanos
        val tSec = frameTimeNanos / 1e9

        // Thermal governor: scale lighting/AA cleanly if device warms up
        val isHot = powerManager.currentThermalStatus >= PowerManager.THERMAL_STATUS_MODERATE
        val lm = engine.lightManager
        val keyInst = lm.getInstance(keyLightEntity)
        lm.setIntensity(keyInst, if (nightLightEnabled) 22_000f else if (isHot) 75_000f else 95_000f)

        val hinge = hingeStateProvider()
        val wPx = surfaceView.width
        val hPx = surfaceView.height
        if (wPx <= 0 || hPx <= 0) return

        val surfaces = if (hinge.presentation == Presentation.STAGE) {
            DisplayLayout.stage(
                hinge.angleDegrees,
                Vec2(screenWidthMeters, screenHeightMeters * hinge.splitRatio),
                Vec2(screenWidthMeters, screenHeightMeters * (1f - hinge.splitRatio))
            )
        } else {
            DisplayLayout.window(Vec2(screenWidthMeters, screenHeightMeters), hinge.presentation)
        }

        val neutralEye = Vec3(0f, 0.22f, 0.46f)
        val targetEye = when (trackingSource) {
            TrackingSource.CAMERA -> viewerTracker.primaryEye() ?: tiltEyeProvider(neutralEye)
            TrackingSource.TILT -> tiltEyeProvider(neutralEye)
            TrackingSource.DRAG -> Vec3(sin(dragYaw) * 0.46f, dragPitch, cos(dragYaw) * 0.46f)
        }
        val eye = eyeBlender.update(viewerTracker.primaryId, targetEye, tSec)

        voiceAudio.updateTalkPulse(tSec)
        val lookEye = viewerTracker.attentionEye() ?: eye
        val lookTarget = LookTarget(
            yaw = atan2(lookEye.x, max(lookEye.z, 0.05f)),
            pitch = atan2(lookEye.y - 0.05f, sqrt(lookEye.x * lookEye.x + lookEye.z * lookEye.z))
        )

        val beat = if (danceStyle != DanceStyle.NONE) { beatPhase += dt * (danceBpm / 60f); beatPhase } else null
        val pose = brain.step(tSec, dt, lookTarget, danceStyle, beat, voiceAudio.talkAmplitude)
        if (turntableEnabled) { turntableAngle += dt * 0.7f; pose.spin += turntableAngle }

        val mainOffsetX = if (duetEnabled) -0.46f else 0f
        activeActor.applyPose(pose, brain.appearScale(tSec), brain.facing, dt, mainOffsetX, 0.50f)
        partnerActor?.applyPose(pose, 1f, brain.facing, dt, 0.46f, 0.52f)

        stepLanterns(dt)

        val sc = swapChain ?: return
        if (!renderer.beginFrame(sc, frameTimeNanos)) return

        if (surfaces.presentation == Presentation.STAGE && surfaces.upper != null) {
            val splitPx = (hPx * (1f - hinge.splitRatio)).toInt().coerceIn(1, hPx - 1)
            upperView.viewport = Viewport(0, splitPx, wPx, hPx - splitPx)
            lowerView.viewport = Viewport(0, 0, wPx, splitPx)
            val camU = OffAxis.compute(surfaces.upper, eye)
            upperCamera.setCustomProjection(camU.projection, OffAxis.DEFAULT_NEAR, OffAxis.DEFAULT_FAR)
            upperCamera.setModelMatrix(camU.modelMatrix)
            val camL = OffAxis.compute(surfaces.lower, eye)
            lowerCamera.setCustomProjection(camL.projection, OffAxis.DEFAULT_NEAR, OffAxis.DEFAULT_FAR)
            lowerCamera.setModelMatrix(camL.modelMatrix)
            renderer.render(upperView)
            renderer.render(lowerView)
        } else {
            lowerView.viewport = Viewport(0, 0, wPx, hPx)
            val camL = OffAxis.compute(surfaces.lower, eye)
            lowerCamera.setCustomProjection(camL.projection, OffAxis.DEFAULT_NEAR, OffAxis.DEFAULT_FAR)
            lowerCamera.setModelMatrix(camL.modelMatrix)
            renderer.render(lowerView)
        }
        renderer.endFrame()
    }

    private fun stepLanterns(dt: Float) {
        val tm = engine.transformManager
        val iter = lanterns.iterator()
        while (iter.hasNext()) {
            val l = iter.next()
            l.age += dt
            l.vy += (0.022f - l.vy) * (dt * 1.2f).coerceAtMost(1f)
            l.x += sin(l.age * 0.9f + l.seed) * 0.004f * dt
            l.z += cos(l.age * 0.7f + l.seed * 1.3f) * 0.003f * dt
            l.y += l.vy * dt
            if (l.y >= 0.08f) {
                l.y = 0.08f
                if (!l.knocked) { l.knocked = true; triggerKnockHaptic(false) }
                l.vy = -0.005f
            }
            Matrix.setIdentityM(lanternMat, 0)
            Matrix.translateM(lanternMat, 0, l.x, l.y, l.z)
            Matrix.scaleM(lanternMat, 0, 0.012f, 0.018f, 0.012f)
            tm.setTransform(tm.getInstance(l.entity), lanternMat)
            if (l.age > 25f) {
                scene.removeEntities(intArrayOf(l.entity))
                engine.destroyEntity(l.entity)
                EntityManager.get().destroy(l.entity)
                iter.remove()
            }
        }
    }

    fun destroy() {
        stop()
        uiHelper.detach()
        activeActor.destroy(engine, scene)
        partnerActor?.destroy(engine, scene)
        stageEntities.forEach {
            scene.removeEntities(intArrayOf(it))
            engine.destroyEntity(it)
            EntityManager.get().destroy(it)
        }
        stageEntities.clear()
        engine.destroyIndirectLight(indirectLight)
        engine.destroySkybox(skybox)
        meshFactory.destroy()
        clayMaterial?.let { engine.destroyMaterial(it) }
        assetLoader.destroy()
        resourceLoader.destroy()
        materialProvider.destroyMaterials()
        materialProvider.destroy()
        engine.destroyRenderer(renderer)
        engine.destroyView(upperView)
        engine.destroyView(lowerView)
        engine.destroyScene(scene)
        engine.destroy()
    }
}
