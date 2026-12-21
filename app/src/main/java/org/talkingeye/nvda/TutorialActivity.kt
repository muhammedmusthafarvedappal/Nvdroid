package org.talkingeye.nvda

import android.os.Bundle
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import org.talkingeye.nvda.settings.SettingsControls

/** A step-by-step text tutorial. Each step is its own focusable paragraph. */
class TutorialActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        LanguagePrefs.syncOnCreate(this)
        title = getString(R.string.tutorial_title)

        val pad = SettingsControls.dp(this, 16)
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }

        column.addView(
            SettingsControls.actionButton(this, getString(R.string.settings_close)) { finish() },
        )
        column.addView(
            TextView(this).apply {
                text = getString(R.string.tutorial_title)
                textSize = 26f
                isFocusable = true
                setPadding(0, SettingsControls.dp(this@TutorialActivity, 8), 0, SettingsControls.dp(this@TutorialActivity, 8))
            },
        )
        column.addView(SettingsControls.paragraph(this, getString(R.string.tutorial_intro)))

        val steps = resources.getStringArray(R.array.tutorial_steps)
        steps.forEachIndexed { index, step ->
            val title = TextView(this).apply {
                text = getString(R.string.tutorial_step, index + 1)
                textSize = 20f
                isFocusable = true
                setPadding(0, SettingsControls.dp(this@TutorialActivity, 12), 0, SettingsControls.dp(this@TutorialActivity, 2))
            }
            val body = TextView(this).apply {
                text = step
                textSize = 18f
                isFocusable = true
                setPadding(0, 0, 0, SettingsControls.dp(this@TutorialActivity, 8))
            }
            column.addView(title)
            column.addView(body)
        }

        setContentView(ScrollView(this).apply { addView(column) })
    }
}
