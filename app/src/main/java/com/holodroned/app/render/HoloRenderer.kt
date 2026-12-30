package com.holodroned.app.render

import android.content.Context
import android.opengl.Matrix
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.VibratorManager
import android.view.Choreographer
import android.view.SurfaceView
import com.google.android.filament.Camera
import com.google.android.filament.ColorGrading
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.IndirectLight
import com.google.android.filament.LightManager
import com.google.android.filament.Material
import com.google.android.filament.MaterialInstance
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

enum class GraphicsQuality(val label: String) {
    ECO("Eco"),
    BALANCED("Balanced"),
    ULTRA("Ultra")
}

enum class TravelDirection(val label: String) { LEFT("Left"), RIGHT("Right"), AWAY("Away"), TOWARD("Toward") }

data class Lantern(val entity: Int, var x: Float, var y: Float, var z: Float, var vy: Float, var age: Float, val seed: Float, var knocked: Boolean = false)

private data class AmbientMote(
    val entity: Int,
    var angle: Float,
    val radius: Float,
    var y: Float,
    val speed: Float,
    val phase: Float,
    val size: Float
)

private data class WeatherDrop(
    val entity: Int,
    var x: Float,
    var y: Float,
    var z: Float,
    val speed: Float,
    val length: Float
)

private data class SpeedStreak(
    val entity: Int,
    var offset: Float,
    val lane: Float,
    val length: Float
)

