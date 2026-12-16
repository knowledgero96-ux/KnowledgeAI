package com.knowledgeai.app

import android.Manifest
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.ViewGroup
import android.widget.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import com.google.ai.edge.litertlm.*
import org.json.JSONArray
import org.json.JSONObject

class MainActivity : Activity(), TextToSpeech.OnInitListener {
    private lateinit var chat: LinearLayout
    private lateinit var input: EditText
    private lateinit var tts: TextToSpeech
    private val prefs by lazy { getSharedPreferences("knowledge_ai_v2", MODE_PRIVATE) }
    private val voiceRequest = 101
    private val fileRequest = 102
    private val voicePermissionRequest = 103
    private val notificationPermissionRequest = 104
    private val accent = 0xFF65D6AD.toInt()
    private val panel = 0xFF243247.toInt()
    private val modelFile = File(filesDir, "Qwen3-0.6B.litertlm")
    private val modelUrl = "https://huggingface.co/litert-community/Qwen3-0.6B/resolve/main/Qwen3-0.6B.litertlm"
    @Volatile private var localAiReady = false
    @Volatile private var localAiBusy = false
    private var localEngine: Engine? = null
    private var localConversation: Conversation? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)
        createNotificationChannel()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(18, 20, 18, 14)
            setBackgroundColor(0xFF101827.toInt())
        }
        root.addView(TextView(this).apply {
            text = "KNOWLEDGE AI"; textSize = 26f; gravity = Gravity.CENTER
            setTextColor(accent); setPadding(0, 4, 0, 2)
        })
        root.addView(TextView(this).apply {
            text = "PERSONAL ASSISTANT  •  VERSION 2.0"; textSize = 11f
            gravity = Gravity.CENTER; setTextColor(0xFF9AA9BD.toInt())
        })
        val shortcuts = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        addQuickButton(shortcuts, "Apps") { showApps() }
        addQuickButton(shortcuts, "Files") { openFiles() }
        addQuickButton(shortcuts, "Notes") { showNotes() }
        addQuickButton(shortcuts, "Help") { showHelp() }
        addQuickButton(shortcuts, "Get AI") { ensureAiModel() }
        root.addView(shortcuts)
        chat = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(3, 10, 3, 10) }
        root.addView(ScrollView(this).apply { addView(chat) }, LinearLayout.LayoutParams(-1, 0, 1f))
        input = EditText(this).apply {
            hint = "கட்டளையை எழுதுங்கள்..."; setTextColor(-1)
            setHintTextColor(0xFF9AA9BD.toInt()); setBackgroundColor(panel)
            setPadding(14, 10, 14, 10); maxLines = 3
        }
        root.addView(input)
        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        addQuickButton(actions, "Send") { submitText() }
        addQuickButton(actions, "🎙 Voice") { startVoice() }
        root.addView(actions)
        setContentView(root)
        addMessage("KnowledgeAI", "வணக்கம்! நான் உங்கள் offline personal assistant.\nTry: time, date, calculate 25*4, note வாங்க பால், notes, remind 5m தண்ணீர் குடிக்க, apps, files, help")
        addMessage("System", "V3.0: On-device AI. Tap Get AI once to download the 586 MB model; after download, chat runs offline.")
        if (modelFile.exists() && modelFile.length() > 100_000_000L) initializeLocalAi()
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), notificationPermissionRequest)
        }
    }


    private fun ensureAiModel() {
        if (localAiReady) { Toast.makeText(this, "Offline AI தயாராக உள்ளது.", Toast.LENGTH_SHORT).show(); return }
        if (modelFile.exists() && modelFile.length() > 100_000_000L) { initializeLocalAi(); return }
        AlertDialog.Builder(this).setTitle("Download Offline AI")
            .setMessage("Qwen3 0.6B model சுமார் 586 MB. ஒருமுறை Wi-Fi மூலம் download செய்தால் பின்னர் internet இல்லாமலும் text AI chat பயன்படுத்தலாம். குறைந்தது 1.5 GB free storage வைத்திருங்கள்.")
            .setPositiveButton("Download") { _, _ -> downloadLocalModel() }
            .setNegativeButton("Cancel", null).show()
    }
    private fun downloadLocalModel() {
        addMessage("System", "586 MB AI model download தொடங்கியது. App-ஐ திறந்தே வைத்திருக்கவும்; முடிந்ததும் offline AI தானாகத் தொடங்கும்.")
        Thread {
            val part = File(filesDir, "Qwen3-0.6B.litertlm.part")
            try {
                val connection = (URL(modelUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 30000; readTimeout = 60000; instanceFollowRedirects = true
                    setRequestProperty("User-Agent", "KnowledgeAI-Android")
                }
                connection.connect()
                if (connection.responseCode !in 200..299) throw Exception("HTTP \${connection.responseCode}")
                val total = connection.contentLengthLong
                connection.inputStream.use { source ->
                    part.outputStream().buffered().use { target ->
                        val buffer = ByteArray(1024 * 1024)
                        var count: Int
                        var done = 0L
                        var lastPercent = -1
                        while (source.read(buffer).also { count = it } != -1) {
                            target.write(buffer, 0, count); done += count
                            if (total > 0) {
                                val percent = (done * 100 / total).toInt()
                                if (percent >= lastPercent + 10) {
                                    lastPercent = percent
                                    runOnUiThread { addMessage("System", "AI model download: \${percent}%") }
                                }
                            }
                        }
                    }
                }
                connection.disconnect()
                if (!part.renameTo(modelFile)) throw Exception("Model file save failed")
                runOnUiThread { addMessage("System", "Download முடிந்தது. Offline AI initialize ஆகிறது...") }
                initializeLocalAi()
            } catch (e: Exception) {
                part.delete()
                runOnUiThread { addMessage("System", "AI download error: \${e.message}") }
            }
        }.start()
    }
    private fun initializeLocalAi() {
        if (localAiReady) return
        addMessage("System", "On-device AI model load ஆகிறது. முதல் முறை சில நேரம் ஆகலாம்...")
        Thread {
            try {
                val engine = Engine(EngineConfig(modelPath = modelFile.absolutePath, backend = Backend.CPU(), cacheDir = cacheDir.absolutePath))
                engine.initialize()
                val conversation = engine.createConversation(
                    ConversationConfig(systemInstruction = Contents.of("You are KnowledgeAI, a helpful personal assistant. Reply clearly and naturally. The user may write in Tamil or English. Prefer Tamil when the user uses Tamil. Be honest when unsure."))
                )
                localEngine = engine
                localConversation = conversation
                localAiReady = true
                runOnUiThread { addMessage("System", "OFFLINE AI READY! இப்போது பொதுவான கேள்விகளைக் கேட்கலாம்.") }
            } catch (e: Exception) {
                runOnUiThread { addMessage("System", "AI model load ஆகவில்லை: \${e.message}") }
            }
        }.start()
    }
    private fun askLocalAi(prompt: String) {
        val conversation = localConversation
        if (conversation == null || localAiBusy) {
            addMessage("KnowledgeAI", if (localAiBusy) "ஒரு பதில் உருவாகிறது. காத்திருக்கவும்." else "Offline AI இன்னும் தயாராகவில்லை.")
            return
        }
        localAiBusy = true
        addMessage("KnowledgeAI", "யோசிக்கிறேன்...")
        val output = StringBuilder()
        try {
            conversation.sendMessageAsync(prompt, object : MessageCallback {
                override fun onMessage(message: Message) { output.append(message.toString()) }
                override fun onDone() {
                    localAiBusy = false
                    val answer = output.toString().trim().ifBlank { "பதில் கிடைக்கவில்லை. மீண்டும் முயற்சிக்கவும்." }
                    runOnUiThread {
                        addMessage("KnowledgeAI", answer)
                        if (::tts.isInitialized) tts.speak(answer, TextToSpeech.QUEUE_FLUSH, null, "local_ai_reply")
                    }
                }
                override fun onError(throwable: Throwable) {
                    localAiBusy = false
                    runOnUiThread { addMessage("KnowledgeAI", "AI error: \${throwable.message}") }
                }
            })
        } catch (e: Exception) {
            localAiBusy = false
            addMessage("KnowledgeAI", "AI error: \${e.message}")
        }
    }

    private fun addQuickButton(parent: LinearLayout, label: String, action: () -> Unit) {
        parent.addView(Button(this).apply { text = label; textSize = 12f; setOnClickListener { action() } },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
    }
    private fun submitText() {
        val command = input.text.toString().trim()
        if (command.isEmpty()) return
        input.text.clear(); addMessage("நீங்கள்", command); respond(command)
    }
    private fun respond(command: String) {
        val q = command.lowercase(Locale.ROOT).trim()
        val answer = when {
            q == "help" || q == "உதவி" || q == "commands" -> helpText()
            q == "time" || q.contains("நேரம்") -> "இப்போது நேரம் " + SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date())
            q == "date" || q.contains("தேதி") -> "இன்றைய தேதி " + SimpleDateFormat("dd-MM-yyyy", Locale.getDefault()).format(Date())
            q.startsWith("note ") || q.startsWith("குறிப்பு ") || q.startsWith("save note ") -> {
                val note = command.substringAfter(' ').trim()
                if (note.isBlank()) "குறிப்பைச் சொல்லுங்கள்." else { saveNote(note); "குறிப்பு சேமிக்கப்பட்டது." }
            }
            q == "notes" || q.contains("குறிப்புகள்") -> notesText()
            q == "clear notes" || q == "delete all notes" || q.contains("எல்லா குறிப்புகளையும் நீக்கு") -> { clearNotes(); "சேமித்த எல்லா குறிப்புகளும் நீக்கப்பட்டன." }
            q.startsWith("calculate ") || q.startsWith("கணக்கு ") || q.startsWith("calc ") ->
                calculate(command.substringAfter(' ')) ?: "உதாரணம்: calculate 25*4"
            q.startsWith("remind ") || q.startsWith("நினைவூட்டு ") || q.startsWith("நினைவூட்ட ") -> createReminder(command)
            q == "apps" || q.contains("app list") || q.contains("செயலி") -> { showApps(); "செயலிகள் பட்டியல் திறக்கப்பட்டது." }
            q == "files" || q.contains("கோப்பு") -> { openFiles(); "கோப்பு தேர்வு திறக்கப்பட்டது." }
            q.contains("வணக்கம்") || q.contains("hello") -> "வணக்கம்! என்ன செய்ய வேண்டும்?"
            q.contains("battery") || q.contains("பேட்டரி") -> batteryInfo()
            else -> {
                if (localAiReady) { askLocalAi(command); return }
                "பொது கேள்விகளுக்கான Offline AI தயாராகவில்லை. 'Get AI' பொத்தானை அழுத்தி சுமார் 586 MB model-ஐ ஒருமுறை download செய்யுங்கள். அதன் பிறகு AI internet இல்லாமலும் இயங்கும்."
            }
        }
        addMessage("KnowledgeAI", answer)
        if (::tts.isInitialized) tts.speak(answer, TextToSpeech.QUEUE_FLUSH, null, "knowledge_reply")
    }
    private fun helpText() = """கட்டளைகள்:
• time / date – நேரம், தேதி
• calculate 25*4 – கணக்கிடு (+, -, *, /)
• note வாங்க பால் – குறிப்பு சேமி
• notes – சேமித்த குறிப்புகள்
• clear notes – எல்லா குறிப்புகளையும் நீக்கு
• remind 5m தண்ணீர் குடிக்க – 5 நிமிட நினைவூட்டல்
• apps – செயலிகள் பட்டியல்
• files – கோப்பு தேர்வு
• battery – பேட்டரி நிலை
• Voice – குரல் கட்டளை
• Get AI – 586 MB local AI model-ஐ ஒருமுறை download செய்து offline chat இயக்கவும்

App launch / file access உங்கள் தேர்வுக்குப் பிறகே நடக்கும். Sensitive actions தானாக செய்யப்படாது."""
    private fun saveNote(note: String) {
        val list = loadNotes()
        list.put(JSONObject().put("text", note).put("time", System.currentTimeMillis()))
        prefs.edit().putString("notes", list.toString()).apply()
    }
    private fun loadNotes(): JSONArray = try { JSONArray(prefs.getString("notes", "[]")) } catch (_: Exception) { JSONArray() }
    private fun clearNotes() { prefs.edit().remove("notes").apply() }
    private fun notesText(): String {
        val list = loadNotes()
        if (list.length() == 0) return "சேமித்த குறிப்புகள் இல்லை."
        return buildString { for (i in 0 until list.length()) append(i + 1).append(". ").append(list.optJSONObject(i)?.optString("text") ?: "").append("\n") }
    }
    private fun showNotes() {
        val list = loadNotes()
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(18, 10, 18, 8) }
        val dialog = AlertDialog.Builder(this).setTitle("Saved Notes").create()
        if (list.length() == 0) box.addView(TextView(this).apply { text = "குறிப்புகள் இல்லை."; setTextColor(0xFF182334.toInt()) })
        for (i in 0 until list.length()) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            row.addView(TextView(this).apply { text = list.optJSONObject(i)?.optString("text"); setTextColor(0xFF182334.toInt()) },
                LinearLayout.LayoutParams(0, -2, 1f))
            row.addView(Button(this).apply { text = "Delete"; setOnClickListener {
                val updated = JSONArray(); for (j in 0 until list.length()) if (j != i) updated.put(list.get(j))
                prefs.edit().putString("notes", updated.toString()).apply(); dialog.dismiss(); showNotes()
            } })
            box.addView(row)
        }
        dialog.setView(ScrollView(this).apply { addView(box) })
        dialog.setButton(AlertDialog.BUTTON_POSITIVE, "Close") { _, _ -> }
        dialog.show()
    }
    private fun createReminder(command: String): String {
        val match = Regex("(?i)^(?:remind|நினைவூட்டு|நினைவூட்ட)\\s+(\\d+)\\s*(m|min|minutes|நிமிடம்|h|hr|hours|மணி)\\s+(.+)$").find(command)
            ?: return "உதாரணம்: remind 5m தண்ணீர் குடிக்க அல்லது remind 2h ஓய்வு எடுக்க"
        val amount = match.groupValues[1].toLongOrNull() ?: return "நேரம் சரியாக இல்லை."
        val unit = match.groupValues[2].lowercase(Locale.ROOT)
        val message = match.groupValues[3].trim()
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return "Reminder notification அனுமதி இல்லை. Android Settings > Apps > KnowledgeAI > Notifications-ல் அனுமதிக்கவும்."
        val millis = if (unit.startsWith("h") || unit == "மணி") TimeUnit.HOURS.toMillis(amount) else TimeUnit.MINUTES.toMillis(amount)
        if (millis < 10000 || millis > TimeUnit.DAYS.toMillis(30)) return "நினைவூட்டல் 10 விநாடி முதல் 30 நாட்களுக்குள் இருக்க வேண்டும்."
        val id = (System.currentTimeMillis() % Int.MAX_VALUE).toInt()
        val intent = Intent(this, ReminderReceiver::class.java).putExtra("message", message).putExtra("id", id)
        val pending = PendingIntent.getBroadcast(this, id, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        (getSystemService(ALARM_SERVICE) as AlarmManager).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + millis, pending)
        return "நினைவூட்டல் அமைக்கப்பட்டது: $message"
    }
    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel("knowledge_reminders", "KnowledgeAI Reminders", NotificationManager.IMPORTANCE_HIGH)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }
    private fun showApps() {
        val intent = Intent(Intent.ACTION_MAIN, null).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = packageManager.queryIntentActivities(intent, 0).filter { it.activityInfo.packageName != packageName }
            .sortedBy { it.loadLabel(packageManager).toString().lowercase(Locale.ROOT) }
        val labels = apps.map { it.loadLabel(packageManager).toString() }.toTypedArray()
        if (apps.isEmpty()) { Toast.makeText(this, "Apps கிடைக்கவில்லை.", Toast.LENGTH_SHORT).show(); return }
        AlertDialog.Builder(this).setTitle("Open an App").setItems(labels) { _, which ->
            packageManager.getLaunchIntentForPackage(apps[which].activityInfo.packageName)?.let { startActivity(it) }
        }.setNegativeButton("Close", null).show()
    }
    private fun openFiles() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply { addCategory(Intent.CATEGORY_OPENABLE); type = "*/*" }
        try { startActivityForResult(intent, fileRequest) } catch (_: Exception) {
            Toast.makeText(this, "File picker கிடைக்கவில்லை.", Toast.LENGTH_LONG).show()
        }
    }
    private fun batteryInfo(): String {
        val battery = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = battery?.getIntExtra("level", -1) ?: -1
        val scale = battery?.getIntExtra("scale", -1) ?: -1
        return if (level >= 0 && scale > 0) "Battery: " + (level * 100 / scale) + "%" else "Battery தகவல் கிடைக்கவில்லை."
    }
    private fun calculate(expression: String): String? {
        val m = Regex("^\\s*(-?\\d+(?:\\.\\d+)?)\\s*([+*/-])\\s*(-?\\d+(?:\\.\\d+)?)\\s*$").matchEntire(expression) ?: return null
        val a = m.groupValues[1].toDouble(); val b = m.groupValues[3].toDouble()
        val result = when (m.groupValues[2]) {
            "+" -> a + b; "-" -> a - b; "*" -> a * b
            "/" -> if (b != 0.0) a / b else return "பூஜ்ஜியத்தால் வகுக்க முடியாது."
            else -> return null
        }
        return "பதில்: $result"
    }
    private fun startVoice() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), voicePermissionRequest)
        else launchVoice()
    }
    private fun launchVoice() {
        try {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ta-IN")
                putExtra(RecognizerIntent.EXTRA_PROMPT, "கட்டளையைப் பேசுங்கள்")
            }
            startActivityForResult(intent, voiceRequest)
        } catch (_: Exception) { Toast.makeText(this, "Voice recognition service கிடைக்கவில்லை.", Toast.LENGTH_LONG).show() }
    }
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == voicePermissionRequest && grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) launchVoice()
    }
    @Deprecated("Deprecated by Android; retained for compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        if (requestCode == voiceRequest) {
            val spoken = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!spoken.isNullOrBlank()) { input.setText(spoken); submitText() }
        } else if (requestCode == fileRequest) {
            val uri: Uri? = data?.data
            if (uri != null) {
                val name = contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                    if (it.moveToFirst()) it.getString(0) else "Selected file"
                } ?: "Selected file"
                try { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) {}
                val mime = contentResolver.getType(uri) ?: ""
                if (mime.startsWith("text/") || name.endsWith(".txt", true) || name.endsWith(".csv", true) || name.endsWith(".md", true)) {
                    val preview = try { contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText().take(12000) } ?: "கோப்பைப் படிக்க முடியவில்லை." } catch (_: Exception) { "இந்த கோப்பைத் திறக்க முடியவில்லை." }
                    addMessage("KnowledgeAI", "கோப்பு: $name\n\n$preview")
                } else {
                    addMessage("KnowledgeAI", "தேர்ந்தெடுத்த கோப்பு: $name\nஇந்த பதிப்பில் text, TXT, CSV, MD கோப்புகளின் உள்ளடக்கத்தைப் படிக்க முடியும். மற்ற கோப்புகளைத் தேர்வு செய்யலாம்; அவற்றை இன்னும் பகுப்பாய்வு செய்ய முடியாது.")
                }
            }
        }
    }
    private fun showHelp() { addMessage("KnowledgeAI", helpText()) }
    private fun addMessage(who: String, message: String) {
        val view = TextView(this).apply {
            text = "$who\n$message"; textSize = 15f; setTextColor(0xFFF2F5FA.toInt())
            setPadding(14, 12, 14, 12); setBackgroundColor(if (who == "KnowledgeAI") panel else 0xFF174B43.toInt())
        }
        val params = LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT)
        params.setMargins(0, 5, 0, 5); chat.addView(view, params)
    }
    override fun onInit(status: Int) { if (status == TextToSpeech.SUCCESS) tts.language = Locale("ta", "IN") }
    override fun onDestroy() {
        try { localConversation?.close() } catch (_: Exception) {}
        try { localEngine?.close() } catch (_: Exception) {}
        if (::tts.isInitialized) { tts.stop(); tts.shutdown() }
        super.onDestroy()
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val message = intent.getStringExtra("message") ?: "உங்கள் நினைவூட்டல்"
        val id = intent.getIntExtra("id", 1)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            manager.createNotificationChannel(NotificationChannel("knowledge_reminders", "KnowledgeAI Reminders", NotificationManager.IMPORTANCE_HIGH))
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) Notification.Builder(context, "knowledge_reminders")
            else Notification.Builder(context)
        manager.notify(id, builder.setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("KnowledgeAI Reminder").setContentText(message).setAutoCancel(true).build())
    }
}
