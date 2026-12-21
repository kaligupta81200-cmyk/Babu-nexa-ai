package com.babuai.app

import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.util.Base64
import okhttp3.*
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

class LiveVoiceSession(private val token: String, private val listener: Listener) {
    interface Listener {
        fun onReady()
        fun onTranscript(text: String, fromUser: Boolean)
        fun onError(message: String)
        fun onClosed()
    }

    private val client = OkHttpClient.Builder().readTimeout(0, TimeUnit.MILLISECONDS).build()
    @Volatile private var socket: WebSocket? = null
    @Volatile private var running = false
    @Volatile private var setupComplete = false
    @Volatile private var recorder: AudioRecord? = null
    @Volatile private var player: AudioTrack? = null
    @Volatile private var echoCanceler: AcousticEchoCanceler? = null
    @Volatile private var noiseSuppressor: NoiseSuppressor? = null

    fun start() {
        val url = "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1alpha.GenerativeService.BidiGenerateContentConstrained?access_token=$token"
        val request = Request.Builder().url(url).build()
        socket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                val setup = JSONObject()
                    .put("model", "models/gemini-live-2.5-flash-native-audio")
                    .put("generationConfig", JSONObject()
                        .put("responseModalities", org.json.JSONArray().put("AUDIO"))
                        .put("speechConfig", JSONObject().put("voiceConfig", JSONObject()
                            .put("prebuiltVoiceConfig", JSONObject().put("voiceName", "Aoede")))))
                    .put("systemInstruction", JSONObject().put("parts", org.json.JSONArray().put(JSONObject()
                        .put("text", "You are BABU NEXA AI, a warm, natural Hindi and Hinglish voice assistant. Speak naturally and briefly. Never claim actions unless actually performed."))))
                    .put("inputAudioTranscription", JSONObject())
                    .put("outputAudioTranscription", JSONObject())
                    .put("realtimeInputConfig", JSONObject()
                        .put("automaticActivityDetection", JSONObject().put("disabled", false))
                        .put("activityHandling", "START_OF_ACTIVITY_INTERRUPTS"))
                webSocket.send(JSONObject().put("setup", setup).toString())
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                try {
                    val root = JSONObject(text)
                    if (root.has("setupComplete")) {
                        setupComplete = true
                        running = true
                        listener.onReady()
                        startAudioCapture()
                    }
                    if (root.has("serverContent")) {
                        val content = root.getJSONObject("serverContent")
                        if (content.optBoolean("interrupted", false)) player?.let { try { it.pause(); it.flush(); it.play() } catch (_: Exception) {} }
                        val inputText = content.optJSONObject("inputTranscription")?.optString("text").orEmpty()
                        if (inputText.isNotBlank()) listener.onTranscript(inputText, true)
                        val outputText = content.optJSONObject("outputTranscription")?.optString("text").orEmpty()
                        if (outputText.isNotBlank()) listener.onTranscript(outputText, false)
                        val parts = content.optJSONObject("modelTurn")?.optJSONArray("parts")
                        if (parts != null) for (i in 0 until parts.length()) {
                            val inline = parts.optJSONObject(i)?.optJSONObject("inlineData")
                            val encoded = inline?.optString("data").orEmpty()
                            if (encoded.isNotBlank()) playAudio(Base64.decode(encoded, Base64.DEFAULT))
                        }
                    }
                    if (root.has("error")) listener.onError(root.optJSONObject("error")?.optString("message") ?: "Live API error")
                } catch (e: Exception) {
                    listener.onError("Live response parse failed: ${e.message}")
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                running = false
                listener.onError("WebSocket failed: ${t.message ?: response?.code ?: "unknown"}")
                releaseAudio()
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                running = false
                releaseAudio()
                listener.onClosed()
            }
        })
    }

    private fun startAudioCapture() {
        thread(name = "BabuLiveMic") {
            try {
                val min = AudioRecord.getMinBufferSize(16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
                if (min <= 0) error("Microphone format unavailable")
                val bufferSize = maxOf(min, 4096)
                val audio = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, 16000,
                    AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, bufferSize)
                recorder = audio
                if (AcousticEchoCanceler.isAvailable()) echoCanceler = AcousticEchoCanceler.create(audio.audioSessionId)?.apply { enabled = true }
                if (NoiseSuppressor.isAvailable()) noiseSuppressor = NoiseSuppressor.create(audio.audioSessionId)?.apply { enabled = true }
                audio.startRecording()
                val buffer = ByteArray(2048)
                while (running && audio.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    val count = audio.read(buffer, 0, buffer.size)
                    if (count > 0 && setupComplete) {
                        val bytes = if (count == buffer.size) buffer.copyOf() else buffer.copyOf(count)
                        val data = Base64.encodeToString(bytes, Base64.NO_WRAP)
                        val msg = JSONObject().put("realtimeInput", JSONObject().put("audio",
                            JSONObject().put("mimeType", "audio/pcm;rate=16000").put("data", data)))
                        socket?.send(msg.toString())
                    }
                }
            } catch (e: Exception) {
                if (running) listener.onError("Mic stream failed: ${e.message}")
            } finally {
                try { recorder?.stop() } catch (_: Exception) {}
                recorder?.release()
                recorder = null
                try { echoCanceler?.release() } catch (_: Exception) {}
                try { noiseSuppressor?.release() } catch (_: Exception) {}
                echoCanceler = null
                noiseSuppressor = null
            }
        }
    }

    @Synchronized private fun playAudio(bytes: ByteArray) {
        try {
            var track = player
            if (track == null || track.state != AudioTrack.STATE_INITIALIZED) {
                val min = AudioTrack.getMinBufferSize(24000, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
                track = AudioTrack.Builder()
                    .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                    .setAudioFormat(AudioFormat.Builder().setSampleRate(24000).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                    .setBufferSizeInBytes(maxOf(min, 8192))
                    .setTransferMode(AudioTrack.MODE_STREAM).build()
                player = track
                track.play()
            }
            track.write(bytes, 0, bytes.size)
        } catch (e: Exception) {
            listener.onError("Audio playback failed: ${e.message}")
        }
    }

    private fun releaseAudio() {
        try { recorder?.stop() } catch (_: Exception) {}
        try { recorder?.release() } catch (_: Exception) {}
        recorder = null
        try { player?.stop() } catch (_: Exception) {}
        try { player?.release() } catch (_: Exception) {}
        player = null
    }

    fun stop() {
        running = false
        setupComplete = false
        socket?.close(1000, "User stopped")
        socket = null
        releaseAudio()
        client.dispatcher.executorService.shutdown()
    }
}
