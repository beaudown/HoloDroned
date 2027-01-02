package com.holodroned.app.bridge

import android.os.Handler
import android.os.Looper
import com.holodroned.app.audio.AmbientSound
import com.holodroned.app.audio.VoiceAudioEngine
import com.holodroned.app.core.Act
import com.holodroned.app.core.DanceStyle
import com.holodroned.app.core.Emotion
import com.holodroned.app.core.MotionStyle
import com.holodroned.app.fold.HingeController
import com.holodroned.app.render.BodyStyle
import com.holodroned.app.render.CastMember
import com.holodroned.app.render.SkinStyle
import com.holodroned.app.render.GraphicsQuality
import com.holodroned.app.render.HoloRenderer
import com.holodroned.app.render.StageMode
import com.holodroned.app.render.StageTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

data class MacTelemetry(
    val batteryPct: Int = -1,
    val charging: Boolean = false,
    val cpuLoad: Float = 0f,
    val volumePct: Int = 50,
    val muted: Boolean = false,
    val frontApp: String = "macOS",
    val timeLabel: String = ""
)

data class ActionFeedback(
    val title: String = "",
    val detail: String = "",
    val ok: Boolean = true,
    val timestampMs: Long = 0L
)

/**
 * v9.0 Smart Auto-Connect WebSocket Bridge:
 * Probes pre-saved URL, Tailscale, Local LAN, and mDNS in parallel and immediately connects
 * to whichever endpoint responds first — seamlessly failing over between LAN and Tailscale.
 */
