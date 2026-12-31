package com.babuai.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.net.Uri
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.concurrent.thread

class WakeWordService : Service(), TextToSpeech.OnInitListener {
    companion object {
        const val ACTION_STOP = "com.babuai.app.action.STOP_WAKE_WORD"
        private const val CHANNEL_ID = "babu_wake_word"
        private const val NOTIFICATION_ID = 7101
    }

    private val handler = Handler(Looper.getMainLooper())
    private val prefs by lazy { getSharedPreferences("babu_settings", MODE_PRIVATE) }
    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var running = false
    private var busy = false
    private var waitingForCommand = false
    private var retryAttempt = 0
    private var listening = false

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        running = true
        tts = TextToSpeech(this, this)
        if (SpeechRecognizer.isRecognitionAvailable(this)) {
            recognizer = SpeechRecognizer.createSpeechRecognizer(this)
            recognizer?.setRecognitionListener(listener)
            handler.postDelayed({ startListening() }, 900)
        } else {
            speak("Speech recognition available nahi hai.")
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            prefs.edit().putBoolean("hands_free_enabled", false).apply()
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(CHANNEL_ID, "BABU Hands-free Voice", NotificationManager.IMPORTANCE_LOW)
            channel.description = "Visible notification while BABU listens for the Hey Babu wake phrase."
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val stopIntent = Intent(this, WakeWordService::class.java).setAction(ACTION_STOP)
        val stopPending = PendingIntent.getService(this, 7102, stopIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val openIntent = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val openPending = PendingIntent.getActivity(this, 7103, openIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CHANNEL_ID) else Notification.Builder(this)
        return builder.setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("BABU NEXA AI is listening")
            .setContentText("Hey Babu boliye • Stop karne ke liye notification ka button dabayein")
            .setContentIntent(openPending)
            .setOngoing(true)
            .addAction(Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(this, android.R.drawable.ic_media_pause), "Stop", stopPending).build())
            .build()
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: android.os.Bundle?) { listening = true; retryAttempt = 0 }
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onError(error: Int) {
            listening = false
            scheduleListeningRetry()
        }
        override fun onResults(results: android.os.Bundle?) {
            listening = false
            val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty().trim()
            val normalized = spoken.lowercase(Locale.ROOT)
                .replace(Regex("[^\\p{L}\\p{N} ]"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
            // Google Hindi/English recognizers may transcribe "Hey Babu" in several ways.
            val wakeWords = listOf(
                "hey babu", "heyबाबू", "हे बाबू", "हेबाबू", "हे बाबु", "हेबाबु",
                "है बाबू", "हैबाबू", "हाय बाबू", "हायबाबू", "ए बाबू", "एबाबू"
            )
            val wake = wakeWords.firstOrNull { normalized.startsWith(it) || normalized.contains(" $it") }
            if (wake != null) {
                val command = normalized.substringAfter(wake, "").trim()
                if (command.isNotBlank()) {
                    waitingForCommand = false
                    if (isStopCommand(command)) {
                        prefs.edit().putBoolean("hands_free_enabled", false).apply()
                        stopSelf()
                    } else {
                        processCommand(command)
                    }
                } else {
                    waitingForCommand = true
                    speak("Ji, boliye. Main sun rahi hoon.")
                }
            } else if (waitingForCommand) {
                waitingForCommand = false
                if (isStopCommand(normalized)) {
                    prefs.edit().putBoolean("hands_free_enabled", false).apply()
                    stopSelf()
                } else if (normalized.isNotBlank()) {
                    processCommand(spoken)
                } else if (running && !busy) {
                    handler.postDelayed({ startListening() }, 450)
                }
            } else if (running && !busy) {
                handler.postDelayed({ startListening() }, 450)
            }
        }
        override fun onPartialResults(partialResults: android.os.Bundle?) {}
        override fun onEvent(eventType: Int, params: android.os.Bundle?) {}
    }

    private fun isStopCommand(text: String): Boolean = text.contains("stop listening") || text.contains("band ho ja") || text.contains("बंद हो जा") || text.contains("सुनना बंद")

    private fun scheduleListeningRetry() {
        if (!running || busy) return
        val delay = (1000L shl retryAttempt.coerceAtMost(4)).coerceAtMost(15_000L)
        retryAttempt = (retryAttempt + 1).coerceAtMost(5)
        handler.postDelayed({ startListening() }, delay)
    }

    private fun startListening() {
        if (!running || busy || listening) return
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "hi-IN")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Hey Babu ya हे बाबू boliye")
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
        }
        try {
            listening = true
            recognizer?.startListening(intent)
        } catch (_: Exception) {
            listening = false
            scheduleListeningRetry()
        }
    }

    private fun speak(text: String) {
        if (!running) return
        if (!ttsReady || tts == null) {
            busy = false
            handler.postDelayed({ startListening() }, 900)
            return
        }
        busy = true
        val result = tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "babu_voice")
        if (result == TextToSpeech.ERROR) {
            busy = false
            handler.postDelayed({ startListening() }, 900)
        }
    }

    private fun handlePhoneCommand(raw: String): Boolean {
        val command = raw.trim()
        try {
            val dial = Regex("^(?:call|dial|phone|कॉल|फोन)\\s+([+0-9][+0-9\\s-]{5,})$", RegexOption.IGNORE_CASE).find(command)
            if (dial != null) {
                val number = dial.groupValues[1].replace(Regex("[^+0-9]"), "")
                startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(number))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                speak("Dialer khol diya hai. Number check karke call button dabaiye.")
                return true
            }
            val whatsapp = Regex("^(?:whatsapp|व्हाट्सएप)\\s+([+0-9][+0-9\\s-]{7,})(?:\\s+(?:message|msg|मैसेज|लिखो)\\s+(.+))?$", RegexOption.IGNORE_CASE).find(command)
            if (whatsapp != null) {
                val number = whatsapp.groupValues[1].replace(Regex("[^0-9]"), "")
                val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$number")).setPackage("com.whatsapp").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                val message = whatsapp.groupValues.getOrNull(2).orEmpty()
                if (message.isNotBlank()) intent.putExtra("sms_body", message)
                startActivity(intent)
                speak("WhatsApp khol diya hai. Message check karke khud bhejiye.")
                return true
            }
            val map = Regex("^(?:maps?|navigate|directions?|रास्ता|लोकेशन|मैप)\\s+(.+)$", RegexOption.IGNORE_CASE).find(command)
            if (map != null) {
                val destination = map.groupValues[1].trim()
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(destination))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                speak("$destination ke liye map khol diya hai.")
                return true
            }
            val open = Regex("^(?:(?:open|launch|खोलो|खोल|चलाओ)\\s+(.+)|(.+?)\\s+(?:open|khol|kholo|खोलो|खोल))$", RegexOption.IGNORE_CASE).find(command)
            if (open != null) {
                val wanted = (open.groupValues[1].ifBlank { open.groupValues[2] }).trim().lowercase(Locale.ROOT)
                val aliases = mapOf(
                    "youtube" to "com.google.android.youtube", "यूट्यूब" to "com.google.android.youtube",
                    "chrome" to "com.android.chrome", "क्रोम" to "com.android.chrome",
                    "whatsapp" to "com.whatsapp", "व्हाट्सएप" to "com.whatsapp",
                    "instagram" to "com.instagram.android", "इंस्टाग्राम" to "com.instagram.android",
                    "facebook" to "com.facebook.katana", "फेसबुक" to "com.facebook.katana",
                    "play store" to "com.android.vending", "प्ले स्टोर" to "com.android.vending",
                    "gmail" to "com.google.android.gm", "जीमेल" to "com.google.android.gm",
                    "maps" to "com.google.android.apps.maps", "मैप" to "com.google.android.apps.maps",
                    "camera" to "com.android.camera", "कैमरा" to "com.android.camera",
                    "settings" to "com.android.settings", "सेटिंग" to "com.android.settings",
                    "messages" to "com.google.android.apps.messaging", "मैसेज" to "com.google.android.apps.messaging",
                    "phone" to "com.google.android.dialer", "फोन" to "com.google.android.dialer"
                )
                val targetPackage = aliases[wanted]
                val apps = packageManager.getInstalledApplications(0)
                val match = apps.firstOrNull { app ->
                    app.packageName != packageName &&
                    packageManager.getLaunchIntentForPackage(app.packageName) != null &&
                    (app.packageName == targetPackage ||
                        packageManager.getApplicationLabel(app).toString().lowercase(Locale.ROOT).contains(wanted))
                }
                if (match != null) {
                    val launch = packageManager.getLaunchIntentForPackage(match.packageName)!!.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    startActivity(launch)
                    speak(packageManager.getApplicationLabel(match).toString() + " khol raha hoon.")
                } else speak("$wanted app nahi mili.")
                return true
            }
        } catch (e: Exception) {
            speak("Phone ka kaam nahi ho paya. " + (e.message ?: "Dobara koshish karein."))
            return true
        }
        return false
    }

    private fun processCommand(command: String) {
        if (handlePhoneCommand(command)) return
        busy = true
        thread {
            var connection: HttpURLConnection? = null
            try {
                val backend = prefs.getString("backend_url", "https://babu-nexa-ai-api.onrender.com/api/chat")?.trim().orEmpty()
                if (!backend.startsWith("https://")) error("AI server URL is not configured.")
                val memory = prefs.getString("user_memory", "") ?: ""
                val history = try { JSONArray(prefs.getString("chat_history", "[]")) } catch (_: Exception) { JSONArray() }
                val agent = prefs.getString("selected_agent", "BABU MASTER AI") ?: "BABU MASTER AI"
                val payload = JSONObject().put("message", command).put("agent", agent).put("history", history).put("memory", memory)
                connection = (URL(backend).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 15000
                    readTimeout = 60000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                }
                connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
                val code = connection.responseCode
                val responseText = (if (code in 200..299) connection.inputStream else connection.errorStream).bufferedReader().use { it.readText() }
                val response = JSONObject(responseText)
                if (code !in 200..299) error(response.optString("error", "AI request failed."))
                val answer = response.optString("reply", "").trim()
                if (answer.isBlank()) error("AI returned an empty response.")
                saveTurn(command, answer)
                handler.post { speak(answer) }
            } catch (e: Exception) {
                handler.post { speak("AI connection mein dikkat hai. " + (e.message ?: "Dobara koshish karein.")) }
            } finally {
                connection?.disconnect()
            }
        }
    }

    private fun saveTurn(user: String, assistant: String) {
        val old = try { JSONArray(prefs.getString("chat_history", "[]")) } catch (_: Exception) { JSONArray() }
        val next = JSONArray()
        for (i in (old.length() - 10).coerceAtLeast(0) until old.length()) next.put(old.getJSONObject(i))
        next.put(JSONObject().put("role", "user").put("content", user))
        next.put(JSONObject().put("role", "assistant").put("content", assistant))
        prefs.edit().putString("chat_history", next.toString()).apply()
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val result = tts?.setLanguage(Locale("hi", "IN"))
            ttsReady = result != TextToSpeech.LANG_MISSING_DATA && result != TextToSpeech.LANG_NOT_SUPPORTED
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) {}
                override fun onDone(id: String?) {
                    handler.post {
                        busy = false
                        if (running) handler.postDelayed({ startListening() }, 600)
                    }
                }
                @Deprecated("legacy callback")
                override fun onError(id: String?) {
                    handler.post {
                        busy = false
                        if (running) handler.postDelayed({ startListening() }, 900)
                    }
                }
            })
        }
    }

    override fun onDestroy() {
        running = false
        listening = false
        busy = true
        handler.removeCallbacksAndMessages(null)
        try { recognizer?.stopListening(); recognizer?.cancel(); recognizer?.destroy() } catch (_: Exception) {}
        recognizer = null
        tts?.shutdown()
        tts = null
        stopForeground(true)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
