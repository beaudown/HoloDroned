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
import kotlin.math.abs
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
 * Unified sound & conversational speech engine:
 * - Offline Tinyfolk-style procedural synth (chirp + lantern/orb knock via AudioTrack)
 * - On-device Android SpeechRecognizer (live partial transcripts + RMS) + TextToSpeech
 * - Hands-Free continuous conversation loop (auto re-arms listening after speaking)
 * - Syllable-cadence lip-sync amplitude envelope for natural jaw/head/gesture sync
 */
class VoiceAudioEngine(
    private val context: Context,
    private val onTranscript: (String) -> Unit,
    private val onListeningChanged: (Boolean) -> Unit,
    private val onPartialTranscript: (String) -> Unit = {}
) {
    @Volatile var voiceSource: VoiceSource = VoiceSource.OFFLINE_CHIRPS
    @Volatile var aiBackend: AiBackend = AiBackend.LOCAL_LLM
    @Volatile var handsFreeEnabled: Boolean = false
    @Volatile var talkAmplitude: Float = 0f; private set
    @Volatile var listenAmplitude: Float = 0f; private set
    @Volatile var isSpeaking: Boolean = false; private set
    @Volatile var isListeningNow: Boolean = false; private set
    @Volatile private var rawMicRms: Float = 0f
    @Volatile private var speechStartSec: Double = 0.0
    @Volatile private var speechCadenceHz: Double = 5.4
    @Volatile private var consecutiveErrors: Int = 0

    private val synthExec = Executors.newSingleThreadExecutor()
    private val synthBusy = AtomicBoolean(false)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var recognizer: SpeechRecognizer? = null

    private val rearmRunnable = Runnable {
        if (handsFreeEnabled && !isSpeaking && !isListeningNow) {
            startListening()
        }
    }

    init {
        tts = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale.US
                tts?.setSpeechRate(1.04f)
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        isSpeaking = true
                        speechStartSec = System.nanoTime() / 1e9
                    }
                    override fun onDone(utteranceId: String?) {
                        isSpeaking = false
                        talkAmplitude = 0f
                        if (handsFreeEnabled) {
                            mainHandler.removeCallbacks(rearmRunnable)
                            mainHandler.postDelayed(rearmRunnable, 480L)
                        }
                    }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        isSpeaking = false
                        talkAmplitude = 0f
                    }
                })
            }
        }
    }

    fun updateTalkPulse(tSec: Double) {
        if (isSpeaking) {
            val elapsed = (tSec - speechStartSec).coerceAtLeast(0.0)
            // Natural syllable-cadence envelope with micro-pauses between phrases
            val syllable = abs(sin(elapsed * PI * speechCadenceHz))
            val wordGroup = 0.55 + 0.45 * sin(elapsed * 3.1 + 0.6)
            val pauseGate = if (sin(elapsed * 1.9) > -0.78) 1.0 else 0.12
            val target = (syllable * wordGroup * pauseGate).toFloat().coerceIn(0.08f, 1f)
            talkAmplitude += (target - talkAmplitude) * 0.38f
        } else {
            talkAmplitude *= 0.72f
            if (talkAmplitude < 0.01f) talkAmplitude = 0f
        }

        val targetMic = if (isListeningNow) rawMicRms else 0f
        val alpha = if (targetMic > listenAmplitude) 0.42f else 0.18f
        listenAmplitude += (targetMic - listenAmplitude) * alpha
        if (listenAmplitude < 0.005f && !isListeningNow) listenAmplitude = 0f
    }

    fun speak(text: String) {
        if (isListeningNow) stopListening()
        if (voiceSource == VoiceSource.OFFLINE_CHIRPS) {
            playChirp(1.15f)
            if (handsFreeEnabled) {
                mainHandler.removeCallbacks(rearmRunnable)
                mainHandler.postDelayed(rearmRunnable, 700L)
            }
            return
        }
        // Estimate syllable cadence from average word length
        val words = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        val avgLen = if (words.isEmpty()) 4.5 else words.map { it.length }.average()
        speechCadenceHz = (4.6 + (6.0 - avgLen.coerceIn(3.0, 8.0)) * 0.35).coerceIn(4.2, 6.4)
        speechStartSec = System.nanoTime() / 1e9
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "holo_${System.nanoTime()}")
    }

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
            mainHandler.removeCallbacks(rearmRunnable)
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
                    override fun onBeginningOfSpeech() {
                        consecutiveErrors = 0
                    }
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
                        if (handsFreeEnabled && consecutiveErrors < 3 &&
                            (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT)
                        ) {
                            consecutiveErrors++
                            mainHandler.postDelayed(rearmRunnable, 900L)
                        }
                    }
                    override fun onResults(results: Bundle?) {
                        isListeningNow = false
                        rawMicRms = 0f
                        consecutiveErrors = 0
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
            mainHandler.removeCallbacks(rearmRunnable)
            consecutiveErrors = 0
            runCatching { recognizer?.stopListening() }
            runCatching { recognizer?.cancel() }
            isListeningNow = false
            rawMicRms = 0f
            onPartialTranscript("")
            onListeningChanged(false)
        }
    }

    fun destroy() {
        mainHandler.removeCallbacks(rearmRunnable)
        mainHandler.post { recognizer?.destroy(); recognizer = null }
        tts?.shutdown(); tts = null
        synthExec.shutdown()
    }
}
