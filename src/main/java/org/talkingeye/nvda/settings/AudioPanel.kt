package org.talkingeye.nvda.settings

import android.content.Context
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import org.talkingeye.nvda.R

/**
 * NVDA's Audio settings panel, bound to the [audio] section of NVDA's configSpec.
 *
 * NVDA's output device, sound split and WASAPI options are desktop audio APIs with no
 * Android counterpart; sound volume, sound volume follows voice, audio ducking mode and
 * the audio awake time are real NVDA config values and are kept in the same section, so
 * the port's own sound output reads them from the same place.
 */
object AudioPanel {

    private val duckingValues = listOf(0, 1, 2)

    fun createView(context: Context, draft: SettingsDraft): View {
        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }

        val soundVolumeLabel = context.getString(R.string.nvda_audio_sound_volume).trimEnd().removeSuffix(":")
        column.addView(
            SettingsControls.sliderRow(
                context,
                soundVolumeLabel,
                draft.getInt("soundVolume", 100).coerceIn(0, 100),
                0,
                100,
            ) { draft.set("soundVolume", it) },
        )

        column.addView(
            SettingsControls.switchRow(
                context,
                context.getString(R.string.nvda_audio_follows_voice),
                draft.getBoolean("soundVolumeFollowsVoice", false),
            ) { draft.set("soundVolumeFollowsVoice", it) },
        )

        val duckingLabels = listOf(
            context.getString(R.string.nvda_audio_ducking_off),
            context.getString(R.string.nvda_audio_ducking_when_speaking),
            context.getString(R.string.nvda_audio_ducking_always),
        )
        val duckingLabel = context.getString(R.string.nvda_audio_ducking).trimEnd().removeSuffix(":")
        val currentMode = draft.getInt("audioDuckingMode", 0)
        var duckingSelected = duckingValues.indexOf(currentMode).let { if (it < 0) 0 else it }
        lateinit var duckingButton: Button
        duckingButton = SettingsControls.choiceRow(
            context,
            duckingLabel,
            duckingLabels[duckingSelected],
            duckingLabels,
            duckingSelected,
        ) { which ->
            duckingSelected = which
            draft.set("audioDuckingMode", duckingValues[which])
            SettingsControls.updateChoice(duckingButton, duckingLabel, duckingLabels[which])
        }
        column.addView(duckingButton)

        val awakeLabel = context.getString(R.string.nvda_audio_awake_time).trimEnd().removeSuffix(":")
        column.addView(
            SettingsControls.numericRow(
                context,
                awakeLabel,
                draft.getInt("audioAwakeTime", 30).coerceIn(0, 3600),
                0,
                3600,
            ) { draft.set("audioAwakeTime", it) },
        )

        return column
    }
}
