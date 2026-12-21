package org.talkingeye.nvda

import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import org.talkingeye.nvda.settings.SettingsControls

/**
 * The language picker: every language NVDA supports, with English first as the default.
 *
 * Each row says the language in its own script and its English name. Choosing one applies it at
 * once to the whole app (resources, port strings and speech) and the screen rebuilds in the new
 * language.
 */
class LanguageActivity : AppCompatActivity() {

    private lateinit var column: LinearLayout
    private lateinit var note: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        LanguagePrefs.syncOnCreate(this)
        title = getString(R.string.language_title)

        val pad = SettingsControls.dp(this, 16)
        column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }
        // Back at the top, before the note and the language list.
        column.addView(SettingsControls.actionButton(this, getString(R.string.settings_close)) { finish() })
        note = SettingsControls.paragraph(this, getString(R.string.language_note))
        column.addView(note)
        buildRows()
        setContentView(ScrollView(this).apply { addView(column) })
    }

    private fun buildRows() {
        // Remove every row after the back button and note so a rebuild leaves one set of rows.
        while (column.childCount > 2) column.removeViewAt(column.childCount - 1)
        val current = LanguagePrefs.current(this)
        for (language in LanguagePrefs.languages) {
            val label = LanguagePrefs.label(this, language.code)
            val selected = language.code == current
            val row = Button(this).apply {
                text = if (selected) {
                    label + getString(R.string.language_current_suffix)
                } else {
                    label
                }
                textSize = 18f
                isFocusable = true
                isSelected = selected
                contentDescription = text
                setOnClickListener { choose(language.code) }
            }
            column.addView(row)
        }
    }

    private fun choose(code: String) {
        if (LanguagePrefs.current(this) == code) return
        LanguagePrefs.apply(this, code)
        // AppCompat recreates the activity when the locale changes. If it did not (older
        // platform), update the screen in place so the selection is visible right away.
        title = getString(R.string.language_title)
        note.text = getString(R.string.language_note)
        buildRows()
        column.requestFocus()
        column.sendAccessibilityEvent(AccessibilityEvent.TYPE_VIEW_FOCUSED)
    }
}
