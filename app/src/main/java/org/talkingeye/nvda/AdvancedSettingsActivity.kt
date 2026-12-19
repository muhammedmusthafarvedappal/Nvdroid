package org.talkingeye.nvda

import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.appcompat.app.AppCompatActivity
import org.talkingeye.nvda.settings.SettingsControls

/**
 * The Advanced settings screen: vibration feedback, startup sound and the extra features of
 * NV Droid that are not part of NVDA's own settings window. Every row applies immediately.
 */
class AdvancedSettingsActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        LanguagePrefs.syncOnCreate(this)
        title = getString(R.string.advanced_title)

        val pad = SettingsControls.dp(this, 16)
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }

        column.addView(SettingsControls.paragraph(this, getString(R.string.advanced_note)))
        column.addView(SettingsControls.sectionHeader(this, getString(R.string.advanced_section_feedback)))

        column.addView(
            SettingsControls.switchRow(
                this,
                getString(R.string.advanced_vibration),
                AdvancedPrefs.vibration(this),
            ) { AdvancedPrefs.setVibration(this, it) },
        )
        column.addView(
            SettingsControls.switchRow(
                this,
                getString(R.string.advanced_explore_vibration),
                AdvancedPrefs.exploreVibration(this),
            ) { AdvancedPrefs.setExploreVibration(this, it) },
        )
        column.addView(
            SettingsControls.switchRow(
                this,
                getString(R.string.advanced_screen_vibration),
                AdvancedPrefs.screenChangeVibration(this),
            ) { AdvancedPrefs.setScreenChangeVibration(this, it) },
        )

        val strengthLabels = listOf(
            getString(R.string.advanced_strength_short),
            getString(R.string.advanced_strength_medium),
            getString(R.string.advanced_strength_long),
        )
        val strengthValues = listOf(
            AdvancedPrefs.STRENGTH_SHORT,
            AdvancedPrefs.STRENGTH_MEDIUM,
            AdvancedPrefs.STRENGTH_LONG,
        )
        val strengthLabel = getString(R.string.advanced_strength)
        var selected = strengthValues.indexOf(AdvancedPrefs.strength(this)).let { if (it < 0) 0 else it }
        lateinit var strengthButton: Button
        strengthButton = SettingsControls.choiceRow(
            this,
            strengthLabel,
            strengthLabels[selected],
            strengthLabels,
            selected,
        ) { which ->
            selected = which
            AdvancedPrefs.setStrength(this, strengthValues[which])
            SettingsControls.updateChoice(strengthButton, strengthLabel, strengthLabels[which])
        }
        column.addView(strengthButton)

        column.addView(SettingsControls.sectionHeader(this, getString(R.string.advanced_section_startup)))
        column.addView(
            SettingsControls.switchRow(
                this,
                getString(R.string.advanced_startup_sound),
                AdvancedPrefs.startupSound(this),
            ) { AdvancedPrefs.setStartupSound(this, it) },
        )
        column.addView(
            SettingsControls.switchRow(
                this,
                getString(R.string.advanced_startup_vibration),
                AdvancedPrefs.startupVibration(this),
            ) { AdvancedPrefs.setStartupVibration(this, it) },
        )
        column.addView(
            SettingsControls.switchRow(
                this,
                getString(R.string.advanced_exit_sound),
                AdvancedPrefs.exitSound(this),
            ) { AdvancedPrefs.setExitSound(this, it) },
        )

        column.addView(
            SettingsControls.actionButton(this, getString(R.string.settings_close)) { finish() },
        )

        setContentView(ScrollView(this).apply { addView(column) })
    }
}
