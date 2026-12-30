package com.holodroned.app.audio

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

enum class VoiceSource(val label: String) {
    OFFLINE_CHIRPS("Offline Chirps"),
    ON_DEVICE_TTS("On-Device Speech"),
    MACBOOK_MCP_AI("MacBook MCP AI")
}

enum class AiBackend(val label: String) {
    LOCAL_LLM("Local LM Studio / Ollama"),
    GEMINI_API("Gemini API")
}

/**
 * Unified sound & speech engine:
 * - Offline Tinyfolk-style procedural synth (chirp + lantern knock via AudioTrack)
 * - On-device Android SpeechRecognizer (with live partial transcripts + RMS) + TextToSpeech
 * - Real-time talk & live microphone RMS amplitude pulse for jaw/head/3D-spectrum reactivity
 */
class VoiceAudioEngine(
    private val context: Context,
    private val onTranscript: (String) -> Unit,
    private val onListeningChanged: (Boolean) -> Unit,
    private val onPartialTranscript: (String) -> Unit = {}
) {
    @Volatile var voiceSource: VoiceSource = VoiceSource.OFFLINE_CHIRPS
    @Volatile var aiBackend: AiBackend = AiBackend.LOCAL_LLM
    @Volatile var talkAmplitude: Float = 0f; private set
    @Volatile var listenAmplitude: Float = 0f; private set
    @Volatile var isSpeaking: Boolean = false; private set
    @Volatile var isListeningNow: Boolean = false; private set
    @Volatile private var rawMicRms: Float = 0f

    private val synthExec = Executors.newSingleThreadExecutor()
    private val synthBusy = AtomicBoolean(false)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var recognizer: SpeechRecognizer? = null

    init {
        tts = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale.US
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) { isSpeaking = true }
                    override fun onDone(utteranceId: String?) { isSpeaking = false; talkAmplitude = 0f }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) { isSpeaking = false; talkAmplitude = 0f }
                })
            }
        }
    }

    fun updateTalkPulse(tSec: Double) {
        talkAmplitude = if (isSpeaking) {
            (0.45f + 0.45f * sin(tSec * 19.0).toFloat() * sin(tSec * 7.3).toFloat()).coerceIn(0f, 1f)
        } else 0f

        val targetMic = if (isListeningNow) rawMicRms else 0f
        val alpha = if (targetMic > listenAmplitude) 0.42f else 0.18f
        listenAmplitude += (targetMic - listenAmplitude) * alpha
        if (listenAmplitude < 0.005f && !isListeningNow) listenAmplitude = 0f
    }

    fun speak(text: String) {
        if (voiceSource == VoiceSource.OFFLINE_CHIRPS) {
            playChirp(1.15f)
            return
        }
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "holo_${System.nanoTime()}")
    }

    /**
     * Tinyfolk-style upward phase-modulated chirp (zero audio files, non-stacking).
     */
    fun playChirp(pitchScale: Float = 1.0f) {
        if (!synthBusy.compareAndSet(false, true)) return
        synthExec.execute {
            try {
                val sr = 24000
                val durSec = 0.18f
                val n = (sr * durSec).toInt()
                val pcm = ShortArray(n)
                var p0 = 0.0
                val baseFreq = 520.0 * pitchScale
                for (i in 0 until n) {
                    val t = i.toDouble() / sr
                    val glide = 1.0 + 0.6 * (t / 0.08).coerceAtMost(1.0)
                    p0 += (baseFreq * glide) / sr
                    val env = (t * 500.0).coerceAtMost(1.0) * exp(-t / 0.06)
                    val sample = sin(2.0 * PI * p0 + 0.6 * sin(4.0 * PI * p0)) * env * 0.35
                    pcm[i] = (sample * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                }
                playPcm(pcm, sr)
            } finally {
                synthBusy.set(false)
            }
        }
    }

    /**
     * Subtle lantern glass-knock transient.
     */
    fun playKnock(strength: Float = 0.7f) {
        if (!synthBusy.compareAndSet(false, true)) return
        synthExec.execute {
            try {
                val sr = 24000
                val n = (sr * 0.06f).toInt()
                val pcm = ShortArray(n)
                for (i in 0 until n) {
                    val t = i.toDouble() / sr
                    val env = exp(-t / 0.015) * strength
                    val s = sin(2.0 * PI * 240.0 * t) * env * 0.45
                    pcm[i] = (s * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                }
                playPcm(pcm, sr)
            } finally {
                synthBusy.set(false)
            }
        }
    }

    private fun playPcm(pcm: ShortArray, sampleRate: Int) {
        runCatching {
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(pcm.size * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            track.write(pcm, 0, pcm.size)
            track.play()
            Thread.sleep(((pcm.size * 1000L) / sampleRate) + 40L)
            track.release()
        }
    }

    fun startListening() {
        mainHandler.post {
            if (!SpeechRecognizer.isRecognitionAvailable(context)) return@post
            if (isListeningNow) {
                stopListening()
                return@post
            }
            recognizer?.destroy()
            isListeningNow = true
            rawMicRms = 0.12f
            onPartialTranscript("")
            onListeningChanged(true)
            playChirp(1.38f)

            recognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        isListeningNow = true
                        onListeningChanged(true)
                    }
                    override fun onBeginningOfSpeech() = Unit
                    override fun onRmsChanged(rmsdB: Float) {
                        rawMicRms = ((rmsdB + 2f) / 9f).coerceIn(0.06f, 1f)
                    }
                    override fun onBufferReceived(buffer: ByteArray?) = Unit
                    override fun onEndOfSpeech() {
                        isListeningNow = false
                        rawMicRms = 0f
                        onListeningChanged(false)
                    }
                    override fun onError(error: Int) {
                        isListeningNow = false
                        rawMicRms = 0f
                        onPartialTranscript("")
                        onListeningChanged(false)
                    }
                    override fun onResults(results: Bundle?) {
                        isListeningNow = false
                        rawMicRms = 0f
                        onListeningChanged(false)
                        val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                        onPartialTranscript("")
                        if (!text.isNullOrBlank()) onTranscript(text)
                    }
                    override fun onPartialResults(partialResults: Bundle?) {
                        val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                        if (!partial.isNullOrBlank()) onPartialTranscript(partial)
                    }
                    override fun onEvent(eventType: Int, params: Bundle?) = Unit
                })
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                }
                startListening(intent)
            }
        }
    }

    fun stopListening() {
        mainHandler.post {
            runCatching { recognizer?.stopListening() }
            runCatching { recognizer?.cancel() }
            isListeningNow = false
            rawMicRms = 0f
            onPartialTranscript("")
            onListeningChanged(false)
        }
    }

    fun destroy() {
        mainHandler.post { recognizer?.destroy(); recognizer = null }
        tts?.shutdown(); tts = null
        synthExec.shutdown()
    }
}
