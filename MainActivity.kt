package com.example.wyra

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.widget.Button
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.Locale

class MainActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    private lateinit var wyraOrb: WyraOrbView
    private lateinit var statusText: TextView
    private lateinit var listenBtn: Button
    private lateinit var screenShareBtn: Button
    private lateinit var accessibilityBtn: Button

    private lateinit var speechRecognizer: SpeechRecognizer
    private lateinit var tts: TextToSpeech

    private var isWaitingForCommand = false
    private val uiScope = CoroutineScope(Dispatchers.Main + Job())

    private val screenCaptureLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            val serviceIntent = Intent(this, WyraScreenService::class.java).apply {
                putExtra(WyraScreenService.EXTRA_RESULT_CODE, result.resultCode)
                putExtra(WyraScreenService.EXTRA_DATA, result.data)
            }
            ContextCompat.startForegroundService(this, serviceIntent)
            speakAndUpdate("Screen share enable ayyindi. 'Diniki answer cheppu' ani adagandi.")
        } else {
            speakAndUpdate("Screen share permission cancel ayyindi.")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        wyraOrb = findViewById(R.id.wyraOrb)
        statusText = findViewById(R.id.statusText)
        listenBtn = findViewById(R.id.listenBtn)
        screenShareBtn = findViewById(R.id.screenShareBtn)
        accessibilityBtn = findViewById(R.id.accessibilityBtn)

        tts = TextToSpeech(this, this)
        requestBasicPermissions()
        setupSpeechRecognizer()

        listenBtn.setOnClickListener { startListening() }
        screenShareBtn.setOnClickListener { requestScreenShare() }
        accessibilityBtn.setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts.language = Locale("en", "IN")
            wyraOrb.setState(WyraOrbView.OrbState.IDLE)
            speakAndUpdate("Hi! Nenu Wyra. 'Hello wyra' ani cheppi start cheyyandi.")
        }
    }

    private fun requestBasicPermissions() {
        val perms = arrayOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.CALL_PHONE,
            Manifest.permission.READ_CONTACTS
        )
        val missing = perms.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) {
            requestPermissions(missing.toTypedArray(), 301)
        }
    }

    private fun requestScreenShare() {
        val mpManager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        screenCaptureLauncher.launch(mpManager.createScreenCaptureIntent())
    }

    private fun setupSpeechRecognizer() {
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this)
        speechRecognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                wyraOrb.setState(WyraOrbView.OrbState.LISTENING)
                statusText.text = if (isWaitingForCommand) {
                    "Wyra active undi! Command cheppandi..."
                } else {
                    "'Hello wyra' ani cheppandi..."
                }
            }

            override fun onResults(results: Bundle?) {
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val spoken = matches?.firstOrNull()?.lowercase(Locale.ROOT).orEmpty()
                handleSpokenText(spoken)
            }

            override fun onError(error: Int) {
                wyraOrb.setState(WyraOrbView.OrbState.IDLE)
                statusText.text = "Malli try cheyyandi (Code: $error)"
            }

            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
    }

    private fun startListening() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
        }
        speechRecognizer.startListening(intent)
    }

    private fun handleSpokenText(spoken: String) {
        if (spoken.isBlank()) {
            wyraOrb.setState(WyraOrbView.OrbState.IDLE)
            return
        }

        if (!isWaitingForCommand) {
            if (spoken.contains("hello wyra") || spoken.contains("hey wyra") || spoken.contains("wyra")) {
                isWaitingForCommand = true
                speakAndUpdate("Yes, cheppandi! Em cheyyali?")
                startListening()
            } else {
                wyraOrb.setState(WyraOrbView.OrbState.IDLE)
            }
            return
        }

        isWaitingForCommand = false
        executeCommand(spoken)
    }

    private fun executeCommand(command: String) {
        when {
            command.contains("diniki answer cheppu") || command.contains("answer cheppu") -> {
                wyraOrb.setState(WyraOrbView.OrbState.THINKING)
                statusText.text = "Screen chusi answer prepare chesthunnanu..."
                uiScope.launch {
                    val answer = WyraAiClient.answerFromScreen(WyraScreenService.latestFrame, command)
                    speakAndUpdate(answer)
                }
            }

            command.contains("scroll up") || command.contains("up scroll") -> {
                WyraAccessibilityService.instance?.scrollVertical(down = false)
                speakAndUpdate("Paiki scroll chesthunnanu.")
            }

            command.contains("scroll") || command.contains("reel") -> {
                WyraAccessibilityService.instance?.scrollVertical(down = true)
                speakAndUpdate("Reels scroll chesthunnanu.")
            }

            command.startsWith("type ") -> {
                val msg = command.removePrefix("type ").trim()
                val ok = WyraAccessibilityService.instance?.typeInFocusedField(msg) == true
                if (ok) {
                    speakAndUpdate("\"$msg\" type chesanu.")
                } else {
                    speakAndUpdate("Message box open chesi Accessibility permission enable cheyyandi.")
                }
            }

            command.contains("map") || command.contains("maps") -> {
                speakAndUpdate("Maps open chesthunnanu.")
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=")))
            }

            command.contains("spotify") -> {
                launchAppByPackageOrName("com.spotify.music", "Spotify")
            }

            command.startsWith("call ") -> {
                val target = command.removePrefix("call ").trim()
                val phone = findPhoneNumber(target) ?: target.replace(Regex("[^0-9+]"), "")
                if (phone.isNotEmpty() && ContextCompat.checkSelfPermission(this, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED) {
                    speakAndUpdate("$target ki call chesthunnanu.")
                    startActivity(Intent(Intent.ACTION_CALL, Uri.parse("tel:$phone")))
                } else {
                    speakAndUpdate("$target contact dorakaledu leda call permission ledu.")
                }
            }

            command.startsWith("open ") -> {
                val appName = command.removePrefix("open ").trim()
                launchAppByName(appName)
            }

            else -> {
                wyraOrb.setState(WyraOrbView.OrbState.THINKING)
                statusText.text = "Doubt ki answer vetukuthunnanu..."
                uiScope.launch {
                    val reply = WyraAiClient.askTenglishDoubt(command)
                    speakAndUpdate(reply)
                }
            }
        }
    }

    private fun launchAppByPackageOrName(pkg: String, displayName: String) {
        val intent = packageManager.getLaunchIntentForPackage(pkg)
        if (intent != null) {
            speakAndUpdate("$displayName open chesthunnanu.")
            startActivity(intent)
        } else {
            launchAppByName(displayName)
        }
    }

    private fun launchAppByName(name: String) {
        val query = name.lowercase(Locale.ROOT)
        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val apps = packageManager.queryIntentActivities(mainIntent, 0)
        val match = apps.firstOrNull {
            it.loadLabel(packageManager).toString().lowercase(Locale.ROOT).contains(query)
        }
        if (match != null) {
            val label = match.loadLabel(packageManager).toString()
            speakAndUpdate("$label open chesthunnanu.")
            val launch = packageManager.getLaunchIntentForPackage(match.activityInfo.packageName)
            if (launch != null) startActivity(launch)
        } else {
            speakAndUpdate("$name app phone lo kanipinchaledu.")
        }
    }

    private fun findPhoneNumber(nameQuery: String): String? {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            return null
        }
        val cursor = contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            ),
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?",
            arrayOf("%$nameQuery%"),
            null
        )
        cursor?.use {
            if (it.moveToFirst()) {
                return it.getString(1)
            }
        }
        return null
    }

    private fun speakAndUpdate(message: String) {
        wyraOrb.setState(WyraOrbView.OrbState.SPEAKING)
        statusText.text = "Wyra: $message"
        tts.speak(message, TextToSpeech.QUEUE_FLUSH, null, "wyra_reply")
    }

    override fun onDestroy() {
        speechRecognizer.destroy()
        tts.stop()
        tts.shutdown()
        super.onDestroy()
    }
}
