package com.babuai.app

import android.app.Activity
import android.os.Bundle
import android.graphics.BitmapFactory
import android.util.Base64
import android.os.Handler
import android.os.Looper
import android.Manifest
import android.content.pm.PackageManager
import android.speech.SpeechRecognizer
import android.content.Intent
import android.net.Uri
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.widget.*
import android.graphics.drawable.GradientDrawable
import android.graphics.Color
import android.app.AlertDialog
import android.app.AlarmManager
import android.app.PendingIntent
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.os.SystemClock
import org.json.JSONObject
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.concurrent.thread

class MainActivity : Activity(), TextToSpeech.OnInitListener {
    private val agents = listOf("BABU MASTER AI","Personal Assistant","Voice Assistant","Coding Agent","Knowledge Agent","Image Creator","App Builder","Study Tutor","Trading Tutor","Security Monitor")
    private var agent = agents[0]
    private lateinit var log: LinearLayout
    private lateinit var entry: EditText
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var handsFree = false
    private var waitingForCommand = false
    private var processingRequest = false
    private var appPaused = false
    private lateinit var handsFreeButton: Button
    private var liveVoice: LiveVoiceSession? = null
    private lateinit var liveVoiceButton: Button
    private lateinit var avatarView: BabuAvatarView
    private val liveUserBuffer = StringBuilder()
    private val liveAssistantBuffer = StringBuilder()
    private val handler = Handler(Looper.getMainLooper())
    private val prefs by lazy { getSharedPreferences("babu_settings", MODE_PRIVATE) }
    private val backend get() = prefs.getString("backend_url", "https://babu-nexa-ai-api.onrender.com/api/chat")?.trim().orEmpty()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        agent = prefs.getString("selected_agent", agents[0])?.takeIf { it in agents } ?: agents[0]
        tts = TextToSpeech(this, this)
        window.statusBarColor = 0xFF090D18.toInt()
        window.navigationBarColor = 0xFF090D18.toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16, 12, 16, 10)
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(0xFF090D18.toInt(), 0xFF111B31.toInt(), 0xFF101827.toInt()))
        }
        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(18, 14, 18, 10)
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(0xFF1B2B4B.toInt(), 0xFF17213A.toInt())).apply {
                cornerRadius = 28f
                setStroke(1, 0x554F70B8)
            }
        }
        hero.addView(TextView(this).apply {
            text = "✦ BABU NEXA AI"
            textSize = 25f
            setTextColor(0xFFF8FAFF.toInt())
            letterSpacing = 0.035f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        })
        hero.addView(TextView(this).apply {
            text = "Aapka apna Hindi AI saathi"
            setTextColor(0xFFB9C9E5.toInt())
            textSize = 13f
            setPadding(2, 3, 2, 0)
        })
        hero.addView(TextView(this).apply {
            text = "6 CORE AGENTS + TRADING TUTOR  •  VOICE + AI"
            textSize = 10f
            letterSpacing = 0.08f
            setTextColor(0xFF7DD3FC.toInt())
            setPadding(2, 8, 2, 0)
        })
        avatarView = BabuAvatarView(this)
        avatarView.setProfile(agentProfile(agent))
        hero.addView(avatarView, LinearLayout.LayoutParams(-1, (145 * resources.displayMetrics.density).toInt()))
        root.addView(hero, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 10 })
        val settingsRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        settingsRow.addView(Button(this).apply {
            text = "⚙ Server"
            styleButton(this)
            setOnClickListener { serverSettings() }
        }, LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = 5 })
        settingsRow.addView(Button(this).apply {
            text = "🎙 Voice"
            styleButton(this)
            setOnClickListener { voiceSettings() }
        }, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = 5 })
        root.addView(settingsRow)
        root.addView(Button(this).apply {
            text = "🤖 Enable App Control"
            styleButton(this, true)
            setOnClickListener { controlSettings() }
        })
        liveVoiceButton = Button(this).apply {
            text = "▶  Start Live Voice (Beta)"
            styleButton(this, true)
            setOnClickListener { toggleLiveVoice() }
        }
        root.addView(liveVoiceButton)
        root.addView(TextView(this).apply {
            text = "CHOOSE YOUR AI AGENT"
            textSize = 10f
            letterSpacing = 0.1f
            setTextColor(0xFF8FA6C8.toInt())
            setPadding(4, 8, 4, 4)
        })
        val agentScroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val agentRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        agents.forEach { name ->
            agentRow.addView(Button(this).apply {
                text = name
                styleButton(this, name == agent)
                setOnClickListener {
                    agent = name
                    avatarView.setProfile(agentProfile(name))
                    applyAgentVoice()
                    prefs.edit().putString("selected_agent", name).apply()
                    toast("$name selected")
                }
            }, LinearLayout.LayoutParams(-2, -2).apply { rightMargin = 6 })
        }
        agentScroll.addView(agentRow)
        root.addView(agentScroll)
        val scroll = ScrollView(this).apply {
            background = GradientDrawable().apply {
                cornerRadius = 22f
                setColor(0xCC111D30.toInt())
                setStroke(1, 0x333F5B82)
            }
            clipToPadding = false
        }
        log = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(8, 10, 8, 10) }
        scroll.addView(log)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = 8; bottomMargin = 8 })
        entry = EditText(this).apply {
            hint = "BABU se kuch bhi poochhiye..."
            setTextColor(0xFFF8FAFF.toInt())
            setHintTextColor(0xFF8292AA.toInt())
            textSize = 15f
            setPadding(18, 13, 18, 13)
            background = GradientDrawable().apply {
                cornerRadius = 20f
                setColor(0xFF1A263A.toInt())
                setStroke(1, 0x664C6590)
            }
        }
        root.addView(entry, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 6 })
        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(Button(this).apply {
            text = "🎙 Mic"
            styleButton(this)
            setOnClickListener { listen() }
        }, LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = 4 })
        actions.addView(Button(this).apply {
            text = "Send  ➤"
            styleButton(this, true)
            setOnClickListener { val m = entry.text.toString().trim(); if (m.isNotEmpty()) { entry.setText(""); ask(m) } }
        }, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = 4; rightMargin = 4 })
        handsFreeButton = Button(this).apply {
            text = "▶ Hands-free"
            styleButton(this, true)
            setOnClickListener { toggleHandsFree() }
        }
        actions.addView(handsFreeButton, LinearLayout.LayoutParams(0, -2, 1.25f).apply { leftMargin = 4 })
        root.addView(actions)
        val utilityRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        utilityRow.addView(Button(this).apply {
            text = "🧠 Memory"
            styleButton(this)
            setOnClickListener { memorySettings() }
        }, LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = 4 })
        utilityRow.addView(Button(this).apply {
            text = "🔔 Reminder"
            styleButton(this)
            setOnClickListener { reminderDialog() }
        }, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = 4; rightMargin = 4 })
        utilityRow.addView(Button(this).apply {
            text = "🛡 Safety"
            styleButton(this)
            setOnClickListener { securityCheck() }
        }, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = 4 })
        root.addView(utilityRow)
        setContentView(root)
        val previousConversation = savedHistory()
        if (previousConversation.length() == 0) {
            say("Namaste! Main BABU MASTER AI hoon. Main aapke liye sahi specialist agent chun sakta hoon. Apna sawaal poochhiye.")
        } else {
            for (index in 0 until previousConversation.length()) {
                val item = previousConversation.optJSONObject(index) ?: continue
                val content = item.optString("content").trim()
                if (content.isNotBlank()) say(content, item.optString("role") == "user")
            }
            say("Pichhli baatcheet yahin se jaari rakhein.")
        }
        if(prefs.getBoolean("hands_free_enabled",false) && checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED) {
            handler.postDelayed({ startHandsFree() },900)
        }
    }
    private fun agentProfile(name: String): Int = when (name) {
        "Personal Assistant" -> 0
        "Voice Assistant" -> 1
        "Coding Agent" -> 2
        "Knowledge Agent" -> 3
        "Image Creator" -> 4
        "App Builder" -> 5
        else -> 0
    }
    private fun applyAgentVoice() {
        val engine = tts ?: return
        val profile = agentProfile(agent)
        val voices = engine.voices?.filter { it.locale.language == "hi" }?.sortedBy { it.name }.orEmpty()
        if (voices.size >= 6) engine.voice = voices[profile.coerceAtMost(voices.lastIndex)]
        val pitches = floatArrayOf(1.08f, 0.88f, 0.98f, 1.16f, 1.24f, 0.93f)
        val rates = floatArrayOf(0.96f, 1.04f, 0.92f, 0.90f, 1.02f, 0.97f)
        engine.setPitch(pitches[profile])
        engine.setSpeechRate(rates[profile])
    }
    private fun parseApiJson(body: String, code: Int): JSONObject {
        val trimmed = body.trim()
        if (!trimmed.startsWith("{")) {
            val preview = trimmed.take(160).replace("\\s+".toRegex(), " ")
            throw IllegalStateException("Server ne JSON ke bajay HTML/text bheja (HTTP $code). Backend URL/deploy check karein. $preview")
        }
        return try { JSONObject(trimmed) }
        catch (e: Exception) { throw IllegalStateException("Server ka JSON jawab valid nahi hai (HTTP $code).") }
    }
    private fun toast(s:String)=Toast.makeText(this,s,Toast.LENGTH_SHORT).show()
    private fun styleButton(button: Button, primary: Boolean = false) {
        val colors = if (primary) intArrayOf(0xFF3478F6.toInt(), 0xFF6254D9.toInt())
            else intArrayOf(0xFF26364F.toInt(), 0xFF1B2940.toInt())
        val shape = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, colors).apply {
            cornerRadius = 18f
            setStroke(1, if (primary) 0x775F9CFF else 0x554B6385)
        }
        button.background = shape
        button.setTextColor(0xFFF7FAFF.toInt())
        button.isAllCaps = false
        button.textSize = 12f
        button.typeface = android.graphics.Typeface.DEFAULT_BOLD
        button.minHeight = (44 * resources.displayMetrics.density).toInt()
        button.elevation = 3f
        button.setPadding(12, 9, 12, 9)
    }
    private fun securityCheck() {
        val mic=if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED) "Allowed" else "Not allowed"
        val notifications=if(android.os.Build.VERSION.SDK_INT<33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED) "Allowed" else "Not allowed"
        val https=if(backend.startsWith("https://")) "Secure HTTPS" else "Check server URL"
        val memory=if((prefs.getString("user_memory","") ?: "").isBlank()) "No personal notes saved" else "Saved locally on this phone"
        val report="Microphone permission: $mic\nNotifications: $notifications\nBackend connection: $https\nPersonal memory: $memory\n\nThis is a basic app privacy check, not a full device malware scan."
        AlertDialog.Builder(this).setTitle("BABU Security Check").setMessage(report).setPositiveButton("OK",null).show()
    }
    private fun reminderDialog() {
        val message=EditText(this).apply { hint="Reminder kis baat ka hai?" }
        val minutes=EditText(this).apply { hint="Kitne minute baad?"; inputType=android.text.InputType.TYPE_CLASS_NUMBER }
        val box=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(24,8,24,0); addView(message); addView(minutes) }
        AlertDialog.Builder(this).setTitle("Smart Reminder").setMessage("Phone par local notification schedule karein.")
            .setView(box).setPositiveButton("Schedule") { _,_ ->
                val text=message.text.toString().trim()
                val delay=minutes.text.toString().toLongOrNull()
                if(text.isBlank() || delay==null || delay !in 1..10080) { toast("Message aur 1 se 10080 minute ka time daalein"); return@setPositiveButton }
                if(android.os.Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED) {
                    prefs.edit().putString("pending_reminder_text",text).putLong("pending_reminder_minutes",delay).apply()
                    requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS),44)
                    return@setPositiveButton
                }
                scheduleReminder(text,delay)
            }.setNegativeButton("Cancel",null).show()
    }
    private fun scheduleReminder(text:String, minutes:Long) {
        val intent=Intent(this,ReminderReceiver::class.java).putExtra("message",text)
        val pi=PendingIntent.getBroadcast(this, (System.currentTimeMillis()%Int.MAX_VALUE).toInt(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val alarm=getSystemService(ALARM_SERVICE) as AlarmManager
        alarm.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP,SystemClock.elapsedRealtime()+minutes*60_000L,pi)
        toast("Reminder schedule ho gaya")
    }
    private fun memorySettings() {
        val field=EditText(this).apply {
            hint="Jaise: mujhe Hindi mein jawab pasand hain"
            setText(prefs.getString("user_memory","") ?: "")
            minLines=3
        }
        AlertDialog.Builder(this).setTitle("BABU ki Memory")
            .setMessage("Yahan apni pasand aur zaroori baatein save karein. Ye memory isi phone par rahegi.")
            .setView(field)
            .setPositiveButton("Save") { _,_ ->
                val value=field.text.toString().trim().take(4000)
                prefs.edit().putString("user_memory",value).apply()
                toast("Memory phone par save ho gayi")
            }
            .setNeutralButton("Clear") { _,_ -> prefs.edit().remove("user_memory").apply(); toast("Memory clear ho gayi") }
            .setNegativeButton("Cancel",null).show()
    }
    private fun serverSettings() {
        val field = EditText(this).apply { setSingleLine(true); hint = "https://your-domain.com/api/chat"; setText(backend) }
        AlertDialog.Builder(this).setTitle("BABU AI Server").setMessage("Deployed backend ka HTTPS /api/chat URL daalein. API key app mein kabhi na daalein.").setView(field).setPositiveButton("Save") { _, _ ->
            val value = field.text.toString().trim().trimEnd('/')
            if (value.startsWith("https://") && value.endsWith("/api/chat")) { prefs.edit().putString("backend_url", value).apply(); toast("Server URL save ho gaya") } else toast("Valid HTTPS URL /api/chat ke saath daalein")
        }.setNegativeButton("Cancel", null).show()
    }
    private fun say(s:String, user:Boolean=false) { val t=TextView(this).apply { text=(if(user) "Aap: " else "BABU: ")+s; setTextIsSelectable(true); textSize=16f; setTextColor(if(user) 0xFFBFDBFE.toInt() else -1); setPadding(16,12,16,12); background=GradientDrawable().apply { cornerRadius=18f; setColor(if(user) 0xFF1E3A5F.toInt() else 0xFF1F2937.toInt()) } }; log.addView(t); (log.parent as? ScrollView)?.post { (log.parent as ScrollView).fullScroll(ScrollView.FOCUS_DOWN) } }
    private fun savedHistory(): JSONArray = try { JSONArray(prefs.getString("chat_history","[]")) } catch (_:Exception) { JSONArray() }
    private fun saveTurn(user:String, assistant:String) {
        val old=savedHistory(); val next=JSONArray()
        for(i in (old.length()-10).coerceAtLeast(0) until old.length()) next.put(old.getJSONObject(i))
        next.put(JSONObject().put("role","user").put("content",user))
        next.put(JSONObject().put("role","assistant").put("content",assistant))
        prefs.edit().putString("chat_history",next.toString()).apply()
    }
    private fun controlSettings() {
        AlertDialog.Builder(this).setTitle("BABU App Control")
            .setMessage("App ke andar tap, type aur scroll karne ke liye Android Accessibility permission zaroori hai. Ye permission aap khud Settings mein enable karein. BABU visible screen content padh sakta hai; password, OTP, payment aur trading confirmation aap khud karein.")
            .setPositiveButton("Open Accessibility Settings") { _, _ ->
                startActivity(Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }.setNegativeButton("Cancel", null).show()
    }
    private fun runAccessibilityCommand(action:String, value:String = ""): Boolean {
        if (action == "tap" && Regex("(?i)\\b(pay|payment|send|buy|sell|trade|withdraw|transfer|delete|confirm|submit|place order|upi|otp|password)\\b|भुगतान|पैसे भेज|खरीद|बेच|ट्रेड|निकासी|हटाएं|डिलीट|पुष्टि").containsMatchIn(value)) {
            AlertDialog.Builder(this).setTitle("Confirm action")
                .setMessage("Ye action sensitive ho sakta hai: '$value'. Screen dekhkar aap khud confirm karein; BABU ise automatically tap nahi karega.")
                .setPositiveButton("Cancel", null).setNegativeButton("I will do it myself", null).show()
            return false
        }
        val ok = BabuControlService.perform(action, value)
        if (!ok) {
            say("App Control active nahi hai ya screen par control nahi mila. Accessibility permission enable karke target app ki screen kholiye.")
            return false
        }
        val reply = when(action) {
            "tap" -> "'$value' control tap kar diya."
            "type" -> "Focused field mein text bhar diya."
            "scroll_down" -> "Screen neeche scroll kar di."
            "scroll_up" -> "Screen upar scroll kar di."
            else -> "Pichhli screen par aa gaya."
        }
        say(reply)
        speakAndResume(reply, "app-control")
        return true
    }
    private fun handlePhoneCommand(raw:String): Boolean {
        val command = raw.trim()
        val tap = Regex("^(?:tap|click|press|dabao|दबाओ|टैप करो)\\s+(.+)$", RegexOption.IGNORE_CASE).find(command)
        if (tap != null) return runAccessibilityCommand("tap", tap.groupValues[1].trim())
        val type = Regex("^(?:type|enter|likho|लिखो|टाइप करो)\\s+(.+)$", RegexOption.IGNORE_CASE).find(command)
        if (type != null) return runAccessibilityCommand("type", type.groupValues[1].trim())
        if (Regex("^(?:scroll down|neeche scroll|नीचे स्क्रोल)$", RegexOption.IGNORE_CASE).matches(command)) return runAccessibilityCommand("scroll_down")
        if (Regex("^(?:scroll up|upar scroll|ऊपर स्क्रोल)$", RegexOption.IGNORE_CASE).matches(command)) return runAccessibilityCommand("scroll_up")
        if (Regex("^(?:go back|back|पीछे जाओ)$", RegexOption.IGNORE_CASE).matches(command)) return runAccessibilityCommand("back")
        try {
            val dial = Regex("^(?:call|dial|phone|कॉल|फोन)\\s+([+0-9][+0-9\\s-]{5,})$").find(command)
            if (dial != null) {
                val number = dial.groupValues[1].replace(Regex("[^+0-9]"), "")
                startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(number))))
                val reply = "Dialer khol diya hai. Number check karke call button aap dabaiye."
                say(reply); speakAndResume(reply, "phone-dial"); return true
            }
            val whatsapp = Regex("^(?:whatsapp|व्हाट्सएप)\\s+([+0-9][+0-9\\s-]{7,})(?:\\s+(?:message|msg|मैसेज|बोलो|लिखो)\\s+(.+))?$", RegexOption.IGNORE_CASE).find(command)
            if (whatsapp != null) {
                val number = whatsapp.groupValues[1].replace(Regex("[^0-9]"), "")
                val message = whatsapp.groupValues.getOrNull(2).orEmpty()
                val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$number")).setPackage("com.whatsapp")
                if (message.isNotBlank()) intent.putExtra("sms_body", message)
                startActivity(intent)
                val reply = if (message.isBlank()) "WhatsApp chat khol diya hai. Message aap type karke bhej sakte hain." else "WhatsApp mein message taiyar kar diya hai. Bhejne se pehle check kar lijiye."
                say(reply); speakAndResume(reply, "phone-whatsapp"); return true
            }
            val sms = Regex("^(?:sms|संदेश)\\s+([+0-9][+0-9\\s-]{5,})\\s+(?:message|msg|मैसेज|लिखो)\\s+(.+)$", RegexOption.IGNORE_CASE).find(command)
            if (sms != null) {
                val number = sms.groupValues[1].replace(Regex("[^+0-9]"), "")
                val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(number))).putExtra("sms_body", sms.groupValues[2])
                startActivity(intent)
                val reply = "SMS draft khol diya hai. Bhejne se pehle message check kar lijiye."
                say(reply); speakAndResume(reply, "phone-sms"); return true
            }
            val map = Regex("^(?:maps?|navigate|directions?|रास्ता|लोकेशन|मैप)\\s+(.+)$", RegexOption.IGNORE_CASE).find(command)
            if (map != null) {
                val destination = map.groupValues[1].trim()
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(destination))))
                val reply = "$destination ke liye map khol diya hai."
                say(reply); speakAndResume(reply, "phone-maps"); return true
            }
            val open = Regex("^(?:(?:open|launch|start|खोलो|खोल|चलाओ|चालू करो|शुरू करो)\\s+(.+)|(.+?)\\s+(?:open|khol|kholo|खोलो|खोल|on karo|start karo|chalu karo|चालू करो|शुरू करो))$", RegexOption.IGNORE_CASE).find(command)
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
                    "phone" to "com.google.android.dialer", "फोन" to "com.google.android.dialer",
                    "vantage" to "cn.com.vau", "vantage app" to "cn.com.vau",
                    "वैंटेज" to "cn.com.vau", "वैंटेज ऐप" to "cn.com.vau"
                )
                val targetPackage = aliases[wanted]
                val targetPackages = if (wanted in setOf("vantage", "vantage app", "वैंटेज", "वैंटेज ऐप")) setOf("cn.com.vau", "com.vantage.vantagetrading") else setOfNotNull(targetPackage)
                val apps = packageManager.getInstalledApplications(PackageManager.GET_META_DATA)
                val match = apps.firstOrNull { app ->
                    app.packageName != packageName &&
                    packageManager.getLaunchIntentForPackage(app.packageName) != null &&
                    (app.packageName in targetPackages ||
                        packageManager.getApplicationLabel(app).toString().lowercase(Locale.ROOT).contains(wanted))
                }
                if (match != null) {
                    startActivity(packageManager.getLaunchIntentForPackage(match.packageName)!!)
                    val reply = "${packageManager.getApplicationLabel(match)} khol raha hoon."
                    say(reply); speakAndResume(reply, "phone-open"); return true
                }
                val reply = "$wanted app nahi mili. App ka naam dobara boliye."
                say(reply); speakAndResume(reply, "phone-open-missing"); return true
            }
        } catch (e: Exception) {
            val reply = "Phone action nahi ho paya: " + (e.message ?: "app available nahi hai.")
            say(reply); speakAndResume(reply, "phone-action-error"); return true
        }
        return false
    }

    private fun ask(message:String) {
        processingRequest = true
        say(message,true)
        if (handlePhoneCommand(message)) { processingRequest = false; return }
        if(backend.isBlank() || !backend.startsWith("https://")) { say("AI server abhi configure nahi hai. Server Settings mein deployed backend URL save karna hoga."); processingRequest=false; return }
        if(agent=="Image Creator") { createImage(message); return }
        say("$agent soch raha hai…")
        thread {
            var c:HttpURLConnection?=null
            try {
                val memory=prefs.getString("user_memory","") ?: ""
                val payload=JSONObject().put("message",message).put("agent",agent).put("history",savedHistory()).put("memory",memory)
                c=(URL(backend).openConnection() as HttpURLConnection).apply { requestMethod="POST"; connectTimeout=10000; readTimeout=40000; doOutput=true; setRequestProperty("Content-Type","application/json") }
                c.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
                val code=c.responseCode; val body=(if(code in 200..299)c.inputStream else c.errorStream).bufferedReader().use{it.readText()}
                val result=parseApiJson(body, code)
                if(code !in 200..299) error(result.optString("error","HTTP $code"))
                if (!result.has("reply")) error(result.optString("error", "AI service se jawab nahi mila."))
                val answer=result.optString("reply","Jawab nahi mila.")
                saveTurn(message,answer)
                runOnUiThread { say(answer); speakAndResume(answer, "babu") }
            } catch(e:Exception) { runOnUiThread { say("AI connection error: "+(e.message ?: "Internet ya backend check karein.")); processingRequest=false } }
            finally { c?.disconnect() }
        }
    }
    private fun createImage(prompt:String) {
        say("Gemini se image bana raha hoon…")
        thread {
            var c:HttpURLConnection?=null
            try {
                val imageUrl=backend.removeSuffix("/api/chat")+"/api/image"
                c=(URL(imageUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod="POST"; connectTimeout=20000; readTimeout=120000; doOutput=true
                    setRequestProperty("Content-Type","application/json")
                }
                val payload=JSONObject().put("prompt",prompt)
                c.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
                val code=c.responseCode
                val body=(if(code in 200..299)c.inputStream else c.errorStream).bufferedReader().use{it.readText()}
                val result=parseApiJson(body, code)
                if(code !in 200..299) error(result.optString("error","Image generation failed."))
                val encoded=result.optString("image_base64")
                if(encoded.isBlank()) error("Image service returned no image.")
                val bytes=Base64.decode(encoded,Base64.DEFAULT)
                val bitmap=BitmapFactory.decodeByteArray(bytes,0,bytes.size) ?: error("Generated image could not be opened.")
                runOnUiThread {
                    val preview=ImageView(this).apply {
                        setImageBitmap(bitmap); adjustViewBounds=true; scaleType=ImageView.ScaleType.FIT_CENTER
                        setBackgroundColor(0xFF1F2937.toInt()); contentDescription="BABU generated image"
                    }
                    log.addView(preview,LinearLayout.LayoutParams(-1,480))
                    say("Image taiyar hai.")
                    speakAndResume("Aapki image taiyar hai.", "image")
                }
            } catch(e:Exception) {
                runOnUiThread {
                    say("Image nahi ban saki: "+(e.message ?: "Image service check karein."))
                    processingRequest=false
                }
            } finally { c?.disconnect() }
        }
    }
    private fun toggleLiveVoice() {
        if (handsFree) stopHandsFree()
        if (liveVoice != null) { liveVoice?.stop(); liveVoice = null; avatarView.setSpeaking(false); avatarView.setListening(false); liveVoiceButton.text = "▶ Live Voice (Beta)"; toast("Live voice band ho gaya"); return }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 46); return
        }
        liveVoiceButton.isEnabled = false
        liveVoiceButton.text = "Connecting…"
        thread {
            var connection: HttpURLConnection? = null
            try {
                val tokenUrl = backend.removeSuffix("/api/chat") + "/api/live-token"
                connection = (URL(tokenUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"; connectTimeout = 15000; readTimeout = 30000
                    doOutput = true; setRequestProperty("Content-Type", "application/json")
                }
                val tokenPayload = JSONObject().put("agent", agent).put("memory", prefs.getString("user_memory", "") ?: "").put("voiceGender", prefs.getString("voice_gender", "female"))
                connection.outputStream.use { it.write(tokenPayload.toString().toByteArray(Charsets.UTF_8)) }
                val code = connection.responseCode
                val body = (if (code in 200..299) connection.inputStream else connection.errorStream).bufferedReader().use { it.readText() }
                val result = parseApiJson(body, code)
                if (code !in 200..299) error(result.optString("error", "Live token failed (HTTP $code)"))
                val token = result.optString("token")
                if (token.isBlank()) error("Live token missing")
                runOnUiThread {
                    try {
                        liveVoice = LiveVoiceSession(token, object : LiveVoiceSession.Listener {
                            override fun onReady() { runOnUiThread { avatarView.setListening(true); liveVoiceButton.isEnabled = true; liveVoiceButton.text = "■ Stop Live Voice"; say("Live voice connected. Ab Hindi mein baat kijiye.") } }
                            override fun onTranscript(text: String, fromUser: Boolean) { runOnUiThread { if (fromUser) liveUserBuffer.append(text) else { liveAssistantBuffer.append(text); avatarView.setSpeaking(true) }; say(text, fromUser) } }
                            override fun onTurnComplete() { runOnUiThread { avatarView.setSpeaking(false); val userText=liveUserBuffer.toString().trim(); val assistantText=liveAssistantBuffer.toString().trim(); if(userText.isNotBlank() && assistantText.isNotBlank()) saveTurn(userText,assistantText); liveUserBuffer.clear(); liveAssistantBuffer.clear() } }
                            override fun onError(message: String) { runOnUiThread { avatarView.setSpeaking(false); avatarView.setListening(false); say("Live voice error: $message"); liveVoiceButton.isEnabled = true; liveVoiceButton.text = "▶ Live Voice (Beta)"; liveVoice = null } }
                            override fun onClosed() { runOnUiThread { avatarView.setSpeaking(false); avatarView.setListening(false); liveVoiceButton.isEnabled = true; liveVoiceButton.text = "▶ Live Voice (Beta)"; liveVoice = null } }
                        })
                        liveVoice?.start()
                    } catch (e: Exception) {
                        liveVoice = null; liveVoiceButton.isEnabled = true; liveVoiceButton.text = "▶ Live Voice (Beta)"
                        say("Live voice start nahi hua: " + (e.message ?: "unknown error"))
                    }
                }
            } catch (e: Exception) {
                runOnUiThread { liveVoiceButton.isEnabled = true; liveVoiceButton.text = "▶ Live Voice (Beta)"; say("Live voice setup error: " + (e.message ?: "check internet/backend")) }
            } finally { connection?.disconnect() }
        }
    }
    private fun toggleHandsFree() {
        if (liveVoice != null) { liveVoice?.stop(); liveVoice = null; liveVoiceButton.text = "▶ Live Voice (Beta)" }
        handsFree=prefs.getBoolean("hands_free_enabled",handsFree)
        if (handsFree) { stopHandsFree(); return }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) { requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 43); return }
        startHandsFree()
    }
    private fun startHandsFree() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) { toast("Speech recognition available nahi hai"); return }
        if(android.os.Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS),45)
            return
        }
        handsFree=true
        prefs.edit().putBoolean("hands_free_enabled",true).apply()
        handsFreeButton.text="■ Hands-free OFF"
        val serviceIntent=Intent(this,WakeWordService::class.java)
        try {
            if(android.os.Build.VERSION.SDK_INT>=26) startForegroundService(serviceIntent) else startService(serviceIntent)
            say("Background hands-free chalu hai. Hey Babu bolkar bulaiye. Android speech service audio process kar sakti hai. Notification se band karein; battery zyada lag sakti hai.")
        } catch(e:Exception) {
            handsFree=false
            prefs.edit().putBoolean("hands_free_enabled",false).apply()
            handsFreeButton.text="▶ Hands-free ON"
            toast("Background voice start nahi hua: "+(e.message ?: "Permission check karein"))
        }
    }
    private fun stopHandsFree() {
        handsFree=false
        prefs.edit().putBoolean("hands_free_enabled",false).apply()
        stopService(Intent(this,WakeWordService::class.java))
        if(::handsFreeButton.isInitialized) handsFreeButton.text="▶ Hands-free ON"
        say("Hands-free band kar diya.")
    }
    private fun listen() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 41)
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            toast("Phone mein speech recognition service nahi mili. Google app/Speech Services update karein.")
            return
        }
        try {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "hi-IN")
                putExtra(RecognizerIntent.EXTRA_PROMPT, "BABU ko apna sawaal boliye")
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            }
            startActivityForResult(intent, 41)
        } catch (e: Exception) {
            toast("Mic start nahi hua: " + (e.message ?: "Speech service check karein"))
        }
    }
    @Deprecated("legacy callback")
    override fun onActivityResult(r: Int, code: Int, data: Intent?) {
        super.onActivityResult(r, code, data)
        if (r != 41) return
        if (code == RESULT_OK) {
            val spoken = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.trim().orEmpty()
            if (spoken.isNotBlank()) ask(spoken) else toast("Awaaz samajh nahi aayi. Dobara mic dabayein.")
        } else {
            toast("Voice input cancel ya fail hua. Mic permission aur Google Speech Services check karein.")
        }
    }
    override fun onRequestPermissionsResult(requestCode:Int, permissions:Array<out String>, grantResults:IntArray) { super.onRequestPermissionsResult(requestCode,permissions,grantResults); if(grantResults.isNotEmpty() && grantResults[0]==PackageManager.PERMISSION_GRANTED) {
        if(requestCode==46) toggleLiveVoice()
        if(requestCode==43) startHandsFree()
        if(requestCode==45) startHandsFree()
        if(requestCode==41) listen()
        if(requestCode==44) {
            val text=prefs.getString("pending_reminder_text","").orEmpty()
            val mins=prefs.getLong("pending_reminder_minutes",0L)
            if(text.isNotBlank() && mins>0) scheduleReminder(text,mins)
            prefs.edit().remove("pending_reminder_text").remove("pending_reminder_minutes").apply()
        }
    } }
    // Neural AI voice only: Gemini first, OpenAI fallback. Never use robotic phone TTS.
    private fun speakAndResume(text:String, utteranceId:String) {
        processingRequest = true
        if (text.isBlank()) { processingRequest = false; return }
        thread {
            var connection: HttpURLConnection? = null
            try {
                val speakUrl = backend.removeSuffix("/api/chat") + "/api/speak"
                connection = (URL(speakUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"; connectTimeout = 10000; readTimeout = 70000
                    doOutput = true; setRequestProperty("Content-Type", "application/json")
                }
                val payload = JSONObject().put("text", text).put("agent", agent).put("voiceGender", prefs.getString("voice_gender", "female"))
                connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
                val code = connection.responseCode
                val body = (if (code in 200..299) connection.inputStream else connection.errorStream).bufferedReader().use { it.readText() }
                if (code !in 200..299) error("Natural AI voice unavailable (HTTP $code)")
                val json = parseApiJson(body, code)
                val audio = Base64.decode(json.optString("audio_base64"), Base64.DEFAULT)
                if (audio.isEmpty()) error("Natural AI voice returned empty audio.")
                val mime = json.optString("mime_type")
                val playable = if (mime.startsWith("audio/L16") || mime.startsWith("audio/pcm")) pcmToWav(audio, 24000, 1, 16) else audio
                val extension = if (mime.startsWith("audio/mpeg")) "mp3" else "wav"
                val audioFile = java.io.File(cacheDir, "babu_voice_$utteranceId.$extension")
                audioFile.writeBytes(playable)
                runOnUiThread {
                    try {
                        val player = android.media.MediaPlayer()
                        player.setDataSource(audioFile.absolutePath)
                        player.setOnCompletionListener { it.release(); audioFile.delete(); processingRequest = false }
                        player.setOnErrorListener { mp, _, _ -> mp.release(); audioFile.delete(); processingRequest = false; toast("Natural AI voice playback failed. Please try again."); true }
                        player.prepare()
                        player.start()
                    } catch (e: Exception) {
                        audioFile.delete()
                        processingRequest = false
                        toast("Natural AI voice playback failed. Please try again.")
                    }
                }
            } catch (e: Exception) {
                runOnUiThread { processingRequest = false; toast("Natural AI voice is temporarily unavailable. Please try again.") }
            } finally { connection?.disconnect() }
        }
    }
    private fun pcmToWav(pcm: ByteArray, sampleRate: Int, channels: Int, bitsPerSample: Int): ByteArray {
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val out = java.io.ByteArrayOutputStream()
        val header = java.nio.ByteBuffer.allocate(44).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray(Charsets.US_ASCII)); header.putInt(36 + pcm.size)
        header.put("WAVE".toByteArray(Charsets.US_ASCII)); header.put("fmt ".toByteArray(Charsets.US_ASCII))
        header.putInt(16); header.putShort(1); header.putShort(channels.toShort())
        header.putInt(sampleRate); header.putInt(byteRate); header.putShort((channels * bitsPerSample / 8).toShort())
        header.putShort(bitsPerSample.toShort()); header.put("data".toByteArray(Charsets.US_ASCII)); header.putInt(pcm.size)
        out.write(header.array()); out.write(pcm); return out.toByteArray()
    }
    private fun fallbackPhoneVoice(text:String, utteranceId:String) {
        if (!ttsReady || tts == null) { processingRequest = false; toast("Natural voice service unavailable and phone TTS is not ready."); return }
        applyAgentVoice()
        tts?.setOnUtteranceProgressListener(object: UtteranceProgressListener() {
            override fun onStart(id:String?) {}
            override fun onDone(id:String?) { runOnUiThread { processingRequest = false } }
            @Deprecated("legacy callback")
            override fun onError(id:String?) { runOnUiThread { processingRequest = false } }
        })
        val result = tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        if (result == TextToSpeech.ERROR) { processingRequest = false; toast("Voice play nahi hui. Media volume check karein.") }
    }
    private fun voiceSettings() {
        val selected = prefs.getString("voice_gender", "female") ?: "female"
        val gender = RadioGroup(this).apply {
            orientation = RadioGroup.VERTICAL
            addView(RadioButton(this@MainActivity).apply { id = 1; text = "Female voice — मीठी और नैचुरल"; setTextColor(Color.WHITE); isChecked = selected == "female" })
            addView(RadioButton(this@MainActivity).apply { id = 2; text = "Male voice — गहरी और दमदार"; setTextColor(Color.WHITE); isChecked = selected == "male" })
            addView(RadioButton(this@MainActivity).apply { id = 3; text = "Both — agent ke hisaab se male/female"; setTextColor(Color.WHITE); isChecked = selected == "both" })
        }
        val pitch = SeekBar(this).apply { max = 100; progress = ((prefs.getFloat("tts_pitch", if (selected == "male") 0.92f else 1.02f) - 0.5f) * 100).toInt().coerceIn(0, 100) }
        val rate = SeekBar(this).apply { max = 100; progress = ((prefs.getFloat("tts_rate", 0.95f) - 0.5f) * 100).toInt().coerceIn(0, 100) }
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(28, 8, 28, 0); addView(gender); addView(TextView(this@MainActivity).apply { text = "Voice pitch"; setTextColor(Color.WHITE) }); addView(pitch); addView(TextView(this@MainActivity).apply { text = "Speaking speed"; setTextColor(Color.WHITE) }); addView(rate); addView(TextView(this@MainActivity).apply { text = "Natural AI voice needs internet. Phone fallback depends on installed Hindi voices."; setTextColor(0xFFB9C5D8.toInt()) }) }
        AlertDialog.Builder(this).setTitle("BABU Voice Settings").setMessage("Choose your preferred voice").setView(content).setPositiveButton("Save & Test") { _, _ ->
            val chosen = when (gender.checkedRadioButtonId) { 2 -> "male"; 3 -> "both"; else -> "female" }
            val p = 0.5f + pitch.progress / 100f; val r = 0.5f + rate.progress / 100f
            prefs.edit().putString("voice_gender", chosen).putFloat("tts_pitch", p).putFloat("tts_rate", r).apply()
            tts?.setLanguage(Locale("hi", "IN")); tts?.setPitch(p); tts?.setSpeechRate(r)
            val test = if (chosen == "male") "Namaste! Main BABU hoon. Main aapse Hindi mein baat karunga." else "Namaste! Main BABU hoon. Main aapse Hindi mein baat karungi."
            tts?.speak(test, TextToSpeech.QUEUE_FLUSH, null, "babu-voice-test")
        }.setNegativeButton("Cancel", null).show()
    }
    override fun onInit(status:Int) {
        if(status==TextToSpeech.SUCCESS) {
            val languageResult = tts?.setLanguage(Locale("hi","IN")) ?: TextToSpeech.LANG_NOT_SUPPORTED
            ttsReady = languageResult != TextToSpeech.LANG_MISSING_DATA && languageResult != TextToSpeech.LANG_NOT_SUPPORTED
            applyAgentVoice()
            if(!ttsReady) handler.post { toast("Hindi voice installed nahi hai. Google Speech Services mein Hindi voice download karein.") }
        } else {
            ttsReady = false
            handler.post { toast("Phone ka Text-to-Speech engine start nahi hua.") }
        }
    }
    override fun onPause() { appPaused=true; super.onPause() }
    override fun onResume() { super.onResume(); appPaused=false; if(::handsFreeButton.isInitialized) { handsFree=prefs.getBoolean("hands_free_enabled",false); handsFreeButton.text=if(handsFree) "■ Hands-free OFF" else "▶ Hands-free ON" } }
    override fun onDestroy(){ liveVoice?.stop(); liveVoice=null; handler.removeCallbacksAndMessages(null); tts?.shutdown(); super.onDestroy() }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val manager=context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channelId="babu_reminders"
        if(android.os.Build.VERSION.SDK_INT>=26) manager.createNotificationChannel(NotificationChannel(channelId,"BABU Reminders",NotificationManager.IMPORTANCE_DEFAULT))
        val builder=if(android.os.Build.VERSION.SDK_INT>=26) Notification.Builder(context,channelId) else Notification.Builder(context).setPriority(Notification.PRIORITY_DEFAULT)
        val notification=builder.setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("BABU NEXA AI Reminder")
            .setContentText(intent.getStringExtra("message") ?: "Aapka reminder")
            .setAutoCancel(true).build()
        manager.notify((System.currentTimeMillis()%Int.MAX_VALUE).toInt(),notification)
    }
}
