package com.holodroned.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.MotionEvent
import android.view.SurfaceView
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.lifecycleScope
import com.google.android.filament.utils.Utils
import com.holodroned.app.audio.AiBackend
import com.holodroned.app.audio.AmbientSound
import com.holodroned.app.audio.VoiceAudioEngine
import com.holodroned.app.audio.VoiceSource
import com.holodroned.app.bridge.AppUpdater
import com.holodroned.app.bridge.RemoteBridge
import com.holodroned.app.bridge.UpdateInfo
import com.holodroned.app.core.Act
import com.holodroned.app.core.DanceStyle
import com.holodroned.app.core.Emotion
import com.holodroned.app.core.MotionStyle
import com.holodroned.app.core.TrackingPreset
import com.holodroned.app.core.TrackingSource
import com.holodroned.app.fold.HingeController
import com.holodroned.app.render.BodyStyle
import com.holodroned.app.render.CastMember
import com.holodroned.app.render.GraphicsQuality
import com.holodroned.app.render.HoloRenderer
import com.holodroned.app.render.SkinStyle
import com.holodroned.app.render.StageMode
import com.holodroned.app.render.StageTheme
import com.holodroned.app.render.TravelDirection
import com.holodroned.app.render.VoicePhase
import com.holodroned.app.tracking.EyeTracker
import com.holodroned.app.tracking.MotionFallback
import com.holodroned.app.ui.HoloHud
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import com.holodroned.app.core.Presentation
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.hypot

private val Context.holoPrefs by preferencesDataStore(name = "holodroned_prefs")
private val KEY_CAST = stringPreferencesKey("cast")
private val KEY_BODY_STYLE = stringPreferencesKey("body_style")
private val KEY_SKIN_STYLE = stringPreferencesKey("skin_style")
private val KEY_MOTION_STYLE = stringPreferencesKey("motion_style")
private val KEY_MODE = stringPreferencesKey("mode")
private val KEY_QUALITY = stringPreferencesKey("quality")
private val KEY_BATTERY_SAVER = booleanPreferencesKey("battery_saver")
private val KEY_FULLSCREEN = booleanPreferencesKey("fullscreen")
private val KEY_THEME = stringPreferencesKey("theme")
private val KEY_AMBIENT = stringPreferencesKey("ambient")
private val KEY_WS_URL = stringPreferencesKey("ws_url")
private val KEY_HANDS_FREE = booleanPreferencesKey("hands_free")
private val KEY_FLEX_DASH = booleanPreferencesKey("flex_dashboard")
private val KEY_CAL_WIDTH_M = floatPreferencesKey("cal_screen_width_m")
private val KEY_CAL_HEIGHT_M = floatPreferencesKey("cal_screen_height_m")
private val KEY_CAL_EYE_Z_M = floatPreferencesKey("cal_neutral_eye_z_m")
private const val DEFAULT_WS_URL = "ws://100.80.216.88:8765"
private const val DEFAULT_FOCUS_SEC = 25 * 60

class MainActivity : ComponentActivity() {

    private lateinit var surfaceView: SurfaceView
    private lateinit var hingeController: HingeController
    private lateinit var motionFallback: MotionFallback
    private lateinit var voiceAudio: VoiceAudioEngine
    private lateinit var renderer: HoloRenderer
    private lateinit var remoteBridge: RemoteBridge
    private var eyeTracker: EyeTracker? = null

