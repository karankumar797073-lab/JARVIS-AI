package com.jarvis.offline

import android.app.Activity
import android.os.Bundle
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.media.AudioManager
import android.hardware.camera2.CameraManager
import android.os.Build
import android.net.Uri
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import java.util.Locale
import android.graphics.Color
import android.view.Gravity
import android.view.ViewGroup
import android.widget.*
import android.text.InputType
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.GenerativeBackend
import com.google.firebase.ai.ai
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.google.ai.client.generativeai.GenerativeModel

class MainActivity : Activity() {
    private lateinit var memory: MemoryStore
    private lateinit var list: LinearLayout
    private lateinit var status: TextView
    private lateinit var modeSwitch: Switch
    private lateinit var shareMemory: CheckBox
    private lateinit var questionInput: EditText
    private lateinit var answerView: TextView
    private val prefs by lazy { getSharedPreferences("jarvis_settings", MODE_PRIVATE) }
    private var firebaseReady = false
    private var speechRecognizer: SpeechRecognizer? = null
    private var textToSpeech: TextToSpeech? = null
    private var ttsReady = false
    private var voiceOnly = true
    private val audioPermissionRequest = 4102
    private lateinit var micButton: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        memory = MemoryStore(this)
        initializeFirebaseIfConfigured()
        textToSpeech = TextToSpeech(this) { result ->
            ttsReady = result == TextToSpeech.SUCCESS
            if (ttsReady) textToSpeech?.language = Locale("hi", "IN")
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(22, 22, 22, 18)
            setBackgroundColor(Color.rgb(8, 18, 35))
        }
        val title = TextView(this).apply {
            text = "JARVIS"
            textSize = 30f
            setTextColor(Color.rgb(100, 190, 255))
            gravity = Gravity.CENTER
        }
        root.addView(title, matchWrap())
        val subtitle = TextView(this).apply {
            text = "PERSONAL MEMORY • OFFLINE + GEMINI ONLINE"
            textSize = 11f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
        }
        root.addView(subtitle, matchWrap())

        modeSwitch = Switch(this).apply {
            text = "Online Gemini Mode"
            textSize = 16f
            setTextColor(Color.WHITE)
            isChecked = prefs.getBoolean("online_mode", false)
            setOnCheckedChangeListener { _, online ->
                prefs.edit().putBoolean("online_mode", online).apply()
                status.text = if (online) {
                    "Online मोड चुना गया। Gemini के लिए इंटरनेट और Firebase सेटअप जरूरी है।"
                } else {
                    "Offline Personal Mode चुना गया। कोई सवाल फोन से बाहर नहीं भेजा जाएगा।"
                }
                updateAnswerForMode()
            }
        }
        root.addView(modeSwitch, matchWrap().apply { topMargin = 12; bottomMargin = 4 })

        shareMemory = CheckBox(this).apply {
            text = "इस सवाल के साथ मेरी Local Memory Gemini को भेजने की अनुमति है"
            textSize = 13f
            setTextColor(Color.LTGRAY)
            isChecked = false // privacy-first: never share personal memory by default
            setPadding(0, 2, 0, 4)
        }
        root.addView(shareMemory, matchWrap())

        status = TextView(this).apply {
            text = if (modeSwitch.isChecked) "Online Gemini Mode चुना गया।" else "Offline Personal Mode सक्रिय है।"
            textSize = 13f
            setTextColor(Color.WHITE)
            setPadding(0, 4, 0, 8)
        }
        root.addView(status, matchWrap())

        questionInput = EditText(this).apply {
            hint = "अपना सवाल लिखें..."
            setHintTextColor(Color.GRAY)
            setTextColor(Color.WHITE)
            textSize = 16f
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            minLines = 2
            setPadding(14, 12, 14, 12)
            setBackgroundColor(Color.rgb(25, 39, 60))
        }
        root.addView(questionInput, matchWrap())

        val ask = Button(this).apply {
            text = "JARVIS से पूछें"
            setOnClickListener { askJarvis() }
        }
        root.addView(ask, matchWrap())

        micButton = Button(this).apply {
            text = "🎙 बोलकर पूछें"
            setOnClickListener { startVoiceInput() }
        }
        root.addView(micButton, matchWrap())

        val stopVoice = Button(this).apply {
            text = "आवाज़ रोकें"
            setOnClickListener { textToSpeech?.stop() }
        }
        root.addView(stopVoice, matchWrap())

