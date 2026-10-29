package dev.capri.companion

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var sampleText: TextView
    private lateinit var modeText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
            text = "Your mischievous companion. Early prototype."
            textSize = 16f; setPadding(0, padding / 2, 0, padding)
        })
        modeText = TextView(this).apply { textSize = 18f }
        sampleText = TextView(this).apply {
            textSize = 20f; setPadding(0, padding, 0, padding)
        }
        content.addView(modeText)
        content.addView(sampleText)
        ActingMode.entries.forEach { mode ->
            content.addView(Button(this).apply {
                text = mode.label
                setOnClickListener { showMode(mode) }
            }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        setContentView(ScrollView(this).apply { addView(content) })
        showMode(ActingMode.GLEEFUL_MISCHIEF)
    }

    private fun showMode(mode: ActingMode) {
        modeText.text = mode.label + "\n" + mode.direction
        sampleText.text = "“${CapriPersonality.sample(mode)}”"
    }
}