    private var activeMode by mutableStateOf(StageMode.COMPANION)
    private var activeCast by mutableStateOf(CastMember.PIM)
    private var bodyStyle by mutableStateOf(BodyStyle.CHIBI)
    private var skinStyle by mutableStateOf(SkinStyle.HOLO)
    private var motionStyle by mutableStateOf(MotionStyle.NATURAL)
    private var stageTheme by mutableStateOf(StageTheme.CYBER_DOCK)
    private var lastNonBlackTheme: StageTheme = StageTheme.CYBER_DOCK
    private var ambientSound by mutableStateOf(AmbientSound.OFF)
    private var modelClips by mutableStateOf<List<String>>(emptyList())
    private var graphicsQuality by mutableStateOf(GraphicsQuality.BALANCED)
    private var batterySaverEnabled by mutableStateOf(false)
    private var fullScreenEnabled by mutableStateOf(true)
    private var liveFps by mutableIntStateOf(60)
    private var savedWsUrl by mutableStateOf(DEFAULT_WS_URL)
    private var duetEnabled by mutableStateOf(false)
    private var turntableEnabled by mutableStateOf(false)
    private var nightLightEnabled by mutableStateOf(false)
    private var lowerLockout by mutableStateOf(false)
    private var focusRunning by mutableStateOf(false)
    private var focusSecondsLeft by mutableIntStateOf(DEFAULT_FOCUS_SEC)
    private var flexDashboardEnabled by mutableStateOf(true)
    private var handsFreeEnabled by mutableStateOf(true)
    private var danceStyle by mutableStateOf(DanceStyle.NONE)
    private var speedKmh by mutableFloatStateOf(40f)
    private var direction by mutableStateOf(TravelDirection.RIGHT)
    private var weather by mutableFloatStateOf(0f)
    private var headlights by mutableStateOf(false)
    private var voiceSource by mutableStateOf(VoiceSource.MACBOOK_MCP_AI)
    private var aiBackend by mutableStateOf(AiBackend.LOCAL_LLM)
    private var voicePhase by mutableStateOf(VoicePhase.IDLE)
    private var voiceLevel by mutableFloatStateOf(0f)
    private var partialTranscript by mutableStateOf("")
    private var trackingPreset by mutableStateOf(TrackingPreset.BALANCED)
    private var trackingSource by mutableStateOf(TrackingSource.CAMERA)
    private var installedVersionName by mutableStateOf("9.4.0")
    private var installedVersionCode by mutableIntStateOf(94)
    private var updateInfo by mutableStateOf(UpdateInfo())
    private var updateBusy by mutableStateOf(false)
    private var updateProgress by mutableFloatStateOf(0f)
    private var updateProgressLabel by mutableStateOf("")

    private var downTouchX = 0f
    private var downTouchY = 0f
    private var lastTouchX = 0f
    private var lastTouchY = 0f

