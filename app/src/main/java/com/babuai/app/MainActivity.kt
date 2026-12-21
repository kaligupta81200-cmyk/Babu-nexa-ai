package com.babuai.app

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.Manifest
import android.content.pm.PackageManager
import android.speech.RecognitionListener
import android.speech.SpeechRecognizer
import android.content.Intent
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.widget.*
import android.app.AlertDialog
import org.json.JSONObject
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.concurrent.thread

class MainActivity : Activity(), TextToSpeech.OnInitListener {
    private val agents = listOf("BABU MASTER AI","Personal Assistant","Voice Assistant","Coding Agent","Knowledge Agent","Image Creator","App Builder","Study Tutor","Security Monitor")
    private var agent = agents[0]
    private lateinit var log: LinearLayout
    private lateinit var entry: EditText
    private var tts: TextToSpeech? = null
    private var speech: SpeechRecognizer? = null
    private var handsFree = false
    private var waitingForCommand = false
    private var processingRequest = false
    private var appPaused = false
    private lateinit var handsFreeButton: Button
    private val handler = Handler(Looper.getMainLooper())
    private val prefs by lazy { getSharedPreferences("babu_settings", MODE_PRIVATE) }
    private val backend get() = prefs.getString("backend_url", "https://babu-nexa-ai-api.onrender.com/api/chat")?.trim().orEmpty()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)
        val root = LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(16,16,16,12); setBackgroundColor(0xFF111827.toInt()) }
        root.addView(TextView(this).apply { text="✦ BABU NEXA AI"; textSize=25f; setTextColor(-1); setPadding(4,12,4,12) })
        root.addView(TextView(this).apply { text="Hindi AI saathi • Master AI + specialist agents"; setTextColor(0xFFB9C5D8.toInt()); textSize=14f })
        root.addView(Button(this).apply { text="⚙ AI Server Settings"; setOnClickListener { serverSettings() } })
        val agentScroll=HorizontalScrollView(this)
        val agentRow=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL }
        agents.forEach { name -> agentRow.addView(Button(this).apply { text=name; setOnClickListener { agent=name; toast("$name selected") } }) }
        agentScroll.addView(agentRow); root.addView(agentScroll)
        val scroll=ScrollView(this); log=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(4,12,4,12) }
        scroll.addView(log); root.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
        entry=EditText(this).apply { hint="Yahan likhein ya mic dabayein..."; setTextColor(-1); setHintTextColor(0xFF9CA3AF.toInt()) }; root.addView(entry)
        val actions=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL }
        actions.addView(Button(this).apply { text="🎙"; setOnClickListener { listen() } },LinearLayout.LayoutParams(0,-2,1f))
        actions.addView(Button(this).apply { text="Send"; setOnClickListener { val m=entry.text.toString().trim(); if(m.isNotEmpty()){entry.setText(""); ask(m)} } },LinearLayout.LayoutParams(0,-2,1f))
        handsFreeButton=Button(this).apply { text="▶ Hands-free ON"; setOnClickListener { toggleHandsFree() } }
        actions.addView(handsFreeButton,LinearLayout.LayoutParams(0,-2,2f))
        root.addView(Button(this).apply { text="🧠 My Memory"; setOnClickListener { memorySettings() } })
        root.addView(actions); setContentView(root)
        say("Namaste! Main BABU MASTER AI hoon. Main aapke liye sahi specialist agent chun sakta hoon. Apna sawaal poochhiye.")
    }
    private fun toast(s:String)=Toast.makeText(this,s,Toast.LENGTH_SHORT).show()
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
    private fun say(s:String, user:Boolean=false) { val t=TextView(this).apply { text=(if(user) "Aap: " else "BABU: ")+s; textSize=16f; setTextColor(if(user) 0xFFBFDBFE.toInt() else -1); setPadding(12,10,12,10) }; log.addView(t); (log.parent as? ScrollView)?.post { (log.parent as ScrollView).fullScroll(ScrollView.FOCUS_DOWN) } }
    private fun savedHistory(): JSONArray = try { JSONArray(prefs.getString("chat_history","[]")) } catch (_:Exception) { JSONArray() }
    private fun saveTurn(user:String, assistant:String) {
        val old=savedHistory(); val next=JSONArray()
        for(i in (old.length()-10).coerceAtLeast(0) until old.length()) next.put(old.getJSONObject(i))
        next.put(JSONObject().put("role","user").put("content",user))
        next.put(JSONObject().put("role","assistant").put("content",assistant))
        prefs.edit().putString("chat_history",next.toString()).apply()
    }
    private fun ask(message:String) {
        processingRequest = true
        say(message,true)
        if(backend.isBlank() || !backend.startsWith("https://")) { say("AI server abhi configure nahi hai. Server Settings mein deployed backend URL save karna hoga."); processingRequest=false; return }
        say("$agent soch raha hai…")
        thread {
            var c:HttpURLConnection?=null
            try {
                val payload=JSONObject().put("message",message).put("agent",agent).put("history",savedHistory()).put("memory",prefs.getString("user_memory","") ?: "")
                c=(URL(backend).openConnection() as HttpURLConnection).apply { requestMethod="POST"; connectTimeout=15000; readTimeout=60000; doOutput=true; setRequestProperty("Content-Type","application/json") }
                c.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
                val code=c.responseCode; val body=(if(code in 200..299)c.inputStream else c.errorStream).bufferedReader().use{it.readText()}
                val result=JSONObject(body)
                if(code !in 200..299) error(result.optString("error","HTTP $code"))
                if (!result.has("reply")) error(result.optString("error", "AI service se jawab nahi mila."))
                val answer=result.optString("reply","Jawab nahi mila.")
                saveTurn(message,answer)
                runOnUiThread { say(answer); speakAndResume(answer, "babu") }
            } catch(e:Exception) { runOnUiThread { say("AI connection error: "+(e.message ?: "Internet ya backend check karein.")); processingRequest=false; if(handsFree) handler.postDelayed({ startListeningCycle() },1200) } }
            finally { c?.disconnect() }
        }
    }
    private fun toggleHandsFree() {
        if (handsFree) { stopHandsFree(); return }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) { requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 43); return }
        startHandsFree()
    }
    private fun startHandsFree() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) { toast("Speech recognition available nahi hai"); return }
        handsFree=true; waitingForCommand=false; handsFreeButton.text="■ Hands-free OFF"
        speech=SpeechRecognizer.createSpeechRecognizer(this)
        speech?.setRecognitionListener(object: RecognitionListener {
            override fun onReadyForSpeech(params: android.os.Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onError(error: Int) { if(handsFree) handler.postDelayed({ startListeningCycle() },800) }
            override fun onResults(results: android.os.Bundle?) {
                val spoken=results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                val lower=spoken.lowercase(Locale.ROOT)
                val wake=listOf("hey babu","हे बाबू","हाय बाबू","ए बाबू")
                val trigger=wake.firstOrNull { lower.contains(it) }
                if(trigger!=null) {
                    val command=spoken.substring(lower.indexOf(trigger)+trigger.length).trim()
                    if(command.isNotBlank()) ask(command) else { waitingForCommand=true; speakAndResume("Ji, boliye", "wake") }
                } else if(waitingForCommand) { waitingForCommand=false; if(lower.contains("stop listening") || lower.contains("band ho ja")) stopHandsFree() else ask(spoken) }
                if(handsFree && !processingRequest) handler.postDelayed({ startListeningCycle() },600)
            }
            override fun onPartialResults(partialResults: android.os.Bundle?) {}
            override fun onEvent(eventType: Int, params: android.os.Bundle?) {}
        })
        say("Hands-free chalu hai. Hey Babu bolkar bulaiye. App khuli rehne par hi sunega.")
        startListeningCycle()
    }
    private fun startListeningCycle() {
        if(!handsFree || isFinishing || processingRequest || appPaused) return
        val intent=Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply { putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM); putExtra(RecognizerIntent.EXTRA_LANGUAGE,"hi-IN"); putExtra(RecognizerIntent.EXTRA_MAX_RESULTS,1) }
        try { speech?.startListening(intent) } catch (_:Exception) { if(handsFree) handler.postDelayed({ startListeningCycle() },1000) }
    }
    private fun stopHandsFree() {
        handsFree=false; waitingForCommand=false; handler.removeCallbacksAndMessages(null)
        try { speech?.stopListening(); speech?.cancel(); speech?.destroy() } catch (_:Exception) {}
        speech=null
        if(::handsFreeButton.isInitialized) handsFreeButton.text="▶ Hands-free ON"
    }

    private fun listen() { if(checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) { requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 41); return }; try { startActivityForResult(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply { putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM); putExtra(RecognizerIntent.EXTRA_LANGUAGE,"hi-IN") },41) } catch(e:Exception){toast("Voice input available nahi hai")} }
    @Deprecated("legacy callback")
    override fun onActivityResult(r:Int, code:Int, data:Intent?) { super.onActivityResult(r,code,data); if(r==41 && code==RESULT_OK) data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let{ask(it)} }
    override fun onRequestPermissionsResult(requestCode:Int, permissions:Array<out String>, grantResults:IntArray) { super.onRequestPermissionsResult(requestCode,permissions,grantResults); if(grantResults.isNotEmpty() && grantResults[0]==PackageManager.PERMISSION_GRANTED) { if(requestCode==43) startHandsFree(); if(requestCode==41) listen() } }
    private fun speakAndResume(text:String, utteranceId:String) {
        processingRequest = true
        tts?.setOnUtteranceProgressListener(object: UtteranceProgressListener() {
            override fun onStart(id:String?) {}
            override fun onDone(id:String?) { runOnUiThread { processingRequest=false; if(handsFree) handler.postDelayed({ startListeningCycle() },500) } }
            @Deprecated("legacy callback")
            override fun onError(id:String?) { runOnUiThread { processingRequest=false; if(handsFree) handler.postDelayed({ startListeningCycle() },800) } }
        })
        val result=tts?.speak(text,TextToSpeech.QUEUE_FLUSH,null,utteranceId)
        if(result==TextToSpeech.ERROR) { processingRequest=false; if(handsFree) handler.postDelayed({ startListeningCycle() },800) }
    }
    override fun onInit(status:Int) { if(status==TextToSpeech.SUCCESS) tts?.setLanguage(Locale("hi","IN")) }
    override fun onPause() { appPaused=true; if(handsFree) try { speech?.stopListening(); speech?.cancel() } catch (_:Exception) {}; super.onPause() }
    override fun onResume() { super.onResume(); appPaused=false; if(handsFree) handler.postDelayed({ startListeningCycle() },700) }
    override fun onDestroy(){ handsFree=false; handler.removeCallbacksAndMessages(null); try { speech?.cancel(); speech?.destroy() } catch (_:Exception) {}; speech=null; tts?.shutdown(); super.onDestroy() }
}