class RemoteBridge(
    private val renderer: HoloRenderer,
    private val hingeController: HingeController,
    private val voiceAudio: VoiceAudioEngine,
    private val onRemoteMode: (StageMode) -> Unit = {},
    private val onRemoteCast: (CastMember) -> Unit = {},
    private val onRemoteBodyStyle: (BodyStyle) -> Unit = {},
    private val onRemoteSkinStyle: (SkinStyle) -> Unit = {},
    private val onRemoteMotionStyle: (MotionStyle) -> Unit = {},
    private val onRemoteBatterySaver: (Boolean) -> Unit = {},
    private val onRemoteDance: (DanceStyle) -> Unit = {},
    private val onRemoteQuality: (GraphicsQuality) -> Unit = {},
    private val onRemoteTheme: (StageTheme) -> Unit = {},
    private val onRemoteAmbient: (AmbientSound) -> Unit = {},
    private val onRollDie: (Int) -> Unit = {},
    private val onFocusMacro: () -> Unit = {},
    private val onRemoteCalibrationProfile: (Float?, Float?, Float?, Float?) -> Unit = { _, _, _, _ -> }
) {
    companion object {
        val DEFAULT_CANDIDATES = listOf(
            "ws://100.80.216.88:8765",
            "ws://192.168.12.244:8765",
            "ws://Michaels-MBP.local:8765"
        )

        fun classifyRoute(wsUrl: String): String {
            val host = wsUrl.trim()
                .removePrefix("wss://")
                .removePrefix("ws://")
                .substringBefore("/")
                .substringBefore(":")
                .lowercase()
            return when {
                host.startsWith("100.") || host.endsWith(".ts.net") -> "Tailscale"
                host.startsWith("192.168.") || host.startsWith("10.") || host.endsWith(".local") || host.endsWith(".lan") -> "LAN"
                host == "127.0.0.1" || host == "localhost" -> "Local"
                host.isBlank() -> "Offline"
                else -> "Custom"
            }
        }
    }

    private val client = OkHttpClient.Builder()
        .pingInterval(20, TimeUnit.SECONDS)
        .connectTimeout(4, TimeUnit.SECONDS)
        .build()

    private val probeClient = OkHttpClient.Builder()
        .connectTimeout(2200, TimeUnit.MILLISECONDS)
        .readTimeout(2200, TimeUnit.MILLISECONDS)
        .build()

    private val probeExecutor = Executors.newCachedThreadPool()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var socket: WebSocket? = null
    private var candidateUrls: List<String> = DEFAULT_CANDIDATES
    private var shouldReconnect: Boolean = false
    private var backoffMs: Long = 2000L
    private val probeGeneration = AtomicInteger(0)

    private val reconnectRunnable = Runnable {
        if (shouldReconnect && !_connected.value) {
            probeAndConnect(candidateUrls)
        }
    }

    private val clearFeedbackRunnable = Runnable {
        _actionFeedback.value = null
    }

    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    private val _probing = MutableStateFlow(false)
    val probing: StateFlow<Boolean> = _probing.asStateFlow()

    private val _activeWsUrl = MutableStateFlow(DEFAULT_CANDIDATES.first())
    val activeWsUrl: StateFlow<String> = _activeWsUrl.asStateFlow()

    private val _activeRouteLabel = MutableStateFlow("Offline")
    val activeRouteLabel: StateFlow<String> = _activeRouteLabel.asStateFlow()

    private val _lastReply = MutableStateFlow("")
    val lastReply: StateFlow<String> = _lastReply.asStateFlow()

    private val _macTelemetry = MutableStateFlow(MacTelemetry())
    val macTelemetry: StateFlow<MacTelemetry> = _macTelemetry.asStateFlow()

    private val _actionFeedback = MutableStateFlow<ActionFeedback?>(null)
    val actionFeedback: StateFlow<ActionFeedback?> = _actionFeedback.asStateFlow()

    private val _calibrationStatus = MutableStateFlow("Auto-syncs on connect & fold")
    val calibrationStatus: StateFlow<String> = _calibrationStatus.asStateFlow()

    fun connect(wsUrl: String) {
        connectAuto(wsUrl)
    }

    fun connectAuto(preferredUrl: String = "", extraCandidates: List<String> = DEFAULT_CANDIDATES) {
        val merged = buildList {
            val cleanPref = preferredUrl.trim()
            if (cleanPref.isNotEmpty()) add(cleanPref)
            extraCandidates.forEach { c ->
                val clean = c.trim()
                if (clean.isNotEmpty() && none { it.equals(clean, ignoreCase = true) }) add(clean)
            }
        }
        if (merged.isEmpty()) return
        mainHandler.removeCallbacks(reconnectRunnable)
        socket?.close(1000, "Reconnecting")
        socket = null
        candidateUrls = merged
        shouldReconnect = true
        backoffMs = 2000L
        probeAndConnect(merged)
    }

    fun ensureConnected(preferredUrl: String = "") {
        if (_connected.value || _probing.value) return
        connectAuto(preferredUrl.ifBlank { _activeWsUrl.value })
    }

    private fun probeAndConnect(urls: List<String>) {
        val gen = probeGeneration.incrementAndGet()
        _probing.value = true
        _activeRouteLabel.value = "Probing…"
        val winnerChosen = AtomicBoolean(false)
        val remaining = AtomicInteger(urls.size)

        urls.forEach { wsUrl ->
            probeExecutor.execute {
                val ok = runCatching {
                    val base = AppUpdater.wsToHttpBase(wsUrl)
                    val req = Request.Builder().url("$base/health").get().build()
                    probeClient.newCall(req).execute().use { it.isSuccessful }
                }.getOrDefault(false)

                if (gen != probeGeneration.get()) return@execute

                if (ok && winnerChosen.compareAndSet(false, true)) {
                    mainHandler.post {
                        if (gen != probeGeneration.get() || !shouldReconnect) return@post
                        _probing.value = false
                        openSocket(wsUrl)
                    }
                    return@execute
                }

                if (remaining.decrementAndGet() == 0 && winnerChosen.compareAndSet(false, true)) {
                    mainHandler.post {
                        if (gen != probeGeneration.get() || !shouldReconnect) return@post
                        _probing.value = false
                        // Fall back to direct WebSocket attempt on first candidate, then cycle
                        openSocket(urls.first())
                    }
                }
            }
        }
    }

    private fun openSocket(wsUrl: String) {
        val req = runCatching { Request.Builder().url(wsUrl).build() }.getOrNull() ?: return
        _activeWsUrl.value = wsUrl
        val route = classifyRoute(wsUrl)
        socket?.close(1000, "Switching endpoint")
        socket = client.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                backoffMs = 2000L
                _probing.value = false
                _connected.value = true
                _activeWsUrl.value = wsUrl
                _activeRouteLabel.value = route
                sendState(webSocket)
                mainHandler.postDelayed({
                    if (socket === webSocket && _connected.value) {
                        sendScreenReport(webSocket, autoTriggered = true)
                    }
                }, 700L)
            }
            override fun onMessage(webSocket: WebSocket, text: String) {
                mainHandler.post { handleCommand(webSocket, text) }
            }
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (socket !== webSocket) return
                _connected.value = false
                _activeRouteLabel.value = "Offline"
                if (shouldReconnect && code != 1000) scheduleReconnect()
            }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (socket !== webSocket) return
                _connected.value = false
                _activeRouteLabel.value = "Offline"
                if (shouldReconnect) scheduleReconnect()
            }
        })
    }

    private fun scheduleReconnect() {
        mainHandler.removeCallbacks(reconnectRunnable)
        val delay = backoffMs
        backoffMs = (backoffMs * 2L).coerceAtMost(12_000L)
        mainHandler.postDelayed(reconnectRunnable, delay)
    }

    fun disconnect() {
        shouldReconnect = false
        probeGeneration.incrementAndGet()
        mainHandler.removeCallbacks(reconnectRunnable)
        socket?.close(1000, "User disconnected")
        socket = null
        _probing.value = false
        _connected.value = false
        _activeRouteLabel.value = "Offline"
    }

    fun sendUserSpeech(transcript: String) {
        val ws = socket
        val payload = JSONObject().apply {
            put("type", "user_speech")
            put("text", transcript)
            put("backend", voiceAudio.aiBackend.name.lowercase())
        }
        if (!_connected.value || ws == null || !ws.send(payload.toString())) {
            renderer.brain.clearAct()
            postActionFeedback("MacBook Offline", "Tap Connect to auto-link via Tailscale or LAN", ok = false)
            val fallback = "My MacBook link is offline right now."
            _lastReply.value = fallback
            voiceAudio.speak(fallback)
            return
        }
        renderer.brain.trigger(Act.THINK, System.nanoTime() / 1e9)
    }

    fun sendMacAction(name: String, arg: String = "") {
        val ws = socket
        val payload = JSONObject().apply {
            put("type", "mac_action")
            put("name", name)
            put("arg", arg)
        }
        if (!_connected.value || ws == null || !ws.send(payload.toString())) {
            postActionFeedback("MacBook Offline", "Tap Connect to auto-link", ok = false)
        }
    }

    fun sendScreenReport(ws: WebSocket? = socket, reqId: String = "", autoTriggered: Boolean = false): Boolean {
        val report = renderer.buildScreenCalibrationReport().apply {
            put("type", "screen_report")
            put("auto_triggered", autoTriggered)
            if (reqId.isNotBlank()) put("id", reqId)
        }
        val dimsLabel = "${report.optInt("surface_w_px")}x${report.optInt("surface_h_px")} @ ${report.optDouble("hinge_angle_deg").toInt()}° (${report.optString("posture")})"
        val payloadStr = report.toString()
        if (_connected.value && ws != null && ws.send(payloadStr)) {
            _calibrationStatus.value = "Sent via ${_activeRouteLabel.value} • $dimsLabel (awaiting Mac ACK…)"
            if (!autoTriggered) {
                postActionFeedback("Screen Report Sent", dimsLabel, ok = true)
            }
            return true
        }
        // HTTP fallback: post directly to POST /screen-report across Tailscale/LAN candidates
        _calibrationStatus.value = "WS offline — trying HTTP fallback…"
        val targets = (listOf(_activeWsUrl.value) + candidateUrls + DEFAULT_CANDIDATES).distinct().filter { it.isNotBlank() }
        val jsonMedia = "application/json; charset=utf-8".toMediaType()
        probeExecutor.execute {
            var deliveredUrl = ""
            for (cand in targets) {
                val ok = runCatching {
                    val base = AppUpdater.wsToHttpBase(cand)
                    val req = Request.Builder()
                        .url("$base/screen-report")
                        .post(payloadStr.toRequestBody(jsonMedia))
                        .build()
                    probeClient.newCall(req).execute().use { it.isSuccessful }
                }.getOrDefault(false)
                if (ok) {
                    deliveredUrl = classifyRoute(cand)
                    break
                }
            }
            mainHandler.post {
                if (deliveredUrl.isNotEmpty()) {
                    _calibrationStatus.value = "Saved on Mac via HTTP ($deliveredUrl) • $dimsLabel"
                    if (!autoTriggered) postActionFeedback("Calibration Saved (HTTP)", dimsLabel, ok = true)
                } else {
                    _calibrationStatus.value = "Offline — Mac hub unreachable on Tailscale/LAN"
                    if (!autoTriggered) postActionFeedback("MacBook Offline", "Could not reach hub on Tailscale or LAN", ok = false)
                }
            }
        }
        return false
    }

    private fun postActionFeedback(title: String, detail: String, ok: Boolean) {
        if (title.isBlank()) return
        _actionFeedback.value = ActionFeedback(title, detail, ok, System.currentTimeMillis())
        mainHandler.removeCallbacks(clearFeedbackRunnable)
        mainHandler.postDelayed(clearFeedbackRunnable, 5500L)
    }

    private fun handleCommand(ws: WebSocket, raw: String) {
        val json = runCatching { JSONObject(raw) }.getOrNull() ?: return
        if (json.optString("type") == "mac_telemetry") {
            _macTelemetry.value = MacTelemetry(
                batteryPct = json.optInt("battery_pct", -1),
                charging = json.optBoolean("charging", false),
                cpuLoad = json.optDouble("cpu_load", 0.0).toFloat(),
                volumePct = json.optInt("volume_pct", 50),
                muted = json.optBoolean("muted", false),
                frontApp = json.optString("front_app", "macOS"),
                timeLabel = json.optString("time", "")
            )
            return
        }

        val cmd = json.optString("cmd")
        val reqId = json.optString("id", "")
        val tSec = System.nanoTime() / 1e9

        when (cmd) {
            "get_state" -> sendState(ws, reqId)
            "get_screen_report" -> {
                sendScreenReport(ws, reqId, autoTriggered = true)
                sendAck(ws, reqId, "ok")
            }
            "calibration_ack" -> {
                val summary = json.optString("summary", "Saved on MacBook")
                _calibrationStatus.value = "Saved on Mac • $summary"
                postActionFeedback("Calibration Saved", summary, ok = true)
            }
            "set_calibration_profile" -> {
                val wM = if (json.has("screen_width_m") && !json.isNull("screen_width_m")) json.optDouble("screen_width_m").toFloat() else null
                val hM = if (json.has("screen_height_m") && !json.isNull("screen_height_m")) json.optDouble("screen_height_m").toFloat() else null
                val eyeZ = if (json.has("neutral_eye_z_m") && !json.isNull("neutral_eye_z_m")) json.optDouble("neutral_eye_z_m").toFloat() else null
                val off = if (json.has("calibration_offset") && !json.isNull("calibration_offset")) json.optDouble("calibration_offset").toFloat() else null
                renderer.applyCalibrationProfile(wM, hM, eyeZ)
                if (off != null) hingeController.setCalibrationOffset(off)
                onRemoteCalibrationProfile(wM, hM, eyeZ, off)
                _calibrationStatus.value = "Calibrated profile applied from Mac"
                postActionFeedback("Calibration Applied", "Fold 8 dimensions updated", ok = true)
                sendAck(ws, reqId, "ok")
            }
            "set_body_style" -> {
                val rawStyle = json.optString("style").ifBlank { json.optString("value", "CHIBI") }
                val style = runCatching { BodyStyle.valueOf(rawStyle.uppercase()) }.getOrDefault(BodyStyle.CHIBI)
                renderer.setBodyStyle(style)
                onRemoteBodyStyle(style)
                sendAck(ws, reqId, "ok")
            }
            "set_skin_style" -> {
                val rawStyle = json.optString("style").ifBlank { json.optString("value", "HOLO") }
                val style = runCatching { SkinStyle.valueOf(rawStyle.uppercase()) }.getOrDefault(SkinStyle.HOLO)
                renderer.setSkinStyle(style)
                onRemoteSkinStyle(style)
                sendAck(ws, reqId, "ok")
            }
            "set_motion_style" -> {
                val rawStyle = json.optString("style").ifBlank { json.optString("value", "NATURAL") }
                val style = runCatching { MotionStyle.valueOf(rawStyle.uppercase()) }.getOrDefault(MotionStyle.NATURAL)
                renderer.setMotionStyle(style)
                onRemoteMotionStyle(style)
                sendAck(ws, reqId, "ok")
            }
            "set_battery_saver" -> {
                val enabled = json.optBoolean("enabled", true)
                renderer.setBatterySaver(enabled)
                onRemoteBatterySaver(enabled)
                sendAck(ws, reqId, "ok")
            }
            "action_result" -> {
                postActionFeedback(
                    json.optString("action_title", ""),
                    json.optString("action_detail", ""),
                    json.optBoolean("action_ok", true)
                )
            }
            "trigger_gesture" -> {
                val name = json.optString("name", "wave").uppercase()
                val act = runCatching { Act.valueOf(name) }.getOrDefault(Act.WAVE)
                renderer.brain.trigger(act, tSec)
                renderer.activeActor.playAnimation(name.lowercase(), loop = false)
                sendAck(ws, reqId, "ok")
            }
            "set_emotion" -> {
                val emo = runCatching { Emotion.valueOf(json.optString("emotion", "HAPPY").uppercase()) }.getOrDefault(Emotion.HAPPY)
                renderer.brain.setEmotion(emo, tSec, 7.0)
                sendAck(ws, reqId, "ok")
            }
            "play_animation" -> {
                val clip = json.optString("clip", "")
                val ok = renderer.activeActor.playAnimation(clip.ifBlank { null }, json.optBoolean("loop", true), json.optDouble("speed", 1.0).toFloat())
                sendAck(ws, reqId, if (ok) "ok" else "clip_not_found")
            }
            "set_dance" -> {
                val rawStyle = json.optString("style").ifBlank { json.optString("value", "BOUNCE") }
                val style = runCatching { DanceStyle.valueOf(rawStyle.uppercase()) }.getOrDefault(DanceStyle.NONE)
                renderer.danceStyle = style
                onRemoteDance(style)
                if (json.has("bpm")) renderer.danceBpm = json.optDouble("bpm", 108.0).toFloat()
                sendAck(ws, reqId, "ok")
            }
            "set_mode" -> {
                val rawMode = json.optString("mode").ifBlank { json.optString("value", "COMPANION") }
                val mode = runCatching { StageMode.valueOf(rawMode.uppercase()) }.getOrDefault(StageMode.COMPANION)
                renderer.stageMode = mode
                onRemoteMode(mode)
                sendAck(ws, reqId, "ok")
            }
            "set_cast" -> {
                val rawName = json.optString("name").ifBlank { json.optString("value", "PIM") }
                val m = runCatching { CastMember.valueOf(rawName.uppercase()) }.getOrDefault(CastMember.PIM)
                renderer.selectCastMember(m)
                onRemoteCast(m)
                sendAck(ws, reqId, "ok")
            }
            "set_quality" -> {
                val rawQ = json.optString("quality").ifBlank { json.optString("value", "BALANCED") }
                val q = runCatching { GraphicsQuality.valueOf(rawQ.uppercase()) }.getOrDefault(GraphicsQuality.BALANCED)
                renderer.setGraphicsQuality(q)
                onRemoteQuality(q)
                sendAck(ws, reqId, "ok")
            }
            "set_theme" -> {
                val rawT = json.optString("theme").ifBlank { json.optString("value", "CYBER_DOCK") }
                val t = runCatching { StageTheme.valueOf(rawT.uppercase()) }.getOrDefault(StageTheme.CYBER_DOCK)
                renderer.setStageTheme(t)
                onRemoteTheme(t)
                sendAck(ws, reqId, "ok")
            }
            "set_ambient" -> {
                val rawA = json.optString("sound").ifBlank { json.optString("value", "OFF") }
                val a = runCatching { AmbientSound.valueOf(rawA.uppercase()) }.getOrDefault(AmbientSound.OFF)
                voiceAudio.setAmbientSound(a)
                onRemoteAmbient(a)
                sendAck(ws, reqId, "ok")
            }
            "roll_die" -> {
                val sides = json.optInt("sides", 6).coerceIn(2, 100)
                onRollDie(sides)
                sendAck(ws, reqId, "ok")
            }
            "start_focus_macro" -> {
                onFocusMacro()
                sendAck(ws, reqId, "ok")
            }
            "spawn_lantern" -> {
                renderer.spawnLantern()
                sendAck(ws, reqId, "ok")
            }
            "toss_prop" -> {
                val vx = json.optDouble("vx", 0.05).toFloat()
                val vz = json.optDouble("vz", 0.04).toFloat()
                renderer.tossHoloOrb(vx, vz)
                sendAck(ws, reqId, "ok")
            }
            "speak_reply" -> {
                val reply = json.optString("reply", "")
                val gesture = json.optString("gesture", "wave").uppercase()
                val emoName = json.optString("emotion", "happy").uppercase()
                val act = runCatching { Act.valueOf(gesture) }.getOrDefault(Act.WAVE)
                val emo = runCatching { Emotion.valueOf(emoName) }.getOrDefault(Emotion.HAPPY)
                renderer.brain.trigger(act, tSec)
                renderer.brain.setEmotion(emo, tSec, 6.5)
                val actTitle = json.optString("action_title", "")
                if (actTitle.isNotBlank()) {
                    postActionFeedback(actTitle, json.optString("action_detail", ""), json.optBoolean("action_ok", true))
                }
                if (reply.isNotBlank()) {
                    _lastReply.value = reply
                    voiceAudio.speak(reply)
                }
                sendAck(ws, reqId, "ok")
            }
            "set_hinge_sim" -> {
                val angle = if (json.isNull("angle")) null else json.optDouble("angle").toFloat()
                hingeController.setSimulatedAngle(angle)
                sendAck(ws, reqId, "ok")
            }
            "knock_haptic" -> {
                renderer.triggerKnockHaptic(json.optBoolean("heavy", false))
                sendAck(ws, reqId, "ok")
            }
            else -> sendAck(ws, reqId, "unknown_cmd")
        }
    }

    private fun sendState(ws: WebSocket, reqId: String = "") {
        val hinge = hingeController.state.value
        val payload = JSONObject().apply {
            put("type", "state")
            if (reqId.isNotBlank()) put("id", reqId)
            put("actor_name", renderer.activeActor.name)
            put("actor_kind", renderer.activeActor.kind)
            put("animations", JSONArray(renderer.activeActor.animationNames()))
            put("stage_mode", renderer.stageMode.name.lowercase())
            put("stage_theme", renderer.stageTheme.name.lowercase())
            put("body_style", renderer.bodyStyle.name.lowercase())
            put("skin_style", renderer.skinStyle.name.lowercase())
            put("motion_style", renderer.motionStyle.name.lowercase())
            put("battery_saver", renderer.batterySaverEnabled)
            put("ambient_sound", voiceAudio.ambientSound.name.lowercase())
            put("graphics_quality", renderer.graphicsQuality.name.lowercase())
            put("fps", renderer.currentFps)
            put("voice_source", voiceAudio.voiceSource.name.lowercase())
            put("ai_backend", voiceAudio.aiBackend.name.lowercase())
            put("hands_free", voiceAudio.handsFreeEnabled)
            put("hinge_angle", hinge.angleDegrees.toDouble())
            put("split_ratio", hinge.splitRatio.toDouble())
            put("posture", hinge.presentation.name.lowercase())
            put("viewers", renderer.viewerTracker.activeViewerCount())
            put("route", _activeRouteLabel.value.lowercase())
        }
        ws.send(payload.toString())
    }

    private fun sendAck(ws: WebSocket, reqId: String, status: String) {
        val payload = JSONObject().apply {
            put("type", "ack")
            if (reqId.isNotBlank()) put("id", reqId)
            put("status", status)
        }
        ws.send(payload.toString())
    }
}
