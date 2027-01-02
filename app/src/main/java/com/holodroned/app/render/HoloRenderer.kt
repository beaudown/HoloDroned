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
import android.os.Build
import com.holodroned.app.core.Act
import com.holodroned.app.core.Brain
import com.holodroned.app.core.DanceStyle
import com.holodroned.app.core.DisplayLayout
import com.holodroned.app.core.Emotion
import com.holodroned.app.core.EyeBlender
import com.holodroned.app.core.LookTarget
import com.holodroned.app.core.MotionStyle
import com.holodroned.app.core.OffAxis
import com.holodroned.app.core.Presentation
import com.holodroned.app.core.SocialContext
import com.holodroned.app.core.TrackingSource
import com.holodroned.app.core.Vec2
import com.holodroned.app.core.Vec3
import com.holodroned.app.core.ViewerTracker
import com.holodroned.app.fold.HingeState
import org.json.JSONArray
import org.json.JSONObject
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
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

enum class StageTheme(val label: String) {
    CYBER_DOCK("Cyber Dock"),
    PURE_BLACK("Pure Black"),
    ZEN_GARDEN("Zen Garden"),
    COZY_LAMP("Cozy Lamp"),
    STARFIELD("Starfield")
}

enum class VoicePhase {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING
}

enum class TravelDirection(val label: String) { LEFT("Left"), RIGHT("Right"), AWAY("Away"), TOWARD("Toward") }

data class Lantern(val entity: Int, var x: Float, var y: Float, var z: Float, var vy: Float, var age: Float, val seed: Float, var knocked: Boolean = false)

data class HoloOrb(
    val entity: Int,
    var x: Float,
    var y: Float,
    var z: Float,
    var vx: Float,
    var vy: Float,
    var vz: Float,
    var age: Float = 0f
)