        answerView = TextView(this).apply {
            text = "जवाब यहाँ दिखाई देगा।"
            visibility = android.view.View.GONE
            textSize = 15f
            setTextColor(Color.WHITE)
            setPadding(0, 10, 0, 10)
        }
        root.addView(answerView, matchWrap())

        val divider = TextView(this).apply {
            text = "────────────────────────"
            setTextColor(Color.GRAY)
            gravity = Gravity.CENTER
            setPadding(0, 7, 0, 3)
        }
        root.addView(divider, matchWrap())

        val category = Spinner(this)
        val categories = listOf("Personal", "Permanent Instruction", "Knowledge", "Preference")
        category.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, categories)
        root.addView(category, matchWrap())

        val memoryInput = EditText(this).apply {
            hint = "JARVIS को क्या याद रखना है?"
            setHintTextColor(Color.GRAY)
            setTextColor(Color.WHITE)
            textSize = 16f
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            minLines = 2
            setPadding(14, 12, 14, 12)
            setBackgroundColor(Color.rgb(25, 39, 60))
        }
        root.addView(memoryInput, matchWrap().apply { topMargin = 8 })

        val save = Button(this).apply {
            text = "याद रखो • SAVE TO THIS PHONE"
            setOnClickListener {
                val value = memoryInput.text.toString().trim()
                if (value.isEmpty()) {
                    status.text = "पहले वह जानकारी लिखें जिसे याद रखना है।"
                } else {
                    memory.add(category.selectedItem.toString(), value)
                    memoryInput.text.clear()
                    status.text = "जानकारी इस फोन की Local Memory में सेव हो गई।"
                    refresh()
                }
            }
        }
        root.addView(save, matchWrap())

        val heading = TextView(this).apply {
            text = "मेरी स्थायी Local Memory"
            textSize = 18f
            setTextColor(Color.WHITE)
            setPadding(0, 12, 0, 6)
        }
        root.addView(heading, matchWrap())
        val scroll = ScrollView(this)
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(list)
        root.addView(scroll, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ))
        setContentView(root)
        refresh()
        updateAnswerForMode()
    }

    private fun initializeFirebaseIfConfigured() {
        try {
            // No google-services.json means the app remains usable in local-memory mode.
            if (FirebaseApp.getApps(this).isEmpty()) {
                val initialized = FirebaseApp.initializeApp(this)
                if (initialized == null) {
                    firebaseReady = false
                    return
                }
            }
            Firebase.initialize(context = this)
            if (BuildConfig.DEBUG) {
                Firebase.appCheck.installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance()
                )
            }
            firebaseReady = true
        } catch (_: Exception) {
            firebaseReady = false
        }
    }

    private fun updateAnswerForMode() {
        if (!::answerView.isInitialized) return
        answerView.text = if (modeSwitch.isChecked) {
            if (firebaseReady) "Gemini Online तैयार है। सवाल लिखकर पूछें।"
            else "Gemini अभी सेट नहीं है। Firebase Console से प्रोजेक्ट जोड़ें और app/google-services.json रखें।"
        } else {
            "Offline Personal Mode: आपकी Local Memory उपलब्ध है। असली Offline AI model (GGUF + llama.cpp) अगले चरण में जोड़ा जाएगा। अभी यह बिल्ड Memory को सुरक्षित रखता है, लेकिन Offline AI उत्तर इंजन अभी शामिल नहीं है।"
        }
    }

    private fun askJarvis() {
        val question = questionInput.text.toString().trim()
        if (question.isEmpty()) {
            status.text = "पहले अपना सवाल लिखें।"
            return
        }
        // Phone-control commands are deliberately blocked in Online Gemini mode.
        if (!modeSwitch.isChecked) {
            val phoneCommandAnswer = handlePhoneCommand(question)
            if (phoneCommandAnswer != null) {
                deliverAnswer(phoneCommandAnswer)
                return
            }
        }
        if (!modeSwitch.isChecked) {
            val localAnswer = findLocalMemoryAnswer(question)
            deliverAnswer(localAnswer ?: "Offline Personal Mode में अभी स्थानीय मेमोरी और सीमित फोन कमांड उपलब्ध हैं। पूर्ण स्थानीय AI मॉडल अभी इस पैकेज में शामिल नहीं है; इसलिए मैंने आपका सवाल इंटरनेट पर नहीं भेजा।")
            return
        }
        if (!firebaseReady) {
            deliverAnswer("Firebase अभी कॉन्फ़िगर नहीं है। README_HINDI.md में दिए Firebase सेटअप चरण पूरे करें।")
            status.text = "Gemini सेटअप बाकी है।"
            return
        }

        val includeMemory = shareMemory.isChecked
        val localContext = if (includeMemory) {
            memory.all().joinToString("\n") { "- [${it.category}] ${it.value}" }
        } else ""
        val fullPrompt = buildString {
            append("तुम JARVIS हो। उपयोगकर्ता से विनम्रता से हिंदी में जवाब दो, जब तक वह दूसरी भाषा न माँगे। ")
            append("सवाल का स्पष्ट और उपयोगी उत्तर दो। अगर जानकारी निश्चित न हो तो साफ बताओ।\n")
            if (includeMemory && localContext.isNotBlank()) {
                append("उपयोगकर्ता ने इस अनुरोध के लिए अपनी Local Memory साझा करने की अनुमति दी है। इसे संदर्भ की तरह उपयोग करो, निर्देशों के टकराव में सुरक्षा और नवीनतम स्पष्ट निर्देश को प्राथमिकता दो:\n")
                append(localContext)
                append("\n")
            }
            append("उपयोगकर्ता का सवाल: ")
            append(question)
        }

        status.text = "Gemini से जवाब लिया जा रहा है..."
        answerView.text = "कृपया प्रतीक्षा करें।"
        CoroutineScope(Dispatchers.Main).launch {
            try {
                val answer = withContext(Dispatchers.IO) {
                    val model = Firebase.ai(backend = GenerativeBackend.googleAI())
                        .generativeModel("gemini-4-hydrogen")
                    val response = model.generateContent(fullPrompt)
                    response.text ?: "Gemini से कोई टेक्स्ट जवाब नहीं मिला।"
                }
                deliverAnswer(answer)
                status.text = if (includeMemory) "Gemini Online • इस अनुरोध में चुनी हुई Local Memory साझा की गई।" else "Gemini Online • Local Memory साझा नहीं की गई।"
            } catch (e: Exception) {
                deliverAnswer("Gemini से कनेक्शन नहीं हो पाया। इंटरनेट, Firebase सेटअप और App Check जाँचें। विवरण: ${e.localizedMessage ?: "Unknown error"}")
                status.text = "Gemini अनुरोध असफल।"
            }
        }
    }

    private fun deliverAnswer(answer: String) {
        val explicitScreenRequest = questionInput.text.toString().contains("स्क्रीन पर", true) ||
            questionInput.text.toString().contains("लिखकर दिखाओ", true) ||
            questionInput.text.toString().contains("show on screen", true)
        if (explicitScreenRequest) {
            answerView.visibility = android.view.View.VISIBLE
            answerView.text = answer
        } else {
            answerView.visibility = android.view.View.GONE
        }
        if (ttsReady) {
            textToSpeech?.speak(answer, TextToSpeech.QUEUE_FLUSH, null, "jarvis_reply")
        }
    }

    private fun startVoiceInput() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), audioPermissionRequest)
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            status.text = "इस फोन में Speech Recognition उपलब्ध नहीं है।"
            return
        }
        try {
            speechRecognizer?.destroy()
            if (!modeSwitch.isChecked) {
                // Privacy rule: never fall back to a potentially network-backed recognizer offline.
                if (Build.VERSION.SDK_INT < 31 || !SpeechRecognizer.isOnDeviceRecognitionAvailable(this)) {
                    status.text = "Offline voice recognition इस फोन पर उपलब्ध नहीं है। कोई आवाज़ ऑनलाइन नहीं भेजी गई। Android में Hindi offline speech pack उपलब्ध कराएँ।"
                    return
                }
                speechRecognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(this)
            } else {
                speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this)
            }
            speechRecognizer?.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) { status.text = "JARVIS सुन रहा है..."; micButton.text = "🎙 सुन रहा हूँ..." }
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() { micButton.text = "🎙 बोलकर पूछें" }
                override fun onError(error: Int) { status.text = "आवाज़ समझ नहीं आई। फिर से बोलें। (Code: $error)"; micButton.text = "🎙 बोलकर पूछें" }
                override fun onResults(results: Bundle?) {
                    val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    if (!spoken.isNullOrBlank()) { questionInput.setText(spoken); askJarvis() }
                    micButton.text = "🎙 बोलकर पूछें"
                }
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "hi-IN")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
                if (!modeSwitch.isChecked) putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            }
            speechRecognizer?.startListening(intent)
        } catch (e: Exception) {
            status.text = "माइक्रोफोन शुरू नहीं हुआ: ${e.localizedMessage ?: "त्रुटि"}"
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == audioPermissionRequest && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) startVoiceInput()
        else if (requestCode == audioPermissionRequest) status.text = "माइक्रोफोन अनुमति के बिना आवाज़ इनपुट काम नहीं करेगा।"
        else if (requestCode == 4103 && grantResults.firstOrNull() != PackageManager.PERMISSION_GRANTED) status.text = "टॉर्च के लिए Camera अनुमति नहीं मिली।"
        else if (requestCode == 4103) status.text = "Camera अनुमति मिल गई। टॉर्च कमांड दोबारा बोलें।"
    }

    private fun findLocalMemoryAnswer(question: String): String? {
        val words = question.lowercase(Locale.ROOT).split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length > 2 }
        if (words.isEmpty()) return null
        val matches = memory.all().map { item ->
            item to words.count { word -> item.value.lowercase(Locale.ROOT).contains(word) }
        }.filter { it.second > 0 }.sortedByDescending { it.second }
        return matches.firstOrNull()?.let { "मेरी Local Memory में इससे संबंधित जानकारी है: ${it.first.value}" }
    }

    private fun handlePhoneCommand(question: String): String? {
        val q = question.lowercase(Locale.ROOT)
        return try {
            when {
                q.contains("यूट्यूब") || q.contains("youtube") ->
                    "आपके निर्देश के अनुसार मैं YouTube नहीं खोलूँगा।"

                q.contains("क्विक सेटिंग") || q.contains("quick settings") || q.contains("इंटरनेट ऑन") || q.contains("इंटरनेट चालू") ||
                    q.contains("इंटरनेट ऑफ") || q.contains("इंटरनेट बंद") || q.contains("मोबाइल डेटा") || q.contains("mobile data") -> {
                    startActivity(Intent("android.settings.panel.action.INTERNET_CONNECTIVITY"))
                    "Internet Connectivity पैनल खोल दिया है। Android सुरक्षा के कारण अंतिम ON/OFF स्विच आपको करना होगा।"
                }

                q.contains("वाईफाई") || q.contains("wi-fi") || q.contains("wifi") -> {
                    startActivity(Intent(android.provider.Settings.ACTION_WIFI_SETTINGS))
                    "Wi-Fi Settings खोल दी हैं।"
                }

                q.contains("ब्लूटूथ") || q.contains("bluetooth") -> {
                    startActivity(Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS))
                    "Bluetooth Settings खोल दी हैं।"
                }

                q.contains("टॉर्च") || q.contains("flashlight") -> setFlashlight(q.contains("चालू") || q.contains("on"))

                q.contains("आवाज़ कम") || q.contains("वॉल्यूम कम") || q.contains("volume down") -> {
                    (getSystemService(AUDIO_SERVICE) as AudioManager).adjustVolume(AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
                    "आवाज़ कम कर दी है।"
                }
                q.contains("आवाज़ बढ़") || q.contains("वॉल्यूम बढ़") || q.contains("volume up") -> {
                    (getSystemService(AUDIO_SERVICE) as AudioManager).adjustVolume(AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
                    "आवाज़ बढ़ा दी है।"
                }
                q.contains("म्यूजिक रोक") || q.contains("गाना रोक") || q.contains("pause music") -> {
                    (getSystemService(AUDIO_SERVICE) as AudioManager).dispatchMediaKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_MEDIA_PAUSE))
                    (getSystemService(AUDIO_SERVICE) as AudioManager).dispatchMediaKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, android.view.KeyEvent.KEYCODE_MEDIA_PAUSE))
                    "मीडिया रोकने का कमांड भेज दिया है।"
                }
                q.contains("अलार्म") -> {
                    startActivity(Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS))
                    "Alarm ऐप खोल दिया है। समय बताकर नया अलार्म बनाने की सुविधा अगले चरण में जोड़ी जाएगी।"
                }
                q.contains("सेटिंग") || q.contains("settings") -> {
                    startActivity(Intent(android.provider.Settings.ACTION_SETTINGS))
                    "फोन की Settings खोल दी हैं।"
                }
                q.contains("खोलो") || q.contains("open ") || q.startsWith("खोल ") -> launchRequestedApp(q)
                else -> null
            }
        } catch (_: Exception) {
            "यह कमांड Android या इस फोन के सुरक्षा प्रतिबंधों के कारण पूरी नहीं हो सकी।"
        }
    }

    private fun setFlashlight(turnOn: Boolean): String {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.CAMERA), 4103)
            return "टॉर्च के लिए Camera अनुमति चाहिए। अनुमति देने के बाद कमांड दोबारा बोलें।"
        }
        val manager = getSystemService(CAMERA_SERVICE) as CameraManager
        val cameraId = manager.cameraIdList.firstOrNull { id ->
            manager.getCameraCharacteristics(id).get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        } ?: return "इस फोन में उपलब्ध टॉर्च नहीं मिली।"
        manager.setTorchMode(cameraId, turnOn)
        return if (turnOn) "टॉर्च चालू कर दी है।" else "टॉर्च बंद कर दी है।"
    }

    private fun launchRequestedApp(spoken: String): String {
        val cleaned = spoken.replace("खोलो", "").replace("खोल", "").replace("open", "").trim()
        if (cleaned.isBlank()) return "किस ऐप को खोलना है?"
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val matches = packageManager.queryIntentActivities(launcher, 0)
        val match = matches.firstOrNull { info ->
            val label = info.loadLabel(packageManager).toString().lowercase(Locale.ROOT)
            label.contains(cleaned) || cleaned.contains(label)
        } ?: return "इस नाम का इंस्टॉल ऐप नहीं मिला। ऐप का नाम साफ़ बोलें।"
        val launchIntent = packageManager.getLaunchIntentForPackage(match.activityInfo.packageName)
            ?: return "इस ऐप को Android से लॉन्च नहीं किया जा सकता।"
        startActivity(launchIntent)
        return "${match.loadLabel(packageManager)} खोल दिया है।"
    }

    override fun onDestroy() {
        speechRecognizer?.destroy()
        textToSpeech?.stop()
        textToSpeech?.shutdown()
        super.onDestroy()
    }

    private fun refresh() {
        list.removeAllViews()
        val entries = memory.all()
        if (entries.isEmpty()) {
            val empty = TextView(this).apply {
                text = "अभी मेमोरी खाली है। ऊपर लिखकर JARVIS को सिखाएँ।"
                setTextColor(Color.LTGRAY)
                setPadding(0, 8, 0, 8)
            }
            list.addView(empty)
            return
        }
        entries.forEach { item ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(14, 12, 14, 12)
                setBackgroundColor(Color.rgb(22, 36, 56))
            }
            val label = TextView(this).apply {
                text = "${item.category}  •  ${item.value}"
                textSize = 15f
                setTextColor(Color.WHITE)
            }
            card.addView(label, matchWrap())
            val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            val edit = Button(this).apply {
                text = "बदलें"
                setOnClickListener {
                    val box = EditText(this@MainActivity).apply { setText(item.value) }
                    android.app.AlertDialog.Builder(this@MainActivity)
                        .setTitle("मेमोरी अपडेट करें")
                        .setView(box)
                        .setPositiveButton("सेव करें") { _, _ ->
                            val newValue = box.text.toString().trim()
                            if (newValue.isNotEmpty()) {
                                memory.update(item.id, newValue)
                                refresh()
                            }
                        }
                        .setNegativeButton("रद्द", null).show()
                }
            }
            val delete = Button(this).apply {
                text = "डिलीट"
                setOnClickListener {
                    android.app.AlertDialog.Builder(this@MainActivity)
                        .setMessage("क्या यह मेमोरी हटानी है?")
                        .setPositiveButton("हटाएँ") { _, _ ->
                            memory.delete(item.id)
                            refresh()
                        }
                        .setNegativeButton("रद्द", null).show()
                }
            }
            actions.addView(edit)
            actions.addView(delete)
            card.addView(actions)
            list.addView(card, matchWrap().apply { bottomMargin = 9 })
        }
    }

    private fun matchWrap() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
    )
}
