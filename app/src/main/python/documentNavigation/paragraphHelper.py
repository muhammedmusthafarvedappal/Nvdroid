# -*- coding: UTF-8 -*-
# A part of NonVisual Desktop Access (NVDA)
# This file is covered by the GNU General Public License.
# See the file COPYING for more details.
"""Paragraph navigation for the port, with NVDA's paragraphHelper interface.

NVDA's editableText calls moveToSingleLineBreakParagraph or moveToMultiLineBreakParagraph when
the paragraph style is Single line break or Multi line break, and falls back to the application's
own paragraph command when the helper returns passKey True. The port's text is the accessibility
text handed to the review cursor, not an editable caret, so the helper moves the review cursor
across paragraph boundaries and returns (False, moved): the move is handled here and there is
no application command to pass through to. When speakNew is true the new paragraph is spoken,
the way NVDA speaks the line the caret landed on.
"""


def _move(nextParagraph, style, speakNew):
	import review_cursor

	try:
		moved, text = review_cursor.move_paragraph(bool(nextParagraph), style)
	except Exception:
		import _diag
		import traceback

		_diag.log("paragraph navigation failed: " + traceback.format_exc())
		return False, False
	if moved and speakNew and text:
		try:
			import reader

			reader.on_focus(text)
		except Exception:
			pass
	return False, moved


def moveToSingleLineBreakParagraph(nextParagraph=False, speakNew=True):
	"""Move to the next or previous paragraph, a single line break ending a paragraph."""
	return _move(nextParagraph, "single_line_break", speakNew)


def moveToMultiLineBreakParagraph(nextParagraph=False, speakNew=True):
	"""Move to the next or previous paragraph, a blank line ending a paragraph."""
	return _move(nextParagraph, "multi_line_break", speakNew)