data class HoloDie(
    val entity: Int,
    val sides: Int,
    val resultText: String,
    val onSettled: (String) -> Unit,
    var x: Float,
    var y: Float,
    var z: Float,
    var vx: Float,
    var vy: Float,
    var vz: Float,
    var rx: Float = 0f,
    var ry: Float = 0f,
    var age: Float = 0f,
    var reported: Boolean = false
)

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
    private val onFpsSample: (Int) -> Unit = {},
    private val onVoiceTelemetry: (VoicePhase, Float) -> Unit = { _, _ -> }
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
    private val partnerBrain = Brain(seed = 42L)

    @Volatile var stageMode: StageMode = StageMode.COMPANION
    @Volatile var stageTheme: StageTheme = StageTheme.CYBER_DOCK; private set
    @Volatile var bodyStyle: BodyStyle = BodyStyle.CHIBI; private set
    @Volatile var skinStyle: SkinStyle = SkinStyle.HOLO; private set
    @Volatile var motionStyle: MotionStyle = MotionStyle.NATURAL; private set
    @Volatile var graphicsQuality: GraphicsQuality = GraphicsQuality.BALANCED; private set
    @Volatile var batterySaverEnabled: Boolean = false; private set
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
    @Volatile var flatOrbitYaw: Float = 0f
    private var smoothFlatDist: Float = 0.235f
    private var smoothFlatTargetY: Float = 0.044f
    private var smoothFlatCamY: Float = 0.072f
    private var smoothFlatYaw: Float = 0f

    @Volatile private var qualityDirty: Boolean = true
    private var appliedQuality: GraphicsQuality = GraphicsQuality.BALANCED
    private var isThermallyThrottled: Boolean = false
    private var lastThermalCheckSec: Float = -10f
    private var lastRenderNanos: Long = 0L
    private var fpsFrameCount: Int = 0
    private var fpsAccumSec: Float = 0f
    private var lastTelemetrySec: Float = -1f
    private var lastVoicePhase: VoicePhase = VoicePhase.IDLE
    private var causticFlash: Float = 0f
    private var lastSurfaceW: Int = 0
    private var lastSurfaceH: Int = 0
    private var lastSplitPx: Int = 0
    private var lastEye: Vec3 = Vec3(0f, 0.22f, 0.46f)
    private var lastRawCameraEye: Vec3? = null
    private var cameraEyeOffset: Vec3 = Vec3(0f, 0f, 0f)
    private var deckEntity: Int = 0
    private var outerPedestalEntity: Int = 0
    private var innerPedestalEntity: Int = 0

    var activeActor: StageActor = ProceduralPuppetActor(engine, scene, meshFactory, clayMaterial, CastMember.PIM, bodyStyle = BodyStyle.CHIBI, skinStyle = SkinStyle.HOLO)
        private set
    private var partnerActor: ProceduralPuppetActor? = null
    private var activeAccentRgb: FloatArray = CastMember.PIM.accentRgb.copyOf()

    private val lanterns = mutableListOf<Lantern>()
    private val holoOrbs = mutableListOf<HoloOrb>()
    private val holoDice = mutableListOf<HoloDie>()
    private val ambientMotes = mutableListOf<AmbientMote>()
    private val weatherDrops = mutableListOf<WeatherDrop>()
    private val speedStreaks = mutableListOf<SpeedStreak>()
    private val headlightEntities = mutableListOf<Int>()
    private val listenEqBars = mutableListOf<Int>()
    private val listenPulseRings = mutableListOf<Int>()
    private var listenFxMat: MaterialInstance? = null
    private var causticRingEntity: Int = 0
    private var causticMat: MaterialInstance? = null
    private var weatherWasActive: Boolean = true
    private var streaksWereActive: Boolean = true
    private var headlightsWereActive: Boolean = true
    private var listenFxWasActive: Boolean = true

    private val tempMat = FloatArray(16)
    private var calibratedNeutralEyeZ: Float = 0.46f
    private val neutralEye: Vec3 get() = Vec3(0f, 0.22f, calibratedNeutralEyeZ)
    private var lastFrameNanos: Long = 0L
    private var beatPhase: Float = 0f
    private var turntableAngle: Float = 0f
    private var stageTimeSec: Float = 0f
    private var running: Boolean = false
    private var screenWidthMeters: Float = 0.1541f
    private var screenHeightMeters: Float = 0.1163f
    @Volatile var calibratedScreenWidthMeters: Float? = null; private set
    @Volatile var calibratedScreenHeightMeters: Float? = null; private set

    private val vibrator = (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
    private val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager

    private val keyLightEntity = EntityManager.get().create()
    private val rimLightEntity = EntityManager.get().create()
    private val fillLightEntity = EntityManager.get().create()
    private val stageGlowLightEntity = EntityManager.get().create()
    private val headlightSpotEntity = EntityManager.get().create()

    private val skybox: Skybox = Skybox.Builder().color(0.015f, 0.02f, 0.042f, 1.0f).build(engine)
    private val pureBlackSkybox: Skybox = Skybox.Builder().color(0.0f, 0.0f, 0.0f, 1.0f).build(engine)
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

    fun setBatterySaver(enabled: Boolean) {
        batterySaverEnabled = enabled
        qualityDirty = true
    }

    fun setMotionStyle(style: MotionStyle) {
        motionStyle = style
        brain.motionStyle = style
        partnerBrain.motionStyle = style
    }

    fun setBodyStyle(style: BodyStyle) {
        if (bodyStyle == style) return
        bodyStyle = style
        rebuildProceduralActors()
    }

    fun setSkinStyle(style: SkinStyle) {
        if (skinStyle == style) return
        skinStyle = style
        rebuildProceduralActors()
    }

    private fun rebuildProceduralActors() {
        val current = activeActor
        if (current is ProceduralPuppetActor) {
            val member = current.member
            current.destroy(engine, scene)
            activeActor = ProceduralPuppetActor(engine, scene, meshFactory, clayMaterial, member, bodyStyle = bodyStyle, skinStyle = skinStyle)
        }
        if (duetEnabled) {
            val leadMember = (activeActor as? ProceduralPuppetActor)?.member ?: CastMember.PIM
            partnerActor?.destroy(engine, scene)
            partnerActor = ProceduralPuppetActor(engine, scene, meshFactory, clayMaterial, pickPartnerMember(leadMember), 0.058f, bodyStyle = bodyStyle, skinStyle = skinStyle)
        }
    }

    fun setStageTheme(theme: StageTheme) {
        stageTheme = theme
        val isPureBlack = theme == StageTheme.PURE_BLACK
        scene.skybox = if (isPureBlack) pureBlackSkybox else skybox
        val lm = engine.lightManager
        val keyI = lm.getInstance(keyLightEntity)
        val rimI = lm.getInstance(rimLightEntity)
        val fillI = lm.getInstance(fillLightEntity)
        when (theme) {
            StageTheme.PURE_BLACK -> {
                renderer.clearOptions = renderer.clearOptions.apply { clear = true; clearColor = doubleArrayOf(0.0, 0.0, 0.0, 1.0) }
                if (keyI != 0) lm.setColor(keyI, 1.0f, 0.98f, 0.95f)
                if (rimI != 0) { lm.setColor(rimI, 0.42f, 0.85f, 1.0f); lm.setIntensity(rimI, 64_000f) }
                if (fillI != 0) lm.setColor(fillI, 0.65f, 0.55f, 1.0f)
            }
            StageTheme.CYBER_DOCK -> {
                renderer.clearOptions = renderer.clearOptions.apply { clear = true; clearColor = doubleArrayOf(0.015, 0.020, 0.042, 1.0) }
                if (keyI != 0) lm.setColor(keyI, 1.0f, 0.96f, 0.90f)
                if (rimI != 0) { lm.setColor(rimI, 0.35f, 0.78f, 1.0f); lm.setIntensity(rimI, 48_000f) }
                if (fillI != 0) lm.setColor(fillI, 0.72f, 0.45f, 1.0f)
                ringOuterMat?.setParameter("emissiveColor", 0.25f, 0.58f, 1.0f, 1.7f)
            }
            StageTheme.ZEN_GARDEN -> {
                renderer.clearOptions = renderer.clearOptions.apply { clear = true; clearColor = doubleArrayOf(0.012, 0.032, 0.024, 1.0) }
                if (keyI != 0) lm.setColor(keyI, 0.95f, 1.0f, 0.88f)
                if (rimI != 0) { lm.setColor(rimI, 0.30f, 0.95f, 0.62f); lm.setIntensity(rimI, 48_000f) }
                if (fillI != 0) lm.setColor(fillI, 0.55f, 0.85f, 0.45f)
                ringOuterMat?.setParameter("emissiveColor", 0.22f, 0.88f, 0.55f, 1.7f)
            }
            StageTheme.COZY_LAMP -> {
                renderer.clearOptions = renderer.clearOptions.apply { clear = true; clearColor = doubleArrayOf(0.035, 0.022, 0.014, 1.0) }
                if (keyI != 0) lm.setColor(keyI, 1.0f, 0.84f, 0.62f)
                if (rimI != 0) { lm.setColor(rimI, 1.0f, 0.62f, 0.28f); lm.setIntensity(rimI, 48_000f) }
                if (fillI != 0) lm.setColor(fillI, 0.95f, 0.52f, 0.30f)
                ringOuterMat?.setParameter("emissiveColor", 1.0f, 0.68f, 0.28f, 1.8f)
            }
            StageTheme.STARFIELD -> {
                renderer.clearOptions = renderer.clearOptions.apply { clear = true; clearColor = doubleArrayOf(0.008, 0.008, 0.022, 1.0) }
                if (keyI != 0) lm.setColor(keyI, 0.88f, 0.90f, 1.0f)
                if (rimI != 0) { lm.setColor(rimI, 0.68f, 0.45f, 1.0f); lm.setIntensity(rimI, 48_000f) }
                if (fillI != 0) lm.setColor(fillI, 0.45f, 0.72f, 1.0f)
                ringOuterMat?.setParameter("emissiveColor", 0.70f, 0.46f, 1.0f, 2.0f)
            }
        }
        updateStagePedestalVisibility(!isPureBlack)
        qualityDirty = true
        causticFlash = if (isPureBlack) 0f else 0.7f
    }

    private fun updateStagePedestalVisibility(visible: Boolean) {
        val tm = engine.transformManager
        if (!visible) {
            if (deckEntity != 0) hideEntity(deckEntity)
            if (outerPedestalEntity != 0) hideEntity(outerPedestalEntity)
            if (innerPedestalEntity != 0) hideEntity(innerPedestalEntity)
            if (ringInnerEntity != 0) hideEntity(ringInnerEntity)
            if (ringOuterEntity != 0) hideEntity(ringOuterEntity)
            if (causticRingEntity != 0) hideEntity(causticRingEntity)
            ambientMotes.forEach { hideEntity(it.entity) }
        } else {
            if (deckEntity != 0) {
                Matrix.setIdentityM(tempMat, 0)
                Matrix.translateM(tempMat, 0, 0f, -0.0045f, 0.052f)
                Matrix.scaleM(tempMat, 0, 0.24f, 0.004f, 0.18f)
                tm.setTransform(tm.getInstance(deckEntity), tempMat)
            }
            if (outerPedestalEntity != 0) {
                Matrix.setIdentityM(tempMat, 0)
                Matrix.translateM(tempMat, 0, 0f, -0.0018f, 0.034f)
                Matrix.scaleM(tempMat, 0, 0.112f, 0.0022f, 0.112f)
                tm.setTransform(tm.getInstance(outerPedestalEntity), tempMat)
            }
            if (innerPedestalEntity != 0) {
                Matrix.setIdentityM(tempMat, 0)
                Matrix.translateM(tempMat, 0, 0f, -0.0005f, 0.034f)
                Matrix.scaleM(tempMat, 0, 0.076f, 0.0012f, 0.076f)
                tm.setTransform(tm.getInstance(innerPedestalEntity), tempMat)
            }
        }
    }

    fun activeAnimationNames(): List<String> = activeActor.animationNames()

    fun playActiveClip(clip: String): Boolean = activeActor.playAnimation(clip, loop = true)

    fun rollHoloDie(sides: Int = 6, onSettled: (String) -> Unit = {}) {
        if (holoDice.size >= 3 || clayMaterial == null) return
        val s = sides.coerceIn(2, 100)
        val rollVal = ((System.nanoTime() and 0x7FFFFFFFL) % s).toInt() + 1
        val resultText = if (s == 2) {
            if (rollVal == 1) "Coin Flip: Heads!" else "Coin Flip: Tails!"
        } else {
            "Rolled d$s: $rollVal"
        }
        val mi = clayMaterial.createInstance().apply {
            setParameter("baseColor", 0.98f, 0.78f, 0.24f, 1f)
            setParameter("roughness", 0.14f)
            setParameter("metallic", 0.35f)
            setParameter("emissiveColor", 0.98f, 0.66f, 0.18f, 3.2f)
        }
        val e = if (s == 2) meshFactory.createCylinderEntity(mi, castShadows = true, receiveShadows = false)
        else meshFactory.createRoundedBoxEntity(mi, castShadows = true, receiveShadows = false)
        scene.addEntity(e)
        val dir = if (holoDice.size % 2 == 0) 1f else -1f
        holoDice += HoloDie(e, s, resultText, onSettled, 0f, 0.056f, 0.030f, 0.055f * dir, 0.18f, 0.045f)
        val tSec = System.nanoTime() / 1e9
        brain.trigger(Act.CHEER, tSec)
        brain.setEmotion(Emotion.EXCITED, tSec, 4.0)
        voiceAudio.playChirp(1.35f)
        causticFlash = 0.9f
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
        val isPureBlack = stageTheme == StageTheme.PURE_BLACK
        val ecoMode = quality == GraphicsQuality.ECO || batterySaverEnabled
        view.isShadowingEnabled = !ecoMode && !isPureBlack
        view.multiSampleAntiAliasingOptions = View.MultiSampleAntiAliasingOptions().apply {
            enabled = !ecoMode
            sampleCount = when {
                ecoMode -> 1
                quality == GraphicsQuality.BALANCED -> 2
                else -> 4
            }
        }
        view.dynamicResolutionOptions = View.DynamicResolutionOptions().apply {
            enabled = true
            homogeneousScaling = true
            minScale = when {
                ecoMode -> 0.60f
                quality == GraphicsQuality.BALANCED -> 0.75f
                else -> 0.88f
            }
            maxScale = 1.0f
            this.quality = when {
                ecoMode -> View.QualityLevel.LOW
                quality == GraphicsQuality.BALANCED -> View.QualityLevel.MEDIUM
                else -> View.QualityLevel.HIGH
            }
        }
        view.bloomOptions = View.BloomOptions().apply {
            enabled = !(isPureBlack && batterySaverEnabled)
            strength = when {
                ecoMode -> 0.14f
                quality == GraphicsQuality.BALANCED -> 0.22f
                else -> 0.28f
            }
            resolution = when {
                ecoMode -> 220
                quality == GraphicsQuality.BALANCED -> 300
                else -> 360
            }
            levels = if (ecoMode) 4 else 6
            threshold = true
            highlight = 1.0f
        }
        view.ambientOcclusionOptions = View.AmbientOcclusionOptions().apply {
            enabled = !ecoMode && !isPureBlack
            radius = 0.04f
            intensity = if (quality == GraphicsQuality.ULTRA) 1.3f else 1.05f
            this.quality = if (quality == GraphicsQuality.ULTRA) View.QualityLevel.HIGH else View.QualityLevel.MEDIUM
        }
    }

    private fun setupHolographicStage() {
        val mat = clayMaterial ?: return
        val tm = engine.transformManager

        val deckMat = mat.createInstance().apply {
            setParameter("baseColor", 0.04f, 0.055f, 0.095f, 1f)
            setParameter("roughness", 0.20f)
            setParameter("metallic", 0.48f)
            setParameter("emissiveColor", 0f, 0f, 0f, 0f)
        }
        deckEntity = meshFactory.createBoxEntity(deckMat, castShadows = false, receiveShadows = true)
        scene.addEntity(deckEntity)
        stageEntities += deckEntity

        val outerPedestalMat = mat.createInstance().apply {
            setParameter("baseColor", 0.09f, 0.12f, 0.19f, 1f)
            setParameter("roughness", 0.16f)
            setParameter("metallic", 0.74f)
            setParameter("emissiveColor", 0f, 0f, 0f, 0f)
        }
        outerPedestalEntity = meshFactory.createCylinderEntity(outerPedestalMat, castShadows = false, receiveShadows = true)
        scene.addEntity(outerPedestalEntity)
        stageEntities += outerPedestalEntity

        val innerPedestalMat = mat.createInstance().apply {
            setParameter("baseColor", 0.11f, 0.15f, 0.24f, 1f)
            setParameter("roughness", 0.12f)
            setParameter("metallic", 0.68f)
            setParameter("emissiveColor", 0.01f, 0.06f, 0.10f, 0.35f)
        }
        innerPedestalEntity = meshFactory.createCylinderEntity(innerPedestalMat, castShadows = false, receiveShadows = true)
        scene.addEntity(innerPedestalEntity)
        stageEntities += innerPedestalEntity
        updateStagePedestalVisibility(stageTheme != StageTheme.PURE_BLACK)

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

        // Reactive caustic floor reflection halo
        causticMat = mat.createInstance().apply {
            setParameter("baseColor", 0.22f, 0.85f, 1.0f, 1f)
            setParameter("roughness", 0.1f)
            setParameter("metallic", 0.0f)
            setParameter("emissiveColor", 0.18f, 0.82f, 1.0f, 1.4f)
        }
        causticRingEntity = meshFactory.createTorusEntity(causticMat!!, castShadows = false, receiveShadows = false)
        scene.addEntity(causticRingEntity)
        stageEntities += causticRingEntity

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

        listenFxMat = mat.createInstance().apply {
            setParameter("baseColor", 0.08f, 1.0f, 0.74f, 1f)
            setParameter("roughness", 0.12f)
            setParameter("metallic", 0.05f)
            setParameter("emissiveColor", 0.08f, 1.0f, 0.74f, 3.6f)
        }
        repeat(16) {
            val e = meshFactory.createRoundedBoxEntity(listenFxMat!!, castShadows = false, receiveShadows = false)
            scene.addEntity(e)
            listenEqBars += e
        }
        repeat(2) {
            val e = meshFactory.createTorusEntity(listenFxMat!!, castShadows = false, receiveShadows = false)
            scene.addEntity(e)
            listenPulseRings += e
        }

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
        LightManager.Builder(LightManager.Type.DIRECTIONAL)
            .color(1.0f, 0.96f, 0.90f)
            .intensity(98_000f)
            .direction(-0.28f, -0.82f, -0.50f)
            .castShadows(true)
            .build(engine, keyLightEntity)
        scene.addEntity(keyLightEntity)

        LightManager.Builder(LightManager.Type.DIRECTIONAL)
            .color(0.35f, 0.78f, 1.0f)
            .intensity(48_000f)
            .direction(0.35f, -0.35f, 0.86f)
            .build(engine, rimLightEntity)
        scene.addEntity(rimLightEntity)

        LightManager.Builder(LightManager.Type.DIRECTIONAL)
            .color(0.72f, 0.45f, 1.0f)
            .intensity(18_000f)
            .direction(-0.75f, -0.25f, 0.60f)
            .build(engine, fillLightEntity)
        scene.addEntity(fillLightEntity)

        LightManager.Builder(LightManager.Type.POINT)
            .color(activeAccentRgb[0], activeAccentRgb[1], activeAccentRgb[2])
            .intensity(1400f)
            .falloff(0.32f)
            .position(0f, 0.012f, 0.034f)
            .build(engine, stageGlowLightEntity)
        scene.addEntity(stageGlowLightEntity)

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

    private fun pickPartnerMember(lead: CastMember): CastMember {
        val entries = CastMember.entries
        val idx = entries.indexOf(lead)
        return entries[(idx + 1) % entries.size]
    }

    fun selectCastMember(member: CastMember) {
        activeActor.destroy(engine, scene)
        activeActor = ProceduralPuppetActor(engine, scene, meshFactory, clayMaterial, member, bodyStyle = bodyStyle, skinStyle = skinStyle)
        updateStageAccentColor(member.accentRgb)
        if (duetEnabled && partnerActor?.member == member) {
            partnerActor?.destroy(engine, scene)
            partnerActor = ProceduralPuppetActor(engine, scene, meshFactory, clayMaterial, pickPartnerMember(member), 0.058f, bodyStyle = bodyStyle, skinStyle = skinStyle)
        }
        brain.trigger(Act.APPEAR, System.nanoTime() / 1e9)
        brain.setEmotion(Emotion.HAPPY, System.nanoTime() / 1e9, 4.0)
        voiceAudio.playChirp(member.voicePitch)
    }

    fun setDuet(enabled: Boolean) {
        duetEnabled = enabled
        partnerActor?.destroy(engine, scene)
        partnerActor = if (enabled) {
            val leadMember = (activeActor as? ProceduralPuppetActor)?.member ?: CastMember.PIM
            partnerBrain.trigger(Act.APPEAR, System.nanoTime() / 1e9)
            ProceduralPuppetActor(engine, scene, meshFactory, clayMaterial, pickPartnerMember(leadMember), 0.058f, bodyStyle = bodyStyle, skinStyle = skinStyle)
        } else null
    }

    fun applyCalibrationProfile(widthMeters: Float?, heightMeters: Float?, neutralEyeZ: Float?) {
        calibratedScreenWidthMeters = widthMeters?.takeIf { it in 0.05f..0.40f }
        calibratedScreenHeightMeters = heightMeters?.takeIf { it in 0.05f..0.40f }
        if (neutralEyeZ != null && neutralEyeZ in 0.20f..0.95f) {
            calibratedNeutralEyeZ = neutralEyeZ
        }
    }

    fun effectiveScreenWidthMeters(): Float = calibratedScreenWidthMeters ?: screenWidthMeters
    fun effectiveScreenHeightMeters(): Float = calibratedScreenHeightMeters ?: screenHeightMeters

    fun buildScreenCalibrationReport(): JSONObject {
        val dm = context.resources.displayMetrics
        val hinge = hingeStateProvider()
        return JSONObject().apply {
            put("device_model", Build.MODEL ?: "Android")
            put("surface_w_px", lastSurfaceW)
            put("surface_h_px", lastSurfaceH)
            put("window_w_px", hinge.windowWidthPx)
            put("window_h_px", hinge.windowHeightPx)
            put("display_w_px", dm.widthPixels)
            put("display_h_px", dm.heightPixels)
            put("xdpi", dm.xdpi.toDouble())
            put("ydpi", dm.ydpi.toDouble())
            put("density", dm.density.toDouble())
            put("screen_width_m", effectiveScreenWidthMeters().toDouble())
            put("screen_height_m", effectiveScreenHeightMeters().toDouble())
            put("raw_display_width_m", screenWidthMeters.toDouble())
            put("raw_display_height_m", screenHeightMeters.toDouble())
            put("calibrated_override_active", calibratedScreenWidthMeters != null || calibratedScreenHeightMeters != null)
            put("neutral_eye_z_m", calibratedNeutralEyeZ.toDouble())
            put("hinge_angle_deg", hinge.angleDegrees.toDouble())
            put("split_ratio", hinge.splitRatio.toDouble())
            put("calibration_offset", hinge.calibrationOffset.toDouble())
            put("split_px", lastSplitPx)
            put("has_folding_feature", hinge.hasFoldingFeature)
            put("hinge_separating", hinge.isSeparating)
            put("hinge_orientation", if (hinge.isHorizontalHinge) "horizontal" else "vertical")
            put("hinge_bounds_px", JSONArray(listOf(hinge.hingeBoundsLeft, hinge.hingeBoundsTop, hinge.hingeBoundsRight, hinge.hingeBoundsBottom)))
            put("posture", hinge.presentation.name.lowercase())
            put("eye_x_m", lastEye.x.toDouble())
            put("eye_y_m", lastEye.y.toDouble())
            put("eye_z_m", lastEye.z.toDouble())
            put("tracking_source", trackingSource.name.lowercase())
            put("body_style", bodyStyle.name.lowercase())
            put("skin_style", skinStyle.name.lowercase())
            put("motion_style", motionStyle.name.lowercase())
            put("stage_theme", stageTheme.name.lowercase())
            put("graphics_quality", graphicsQuality.name.lowercase())
            put("battery_saver", batterySaverEnabled)
            put("fps", currentFps)
            put("timestamp_ms", System.currentTimeMillis())
        }
    }

    fun loadGlb(name: String, bytes: ByteBuffer): Boolean {
        val loaded = runCatching { GltfModelActor(engine, assetLoader, resourceLoader, scene, name, bytes) }.getOrNull() ?: return false
        activeActor.destroy(engine, scene)
        activeActor = loaded
        stageMode = StageMode.MODEL_VIEWER
        brain.trigger(Act.APPEAR, System.nanoTime() / 1e9)
        return true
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

    /**
     * Launch an interactive glowing 3D Holo-Orb with gravity, stage bounce, crease ricochet,
     * and dynamic character gaze tracking.
     */
    fun tossHoloOrb(vx: Float = 0.05f, vz: Float = 0.04f) {
        if (holoOrbs.size >= 5 || clayMaterial == null) return
        val mi = clayMaterial.createInstance().apply {
            setParameter("baseColor", 0.14f, 0.96f, 1.0f, 1f)
            setParameter("roughness", 0.10f)
            setParameter("metallic", 0.25f)
            setParameter("emissiveColor", 0.10f, 0.92f, 1.0f, 3.8f)
        }
        val e = meshFactory.createSphereEntity(mi, castShadows = true, receiveShadows = false)
        scene.addEntity(e)
        val clampedVx = vx.coerceIn(-0.18f, 0.18f)
        val clampedVz = vz.coerceIn(-0.14f, 0.16f)
        holoOrbs += HoloOrb(e, 0f, 0.046f, 0.034f, clampedVx, 0.16f, clampedVz)
        val tSec = System.nanoTime() / 1e9
        brain.setEmotion(Emotion.EXCITED, tSec, 4.5)
        voiceAudio.playChirp(1.42f)
        causticFlash = 1.0f
    }

    fun triggerKnockHaptic(heavy: Boolean = false) {
        vibrator.vibrate(VibrationEffect.createPredefined(if (heavy) VibrationEffect.EFFECT_CLICK else VibrationEffect.EFFECT_TICK))
        voiceAudio.playKnock(if (heavy) 0.9f else 0.5f)
    }

    /** Camera re-center (inspired by a hardware gimbal's recenter button): snaps camera eye offset, orbit, drag, turntable, and companion facing to dead center. */
    fun recenterView() {
        lastRawCameraEye?.let { raw ->
            cameraEyeOffset = Vec3(
                (raw.x - neutralEye.x).coerceIn(-0.35f, 0.35f),
                (raw.y - neutralEye.y).coerceIn(-0.28f, 0.28f),
                (raw.z - neutralEye.z).coerceIn(-0.25f, 0.25f)
            )
        } ?: run {
            cameraEyeOffset = Vec3(0f, 0f, 0f)
        }
        flatOrbitYaw = 0f
        dragYaw = 0f
        dragPitch = 0.25f
        turntableAngle = 0f
        brain.resetOrientation()
        partnerBrain.resetOrientation()
        causticFlash = 0.85f
        triggerKnockHaptic(false)
    }

    fun onStageTapped() {
        if (stageMode == StageMode.REAL_OBJECT && lowerTouchLockout) return
        val tSec = System.nanoTime() / 1e9
        brain.trigger(Act.GIGGLE, tSec)
        brain.setEmotion(Emotion.HAPPY, tSec, 3.5)
        if (duetEnabled) {
            partnerBrain.setEmotion(Emotion.CURIOUS, tSec, 3.2)
        }
        voiceAudio.playChirp(1.2f)
        causticFlash = 0.8f
        lanterns.forEach { it.vy += 0.018f; it.knocked = false }
        holoOrbs.forEach { it.vy += 0.12f }
    }

    override fun doFrame(frameTimeNanos: Long) {
        if (!running) return
        Choreographer.getInstance().postFrameCallback(this)

        // Adaptive frame pacing for Galaxy Z Fold 8 battery optimization
        val isIdleScene = danceStyle == DanceStyle.NONE && brain.activeAct == null && !voiceAudio.isSpeaking && !voiceAudio.isListeningNow && holoOrbs.isEmpty() && holoDice.isEmpty() && lanterns.isEmpty()
        val minIntervalNanos = when {
            batterySaverEnabled || appliedQuality == GraphicsQuality.ECO -> if (isIdleScene) 40_000_000L else 31_000_000L
            appliedQuality == GraphicsQuality.BALANCED -> 15_500_000L
            else -> 0L
        }
        if (minIntervalNanos > 0L && lastRenderNanos != 0L && (frameTimeNanos - lastRenderNanos) < minIntervalNanos) {
            return
        }
        lastRenderNanos = frameTimeNanos

        val dt = if (lastFrameNanos == 0L) 1f / 60f
        else ((frameTimeNanos - lastFrameNanos) / 1e9).toFloat().coerceIn(0.001f, 0.1f)
        lastFrameNanos = frameTimeNanos
        stageTimeSec += dt
        val tSec = frameTimeNanos / 1e9
        causticFlash = (causticFlash - dt * 1.8f).coerceAtLeast(0f)

        fpsFrameCount++
        fpsAccumSec += dt
        if (fpsAccumSec >= 1.0f) {
            val fps = (fpsFrameCount / fpsAccumSec).toInt().coerceIn(1, 240)
            currentFps = fps
            fpsFrameCount = 0
            fpsAccumSec = 0f
            onFpsSample(fps)
        }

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
        val voicePhase = when {
            voiceAudio.isListeningNow || brain.activeAct == Act.LISTEN -> VoicePhase.LISTENING
            brain.activeAct == Act.THINK -> VoicePhase.THINKING
            voiceAudio.isSpeaking -> VoicePhase.SPEAKING
            else -> VoicePhase.IDLE
        }
        val audioEnergy = when (voicePhase) {
            VoicePhase.LISTENING -> voiceAudio.listenAmplitude
            VoicePhase.SPEAKING -> voiceAudio.talkAmplitude
            VoicePhase.THINKING -> 0.5f + 0.5f * sin(stageTimeSec * 4.2f)
            VoicePhase.IDLE -> 0f
        }

        if (voicePhase != lastVoicePhase || (voicePhase != VoicePhase.IDLE && stageTimeSec - lastTelemetrySec >= 0.05f)) {
            lastVoicePhase = voicePhase
            lastTelemetrySec = stageTimeSec
            onVoiceTelemetry(voicePhase, audioEnergy)
        }

        activeActor.setVoiceAura(voicePhase, audioEnergy)
        partnerActor?.setVoiceAura(voicePhase, audioEnergy)

        val lm = engine.lightManager
        val keyInst = lm.getInstance(keyLightEntity)
        val keyBase = if (nightLightEnabled) 24_000f else if (isThermallyThrottled) 78_000f else 98_000f
        lm.setIntensity(keyInst, if (voicePhase == VoicePhase.LISTENING) keyBase * 0.85f else keyBase)

        val glowInst = lm.getInstance(stageGlowLightEntity)
        if (glowInst != 0) {
            when (voicePhase) {
                VoicePhase.LISTENING -> {
                    lm.setColor(glowInst, 0.08f, 1.0f, 0.74f)
                    lm.setIntensity(glowInst, 2400f + audioEnergy * 2200f)
                }
                VoicePhase.THINKING -> {
                    lm.setColor(glowInst, 0.64f, 0.36f, 1.0f)
                    lm.setIntensity(glowInst, 1900f + audioEnergy * 900f)
                }
                else -> {
                    lm.setColor(glowInst, activeAccentRgb[0], activeAccentRgb[1], activeAccentRgb[2])
                    val pulse = 1.0f + 0.25f * sin(stageTimeSec * 2.4f) + audioEnergy * 0.95f + causticFlash * 0.8f
                    lm.setIntensity(glowInst, (if (nightLightEnabled) 950f else 1450f) * pulse)
                }
            }
        }

        val spotInst = lm.getInstance(headlightSpotEntity)
        if (spotInst != 0) {
            lm.setIntensity(spotInst, if (headlightsOn) 44_000f else 0f)
        }

        val hinge = hingeStateProvider()
        val wPx = surfaceView.width
        val hPx = surfaceView.height
        if (wPx <= 0 || hPx <= 0) return
        lastSurfaceW = wPx
        lastSurfaceH = hPx

        val effW = effectiveScreenWidthMeters()
        val effH = effectiveScreenHeightMeters()
        val surfaces = if (hinge.presentation == Presentation.STAGE) {
            DisplayLayout.stage(
                hinge.angleDegrees,
                Vec2(effW, effH * hinge.splitRatio),
                Vec2(effW, effH * (1f - hinge.splitRatio))
            )
        } else {
            DisplayLayout.window(Vec2(effW, effH), hinge.presentation)
        }

        val rawCamEye = viewerTracker.primaryEye()
        lastRawCameraEye = rawCamEye
        val targetEye = when (trackingSource) {
            TrackingSource.CAMERA -> rawCamEye?.let {
                Vec3(
                    it.x - cameraEyeOffset.x,
                    (it.y - cameraEyeOffset.y).coerceIn(0.04f, 0.65f),
                    (it.z - cameraEyeOffset.z).coerceIn(0.18f, 0.95f)
                )
            } ?: tiltEyeProvider(neutralEye)
            TrackingSource.TILT -> tiltEyeProvider(neutralEye)
            TrackingSource.DRAG -> Vec3(sin(dragYaw) * 0.46f, dragPitch, cos(dragYaw) * 0.46f)
        }
        val eye = eyeBlender.update(viewerTracker.primaryId, targetEye, tSec)
        lastEye = eye

        // Character dynamically tracks bouncing Holo-Orb if active, otherwise viewer's eyes
        val activeOrb = holoOrbs.lastOrNull()
        val lookTarget = if (activeOrb != null && voicePhase == VoicePhase.IDLE) {
            LookTarget(
                yaw = atan2(activeOrb.x, max(activeOrb.z + 0.04f, 0.04f)),
                pitch = atan2(activeOrb.y - 0.042f, sqrt(activeOrb.x * activeOrb.x + (activeOrb.z + 0.04f) * (activeOrb.z + 0.04f)))
            )
        } else {
            val lookEye = viewerTracker.attentionEye() ?: eye
            LookTarget(
                yaw = atan2(lookEye.x, max(lookEye.z, 0.05f)),
                pitch = atan2(lookEye.y - 0.05f, sqrt(lookEye.x * lookEye.x + lookEye.z * lookEye.z))
            )
        }

        val beat = if (danceStyle != DanceStyle.NONE) { beatPhase += dt * (danceBpm / 60f); beatPhase } else null
        val viewerPresent = viewerTracker.primaryEye() != null
        val leadSocial = SocialContext(
            hasPartner = duetEnabled && partnerActor != null,
            partnerDirectionX = 1f,
            partnerSpeaking = 0f,
            partnerEmotion = partnerBrain.emotion,
            partnerActing = partnerBrain.activeAct != null,
            viewerPresent = viewerPresent,
            viewerDistanceM = eye.z,
            isSecondaryCompanion = false
        )
        val pose = brain.step(tSec, dt, lookTarget, danceStyle, beat, voiceAudio.talkAmplitude, voiceAudio.listenAmplitude, leadSocial)
        if (turntableEnabled) { turntableAngle += dt * 0.7f; pose.spin += turntableAngle }

        val mainOffsetX = if (duetEnabled) -0.46f else 0f
        activeActor.applyPose(pose, brain.appearScale(tSec), brain.facing, dt, mainOffsetX, 0.50f)
        partnerActor?.let { partner ->
            val partnerSocial = SocialContext(
                hasPartner = true,
                partnerDirectionX = -1f,
                partnerSpeaking = voiceAudio.talkAmplitude,
                partnerEmotion = brain.emotion,
                partnerActing = brain.activeAct != null,
                viewerPresent = viewerPresent,
                viewerDistanceM = eye.z,
                isSecondaryCompanion = true
            )
            val pLook = LookTarget((lookTarget.yaw - 0.14f).coerceIn(-Brain.MAX_YAW, Brain.MAX_YAW), lookTarget.pitch)
            val pPose = partnerBrain.step(tSec, dt, pLook, danceStyle, beat, 0f, voiceAudio.listenAmplitude * 0.45f, partnerSocial)
            if (turntableEnabled) pPose.spin += turntableAngle
            partner.applyPose(pPose, partnerBrain.appearScale(tSec), partnerBrain.facing, dt, 0.46f, 0.52f)
        }

        stepHolographicStage(dt, voicePhase, audioEnergy)
        stepListenSpectrum(voicePhase, audioEnergy)
        stepWeather(dt)
        stepSpeedStreaks(dt)
        stepHeadlights()
        stepLanterns(dt)
        stepHoloOrbs(dt)
        stepHoloDice(dt)

        val sc = swapChain ?: return
        if (!renderer.beginFrame(sc, frameTimeNanos)) return

        if (surfaces.presentation == Presentation.STAGE && surfaces.upper != null) {
            val splitPx = (hPx * (1f - hinge.splitRatio)).toInt().coerceIn(1, hPx - 1)
            lastSplitPx = splitPx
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
            // Normal Flat Mode: clean, centered standard perspective camera (no 3D off-axis parallax skew)
            lastSplitPx = 0
            lowerView.viewport = Viewport(0, 0, wPx, hPx)
            val aspect = wPx.toDouble() / hPx.toDouble().coerceAtLeast(1.0)
            val fovDeg = if (aspect < 0.85) 42.0 else 35.0
            lowerCamera.setProjection(fovDeg, aspect, 0.01, 4.0, Camera.Fov.VERTICAL)

            val baseTargetY = when (bodyStyle) {
                BodyStyle.ADULT -> 0.056f
                BodyStyle.CHIBI -> 0.044f
                BodyStyle.BOXY -> 0.048f
            }
            val baseDist = when (bodyStyle) {
                BodyStyle.ADULT -> 0.270f
                BodyStyle.CHIBI -> 0.230f
                BodyStyle.BOXY -> 0.242f
            } * (if (duetEnabled) 1.24f else 1.0f) * (if (aspect < 0.85) 1.12f else 1.0f)
            val baseCamY = baseTargetY + 0.026f

            val damp = 1f - exp(-9.0f * dt)
            smoothFlatDist += (baseDist - smoothFlatDist) * damp
            smoothFlatTargetY += (baseTargetY - smoothFlatTargetY) * damp
            smoothFlatCamY += (baseCamY - smoothFlatCamY) * damp
            smoothFlatYaw += (flatOrbitYaw.coerceIn(-0.95f, 0.95f) - smoothFlatYaw) * damp

            val centerZ = 0.034
            val eyeX = sin(smoothFlatYaw.toDouble()) * smoothFlatDist.toDouble()
            val eyeY = smoothFlatCamY.toDouble()
            val eyeZ = centerZ + cos(smoothFlatYaw.toDouble()) * smoothFlatDist.toDouble()
            lowerCamera.lookAt(
                eyeX, eyeY, eyeZ,
                0.0, smoothFlatTargetY.toDouble(), centerZ,
                0.0, 1.0, 0.0
            )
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

    private fun stepHolographicStage(dt: Float, voicePhase: VoicePhase, audioEnergy: Float) {
        if (stageTheme == StageTheme.PURE_BLACK) return
        val tm = engine.transformManager
        val isListening = voicePhase == VoicePhase.LISTENING
        val isThinking = voicePhase == VoicePhase.THINKING

        ringInnerMat?.let { m ->
            when (voicePhase) {
                VoicePhase.LISTENING -> {
                    m.setParameter("baseColor", 0.08f, 1.0f, 0.74f, 1f)
                    m.setParameter("emissiveColor", 0.08f, 1.0f, 0.74f, 3.6f + audioEnergy * 2.2f)
                }
                VoicePhase.THINKING -> {
                    m.setParameter("baseColor", 0.64f, 0.36f, 1.0f, 1f)
                    m.setParameter("emissiveColor", 0.64f, 0.36f, 1.0f, 3.2f)
                }
                else -> {
                    m.setParameter("baseColor", activeAccentRgb[0], activeAccentRgb[1], activeAccentRgb[2], 1f)
                    m.setParameter("emissiveColor", activeAccentRgb[0], activeAccentRgb[1], activeAccentRgb[2], 2.6f + audioEnergy * 1.4f + causticFlash * 1.5f)
                }
            }
        }
        ringOuterMat?.let { m ->
            when (voicePhase) {
                VoicePhase.LISTENING -> {
                    m.setParameter("baseColor", 0.14f, 0.94f, 1.0f, 1f)
                    m.setParameter("emissiveColor", 0.10f, 0.92f, 0.88f, 2.8f + audioEnergy * 1.8f)
                }
                VoicePhase.THINKING -> {
                    m.setParameter("baseColor", 0.54f, 0.32f, 1.0f, 1f)
                    m.setParameter("emissiveColor", 0.54f, 0.32f, 1.0f, 2.4f)
                }
                else -> {
                    m.setParameter("baseColor", 0.30f, 0.62f, 1.0f, 1f)
                    m.setParameter("emissiveColor", 0.25f, 0.58f, 1.0f, 1.7f + causticFlash * 1.2f)
                }
            }
        }

        val audioBoost = 1f + audioEnergy * (if (isListening) 0.18f else 0.11f) + causticFlash * 0.08f
        val innerSpin = if (isListening) 68f else if (isThinking) 48f else 26f
        val outerSpin = if (isListening) -44f else if (isThinking) -32f else -14f

        if (ringInnerEntity != 0) {
            val s = 0.082f * audioBoost
            Matrix.setIdentityM(tempMat, 0)
            Matrix.translateM(tempMat, 0, 0f, 0.0014f + sin(stageTimeSec * (if (isListening) 4.5f else 2.0f)) * 0.0010f, 0.034f)
            Matrix.rotateM(tempMat, 0, stageTimeSec * innerSpin, 0f, 1f, 0f)
            Matrix.scaleM(tempMat, 0, s, 0.045f, s)
            tm.setTransform(tm.getInstance(ringInnerEntity), tempMat)
        }
        if (ringOuterEntity != 0) {
            val s = 0.118f * (1f + sin(stageTimeSec * 1.4f) * 0.015f + audioEnergy * 0.08f)
            Matrix.setIdentityM(tempMat, 0)
            Matrix.translateM(tempMat, 0, 0f, 0.0005f, 0.034f)
            Matrix.rotateM(tempMat, 0, stageTimeSec * outerSpin, 0f, 1f, 0f)
            Matrix.scaleM(tempMat, 0, s, 0.04f, s)
            tm.setTransform(tm.getInstance(ringOuterEntity), tempMat)
        }
        if (causticRingEntity != 0) {
            val cPhase = (stageTimeSec * 0.55f) % 1.0f
            val cScale = 0.038f + cPhase * 0.095f + causticFlash * 0.025f
            val cBloom = (1.0f - cPhase) * (1.2f + audioEnergy * 2.0f + causticFlash * 2.8f)
            causticMat?.setParameter("emissiveColor", activeAccentRgb[0], activeAccentRgb[1], activeAccentRgb[2], cBloom)
            Matrix.setIdentityM(tempMat, 0)
            Matrix.translateM(tempMat, 0, 0f, 0.0002f, 0.034f)
            Matrix.scaleM(tempMat, 0, cScale, 0.018f, cScale)
            tm.setTransform(tm.getInstance(causticRingEntity), tempMat)
        }

        val activeMoteCount = if (appliedQuality == GraphicsQuality.ECO) 8 else ambientMotes.size
        val moteSpeedMul = if (isListening) 2.2f else if (isThinking) 1.6f else 1.0f
        for (i in ambientMotes.indices) {
            val m = ambientMotes[i]
            if (i >= activeMoteCount) {
                hideEntity(m.entity)
                continue
            }
            m.angle += m.speed * moteSpeedMul * dt
            m.y += (0.007f + audioEnergy * 0.022f) * moteSpeedMul * dt
            if (m.y > 0.105f) m.y = 0.003f
            val rad = if (isListening) m.radius * (0.85f + audioEnergy * 0.20f) else m.radius
            val x = cos(m.angle) * rad
            val z = 0.034f + sin(m.angle) * rad
            val twinkle = m.size * (0.75f + 0.35f * sin(stageTimeSec * 3.5f + m.phase) + audioEnergy * 0.35f)
            Matrix.setIdentityM(tempMat, 0)
            Matrix.translateM(tempMat, 0, x, m.y, z)
            Matrix.scaleM(tempMat, 0, twinkle, twinkle, twinkle)
            tm.setTransform(tm.getInstance(m.entity), tempMat)
        }
    }

    private fun stepListenSpectrum(voicePhase: VoicePhase, audioEnergy: Float) {
        val active = voicePhase == VoicePhase.LISTENING || voicePhase == VoicePhase.THINKING
        if (!active) {
            if (listenFxWasActive) {
                listenEqBars.forEach { hideEntity(it) }
                listenPulseRings.forEach { hideEntity(it) }
                listenFxWasActive = false
            }
            return
        }
        listenFxWasActive = true

        listenFxMat?.let { m ->
            if (voicePhase == VoicePhase.LISTENING) {
                m.setParameter("baseColor", 0.08f, 1.0f, 0.74f, 1f)
                m.setParameter("emissiveColor", 0.08f, 1.0f, 0.74f, 3.4f + audioEnergy * 2.8f)
            } else {
                m.setParameter("baseColor", 0.66f, 0.38f, 1.0f, 1f)
                m.setParameter("emissiveColor", 0.66f, 0.38f, 1.0f, 3.2f + audioEnergy * 1.2f)
            }
        }

        val tm = engine.transformManager
        val barCount = listenEqBars.size
        val orbitSpeed = if (voicePhase == VoicePhase.LISTENING) 0.55f else 1.25f
        val radius = if (voicePhase == VoicePhase.LISTENING) 0.054f + audioEnergy * 0.008f else 0.050f

        for (i in 0 until barCount) {
            val angle = (i.toFloat() / barCount) * (2f * PI.toFloat()) + stageTimeSec * orbitSpeed
            val x = cos(angle) * radius
            val z = 0.034f + sin(angle) * radius
            val wave = abs(sin(stageTimeSec * (if (voicePhase == VoicePhase.LISTENING) 7.5f else 4.2f) + i * 0.72f))
            val harmonic = abs(cos(stageTimeSec * 11.3f - i * 1.15f))
            val barHeight = if (voicePhase == VoicePhase.LISTENING) {
                0.006f + (0.007f + audioEnergy * 0.028f) * (0.35f + 0.65f * wave * (0.5f + 0.5f * harmonic))
            } else {
                0.005f + 0.011f * wave
            }
            val barY = 0.004f + barHeight * 0.5f

            Matrix.setIdentityM(tempMat, 0)
            Matrix.translateM(tempMat, 0, x, barY, z)
            Matrix.rotateM(tempMat, 0, -Math.toDegrees(angle.toDouble()).toFloat(), 0f, 1f, 0f)
            Matrix.scaleM(tempMat, 0, 0.0032f, barHeight, 0.0052f)
            tm.setTransform(tm.getInstance(listenEqBars[i]), tempMat)
        }

        val rippleRate = if (voicePhase == VoicePhase.LISTENING) 0.75f + audioEnergy * 0.55f else 0.45f
        for (r in listenPulseRings.indices) {
            val phase = (stageTimeSec * rippleRate + r * 0.5f) % 1.0f
            val scale = 0.044f + phase * 0.095f
            val y = 0.003f + phase * 0.042f
            val thickness = (1f - phase).coerceAtLeast(0.08f) * 0.055f

            Matrix.setIdentityM(tempMat, 0)
            Matrix.translateM(tempMat, 0, 0f, y, 0.034f)
            Matrix.scaleM(tempMat, 0, scale, thickness, scale)
            tm.setTransform(tm.getInstance(listenPulseRings[r]), tempMat)
        }
    }

    private fun stepHoloOrbs(dt: Float) {
        val tm = engine.transformManager
        val iter = holoOrbs.iterator()
        while (iter.hasNext()) {
            val o = iter.next()
            o.age += dt
            o.vy -= 0.58f * dt
            o.x += o.vx * dt
            o.y += o.vy * dt
            o.z += o.vz * dt

            // Floor bounce off pedestal with haptic + caustic flash
            if (o.y < 0.009f) {
                o.y = 0.009f
                if (abs(o.vy) > 0.035f) {
                    o.vy = -o.vy * 0.76f
                    o.vx *= 0.94f
                    o.vz *= 0.94f
                    causticFlash = (causticFlash + 0.65f).coerceAtMost(1f)
                    triggerKnockHaptic(false)
                } else {
                    o.vy = 0f
                    o.vx *= 0.90f
                    o.vz *= 0.90f
                }
            }
            // Side & hinge-crease walls ricochet
            if (o.x > 0.095f) { o.x = 0.095f; o.vx = -abs(o.vx) * 0.82f }
            if (o.x < -0.095f) { o.x = -0.095f; o.vx = abs(o.vx) * 0.82f }
            if (o.z > 0.115f) { o.z = 0.115f; o.vz = -abs(o.vz) * 0.82f }
            if (o.z < -0.020f) { o.z = -0.020f; o.vz = abs(o.vz) * 0.82f; triggerKnockHaptic(false) }

            val fade = if (o.age > 9.0f) (1f - (o.age - 9.0f)).coerceIn(0.01f, 1f) else 1f
            val r = 0.012f * fade
            Matrix.setIdentityM(tempMat, 0)
            Matrix.translateM(tempMat, 0, o.x, o.y, o.z)
            Matrix.scaleM(tempMat, 0, r, r, r)
            tm.setTransform(tm.getInstance(o.entity), tempMat)

            if (o.age >= 10.0f) {
                scene.removeEntities(intArrayOf(o.entity))
                engine.destroyEntity(o.entity)
                EntityManager.get().destroy(o.entity)
                iter.remove()
            }
        }
    }

    private fun stepHoloDice(dt: Float) {
        val tm = engine.transformManager
        val iter = holoDice.iterator()
        while (iter.hasNext()) {
            val d = iter.next()
            d.age += dt
            d.vy -= 0.64f * dt
            d.x += d.vx * dt
            d.y += d.vy * dt
            d.z += d.vz * dt
            if (d.y < 0.011f) {
                d.y = 0.011f
                if (abs(d.vy) > 0.03f) {
                    d.vy = -d.vy * 0.62f
                    d.vx *= 0.84f
                    d.vz *= 0.84f
                    triggerKnockHaptic(false)
                } else {
                    d.vy = 0f; d.vx *= 0.80f; d.vz *= 0.80f
                    if (!d.reported) {
                        d.reported = true
                        d.onSettled(d.resultText)
                    }
                }
            }
            if (d.x > 0.09f) { d.x = 0.09f; d.vx = -abs(d.vx) * 0.78f }
            if (d.x < -0.09f) { d.x = -0.09f; d.vx = abs(d.vx) * 0.78f }
            if (d.z > 0.11f) { d.z = 0.11f; d.vz = -abs(d.vz) * 0.78f }
            if (d.z < -0.015f) { d.z = -0.015f; d.vz = abs(d.vz) * 0.78f }
            val spinRate = if (d.reported) 0f else 420f
            d.rx += spinRate * dt
            d.ry += spinRate * 0.72f * dt
            val fade = if (d.age > 6.5f) (1f - (d.age - 6.5f)).coerceIn(0.01f, 1f) else 1f
            Matrix.setIdentityM(tempMat, 0)
            Matrix.translateM(tempMat, 0, d.x, d.y, d.z)
            Matrix.rotateM(tempMat, 0, d.rx, 1f, 0f, 0f)
            Matrix.rotateM(tempMat, 0, d.ry, 0f, 1f, 0f)
            if (d.sides == 2) Matrix.scaleM(tempMat, 0, 0.016f * fade, 0.003f * fade, 0.016f * fade)
            else Matrix.scaleM(tempMat, 0, 0.015f * fade, 0.015f * fade, 0.015f * fade)
            tm.setTransform(tm.getInstance(d.entity), tempMat)
            if (d.age >= 7.5f) {
                scene.removeEntities(intArrayOf(d.entity))
                engine.destroyEntity(d.entity)
                EntityManager.get().destroy(d.entity)
                iter.remove()
            }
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
        lanterns.forEach {
            scene.removeEntities(intArrayOf(it.entity))
            engine.destroyEntity(it.entity)
            EntityManager.get().destroy(it.entity)
        }
        lanterns.clear()
        holoOrbs.forEach {
            scene.removeEntities(intArrayOf(it.entity))
            engine.destroyEntity(it.entity)
            EntityManager.get().destroy(it.entity)
        }
        holoOrbs.clear()
        holoDice.forEach {
            scene.removeEntities(intArrayOf(it.entity))
            engine.destroyEntity(it.entity)
            EntityManager.get().destroy(it.entity)
        }
        holoDice.clear()
        ambientMotes.forEach {
            scene.removeEntities(intArrayOf(it.entity))
            engine.destroyEntity(it.entity)
            EntityManager.get().destroy(it.entity)
        }
        ambientMotes.clear()
        listenEqBars.forEach {
            scene.removeEntities(intArrayOf(it))
            engine.destroyEntity(it)
            EntityManager.get().destroy(it)
        }
        listenEqBars.clear()
        listenPulseRings.forEach {
            scene.removeEntities(intArrayOf(it))
            engine.destroyEntity(it)
            EntityManager.get().destroy(it)
        }
        listenPulseRings.clear()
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
        engine.destroySkybox(pureBlackSkybox)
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
