package org.talkingeye.nvda.settings

import android.content.Context
import android.view.View
import android.widget.LinearLayout
import org.talkingeye.nvda.R

/**
 * NVDA's Browse Mode settings panel, bound to the [virtualBuffers] section of NVDA's configSpec.
 *
 * The labels are NVDA's own English source strings. Every control writes the [SettingsDraft]
 * only; Apply and OK write the values through the reader, and the accessibility service reads
 * them from the same NVDA config when it speaks.
 */
object BrowseModePanel {

    /** NVDA's limit for the maximum line length: 0 means no limit, up to 10000. */
    private const val MAX_LINE_MIN = 0
    private const val MAX_LINE_MAX = 10000

    fun createView(context: Context, draft: SettingsDraft): View {
        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }

        fun add(view: View) {
            column.addView(view)
        }

        val maxLabel = context.getString(R.string.nvda_browse_max_line_length).trimEnd().removeSuffix(":")
        add(
            SettingsControls.numericRow(
                context,
                maxLabel,
                draft.getInt("maxLineLength", 100).coerceIn(MAX_LINE_MIN, MAX_LINE_MAX),
                MAX_LINE_MIN,
                MAX_LINE_MAX,
            ) { draft.set("maxLineLength", it) },
        )

        add(
            SettingsControls.switchRow(
                context,
                context.getString(R.string.nvda_browse_use_screen_layout),
                draft.getBoolean("useScreenLayout", true),
            ) { draft.set("useScreenLayout", it) },
        )
        add(
            SettingsControls.switchRow(
                context,
                context.getString(R.string.nvda_browse_report_layout_tables),
                draft.getBoolean("reportLayoutTables", false),
            ) { draft.set("reportLayoutTables", it) },
        )
        add(
            SettingsControls.switchRow(
                context,
                context.getString(R.string.nvda_browse_auto_say_all),
                draft.getBoolean("autoSayAllOnPageLoad", true),
            ) { draft.set("autoSayAllOnPageLoad", it) },
        )
        add(
            SettingsControls.switchRow(
                context,
                context.getString(R.string.nvda_browse_auto_focus_focus_changes),
                draft.getBoolean("autoPassThroughOnFocusChange", true),
            ) { draft.set("autoPassThroughOnFocusChange", it) },
        )
        add(
            SettingsControls.switchRow(
                context,
                context.getString(R.string.nvda_browse_auto_focus_caret_move),
                draft.getBoolean("autoPassThroughOnCaretMove", false),
            ) { draft.set("autoPassThroughOnCaretMove", it) },
        )
        add(
            SettingsControls.switchRow(
                context,
                context.getString(R.string.nvda_browse_audio_indication),
                draft.getBoolean("passThroughAudioIndication", true),
            ) { draft.set("passThroughAudioIndication", it) },
        )
        add(
            SettingsControls.switchRow(
                context,
                context.getString(R.string.nvda_browse_trap_gestures),
                draft.getBoolean("trapNonCommandGestures", true),
            ) { draft.set("trapNonCommandGestures", it) },
        )
        add(
            SettingsControls.switchRow(
                context,
                context.getString(R.string.nvda_browse_enable_on_load),
                draft.getBoolean("enableOnPageLoad", true),
            ) { draft.set("enableOnPageLoad", it) },
        )

        return column
    }
}
