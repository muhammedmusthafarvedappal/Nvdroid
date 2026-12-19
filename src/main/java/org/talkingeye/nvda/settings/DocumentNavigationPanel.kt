package org.talkingeye.nvda.settings

import android.content.Context
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import org.talkingeye.nvda.R

/**
 * NVDA's Document Navigation settings panel: paragraph style and word segmentation standard.
 *
 * Both options are NVDA feature flags in config/documents/__init__.py: ParagraphNavigationFlag
 * with Application, Single line break and Multi line break (plus Default, which stands for the
 * application), and WordNavigationUnitFlag with Default, Automatic, Chinese, Unicode (ICU) and
 * Legacy (Uniscribe). The values written to the reader are the flag names NVDA's configSpec
 * stores. The review cursor and the paragraph helper in the Python port read the same keys.
 */
object DocumentNavigationPanel {

    private val paragraphValues = listOf(
        "default",
        "application",
        "single_line_break",
        "multi_line_break",
    )

    private val wordValues = listOf(
        "default",
        "auto",
        "chinese",
        "icu",
        "uniscribe",
    )

    fun createView(context: Context, draft: SettingsDraft): View {
        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }

        val paragraphLabels = listOf(
            context.getString(R.string.nvda_option_default),
            context.getString(R.string.nvda_docnav_paragraph_application),
            context.getString(R.string.nvda_docnav_paragraph_single_line),
            context.getString(R.string.nvda_docnav_paragraph_multi_line),
        )
        val paragraphLabel = context.getString(R.string.nvda_docnav_paragraph_style).trimEnd().removeSuffix(":")
        var paragraphSelected = paragraphValues.indexOf(draft.getString("paragraphStyle", "default"))
            .let { if (it < 0) 0 else it }
        lateinit var paragraphButton: Button
        paragraphButton = SettingsControls.choiceRow(
            context,
            paragraphLabel,
            paragraphLabels[paragraphSelected],
            paragraphLabels,
            paragraphSelected,
        ) { which ->
            paragraphSelected = which
            draft.set("paragraphStyle", paragraphValues[which])
            SettingsControls.updateChoice(paragraphButton, paragraphLabel, paragraphLabels[which])
        }
        column.addView(paragraphButton)

        val wordLabels = listOf(
            context.getString(R.string.nvda_docnav_word_default),
            context.getString(R.string.nvda_docnav_word_auto),
            context.getString(R.string.nvda_docnav_word_chinese),
            context.getString(R.string.nvda_docnav_word_icu),
            context.getString(R.string.nvda_docnav_word_uniscribe),
        )
        val wordLabel = context.getString(R.string.nvda_docnav_word_segmentation).trimEnd().removeSuffix(":")
        var wordSelected = wordValues.indexOf(draft.getString("wordSegmentationStandard", "default"))
            .let { if (it < 0) 0 else it }
        lateinit var wordButton: Button
        wordButton = SettingsControls.choiceRow(
            context,
            wordLabel,
            wordLabels[wordSelected],
            wordLabels,
            wordSelected,
        ) { which ->
            wordSelected = which
            draft.set("wordSegmentationStandard", wordValues[which])
            SettingsControls.updateChoice(wordButton, wordLabel, wordLabels[which])
        }
        column.addView(wordButton)

        return column
    }
}