class HoloRenderer(
    private val context: Context,
    private val surfaceView: SurfaceView,
    private val hingeStateProvider: () -> HingeState,
    private val tiltEyeProvider: (Vec3) -> Vec3,
    private val voiceAudio: VoiceAudioEngine,
    private val onFpsSample: (Int) -> Unit = {}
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
    @Volatile var graphicsQuality: GraphicsQuality = GraphicsQuality.BALANCED; private set
    @Volatile var currentFps: Int = 60; private set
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

    @Volatile private var qualityDirty: Boolean = true
    private var appliedQuality: GraphicsQuality = GraphicsQuality.BALANCED
    private var isThermallyThrottled: Boolean = false
    private var lastThermalCheckSec: Float = -10f
    private var fpsFrameCount: Int = 0
    private var fpsAccumSec: Float = 0f

    var activeActor: StageActor = ProceduralPuppetActor(engine, scene, meshFactory, clayMaterial, CastMember.PIM)
        private set
    private var partnerActor: ProceduralPuppetActor? = null
    private var activeAccentRgb: FloatArray = CastMember.PIM.accentRgb.copyOf()

    private val lanterns = mutableListOf<Lantern>()
    private val ambientMotes = mutableListOf<AmbientMote>()
    private val weatherDrops = mutableListOf<WeatherDrop>()
    private val speedStreaks = mutableListOf<SpeedStreak>()
    private val headlightEntities = mutableListOf<Int>()
    private var weatherWasActive: Boolean = true
    private var streaksWereActive: Boolean = true
    private var headlightsWereActive: Boolean = true

    private val tempMat = FloatArray(16)
    private val neutralEye = Vec3(0f, 0.22f, 0.46f)
    private var lastFrameNanos: Long = 0L
    private var beatPhase: Float = 0f
    private var turntableAngle: Float = 0f
    private var stageTimeSec: Float = 0f
    private var running: Boolean = false
    private var screenWidthMeters: Float = 0.1541f
    private var screenHeightMeters: Float = 0.1163f

    private val vibrator = (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
    private val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager

    private val keyLightEntity = EntityManager.get().create()
    private val rimLightEntity = EntityManager.get().create()
    private val fillLightEntity = EntityManager.get().create()
    private val stageGlowLightEntity = EntityManager.get().create()
    private val headlightSpotEntity = EntityManager.get().create()

    private val skybox: Skybox = Skybox.Builder().color(0.015f, 0.02f, 0.042f, 1.0f).build(engine)
    private val indirectLight: IndirectLight = IndirectLight.Builder()
        .irradiance(3, floatArrayOf(
            0.70f, 0.74f, 0.84f,
            0.20f, 0.26f, 0.36f,
            0.00f, 0.00f, 0.00f,
            0.00f, 0.00f, 0.00f,
            0.00f, 0.00f, 0.00f,
            0.00f, 0.00f, 0.00f,
            0.00f, 0.00f, 0.00f,
            0.00f, 0.00f, 0.00f,
            0.00f, 0.00f, 0.00f
        ))
        .intensity(32_000f)
        .build(engine)
    private val colorGrading: ColorGrading = ColorGrading.Builder()
        .toneMapping(ColorGrading.ToneMapping.ACES)
        .contrast(1.08f)
        .saturation(1.14f)
        .build(engine)

    private val stageEntities = mutableListOf<Int>()
    private var ringInnerEntity: Int = 0
    private var ringOuterEntity: Int = 0
    private var ringInnerMat: MaterialInstance? = null
    private var ringOuterMat: MaterialInstance? = null

    init {
        renderer.clearOptions = renderer.clearOptions.apply {
            clear = true
            clearColor = doubleArrayOf(0.015, 0.02, 0.042, 1.0)
        }
        scene.skybox = skybox
        scene.indirectLight = indirectLight
        configureView(upperView, upperCamera, graphicsQuality)
        configureView(lowerView, lowerCamera, graphicsQuality)
        setupLighting()
        setupHolographicStage()
        setupDynamicEffects()
        setupSurface()
    }

    fun setGraphicsQuality(quality: GraphicsQuality) {
        graphicsQuality = quality
        qualityDirty = true
    }

    private fun configureView(view: View, camera: Camera, quality: GraphicsQuality) {
        view.scene = scene
        view.camera = camera
        view.colorGrading = colorGrading
        view.antiAliasing = View.AntiAliasing.FXAA
        view.dithering = View.Dithering.TEMPORAL
        view.shadowType = View.ShadowType.PCF
        view.isShadowingEnabled = quality != GraphicsQuality.ECO
        applyQualityToView(view, quality)
    }

    private fun applyQualityToView(view: View, quality: GraphicsQuality) {
        view.isShadowingEnabled = quality != GraphicsQuality.ECO
        view.multiSampleAntiAliasingOptions = View.MultiSampleAntiAliasingOptions().apply {
            enabled = quality != GraphicsQuality.ECO
            sampleCount = when (quality) {
                GraphicsQuality.ECO -> 1
                GraphicsQuality.BALANCED -> 2
                GraphicsQuality.ULTRA -> 4
            }
        }
        view.dynamicResolutionOptions = View.DynamicResolutionOptions().apply {
            enabled = true
            homogeneousScaling = true
            minScale = when (quality) {
                GraphicsQuality.ECO -> 0.60f
                GraphicsQuality.BALANCED -> 0.75f
                GraphicsQuality.ULTRA -> 0.88f
            }
            maxScale = 1.0f
            this.quality = when (quality) {
                GraphicsQuality.ECO -> View.QualityLevel.LOW
                GraphicsQuality.BALANCED -> View.QualityLevel.MEDIUM
                GraphicsQuality.ULTRA -> View.QualityLevel.HIGH
            }
        }
        view.bloomOptions = View.BloomOptions().apply {
            enabled = true
            strength = when (quality) {
                GraphicsQuality.ECO -> 0.16f
                GraphicsQuality.BALANCED -> 0.22f
                GraphicsQuality.ULTRA -> 0.28f
            }
            resolution = when (quality) {
                GraphicsQuality.ECO -> 240
                GraphicsQuality.BALANCED -> 300
                GraphicsQuality.ULTRA -> 360
            }
            levels = if (quality == GraphicsQuality.ECO) 4 else 6
            threshold = true
            highlight = 1.0f
        }
        view.ambientOcclusionOptions = View.AmbientOcclusionOptions().apply {
            enabled = quality != GraphicsQuality.ECO
            radius = 0.04f
            intensity = if (quality == GraphicsQuality.ULTRA) 1.3f else 1.05f
            this.quality = if (quality == GraphicsQuality.ULTRA) View.QualityLevel.HIGH else View.QualityLevel.MEDIUM
        }
    }

    private fun setupHolographicStage() {
        val mat = clayMaterial ?: return
        val tm = engine.transformManager

        // Glossy obsidian stage deck filling the lower display
        val deckMat = mat.createInstance().apply {
            setParameter("baseColor", 0.04f, 0.055f, 0.095f, 1f)
            setParameter("roughness", 0.22f)
            setParameter("metallic", 0.45f)
            setParameter("emissiveColor", 0f, 0f, 0f, 0f)
        }
        val deckEntity = meshFactory.createBoxEntity(deckMat, castShadows = false, receiveShadows = true)
        Matrix.setIdentityM(tempMat, 0)
        Matrix.translateM(tempMat, 0, 0f, -0.0045f, 0.052f)
        Matrix.scaleM(tempMat, 0, 0.24f, 0.004f, 0.18f)
        tm.setTransform(tm.getInstance(deckEntity), tempMat)
        scene.addEntity(deckEntity)
        stageEntities += deckEntity

        // Outer metallic circular plinth
        val outerPedestalMat = mat.createInstance().apply {
            setParameter("baseColor", 0.09f, 0.12f, 0.19f, 1f)
            setParameter("roughness", 0.18f)
            setParameter("metallic", 0.72f)
            setParameter("emissiveColor", 0f, 0f, 0f, 0f)
        }
        val outerPedestal = meshFactory.createCylinderEntity(outerPedestalMat, castShadows = false, receiveShadows = true)
        Matrix.setIdentityM(tempMat, 0)
        Matrix.translateM(tempMat, 0, 0f, -0.0018f, 0.034f)
        Matrix.scaleM(tempMat, 0, 0.112f, 0.0022f, 0.112f)
        tm.setTransform(tm.getInstance(outerPedestal), tempMat)
        scene.addEntity(outerPedestal)
        stageEntities += outerPedestal

        // Inner elevated reflective stage disc
        val innerPedestalMat = mat.createInstance().apply {
            setParameter("baseColor", 0.11f, 0.15f, 0.24f, 1f)
            setParameter("roughness", 0.14f)
            setParameter("metallic", 0.65f)
            setParameter("emissiveColor", 0.01f, 0.06f, 0.10f, 0.35f)
        }
        val innerPedestal = meshFactory.createCylinderEntity(innerPedestalMat, castShadows = false, receiveShadows = true)
        Matrix.setIdentityM(tempMat, 0)
        Matrix.translateM(tempMat, 0, 0f, -0.0005f, 0.034f)
        Matrix.scaleM(tempMat, 0, 0.076f, 0.0012f, 0.076f)
        tm.setTransform(tm.getInstance(innerPedestal), tempMat)
        scene.addEntity(innerPedestal)
        stageEntities += innerPedestal

        // Dual counter-rotating glowing holographic energy rings (HDR Bloom enabled)
        ringInnerMat = mat.createInstance().apply {
            setParameter("baseColor", activeAccentRgb[0], activeAccentRgb[1], activeAccentRgb[2], 1f)
            setParameter("roughness", 0.15f)
            setParameter("metallic", 0.1f)
            setParameter("emissiveColor", activeAccentRgb[0], activeAccentRgb[1], activeAccentRgb[2], 2.6f)
        }
        ringInnerEntity = meshFactory.createTorusEntity(ringInnerMat!!, castShadows = false, receiveShadows = false)
        scene.addEntity(ringInnerEntity)
        stageEntities += ringInnerEntity

        ringOuterMat = mat.createInstance().apply {
            setParameter("baseColor", 0.30f, 0.62f, 1.0f, 1f)
            setParameter("roughness", 0.15f)
            setParameter("metallic", 0.1f)
            setParameter("emissiveColor", 0.25f, 0.58f, 1.0f, 1.7f)
        }
        ringOuterEntity = meshFactory.createTorusEntity(ringOuterMat!!, castShadows = false, receiveShadows = false)
        scene.addEntity(ringOuterEntity)
        stageEntities += ringOuterEntity

        // 16 floating ambient holographic fireflies/motes
        val moteMat = mat.createInstance().apply {
            setParameter("baseColor", 0.72f, 0.94f, 1.0f, 1f)
            setParameter("roughness", 0.2f)
            setParameter("metallic", 0.0f)
            setParameter("emissiveColor", 0.40f, 0.88f, 1.0f, 2.8f)
        }
        for (i in 0 until 16) {
            val e = meshFactory.createSphereEntity(moteMat, castShadows = false, receiveShadows = false)
            scene.addEntity(e)
            val ang = (i * 2.39996f)
            val rad = 0.036f + (i % 5) * 0.011f
            val y0 = 0.006f + (i % 8) * 0.012f
            val spd = 0.25f + (i % 4) * 0.12f
            val sz = 0.0018f + (i % 3) * 0.0007f
            ambientMotes += AmbientMote(e, ang, rad, y0, spd, i * 0.9f, sz)
        }
    }

    private fun setupDynamicEffects() {
        val mat = clayMaterial ?: return

        // 36 pooled 3D holographic rain/snow streaks (hidden when weatherIntensity == 0)
        val weatherMat = mat.createInstance().apply {
            setParameter("baseColor", 0.72f, 0.90f, 1.0f, 1f)
            setParameter("roughness", 0.1f)
            setParameter("metallic", 0.0f)
            setParameter("emissiveColor", 0.55f, 0.85f, 1.0f, 2.4f)
        }
        for (i in 0 until 36) {
            val e = meshFactory.createBoxEntity(weatherMat, castShadows = false, receiveShadows = false)
            scene.addEntity(e)
            val x = -0.10f + ((i * 37) % 100) * 0.0020f
            val y = ((i * 29) % 100) * 0.0013f
            val z = -0.02f + ((i * 53) % 100) * 0.0012f
            val spd = 0.14f + (i % 5) * 0.035f
            val len = 0.007f + (i % 3) * 0.003f
            weatherDrops += WeatherDrop(e, x, y, z, spd, len)
        }

        // 12 pooled Real-Object road/motion parallax streaks
        val streakMat = mat.createInstance().apply {
            setParameter("baseColor", 0.28f, 0.88f, 1.0f, 1f)
            setParameter("roughness", 0.1f)
            setParameter("metallic", 0.0f)
            setParameter("emissiveColor", 0.20f, 0.82f, 1.0f, 2.9f)
        }
        for (i in 0 until 12) {
            val e = meshFactory.createBoxEntity(streakMat, castShadows = false, receiveShadows = false)
            scene.addEntity(e)
            val lane = -0.075f + (i / 11f) * 0.15f
            val offset = -0.11f + ((i * 41) % 100) * 0.0022f
            val len = 0.020f + (i % 3) * 0.010f
            speedStreaks += SpeedStreak(e, offset, lane, len)
        }

        // Twin glowing headlight emitter beams for dark/real-object scenes
        val beamMat = mat.createInstance().apply {
            setParameter("baseColor", 1.0f, 0.96f, 0.82f, 1f)
            setParameter("roughness", 0.1f)
            setParameter("metallic", 0.0f)
            setParameter("emissiveColor", 1.0f, 0.93f, 0.72f, 3.0f)
        }
        repeat(2) {
            val e = meshFactory.createCylinderEntity(beamMat, castShadows = false, receiveShadows = false)
            scene.addEntity(e)
            headlightEntities += e
        }
    }

    private fun loadCompiledMaterial(assetPath: String): Material? = runCatching {
        val bytes = context.assets.open(assetPath).use { it.readBytes() }
        val buf = ByteBuffer.allocateDirect(bytes.size).apply { put(bytes); rewind() }
        Material.Builder().payload(buf, buf.remaining()).build(engine)
    }.getOrNull()

    private fun setupLighting() {
        // Warm studio key light with soft PCF shadows
        LightManager.Builder(LightManager.Type.DIRECTIONAL)
            .color(1.0f, 0.96f, 0.90f)
            .intensity(98_000f)
            .direction(-0.28f, -0.82f, -0.50f)
            .castShadows(true)
            .build(engine, keyLightEntity)
        scene.addEntity(keyLightEntity)

        // Cool electric cyan rim light for razor-sharp silhouette edge separation
        LightManager.Builder(LightManager.Type.DIRECTIONAL)
            .color(0.35f, 0.78f, 1.0f)
            .intensity(48_000f)
            .direction(0.35f, -0.35f, 0.86f)
            .build(engine, rimLightEntity)
        scene.addEntity(rimLightEntity)

        // Soft magenta-violet opposing fill light for cinematic 3-point depth
        LightManager.Builder(LightManager.Type.DIRECTIONAL)
            .color(0.72f, 0.45f, 1.0f)
            .intensity(18_000f)
            .direction(-0.75f, -0.25f, 0.60f)
            .build(engine, fillLightEntity)
        scene.addEntity(fillLightEntity)

        // Dynamic holographic stage point light illuminating the character from below
        LightManager.Builder(LightManager.Type.POINT)
            .color(activeAccentRgb[0], activeAccentRgb[1], activeAccentRgb[2])
            .intensity(1400f)
            .falloff(0.32f)
            .position(0f, 0.012f, 0.034f)
            .build(engine, stageGlowLightEntity)
        scene.addEntity(stageGlowLightEntity)

        // Forward headlight spotlight (enabled when headlightsOn is toggled)
        LightManager.Builder(LightManager.Type.SPOT)
            .color(1.0f, 0.96f, 0.84f)
            .intensity(0f)
            .direction(0f, -0.25f, 1.0f)
            .position(0f, 0.026f, -0.006f)
            .falloff(0.45f)
            .spotLightCone(0.28f, 0.62f)
            .build(engine, headlightSpotEntity)
        scene.addEntity(headlightSpotEntity)
    }

    private fun updateStageAccentColor(rgb: FloatArray) {
        activeAccentRgb = rgb.copyOf()
        ringInnerMat?.apply {
            setParameter("baseColor", rgb[0], rgb[1], rgb[2], 1f)
            setParameter("emissiveColor", rgb[0], rgb[1], rgb[2], 2.6f)
        }
        val lm = engine.lightManager
        val glowInst = lm.getInstance(stageGlowLightEntity)
        if (glowInst != 0) lm.setColor(glowInst, rgb[0], rgb[1], rgb[2])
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
        updateStageAccentColor(member.accentRgb)
        brain.trigger(Act.APPEAR, System.nanoTime() / 1e9)
        voiceAudio.playChirp(member.voicePitch)
    }

    fun setDuet(enabled: Boolean) {
        duetEnabled = enabled
        partnerActor?.destroy(engine, scene)
        partnerActor = if (enabled) {
            ProceduralPuppetActor(engine, scene, meshFactory, clayMaterial, CastMember.JUNI, 0.056f)
        } else null
    }

    fun loadGlb(name: String, bytes: ByteBuffer) {
        activeActor.destroy(engine, scene)
        activeActor = GltfModelActor(engine, assetLoader, resourceLoader, scene, name, bytes)
        stageMode = StageMode.MODEL_VIEWER
        brain.trigger(Act.APPEAR, System.nanoTime() / 1e9)
    }

    fun spawnLantern() {
        if (lanterns.size >= 8 || clayMaterial == null) return
        val mi = clayMaterial.createInstance().apply {
            setParameter("baseColor", 1.0f, 0.80f, 0.44f, 1f)
            setParameter("roughness", 0.25f)
            setParameter("metallic", 0.0f)
            setParameter("emissiveColor", 1.0f, 0.68f, 0.24f, 3.2f)
        }
        val e = meshFactory.createSphereEntity(mi, castShadows = false, receiveShadows = false)
        scene.addEntity(e)
        lanterns += Lantern(e, 0f, 0.004f, 0.034f, 0.024f, 0f, lanterns.size * 1.7f)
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
        lanterns.forEach { it.vy += 0.018f; it.knocked = false }
    }

    override fun doFrame(frameTimeNanos: Long) {
        if (!running) return
        Choreographer.getInstance().postFrameCallback(this)

        val dt = if (lastFrameNanos == 0L) 1f / 60f
        else ((frameTimeNanos - lastFrameNanos) / 1e9).toFloat().coerceIn(0.001f, 0.1f)
        lastFrameNanos = frameTimeNanos
        stageTimeSec += dt
        val tSec = frameTimeNanos / 1e9

        // Lightweight 1Hz FPS counter
        fpsFrameCount++
        fpsAccumSec += dt
        if (fpsAccumSec >= 1.0f) {
            val fps = (fpsFrameCount / fpsAccumSec).toInt().coerceIn(1, 240)
            currentFps = fps
            fpsFrameCount = 0
            fpsAccumSec = 0f
            onFpsSample(fps)
        }

        // Poll thermal status once every 2 seconds (not 120x/sec!) and step down quality if warm
        if (stageTimeSec - lastThermalCheckSec >= 2.0f) {
            lastThermalCheckSec = stageTimeSec
            val hotNow = powerManager.currentThermalStatus >= PowerManager.THERMAL_STATUS_MODERATE
            if (hotNow != isThermallyThrottled) {
                isThermallyThrottled = hotNow
                qualityDirty = true
            }
        }

        if (qualityDirty) {
            qualityDirty = false
            val effective = if (isThermallyThrottled) {
                when (graphicsQuality) {
                    GraphicsQuality.ULTRA -> GraphicsQuality.BALANCED
                    GraphicsQuality.BALANCED -> GraphicsQuality.ECO
                    GraphicsQuality.ECO -> GraphicsQuality.ECO
                }
            } else graphicsQuality
            if (effective != appliedQuality) {
                appliedQuality = effective
                applyQualityToView(upperView, effective)
                applyQualityToView(lowerView, effective)
            }
        }

        voiceAudio.updateTalkPulse(tSec)
        val audioEnergy = max(voiceAudio.talkAmplitude, voiceAudio.listenAmplitude)

        // Live audio/beat-reactive stage lighting + headlight spotlight
        val lm = engine.lightManager
        val keyInst = lm.getInstance(keyLightEntity)
        lm.setIntensity(keyInst, if (nightLightEnabled) 24_000f else if (isThermallyThrottled) 78_000f else 98_000f)

        val glowInst = lm.getInstance(stageGlowLightEntity)
        if (glowInst != 0) {
            val pulse = 1.0f + 0.25f * sin(stageTimeSec * 2.4f) + audioEnergy * 0.95f
            lm.setIntensity(glowInst, (if (nightLightEnabled) 950f else 1450f) * pulse)
        }

        val spotInst = lm.getInstance(headlightSpotEntity)
        if (spotInst != 0) {
            lm.setIntensity(spotInst, if (headlightsOn) 44_000f else 0f)
        }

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

        val targetEye = when (trackingSource) {
            TrackingSource.CAMERA -> viewerTracker.primaryEye() ?: tiltEyeProvider(neutralEye)
            TrackingSource.TILT -> tiltEyeProvider(neutralEye)
            TrackingSource.DRAG -> Vec3(sin(dragYaw) * 0.46f, dragPitch, cos(dragYaw) * 0.46f)
        }
        val eye = eyeBlender.update(viewerTracker.primaryId, targetEye, tSec)

        val lookEye = viewerTracker.attentionEye() ?: eye
        val lookTarget = LookTarget(
            yaw = atan2(lookEye.x, max(lookEye.z, 0.05f)),
            pitch = atan2(lookEye.y - 0.05f, sqrt(lookEye.x * lookEye.x + lookEye.z * lookEye.z))
        )

        val beat = if (danceStyle != DanceStyle.NONE) { beatPhase += dt * (danceBpm / 60f); beatPhase } else null
        val pose = brain.step(tSec, dt, lookTarget, danceStyle, beat, voiceAudio.talkAmplitude, voiceAudio.listenAmplitude)
        if (turntableEnabled) { turntableAngle += dt * 0.7f; pose.spin += turntableAngle }

        val mainOffsetX = if (duetEnabled) -0.46f else 0f
        activeActor.applyPose(pose, brain.appearScale(tSec), brain.facing, dt, mainOffsetX, 0.50f)
        partnerActor?.applyPose(pose, 1f, brain.facing, dt, 0.46f, 0.52f)

        stepHolographicStage(dt, audioEnergy)
        stepWeather(dt)
        stepSpeedStreaks(dt)
        stepHeadlights()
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

    private fun hideEntity(entity: Int) {
        val tm = engine.transformManager
        Matrix.setIdentityM(tempMat, 0)
        Matrix.translateM(tempMat, 0, 0f, -2f, 0f)
        Matrix.scaleM(tempMat, 0, 0.0001f, 0.0001f, 0.0001f)
        tm.setTransform(tm.getInstance(entity), tempMat)
    }

    private fun stepHolographicStage(dt: Float, audioEnergy: Float) {
        val tm = engine.transformManager
        val audioBoost = 1f + audioEnergy * 0.11f

        if (ringInnerEntity != 0) {
            val s = 0.082f * audioBoost
            Matrix.setIdentityM(tempMat, 0)
            Matrix.translateM(tempMat, 0, 0f, 0.0012f + sin(stageTimeSec * 2.0f) * 0.0008f, 0.034f)
            Matrix.rotateM(tempMat, 0, stageTimeSec * 26f, 0f, 1f, 0f)
            Matrix.scaleM(tempMat, 0, s, 0.045f, s)
            tm.setTransform(tm.getInstance(ringInnerEntity), tempMat)
        }
        if (ringOuterEntity != 0) {
            val s = 0.118f * (1f + sin(stageTimeSec * 1.4f) * 0.015f + audioEnergy * 0.05f)
            Matrix.setIdentityM(tempMat, 0)
            Matrix.translateM(tempMat, 0, 0f, 0.0004f, 0.034f)
            Matrix.rotateM(tempMat, 0, -stageTimeSec * 14f, 0f, 1f, 0f)
            Matrix.scaleM(tempMat, 0, s, 0.04f, s)
            tm.setTransform(tm.getInstance(ringOuterEntity), tempMat)
        }

        val activeMoteCount = if (appliedQuality == GraphicsQuality.ECO) 8 else ambientMotes.size
        for (i in ambientMotes.indices) {
            val m = ambientMotes[i]
            if (i >= activeMoteCount) {
                hideEntity(m.entity)
                continue
            }
            m.angle += m.speed * dt
            m.y += (0.007f + audioEnergy * 0.012f) * dt
            if (m.y > 0.105f) m.y = 0.003f
            val x = cos(m.angle) * m.radius
            val z = 0.034f + sin(m.angle) * m.radius
            val twinkle = m.size * (0.75f + 0.35f * sin(stageTimeSec * 3.5f + m.phase))
            Matrix.setIdentityM(tempMat, 0)
            Matrix.translateM(tempMat, 0, x, m.y, z)
            Matrix.scaleM(tempMat, 0, twinkle, twinkle, twinkle)
            tm.setTransform(tm.getInstance(m.entity), tempMat)
        }
    }

    private fun stepWeather(dt: Float) {
        val intensity = weatherIntensity.coerceIn(0f, 1f)
        if (intensity <= 0.01f) {
            if (weatherWasActive) {
                weatherDrops.forEach { hideEntity(it.entity) }
                weatherWasActive = false
            }
            return
        }
        weatherWasActive = true
        val tm = engine.transformManager
        val activeCount = (weatherDrops.size * intensity).toInt().coerceIn(4, weatherDrops.size)
        val speedMul = 0.65f + intensity * 1.15f
        val windX = 0.025f * intensity
        for (i in weatherDrops.indices) {
            val d = weatherDrops[i]
            if (i >= activeCount) {
                hideEntity(d.entity)
                continue
            }
            d.y -= d.speed * speedMul * dt
            d.x += windX * dt
            if (d.y < 0.001f) {
                d.y = 0.125f
                if (d.x > 0.105f) d.x = -0.10f
            }
            Matrix.setIdentityM(tempMat, 0)
            Matrix.translateM(tempMat, 0, d.x, d.y, d.z)
            Matrix.rotateM(tempMat, 0, -10f * intensity, 0f, 0f, 1f)
            Matrix.scaleM(tempMat, 0, 0.0011f, d.length * (0.7f + 0.6f * intensity), 0.0011f)
            tm.setTransform(tm.getInstance(d.entity), tempMat)
        }
    }

    private fun stepSpeedStreaks(dt: Float) {
        val active = stageMode == StageMode.REAL_OBJECT && realObjectSpeedKmh > 1f
        if (!active) {
            if (streaksWereActive) {
                speedStreaks.forEach { hideEntity(it.entity) }
                streaksWereActive = false
            }
            return
        }
        streaksWereActive = true
        val tm = engine.transformManager
        val velocity = (realObjectSpeedKmh / 200f) * 0.42f + 0.04f
        val horizontal = travelDirection == TravelDirection.LEFT || travelDirection == TravelDirection.RIGHT
        val dirSign = when (travelDirection) {
            TravelDirection.RIGHT, TravelDirection.TOWARD -> 1f
            TravelDirection.LEFT, TravelDirection.AWAY -> -1f
        }
        for (s in speedStreaks) {
            s.offset += velocity * dirSign * dt
            if (s.offset > 0.115f) s.offset = -0.115f
            if (s.offset < -0.115f) s.offset = 0.115f
            val x = if (horizontal) s.offset else s.lane
            val z = if (horizontal) 0.048f + s.lane * 0.72f else 0.048f + s.offset * 0.72f
            Matrix.setIdentityM(tempMat, 0)
            Matrix.translateM(tempMat, 0, x, -0.0014f, z)
            if (horizontal) {
                Matrix.scaleM(tempMat, 0, s.length * (0.6f + realObjectSpeedKmh / 140f), 0.0009f, 0.0016f)
            } else {
                Matrix.scaleM(tempMat, 0, 0.0016f, 0.0009f, s.length * (0.6f + realObjectSpeedKmh / 140f))
            }
            tm.setTransform(tm.getInstance(s.entity), tempMat)
        }
    }

    private fun stepHeadlights() {
        if (!headlightsOn) {
            if (headlightsWereActive) {
                headlightEntities.forEach { hideEntity(it) }
                headlightsWereActive = false
            }
            return
        }
        headlightsWereActive = true
        val tm = engine.transformManager
        val xOffsets = floatArrayOf(-0.022f, 0.022f)
        for (i in headlightEntities.indices) {
            Matrix.setIdentityM(tempMat, 0)
            Matrix.translateM(tempMat, 0, xOffsets[i], 0.012f, 0.068f)
            Matrix.rotateM(tempMat, 0, 82f, 1f, 0f, 0f)
            Matrix.scaleM(tempMat, 0, 0.007f, 0.046f, 0.007f)
            tm.setTransform(tm.getInstance(headlightEntities[i]), tempMat)
        }
    }

    private fun stepLanterns(dt: Float) {
        val tm = engine.transformManager
        val iter = lanterns.iterator()
        while (iter.hasNext()) {
            val l = iter.next()
            l.age += dt
            l.vy += (0.022f - l.vy) * (dt * 1.2f).coerceAtMost(1f)
            l.x += sin(l.age * 0.9f + l.seed) * 0.005f * dt
            l.z += cos(l.age * 0.7f + l.seed * 1.3f) * 0.004f * dt
            l.y += l.vy * dt
            if (l.y >= 0.088f) {
                l.y = 0.088f
                if (!l.knocked) { l.knocked = true; triggerKnockHaptic(false) }
                l.vy = -0.006f
            }
            Matrix.setIdentityM(tempMat, 0)
            Matrix.translateM(tempMat, 0, l.x, l.y, l.z)
            Matrix.scaleM(tempMat, 0, 0.014f, 0.018f, 0.014f)
            tm.setTransform(tm.getInstance(l.entity), tempMat)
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
        ambientMotes.forEach {
            scene.removeEntities(intArrayOf(it.entity))
            engine.destroyEntity(it.entity)
            EntityManager.get().destroy(it.entity)
        }
        ambientMotes.clear()
        weatherDrops.forEach {
            scene.removeEntities(intArrayOf(it.entity))
            engine.destroyEntity(it.entity)
            EntityManager.get().destroy(it.entity)
        }
        weatherDrops.clear()
        speedStreaks.forEach {
            scene.removeEntities(intArrayOf(it.entity))
            engine.destroyEntity(it.entity)
            EntityManager.get().destroy(it.entity)
        }
        speedStreaks.clear()
        headlightEntities.forEach {
            scene.removeEntities(intArrayOf(it))
            engine.destroyEntity(it)
            EntityManager.get().destroy(it)
        }
        headlightEntities.clear()
        listOf(keyLightEntity, rimLightEntity, fillLightEntity, stageGlowLightEntity, headlightSpotEntity).forEach {
            scene.removeEntities(intArrayOf(it))
            engine.destroyEntity(it)
            EntityManager.get().destroy(it)
        }
        engine.destroyColorGrading(colorGrading)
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
