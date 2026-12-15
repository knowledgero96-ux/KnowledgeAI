package com.knowledgeai.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.ViewGroup
import android.widget.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity(), TextToSpeech.OnInitListener {
    private lateinit var chat: LinearLayout
    private lateinit var input: EditText
    private lateinit var tts: TextToSpeech
    private val prefs by lazy { getSharedPreferences("knowledge_ai", MODE_PRIVATE) }
    private val voiceRequest = 101
    private val audioPermissionRequest = 102

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(22, 26, 22, 18)
            setBackgroundColor(0xFF101827.toInt())
        }
        root.addView(TextView(this).apply {
            text = "KNOWLEDGE AI"
            textSize = 25f
            gravity = Gravity.CENTER
            setTextColor(0xFF65D6AD.toInt())
        })
        root.addView(TextView(this).apply {
            text = "PERSONAL ASSISTANT • VERSION 1.0"
            textSize = 11f
            gravity = Gravity.CENTER
            setTextColor(0xFF9AA9BD.toInt())
        })
        chat = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(4, 12, 4, 12) }
        val scroll = ScrollView(this).apply { addView(chat) }
        input = EditText(this).apply {
            hint = "உங்கள் கட்டளையை எழுதுங்கள்..."
            setTextColor(-1)
            setHintTextColor(0xFF9AA9BD.toInt())
            setBackgroundColor(0xFF243247.toInt())
            setPadding(14, 10, 14, 10)
        }
        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(Button(this).apply { text = "Send"; setOnClickListener { submitText() } },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        actions.addView(Button(this).apply { text = "🎙 Voice"; setOnClickListener { startVoice() } },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(input)
        root.addView(actions)
        setContentView(root)
        addMessage("KnowledgeAI", "வணக்கம்! Text அல்லது Voice கட்டளை கொடுக்கலாம்.\nTry: time, date, calculate 25*4, note வாங்க பால்")
    }

    private fun submitText() {
        val text = input.text.toString().trim()
        if (text.isEmpty()) return
        input.text.clear()
        addMessage("நீங்கள்", text)
        respond(text)
    }

    private fun respond(command: String) {
        val q = command.lowercase(Locale.ROOT).trim()
        val answer = when {
            q.contains("time") || q.contains("நேரம்") ->
                "இப்போது நேரம் " + SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date())
            q.contains("date") || q.contains("தேதி") ->
                "இன்றைய தேதி " + SimpleDateFormat("dd-MM-yyyy", Locale.getDefault()).format(Date())
            q.startsWith("note ") || q.startsWith("குறிப்பு ") -> {
                prefs.edit().putString("last_note", command.substringAfter(' ')).apply()
                "குறிப்பு மொபைலில் சேமிக்கப்பட்டது."
            }
            q == "notes" || q.contains("குறிப்புகள்") ->
                "சேமித்த குறிப்பு: " + (prefs.getString("last_note", "குறிப்புகள் இல்லை") ?: "குறிப்புகள் இல்லை")
            q.startsWith("calculate ") || q.startsWith("கணக்கு ") ->
                calculate(command.substringAfter(' ')) ?: "உதாரணம்: calculate 25*4"
            q.contains("வணக்கம்") || q.contains("hello") ->
                "வணக்கம்! உங்களுக்கு என்ன உதவி வேண்டும்?"
            else ->
                "இந்த கட்டளை Offline V1.0-ல் இல்லை. time, date, calculate, note ஆகியவற்றை முயற்சி செய்யுங்கள். Online AI அடுத்த கட்டத்தில் சேர்க்கப்படும்."
        }
        addMessage("KnowledgeAI", answer)
        if (::tts.isInitialized) tts.speak(answer, TextToSpeech.QUEUE_FLUSH, null, "knowledge_reply")
    }

    private fun calculate(expression: String): String? {
        val m = Regex("^\\s*(-?\\d+(?:\\.\\d+)?)\\s*([+*/-])\\s*(-?\\d+(?:\\.\\d+)?)\\s*$").matchEntire(expression) ?: return null
        val a = m.groupValues[1].toDouble()
        val b = m.groupValues[3].toDouble()
        val result = when (m.groupValues[2]) {
            "+" -> a + b
            "-" -> a - b
            "*" -> a * b
            "/" -> if (b != 0.0) a / b else return "பூஜ்ஜியத்தால் வகுக்க முடியாது."
            else -> return null
        }
        return "பதில்: " + result
    }

    private fun startVoice() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), audioPermissionRequest)
        } else launchVoice()
    }

    private fun launchVoice() {
        try {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ta-IN")
                putExtra(RecognizerIntent.EXTRA_PROMPT, "கட்டளையைப் பேசுங்கள்")
            }
            startActivityForResult(intent, voiceRequest)
        } catch (_: Exception) {
            Toast.makeText(this, "Voice recognition service கிடைக்கவில்லை.", Toast.LENGTH_LONG).show()
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == audioPermissionRequest && grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) launchVoice()
    }

    @Deprecated("Deprecated by Android; retained for compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == voiceRequest && resultCode == RESULT_OK) {
            val spoken = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!spoken.isNullOrBlank()) { input.setText(spoken); submitText() }
        }
    }

    private fun addMessage(who: String, message: String) {
        val view = TextView(this).apply {
            text = who + "\n" + message
            textSize = 16f
            setTextColor(0xFFF2F5FA.toInt())
            setPadding(14, 12, 14, 12)
            setBackgroundColor(if (who == "KnowledgeAI") 0xFF243247.toInt() else 0xFF174B43.toInt())
        }
        val params = LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT)
        params.setMargins(0, 6, 0, 6)
        chat.addView(view, params)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) tts.language = Locale("ta", "IN")
    }

    override fun onDestroy() {
        if (::tts.isInitialized) { tts.stop(); tts.shutdown() }
        super.onDestroy()
    }
}
