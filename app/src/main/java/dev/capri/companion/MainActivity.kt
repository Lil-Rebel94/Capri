package dev.capri.companion

import android.app.Activity
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import java.text.DateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity(), TextToSpeech.OnInitListener {
    private lateinit var sampleText: TextView
    private lateinit var modeText: TextView
    private lateinit var speechStatus: TextView
    private lateinit var memoryInput: EditText
    private lateinit var memoryHistory: TextView
    private var speech: TextToSpeech? = null
    private var speechReady = false
    private var selectedMode = ActingMode.GLEEFUL_MISCHIEF
    private var selectedProfanityStyle = ProfanityStyle.NATURAL
    private lateinit var profanityStatus: TextView

    private val memory by lazy { getSharedPreferences(MEMORY_PREFS, MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        selectedMode = runCatching {
            ActingMode.valueOf(getPreferences(MODE_PRIVATE).getString(KEY_MODE, null) ?: "")
        }.getOrDefault(ActingMode.GLEEFUL_MISCHIEF)
        selectedProfanityStyle = runCatching {
            ProfanityStyle.valueOf(getPreferences(MODE_PRIVATE).getString(KEY_PROFANITY, null) ?: "")
        }.getOrDefault(ProfanityStyle.NATURAL)

        val padding = (20 * resources.displayMetrics.density).toInt()
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(padding, padding, padding, padding)
        }
        content.addView(TextView(this).apply {
            text = "CAPRI"; textSize = 32f; letterSpacing = 0.16f
        })
        content.addView(TextView(this).apply {
            text = "A mischievous companion in progress."
            textSize = 16f; setPadding(0, padding / 2, 0, padding)
        })
        modeText = TextView(this).apply { textSize = 18f }
        sampleText = TextView(this).apply {
            textSize = 20f; setPadding(0, padding, 0, padding)
        }
        speechStatus = TextView(this).apply {
            text = "Preparing your device's speech engine…"; textSize = 14f
        }
        content.addView(modeText)
        content.addView(sampleText)
        content.addView(speechStatus)
        content.addView(TextView(this).apply {
            text = "LANGUAGE STYLE"; textSize = 20f
            setPadding(0, padding, 0, padding / 2)
        })
        profanityStatus = TextView(this).apply { textSize = 14f; setPadding(0, 0, 0, padding / 2) }
        content.addView(profanityStatus)
        ProfanityStyle.entries.forEach { style ->
            content.addView(Button(this).apply {
                text = "${style.label} — ${style.description}"
                setOnClickListener { showProfanityStyle(style) }
            }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        ActingMode.entries.forEach { mode ->
            content.addView(Button(this).apply {
                text = mode.label
                setOnClickListener { showMode(mode) }
            }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        content.addView(Button(this).apply {
            text = "Speak preview"
            setOnClickListener { speakSelectedMode() }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        content.addView(Button(this).apply {
            text = "Stop speaking"
            setOnClickListener { speech?.stop() }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)

        content.addView(TextView(this).apply {
            text = "LOCAL MEMORY"; textSize = 20f
            setPadding(0, padding, 0, padding / 2)
        })
        content.addView(TextView(this).apply {
            text = "Save a note for Capri. Notes stay on this device; this is explicit memory, not automatic learning."
            textSize = 14f
        })
        memoryInput = EditText(this).apply {
            hint = "A preference, reminder, or useful detail…"
            minLines = 2; gravity = Gravity.TOP
        }
        content.addView(memoryInput, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        content.addView(Button(this).apply {
            text = "Remember note"
            setOnClickListener { saveMemoryNote() }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        content.addView(Button(this).apply {
            text = "Clear all local memories"
            setOnClickListener {
                memory.edit().remove(KEY_MEMORIES).apply()
                refreshMemoryHistory()
            }
        }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        memoryHistory = TextView(this).apply { textSize = 15f; setPadding(0, padding, 0, padding) }
        content.addView(memoryHistory)

        setContentView(ScrollView(this).apply { addView(content) })
        showMode(selectedMode)
        showProfanityStyle(selectedProfanityStyle)
        refreshMemoryHistory()
        speech = TextToSpeech(this, this)
    }

    override fun onInit(status: Int) {
        val engine = speech
        if (status == TextToSpeech.SUCCESS && engine != null) {
            val languageResult = engine.setLanguage(Locale.getDefault())
            speechReady = languageResult != TextToSpeech.LANG_MISSING_DATA &&
                languageResult != TextToSpeech.LANG_NOT_SUPPORTED
            speechStatus.text = if (speechReady) {
                "Device speech is ready. Voice and accent depend on your installed TTS engine."
            } else {
                "No supported voice for the device language. Install a compatible TTS voice in Android settings."
            }
        } else {
            speechReady = false
            speechStatus.text = "Speech engine unavailable. Acting modes still work as text."
        }
    }

    private fun showMode(mode: ActingMode) {
        selectedMode = mode
        getPreferences(MODE_PRIVATE).edit().putString(KEY_MODE, mode.name).apply()
        modeText.text = mode.label + "\n" + mode.direction
        sampleText.text = "“${CapriPersonality.sample(mode, selectedProfanityStyle)}”"
    }

    private fun showProfanityStyle(style: ProfanityStyle) {
        selectedProfanityStyle = style
        getPreferences(MODE_PRIVATE).edit().putString(KEY_PROFANITY, style.name).apply()
        profanityStatus.text = "Selected: ${style.label}. ${style.description}. This changes the sample now and is saved for future brain integration."
        sampleText.text = "“${CapriPersonality.sample(selectedMode, selectedProfanityStyle)}”"
    }

    private fun speakSelectedMode() {
        val engine = speech
        if (!speechReady || engine == null) {
            speechStatus.text = "Speech is not ready yet. Check Android Text-to-speech settings."
            return
        }
        engine.speak(CapriPersonality.sample(selectedMode, selectedProfanityStyle), TextToSpeech.QUEUE_FLUSH, null, "capri-preview")
    }

    private fun saveMemoryNote() {
        val note = memoryInput.text.toString().trim()
        if (note.isEmpty()) {
            memoryHistory.text = "Write a note first. Nothing was saved."
            return
        }
        val existing = readMemories()
        existing.put(JSONObject().put("text", note).put("createdAt", System.currentTimeMillis()))
        while (existing.length() > MAX_MEMORIES) existing.remove(0)
        memory.edit().putString(KEY_MEMORIES, existing.toString()).apply()
        memoryInput.text.clear()
        refreshMemoryHistory()
    }

    private fun readMemories(): JSONArray = runCatching {
        JSONArray(memory.getString(KEY_MEMORIES, "[]"))
    }.getOrDefault(JSONArray())

    private fun refreshMemoryHistory() {
        val memories = readMemories()
        if (memories.length() == 0) {
            memoryHistory.text = "No saved memories yet."
            return
        }
        val formatter = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
        memoryHistory.text = (0 until memories.length()).mapNotNull { index ->
            runCatching {
                val item = memories.getJSONObject(index)
                val time = formatter.format(Date(item.optLong("createdAt")))
                "$time\n• ${item.optString("text")} "
            }.getOrNull()
        }.reversed().joinToString("\n\n")
    }

    override fun onDestroy() {
        speech?.stop()
        speech?.shutdown()
        speech = null
        super.onDestroy()
    }

    private companion object {
        const val KEY_MODE = "selected_acting_mode"
        const val KEY_PROFANITY = "selected_profanity_style"
        const val MEMORY_PREFS = "capri_local_memory"
        const val KEY_MEMORIES = "explicit_notes"
        const val MAX_MEMORIES = 50
    }
}
