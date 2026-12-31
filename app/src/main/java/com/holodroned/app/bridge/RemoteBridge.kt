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
import com.holodroned.app.render.GraphicsQuality
import com.holodroned.app.render.HoloRenderer
import com.holodroned.app.render.StageMode
import com.holodroned.app.render.StageTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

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

class RemoteBridge(
    private val renderer: HoloRenderer,
    private val hingeController: HingeController,
    private val voiceAudio: VoiceAudioEngine,
    private val onRemoteMode: (StageMode) -> Unit = {},
    private val onRemoteCast: (CastMember) -> Unit = {},
    private val onRemoteBodyStyle: (BodyStyle) -> Unit = {},
    private val onRemoteMotionStyle: (MotionStyle) -> Unit = {},
    private val onRemoteBatterySaver: (Boolean) -> Unit = {},
    private val onRemoteDance: (DanceStyle) -> Unit = {},
    private val onRemoteQuality: (GraphicsQuality) -> Unit = {},
    private val onRemoteTheme: (StageTheme) -> Unit = {},
    private val onRemoteAmbient: (AmbientSound) -> Unit = {},
    private val onRollDie: (Int) -> Unit = {},
    private val onFocusMacro: () -> Unit = {}
) {
    private val client = OkHttpClient.Builder()
        .pingInterval(20, TimeUnit.SECONDS)
        .build()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var socket: WebSocket? = null
    private var targetUrl: String? = null
    private var shouldReconnect: Boolean = false
    private var backoffMs: Long = 2000L

    private val reconnectRunnable = Runnable {
        val url = targetUrl
        if (shouldReconnect && !url.isNullOrBlank()) openSocket(url)
    }

    private val clearFeedbackRunnable = Runnable {
        _actionFeedback.value = null
    }

    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    private val _lastReply = MutableStateFlow("")
    val lastReply: StateFlow<String> = _lastReply.asStateFlow()

    private val _macTelemetry = MutableStateFlow(MacTelemetry())
    val macTelemetry: StateFlow<MacTelemetry> = _macTelemetry.asStateFlow()

    private val _actionFeedback = MutableStateFlow<ActionFeedback?>(null)
    val actionFeedback: StateFlow<ActionFeedback?> = _actionFeedback.asStateFlow()

    fun connect(wsUrl: String) {
        val clean = wsUrl.trim()
        if (clean.isEmpty()) return
        mainHandler.removeCallbacks(reconnectRunnable)
        socket?.close(1000, "Reconnecting")
        socket = null
        targetUrl = clean
        shouldReconnect = true
        backoffMs = 2000L
        openSocket(clean)
    }

    private fun openSocket(wsUrl: String) {
        val req = runCatching { Request.Builder().url(wsUrl).build() }.getOrNull() ?: return
        socket = client.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                backoffMs = 2000L
                _connected.value = true
                sendState(webSocket)
            }
            override fun onMessage(webSocket: WebSocket, text: String) {
                mainHandler.post { handleCommand(webSocket, text) }
            }
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                _connected.value = false
                if (shouldReconnect && code != 1000) scheduleReconnect()
            }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                _connected.value = false
                if (shouldReconnect) scheduleReconnect()
            }
        })
    }

    private fun scheduleReconnect() {
        mainHandler.removeCallbacks(reconnectRunnable)
        val delay = backoffMs
        backoffMs = (backoffMs * 2L).coerceAtMost(16_000L)
        mainHandler.postDelayed(reconnectRunnable, delay)
    }

    fun disconnect() {
        shouldReconnect = false
        mainHandler.removeCallbacks(reconnectRunnable)
        socket?.close(1000, "User disconnected")
        socket = null
        _connected.value = false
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
            postActionFeedback("MacBook Offline", "Start MCP daemon on Mac", ok = false)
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
            postActionFeedback("MacBook Offline", "Start MCP daemon on Mac", ok = false)
        }
    }

    fun sendScreenReport(ws: WebSocket? = socket, reqId: String = ""): Boolean {
        val report = renderer.buildScreenCalibrationReport().apply {
            put("type", "screen_report")
            if (reqId.isNotBlank()) put("id", reqId)
        }
        if (!_connected.value || ws == null || !ws.send(report.toString())) {
            postActionFeedback("MacBook Offline", "Connect MCP to send calibration", ok = false)
            return false
        }
        postActionFeedback("Screen Report Sent", "${report.optInt("surface_w_px")}x${report.optInt("surface_h_px")} @ ${report.optDouble("hinge_angle_deg").toInt()}°", ok = true)
        return true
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
                sendScreenReport(ws, reqId)
                sendAck(ws, reqId, "ok")
            }
            "set_body_style" -> {
                val rawStyle = json.optString("style").ifBlank { json.optString("value", "CHIBI") }
                val style = runCatching { BodyStyle.valueOf(rawStyle.uppercase()) }.getOrDefault(BodyStyle.CHIBI)
                renderer.setBodyStyle(style)
                onRemoteBodyStyle(style)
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
