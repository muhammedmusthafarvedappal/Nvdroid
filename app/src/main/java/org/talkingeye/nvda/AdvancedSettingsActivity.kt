package org.talkingeye.nvda

import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import org.talkingeye.nvda.settings.SettingsControls

/**
 * The Advanced settings screen: vibration, sounds, shortcuts, input and phone control extras of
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

        // Back stays at the top of every screen, where a sighted user expects it.
        column.addView(SettingsControls.actionButton(this, getString(R.string.settings_close)) { finish() })
        column.addView(SettingsControls.paragraph(this, getString(R.string.advanced_note)))

        // Touch feedback: one master vibration switch.
        column.addView(SettingsControls.sectionHeader(this, getString(R.string.advanced_section_feedback)))
        column.addView(
            SettingsControls.switchRow(
                this,
                getString(R.string.advanced_vibration),
                AdvancedPrefs.vibration(this),
            ) { AdvancedPrefs.setVibration(this, it) },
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
        var strengthSelected = strengthValues.indexOf(AdvancedPrefs.strength(this)).let { if (it < 0) 0 else it }
        lateinit var strengthButton: Button
        strengthButton = SettingsControls.choiceRow(
            this,
            strengthLabel,
            strengthLabels[strengthSelected],
            strengthLabels,
            strengthSelected,
        ) { which ->
            strengthSelected = which
            AdvancedPrefs.setStrength(this, strengthValues[which])
            SettingsControls.updateChoice(strengthButton, strengthLabel, strengthLabels[which])
        }
        column.addView(strengthButton)

        // Sounds: the bundled cartoon sound scheme, plus the start and exit earcons.
        column.addView(SettingsControls.sectionHeader(this, getString(R.string.advanced_section_sounds)))
        column.addView(
            SettingsControls.switchRow(
                this,
                getString(R.string.advanced_sound_schemes),
                AdvancedPrefs.soundSchemes(this),
            ) { AdvancedPrefs.setSoundSchemes(this, it) },
        )
        column.addView(SettingsControls.paragraph(this, getString(R.string.advanced_sound_schemes_note)))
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
                getString(R.string.advanced_exit_sound),
                AdvancedPrefs.exitSound(this),
            ) { AdvancedPrefs.setExitSound(this, it) },
        )

        // Shortcuts and input: volume keys, usage hints and keyboard tap mode.
        column.addView(SettingsControls.sectionHeader(this, getString(R.string.advanced_section_shortcuts)))
        column.addView(
            SettingsControls.switchRow(
                this,
                getString(R.string.advanced_volume_shortcuts),
                AdvancedPrefs.volumeKeyShortcuts(this),
            ) { AdvancedPrefs.setVolumeKeyShortcuts(this, it) },
        )
        val volumeLabels = listOf(
            getString(R.string.advanced_volume_increase),
            getString(R.string.advanced_volume_decrease),
            getString(R.string.advanced_volume_next),
            getString(R.string.advanced_volume_previous),
            getString(R.string.advanced_volume_read_top),
            getString(R.string.advanced_volume_pause),
        )
        val volumeValues = AdvancedPrefs.VOLUME_ACTIONS
        addVolumeChoice(
            column,
            getString(R.string.advanced_volume_up),
            volumeValues.indexOf(AdvancedPrefs.volumeUpAction(this)).let { if (it < 0) 0 else it },
            volumeLabels,
            volumeValues,
        ) { AdvancedPrefs.setVolumeUpAction(this, it) }
        addVolumeChoice(
            column,
            getString(R.string.advanced_volume_down),
            volumeValues.indexOf(AdvancedPrefs.volumeDownAction(this)).let { if (it < 0) 1 else it },
            volumeLabels,
            volumeValues,
        ) { AdvancedPrefs.setVolumeDownAction(this, it) }

        column.addView(
            SettingsControls.switchRow(
                this,
                getString(R.string.advanced_speak_hints),
                AdvancedPrefs.speakHints(this),
            ) { AdvancedPrefs.setSpeakHints(this, it) },
        )
        column.addView(SettingsControls.paragraph(this, getString(R.string.advanced_speak_hints_note)))

        val tapLabels = listOf(
            getString(R.string.advanced_tap_single),
            getString(R.string.advanced_tap_double),
        )
        val tapValues = listOf(AdvancedPrefs.TAP_SINGLE, AdvancedPrefs.TAP_DOUBLE)
        val tapLabel = getString(R.string.advanced_keyboard_tap)
        var tapSelected = tapValues.indexOf(AdvancedPrefs.keyboardTapMode(this)).let { if (it < 0) 0 else it }
        lateinit var tapButton: Button
        tapButton = SettingsControls.choiceRow(
            this,
            tapLabel,
            tapLabels[tapSelected],
            tapLabels,
            tapSelected,
        ) { which ->
            tapSelected = which
            AdvancedPrefs.setKeyboardTapMode(this, tapValues[which])
            SettingsControls.updateChoice(tapButton, tapLabel, tapLabels[which])
        }
        column.addView(tapButton)

        // Voice messages: stop a recording without touching Send or Pause.
        column.addView(SettingsControls.sectionHeader(this, getString(R.string.advanced_section_controls)))
        column.addView(
            SettingsControls.actionButton(this, getString(R.string.advanced_stop_recording)) {
                if (!ReaderBridge.stopRecording()) {
                    Toast.makeText(this, R.string.advanced_stop_recording_unavailable, Toast.LENGTH_SHORT).show()
                }
            },
        )
        column.addView(SettingsControls.paragraph(this, getString(R.string.advanced_stop_recording_note)))

        setContentView(ScrollView(this).apply { addView(column) })
    }

    private fun addVolumeChoice(
        column: LinearLayout,
        label: String,
        initial: Int,
        labels: List<String>,
        values: List<String>,
        onChosen: (String) -> Unit,
    ) {
        var selected = initial
        lateinit var button: Button
        button = SettingsControls.choiceRow(
            this,
            label,
            labels[selected],
            labels,
            selected,
        ) { which ->
            selected = which
            onChosen(values[which])
            SettingsControls.updateChoice(button, label, labels[which])
        }
        column.addView(button)
    }
}
