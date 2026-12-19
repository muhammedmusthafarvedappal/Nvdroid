package org.talkingeye.nvda.settings

import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.LinearLayout
import org.talkingeye.nvda.LanguageActivity
import org.talkingeye.nvda.LanguagePrefs
import org.talkingeye.nvda.R

/**
 * NVDA's General settings panel, as far as Android carries it: the language.
 *
 * NVDA's other General items (save configuration on exit, update checks) have no counterpart on
 * Android, where settings are saved as they are applied and updates come from the app store.
 * The language row opens the language picker: English (default), Arabic, Malayalam, Odia,
 * Russian, Persian and Ukrainian.
 */
object GeneralPanel {

    fun createView(context: Context, draft: SettingsDraft): View {
        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }

        val current = LanguagePrefs.current(context)
        val label = context.getString(R.string.nvda_general_language)
        val value = LanguagePrefs.label(context, current)
        val button = SettingsControls.actionButton(context, label + " " + value) {
            val intent = Intent(context, LanguageActivity::class.java)
            if (context !is android.app.Activity) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
        column.addView(button)
        column.addView(SettingsControls.paragraph(context, context.getString(R.string.nvda_general_language_hint)))
        return column
    }
}
