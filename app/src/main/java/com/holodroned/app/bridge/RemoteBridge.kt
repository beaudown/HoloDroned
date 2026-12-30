package com.holodroned.app.bridge

import android.os.Handler
import android.os.Looper
import com.holodroned.app.audio.VoiceAudioEngine
import com.holodroned.app.core.Act
import com.holodroned.app.core.DanceStyle
import com.holodroned.app.fold.HingeController
import com.holodroned.app.render.CastMember
import com.holodroned.app.render.GraphicsQuality
import com.holodroned.app.render.HoloRenderer
import com.holodroned.app.render.StageMode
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

class RemoteBridge(
    private val renderer: HoloRenderer,
    private val hingeController: HingeController,
    private val voiceAudio: VoiceAudioEngine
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

    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    private val _lastReply = MutableStateFlow("")
    val lastReply: StateFlow<String> = _lastReply.asStateFlow()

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
        val ws = socket ?: return
        renderer.brain.trigger(Act.THINK, System.nanoTime() / 1e9)
        val payload = JSONObject().apply {
            put("type", "user_speech")
            put("text", transcript)
            put("backend", voiceAudio.aiBackend.name.lowercase())
        }
        ws.send(payload.toString())
    }

    private fun handleCommand(ws: WebSocket, raw: String) {
        val json = runCatching { JSONObject(raw) }.getOrNull() ?: return
        val cmd = json.optString("cmd")
        val reqId = json.optString("id", "")
        val tSec = System.nanoTime() / 1e9

        when (cmd) {
            "get_state" -> sendState(ws, reqId)
            "trigger_gesture" -> {
                val name = json.optString("name", "wave").uppercase()
                val act = runCatching { Act.valueOf(name) }.getOrDefault(Act.WAVE)
                renderer.brain.trigger(act, tSec)
                renderer.activeActor.playAnimation(name.lowercase(), loop = false)
                sendAck(ws, reqId, "ok")
            }
            "play_animation" -> {
                val clip = json.optString("clip", "")
                val ok = renderer.activeActor.playAnimation(clip.ifBlank { null }, json.optBoolean("loop", true), json.optDouble("speed", 1.0).toFloat())
                sendAck(ws, reqId, if (ok) "ok" else "clip_not_found")
            }
            "set_dance" -> {
                val style = runCatching { DanceStyle.valueOf(json.optString("style", "BOUNCE").uppercase()) }.getOrDefault(DanceStyle.NONE)
                renderer.danceStyle = style
                if (json.has("bpm")) renderer.danceBpm = json.optDouble("bpm", 108.0).toFloat()
                sendAck(ws, reqId, "ok")
            }
            "set_mode" -> {
                val mode = runCatching { StageMode.valueOf(json.optString("mode", "COMPANION").uppercase()) }.getOrDefault(StageMode.COMPANION)
                renderer.stageMode = mode
                sendAck(ws, reqId, "ok")
            }
            "set_cast" -> {
                val m = runCatching { CastMember.valueOf(json.optString("name", "PIM").uppercase()) }.getOrDefault(CastMember.PIM)
                renderer.selectCastMember(m)
                sendAck(ws, reqId, "ok")
            }
            "set_quality" -> {
                val q = runCatching { GraphicsQuality.valueOf(json.optString("quality", "BALANCED").uppercase()) }.getOrDefault(GraphicsQuality.BALANCED)
                renderer.setGraphicsQuality(q)
                sendAck(ws, reqId, "ok")
            }
            "spawn_lantern" -> {
                renderer.spawnLantern()
                sendAck(ws, reqId, "ok")
            }
            "speak_reply" -> {
                val reply = json.optString("reply", "")
                val gesture = json.optString("gesture", "wave").uppercase()
                val act = runCatching { Act.valueOf(gesture) }.getOrDefault(Act.WAVE)
                renderer.brain.trigger(act, tSec)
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
            put("graphics_quality", renderer.graphicsQuality.name.lowercase())
            put("fps", renderer.currentFps)
            put("voice_source", voiceAudio.voiceSource.name.lowercase())
            put("ai_backend", voiceAudio.aiBackend.name.lowercase())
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