    private val requestPerms =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
            if (res[Manifest.permission.CAMERA] == true) startEyeTracker()
            if (res[Manifest.permission.RECORD_AUDIO] == true && handsFreeEnabled) {
                voiceAudio.resumeHandsFreeIfEnabled()
            }
        }

    private val pickGlbLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            uri ?: return@registerForActivityResult
            val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@registerForActivityResult
            val name = uri.lastPathSegment?.substringAfterLast('/') ?: "model.glb"
            if (renderer.loadGlb(name, ByteBuffer.wrap(bytes))) {
                activeMode = StageMode.MODEL_VIEWER
                modelClips = renderer.activeAnimationNames()
            }
        }

    private fun applyFullScreen(enabled: Boolean) {
        WindowCompat.setDecorFitsSystemWindows(window, !enabled)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = if (enabled) {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                } else {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT
                }
            }
        }
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (enabled) {
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    private fun bestDaemonUrl(): String = remoteBridge.activeWsUrl.value.ifBlank { savedWsUrl }

    private fun triggerUpdateCheck(url: String = bestDaemonUrl()) {
        if (updateBusy) return
        updateBusy = true
        updateProgress = 0.15f
        updateProgressLabel = "Checking daemon for updates..."
        lifecycleScope.launch {
            val candidates = listOf(url, savedWsUrl) + RemoteBridge.DEFAULT_CANDIDATES
            var result = UpdateInfo(statusMessage = "Could not reach daemon over Tailscale or LAN")
            for (cand in candidates.distinct().filter { it.isNotBlank() }) {
                val res = AppUpdater.checkForUpdate(cand, installedVersionCode, installedVersionName)
                result = res
                if (res.available || !res.statusMessage.startsWith("Could not reach")) break
            }
            updateInfo = result
            updateBusy = false
            updateProgress = 0f
            updateProgressLabel = ""
        }
    }

    private fun triggerUpdateInstall() {
        if (updateBusy || !updateInfo.available) return
        updateBusy = true
        updateProgress = 0.02f
        updateProgressLabel = "Starting download..."
        lifecycleScope.launch {
            val (_, msg) = AppUpdater.downloadAndInstall(
                context = this@MainActivity,
                serverUrl = bestDaemonUrl(),
                expectedSha256 = updateInfo.sha256,
                suggestedFilename = updateInfo.filename
            ) { pct, label ->
                runOnUiThread {
                    updateProgress = pct
                    updateProgressLabel = label
                }
            }
            updateInfo = updateInfo.copy(statusMessage = msg)
            updateBusy = false
            updateProgress = 0f
            updateProgressLabel = ""
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Utils.init()
        val (vName, vCode) = AppUpdater.installedVersion(this)
        installedVersionName = vName
        installedVersionCode = vCode
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        applyFullScreen(fullScreenEnabled)

        surfaceView = SurfaceView(this)
        hingeController = HingeController(this, lifecycleScope)
        motionFallback = MotionFallback(this) { isFlat -> hingeController.updateFlatOrientation(isFlat) }

        voiceAudio = VoiceAudioEngine(
            context = this,
            onTranscript = { text ->
                when (voiceSource) {
                    VoiceSource.MACBOOK_MCP_AI -> remoteBridge.sendUserSpeech(text)
                    VoiceSource.ON_DEVICE_TTS -> {
                        renderer.brain.trigger(Act.WAVE, System.nanoTime() / 1e9)
                        voiceAudio.speak("I heard you say: $text")
                    }
                    VoiceSource.OFFLINE_CHIRPS -> {
                        renderer.brain.trigger(Act.GIGGLE, System.nanoTime() / 1e9)
                        voiceAudio.playChirp(activeCast.voicePitch)
                    }
                }
            },
            onListeningChanged = { listening ->
                if (listening) {
                    renderer.brain.trigger(Act.LISTEN, System.nanoTime() / 1e9)
                } else if (renderer.brain.activeAct == Act.LISTEN) {
                    renderer.brain.clearAct()
                }
            },
            onPartialTranscript = { partial ->
                runOnUiThread { partialTranscript = partial }
            }
        ).apply {
            voiceSource = VoiceSource.MACBOOK_MCP_AI
        }

        renderer = HoloRenderer(
            context = this,
            surfaceView = surfaceView,
            hingeStateProvider = { hingeController.state.value },
            tiltEyeProvider = { neutral -> motionFallback.tiltEye(neutral) },
            voiceAudio = voiceAudio,
            onFpsSample = { fps -> runOnUiThread { liveFps = fps } },
            onVoiceTelemetry = { phase, level ->
                runOnUiThread {
                    voicePhase = phase
                    voiceLevel = level
                }
            }
        )
        remoteBridge = RemoteBridge(
            renderer = renderer,
            hingeController = hingeController,
            voiceAudio = voiceAudio,
            onRemoteMode = { mode ->
                activeMode = mode
                if (mode == StageMode.REAL_OBJECT) { lowerLockout = true; renderer.lowerTouchLockout = true }
            },
            onRemoteCast = { cast -> activeCast = cast },
            onRemoteBodyStyle = { style ->
                bodyStyle = style
                savePref(KEY_BODY_STYLE, style.name)
            },
            onRemoteSkinStyle = { style ->
                skinStyle = style
                savePref(KEY_SKIN_STYLE, style.name)
            },
            onRemoteMotionStyle = { style ->
                motionStyle = style
                savePref(KEY_MOTION_STYLE, style.name)
            },
            onRemoteBatterySaver = { enabled ->
                batterySaverEnabled = enabled
                saveBoolPref(KEY_BATTERY_SAVER, enabled)
            },
            onRemoteDance = { style -> danceStyle = style },
            onRemoteQuality = { q -> graphicsQuality = q },
            onRemoteTheme = { th ->
                if (th != StageTheme.PURE_BLACK) lastNonBlackTheme = th
                stageTheme = th
            },
            onRemoteAmbient = { amb -> ambientSound = amb },
            onRollDie = { sides ->
                renderer.rollHoloDie(sides) { result ->
                    runOnUiThread { voiceAudio.speak(result) }
                }
            },
            onFocusMacro = {
                activeMode = StageMode.FOCUS
                renderer.stageMode = StageMode.FOCUS
                nightLightEnabled = true
                renderer.nightLightEnabled = true
                stageTheme = StageTheme.COZY_LAMP
                lastNonBlackTheme = StageTheme.COZY_LAMP
                renderer.setStageTheme(StageTheme.COZY_LAMP)
                ambientSound = AmbientSound.LOFI_DRONE
                voiceAudio.setAmbientSound(AmbientSound.LOFI_DRONE)
                focusSecondsLeft = DEFAULT_FOCUS_SEC
                focusRunning = true
                renderer.focusTimerRunning = true
                renderer.brain.trigger(Act.NAP, System.nanoTime() / 1e9)
            },
            onRemoteCalibrationProfile = { wM, hM, eyeZ, _ ->
                lifecycleScope.launch {
                    runCatching {
                        holoPrefs.edit { prefs ->
                            if (wM != null) prefs[KEY_CAL_WIDTH_M] = wM else prefs.remove(KEY_CAL_WIDTH_M)
                            if (hM != null) prefs[KEY_CAL_HEIGHT_M] = hM else prefs.remove(KEY_CAL_HEIGHT_M)
                            if (eyeZ != null) prefs[KEY_CAL_EYE_Z_M] = eyeZ else prefs.remove(KEY_CAL_EYE_Z_M)
                        }
                    }
                }
            }
        )

        lifecycleScope.launch {
            val prefs = runCatching { holoPrefs.data.first() }.getOrNull()
            val restoredCast = prefs?.get(KEY_CAST)?.let { runCatching { CastMember.valueOf(it) }.getOrNull() }
            val restoredBody = prefs?.get(KEY_BODY_STYLE)?.let { runCatching { BodyStyle.valueOf(it) }.getOrNull() }
            val restoredSkin = prefs?.get(KEY_SKIN_STYLE)?.let { runCatching { SkinStyle.valueOf(it) }.getOrNull() }
            val restoredMotion = prefs?.get(KEY_MOTION_STYLE)?.let { runCatching { MotionStyle.valueOf(it) }.getOrNull() }
            val restoredMode = prefs?.get(KEY_MODE)?.let { runCatching { StageMode.valueOf(it) }.getOrNull() }
            val restoredQuality = prefs?.get(KEY_QUALITY)?.let { runCatching { GraphicsQuality.valueOf(it) }.getOrNull() }
            val restoredBatterySaver = prefs?.get(KEY_BATTERY_SAVER) ?: false
            val restoredFullScreen = prefs?.get(KEY_FULLSCREEN) ?: true
            val restoredTheme = prefs?.get(KEY_THEME)?.let { runCatching { StageTheme.valueOf(it) }.getOrNull() }
            val restoredAmbient = prefs?.get(KEY_AMBIENT)?.let { runCatching { AmbientSound.valueOf(it) }.getOrNull() }
            val restoredUrl = prefs?.get(KEY_WS_URL)?.takeIf { it.isNotBlank() } ?: DEFAULT_WS_URL
            val restoredHandsFree = prefs?.get(KEY_HANDS_FREE) ?: true
            val restoredFlex = prefs?.get(KEY_FLEX_DASH) ?: true
            val restoredCalW = prefs?.get(KEY_CAL_WIDTH_M)
            val restoredCalH = prefs?.get(KEY_CAL_HEIGHT_M)
            val restoredCalEyeZ = prefs?.get(KEY_CAL_EYE_Z_M)
            if (restoredCalW != null || restoredCalH != null || restoredCalEyeZ != null) {
                renderer.applyCalibrationProfile(restoredCalW, restoredCalH, restoredCalEyeZ)
            }

            if (restoredBody != null) {
                bodyStyle = restoredBody
                renderer.setBodyStyle(restoredBody)
            }
            if (restoredSkin != null) {
                skinStyle = restoredSkin
                renderer.setSkinStyle(restoredSkin)
            }
            if (restoredMotion != null) {
                motionStyle = restoredMotion
                renderer.setMotionStyle(restoredMotion)
            }
            if (restoredCast != null && restoredCast != activeCast) {
                activeCast = restoredCast
                renderer.selectCastMember(restoredCast)
            }
            if (restoredMode != null) {
                activeMode = restoredMode
                renderer.stageMode = restoredMode
                if (restoredMode == StageMode.REAL_OBJECT) {
                    lowerLockout = true
                    renderer.lowerTouchLockout = true
                }
            }
            if (restoredQuality != null) {
                graphicsQuality = restoredQuality
                renderer.setGraphicsQuality(restoredQuality)
            }
            batterySaverEnabled = restoredBatterySaver
            renderer.setBatterySaver(restoredBatterySaver)
            fullScreenEnabled = restoredFullScreen
            runOnUiThread { applyFullScreen(restoredFullScreen) }

            if (restoredTheme != null) {
                if (restoredTheme != StageTheme.PURE_BLACK) lastNonBlackTheme = restoredTheme
                stageTheme = restoredTheme
                renderer.setStageTheme(restoredTheme)
            }
            if (restoredAmbient != null) {
                ambientSound = restoredAmbient
                voiceAudio.setAmbientSound(restoredAmbient)
            }
            handsFreeEnabled = restoredHandsFree
            voiceAudio.handsFreeEnabled = restoredHandsFree
            flexDashboardEnabled = restoredFlex
            savedWsUrl = restoredUrl
            remoteBridge.connectAuto(restoredUrl)
            delay(900L)
            triggerUpdateCheck(bestDaemonUrl())
        }

        surfaceView.setOnTouchListener { v, ev ->
            val currentHinge = hingeController.state.value
            val isFlatNormal = currentHinge.presentation == Presentation.FLAT_NORMAL
            if (!isFlatNormal && lowerLockout && ev.y > v.height * currentHinge.splitRatio) {
                return@setOnTouchListener true
            }
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> {
                    downTouchX = ev.x; downTouchY = ev.y
                    lastTouchX = ev.x; lastTouchY = ev.y
                }
                MotionEvent.ACTION_MOVE -> {
                    val stepX = ev.x - lastTouchX
                    val stepY = ev.y - lastTouchY
                    if (isFlatNormal) {
                        renderer.flatOrbitYaw = (renderer.flatOrbitYaw - stepX * 0.0045f).coerceIn(-0.95f, 0.95f)
                        lastTouchX = ev.x; lastTouchY = ev.y
                    } else if (trackingSource == TrackingSource.DRAG) {
                        renderer.dragYaw += stepX * 0.006f
                        renderer.dragPitch = (renderer.dragPitch - stepY * 0.002f).coerceIn(0.05f, 0.55f)
                        lastTouchX = ev.x; lastTouchY = ev.y
                    }
                }
                MotionEvent.ACTION_UP -> {
                    val dx = ev.x - downTouchX
                    val dy = ev.y - downTouchY
                    val dist = hypot(dx.toDouble(), dy.toDouble())
                    if (isFlatNormal) {
                        if (dist < 36.0) {
                            renderer.onStageTapped()
                        } else if (abs(dy) > abs(dx) * 1.35f && dist > 100.0) {
                            renderer.tossHoloOrb(dx * 0.00045f, dy * 0.00035f)
                        }
                    } else if (trackingSource != TrackingSource.DRAG) {
                        if (dist > 90.0) {
                            renderer.tossHoloOrb(dx * 0.00045f, dy * 0.00035f)
                        } else {
                            renderer.onStageTapped()
                        }
                    }
                    v.performClick()
                }
            }
            true
        }

        val needed = listOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
            .filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
        if (needed.isEmpty()) startEyeTracker() else requestPerms.launch(needed.toTypedArray())

        setContent {
            val hinge by hingeController.state.collectAsState()
            val mcpConnected by remoteBridge.connected.collectAsState()
            val mcpProbing by remoteBridge.probing.collectAsState()
            val activeWsUrl by remoteBridge.activeWsUrl.collectAsState()
            val mcpRouteLabel by remoteBridge.activeRouteLabel.collectAsState()
            val lastReply by remoteBridge.lastReply.collectAsState()
            val macTelemetry by remoteBridge.macTelemetry.collectAsState()
            val actionFeedback by remoteBridge.actionFeedback.collectAsState()
            val calibrationStatus by remoteBridge.calibrationStatus.collectAsState()

            LaunchedEffect(hinge.presentation) {
                delay(550L)
                remoteBridge.sendScreenReport(autoTriggered = true)
            }

            LaunchedEffect(focusRunning) {
                while (focusRunning && focusSecondsLeft > 0) {
                    delay(1000L)
                    focusSecondsLeft--
                }
                if (focusRunning && focusSecondsLeft <= 0) {
                    focusRunning = false
                    renderer.focusTimerRunning = false
                    renderer.brain.trigger(Act.CHEER, System.nanoTime() / 1e9)
                    renderer.brain.setEmotion(Emotion.EXCITED, System.nanoTime() / 1e9, 6.0)
                    voiceAudio.speak("Focus session complete! Great work.")
                }
            }

            MaterialTheme(colorScheme = darkColorScheme()) {
                Box(modifier = Modifier.fillMaxSize()) {
                    AndroidView(factory = { surfaceView }, modifier = Modifier.fillMaxSize())
                    HoloHud(
                        hinge = hinge,
                        activeMode = activeMode,
                        activeCast = activeCast,
                        bodyStyle = bodyStyle,
                        skinStyle = skinStyle,
                        motionStyle = motionStyle,
                        stageTheme = stageTheme,
                        ambientSound = ambientSound,
                        modelClips = modelClips,
                        graphicsQuality = graphicsQuality,
                        batterySaverEnabled = batterySaverEnabled,
                        fullScreenEnabled = fullScreenEnabled,
                        liveFps = liveFps,
                        savedWsUrl = savedWsUrl,
                        activeWsUrl = activeWsUrl,
                        mcpProbing = mcpProbing,
                        mcpRouteLabel = mcpRouteLabel,
                        duetEnabled = duetEnabled,
                        turntableEnabled = turntableEnabled,
                        nightLightEnabled = nightLightEnabled,
                        lowerLockout = lowerLockout,
                        focusRunning = focusRunning,
                        focusSecondsLeft = focusSecondsLeft,
                        flexDashboardEnabled = flexDashboardEnabled,
                        handsFreeEnabled = handsFreeEnabled,
                        danceStyle = danceStyle,
                        speedKmh = speedKmh,
                        direction = direction,
                        weather = weather,
                        headlights = headlights,
                        voiceSource = voiceSource,
                        aiBackend = aiBackend,
                        voicePhase = voicePhase,
                        voiceLevel = voiceLevel,
                        partialTranscript = partialTranscript,
                        mcpConnected = mcpConnected,
                        lastReply = lastReply,
                        macTelemetry = macTelemetry,
                        actionFeedback = actionFeedback,
                        calibrationStatus = calibrationStatus,
                        installedVersionLabel = "v$installedVersionName ($installedVersionCode)",
                        updateInfo = updateInfo,
                        updateBusy = updateBusy,
                        updateProgress = updateProgress,
                        updateProgressLabel = updateProgressLabel,
                        trackingPreset = trackingPreset,
                        trackingSource = trackingSource,
                        onSelectMode = {
                            activeMode = it; renderer.stageMode = it
                            if (it == StageMode.REAL_OBJECT) { lowerLockout = true; renderer.lowerTouchLockout = true }
                            savePref(KEY_MODE, it.name)
                        },
                        onSelectCast = {
                            activeCast = it; renderer.selectCastMember(it)
                            modelClips = emptyList()
                            savePref(KEY_CAST, it.name)
                        },
                        onSelectBodyStyle = {
                            bodyStyle = it; renderer.setBodyStyle(it)
                            savePref(KEY_BODY_STYLE, it.name)
                        },
                        onSelectSkinStyle = {
                            skinStyle = it; renderer.setSkinStyle(it)
                            savePref(KEY_SKIN_STYLE, it.name)
                        },
                        onSelectMotionStyle = {
                            motionStyle = it; renderer.setMotionStyle(it)
                            savePref(KEY_MOTION_STYLE, it.name)
                        },
                        onSelectTheme = {
                            if (it != StageTheme.PURE_BLACK) lastNonBlackTheme = it
                            stageTheme = it; renderer.setStageTheme(it)
                            savePref(KEY_THEME, it.name)
                        },
                        onTogglePureBlack = { enabled ->
                            val target = if (enabled) StageTheme.PURE_BLACK else lastNonBlackTheme
                            stageTheme = target; renderer.setStageTheme(target)
                            savePref(KEY_THEME, target.name)
                        },
                        onSelectAmbient = {
                            ambientSound = it; voiceAudio.setAmbientSound(it)
                            savePref(KEY_AMBIENT, it.name)
                        },
                        onPlayClip = { clip -> renderer.playActiveClip(clip) },
                        onRollDie = {
                            renderer.rollHoloDie(6) { result ->
                                runOnUiThread { voiceAudio.speak(result) }
                            }
                        },
                        onSelectQuality = {
                            graphicsQuality = it; renderer.setGraphicsQuality(it)
                            savePref(KEY_QUALITY, it.name)
                        },
                        onToggleBatterySaver = {
                            batterySaverEnabled = it; renderer.setBatterySaver(it)
                            saveBoolPref(KEY_BATTERY_SAVER, it)
                        },
                        onToggleFullScreen = {
                            fullScreenEnabled = it
                            applyFullScreen(it)
                            saveBoolPref(KEY_FULLSCREEN, it)
                        },
                        onQuickConnectToggle = {
                            if (mcpConnected) remoteBridge.disconnect() else remoteBridge.connectAuto(savedWsUrl)
                        },
                        onRecenterView = {
                            motionFallback.recenter()
                            renderer.recenterView()
                        },
                        onSendScreenReport = { remoteBridge.sendScreenReport() },
                        onCheckUpdate = { triggerUpdateCheck(bestDaemonUrl()) },
                        onInstallUpdate = { triggerUpdateInstall() },
                        onToggleDuet = { duetEnabled = it; renderer.setDuet(it) },
                        onToggleTurntable = { turntableEnabled = it; renderer.turntableEnabled = it },
                        onToggleNightLight = { nightLightEnabled = it; renderer.nightLightEnabled = it },
                        onToggleLowerLockout = { lowerLockout = it; renderer.lowerTouchLockout = it },
                        onToggleFocus = {
                            focusRunning = it; renderer.focusTimerRunning = it
                            if (it) {
                                if (focusSecondsLeft <= 0) focusSecondsLeft = DEFAULT_FOCUS_SEC
                                renderer.brain.trigger(Act.NAP, System.nanoTime() / 1e9)
                            } else {
                                renderer.brain.trigger(Act.CHEER, System.nanoTime() / 1e9)
                            }
                        },
                        onResetFocus = {
                            focusRunning = false
                            renderer.focusTimerRunning = false
                            focusSecondsLeft = DEFAULT_FOCUS_SEC
                            renderer.brain.clearAct()
                        },
                        onToggleFlexDashboard = {
                            flexDashboardEnabled = it
                            saveBoolPref(KEY_FLEX_DASH, it)
                        },
                        onToggleHandsFree = {
                            handsFreeEnabled = it
                            voiceAudio.handsFreeEnabled = it
                            if (it) voiceAudio.startListening() else voiceAudio.stopListening(byUser = true)
                            saveBoolPref(KEY_HANDS_FREE, it)
                        },
                        onSelectDance = { danceStyle = it; renderer.danceStyle = it },
                        onSelectEmotion = { renderer.brain.setEmotion(it, System.nanoTime() / 1e9, 7.0) },
                        onSpawnLantern = { renderer.spawnLantern() },
                        onTossOrb = { renderer.tossHoloOrb(0.055f, 0.045f) },
                        onWave = {
                            renderer.brain.trigger(Act.WAVE, System.nanoTime() / 1e9)
                            voiceAudio.playChirp(activeCast.voicePitch)
                        },
                        onMacQuickAction = { name, arg -> remoteBridge.sendMacAction(name, arg) },
                        onSpeedChange = { speedKmh = it; renderer.realObjectSpeedKmh = it },
                        onDirectionChange = { direction = it; renderer.travelDirection = it },
                        onWeatherChange = { weather = it; renderer.weatherIntensity = it },
                        onToggleHeadlights = { headlights = it; renderer.headlightsOn = it },
                        onPickGlb = { pickGlbLauncher.launch(arrayOf("*/*")) },
                        onSelectVoiceSource = { voiceSource = it; voiceAudio.voiceSource = it },
                        onSelectAiBackend = { aiBackend = it; voiceAudio.aiBackend = it },
                        onPushToTalk = { voiceAudio.startListening() },
                        onStopListening = { voiceAudio.stopListening() },
                        onConnectMcp = {
                            savedWsUrl = it
                            savePref(KEY_WS_URL, it)
                            remoteBridge.connectAuto(it)
                        },
                        onDisconnectMcp = { remoteBridge.disconnect() },
                        onCalibrationChange = { hingeController.setCalibrationOffset(it) },
                        onSimAngleChange = { hingeController.setSimulatedAngle(it) },
                        onSelectPreset = { trackingPreset = it; renderer.viewerTracker.setPreset(it) },
                        onSelectTrackingSource = { trackingSource = it; renderer.trackingSource = it }
                    )
                }
            }
        }
    }

    private fun savePref(key: androidx.datastore.preferences.core.Preferences.Key<String>, value: String) {
        lifecycleScope.launch {
            runCatching { holoPrefs.edit { it[key] = value } }
        }
    }

    private fun saveBoolPref(key: androidx.datastore.preferences.core.Preferences.Key<Boolean>, value: Boolean) {
        lifecycleScope.launch {
            runCatching { holoPrefs.edit { it[key] = value } }
        }
    }

    private fun startEyeTracker() {
        if (eyeTracker != null) return
        eyeTracker = EyeTracker(this) { detections, tSec ->
            renderer.viewerTracker.update(detections, tSec)
        }.also { it.start(this) }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) applyFullScreen(fullScreenEnabled)
    }

    override fun onResume() {
        super.onResume()
        applyFullScreen(fullScreenEnabled)
        hingeController.start(); motionFallback.start(); renderer.start(); voiceAudio.resumeAmbient()
        remoteBridge.ensureConnected(savedWsUrl)
        if (handsFreeEnabled && ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            voiceAudio.resumeHandsFreeIfEnabled()
        }
    }

    override fun onPause() {
        voiceAudio.stopListening(byUser = false); voiceAudio.pauseAmbient()
        renderer.stop(); motionFallback.stop(); hingeController.stop()
        super.onPause()
    }

    override fun onDestroy() {
        remoteBridge.disconnect()
        eyeTracker?.stop()
        voiceAudio.destroy()
        renderer.destroy()
        super.onDestroy()
    }
}
