"""NVDA's review cursor, over the text this port can see.

NVDA keeps a review cursor that moves through text without moving the system caret or the focus,
so a reader can look around without losing their place. This port has no NVDA TextInfos over
Android nodes, so the cursor runs over the text the accessibility service hands in: an ordered
list of pieces, one per node, which is the same content say all reads.

What is NVDA's here: the units (character, word, line, paragraph), the three review modes, and
the rule that moving the review cursor never moves focus. Words are found by the standard in
[documentNavigation] and paragraphs by its paragraph style, the same settings NVDA's Document
Navigation panel changes. What is this port's: the content is a flat list rather than a
document model, so document review and screen review currently review the same text, and the
difference between them is recorded rather than pretended.
"""

import json
import traceback

import _diag
import port_i18n

MODES = ("object", "document", "screen")
"""NVDA's review modes, in its own order."""

UNITS = ("character", "word", "line", "paragraph")

_mode = "object"
_pieces = []
_piece = 0
_offset = 0
_last_report = ""


def set_content(items):
	"""Hand the cursor the text to review, in reading order, and put it at the start."""
	global _pieces, _piece, _offset
	try:
		pieces = items if isinstance(items, (list, tuple)) else json.loads(items)
	except Exception:
		_diag.log("review: unreadable content: " + traceback.format_exc())
		return port_i18n.t("review.bad_content")
	_pieces = [str(piece) for piece in pieces]
	_piece = 0
	_offset = 0
	return "ok"


def set_mode(mode):
	"""Switch review mode. NVDA cycles object, document and screen."""
	global _mode
	name = str(mode)
	if name not in MODES:
		return port_i18n.t("review.unknown_mode") % name
	_mode = name
	return "ok"


def next_mode(forward=True):
	index = MODES.index(_mode)
	step = 1 if forward else -1
	return set_mode(MODES[(index + step) % len(MODES)])


def state():
	return json.dumps(
		{
			"mode": _mode,
			"piece": _piece,
			"offset": _offset,
			"pieces": len(_pieces),
			"last": _last_report,
		},
		ensure_ascii=False,
	)


def _current_piece():
	if not _pieces:
		return ""
	return _pieces[min(max(_piece, 0), len(_pieces) - 1)]


def _clamp():
	global _offset
	text = _current_piece()
	_offset = min(max(_offset, 0), max(len(text) - 1, 0))


def _word_bounds(text, offset):
	import document_navigation

	return document_navigation.word_bounds(text, offset)


def _next_piece_with_spans(start, forward):
	"""(piece index, start offset) of the next piece that has a paragraph, or None."""
	import document_navigation

	index = start
	while True:
		index += 1 if forward else -1
		if index < 0 or index >= len(_pieces):
			return None
		spans = document_navigation.paragraph_spans(_pieces[index])
		if spans:
			return index, spans[0][0]


def _move_paragraph_in_piece(text, forward):
	global _offset
	import document_navigation

	spans = document_navigation.paragraph_spans(text)
	if not spans:
		return False
	current = document_navigation.paragraph_at(text, _offset)
	if current is None:
		return False
	target = current[0] + (1 if forward else -1)
	if target < 0 or target >= len(spans):
		return False
	_offset = spans[target][0]
	return True


def move(unit, forward=True):
	"""Move the review cursor one unit and return what is now under it."""
	global _piece, _offset, _last_report
	unit = str(unit)
	if unit not in UNITS:
		return port_i18n.t("review.unknown_unit") % unit
	if not _pieces:
		return port_i18n.t("review.no_text")
	_clamp()
	text = _current_piece()

	if unit == "character":
		if forward:
			if _offset + 1 < len(text):
				_offset += 1
			elif _piece + 1 < len(_pieces):
				_piece += 1
				_offset = 0
		else:
			if _offset > 0:
				_offset -= 1
			elif _piece > 0:
				_piece -= 1
				_offset = max(len(_current_piece()) - 1, 0)
	elif unit == "word":
		start, end = _word_bounds(text, _offset)
		if forward:
			_offset = end
			while _offset < len(text) and text[_offset].isspace():
				_offset += 1
			if _offset >= len(text):
				if _piece + 1 < len(_pieces):
					_piece += 1
					_offset = 0
				else:
					_offset = max(len(text) - 1, 0)
		else:
			_offset = max(start - 1, 0)
			start, _ = _word_bounds(text, _offset)
			_offset = start
	elif unit == "paragraph":
		moved = _move_paragraph_in_piece(text, forward)
		if not moved:
			found = _next_piece_with_spans(_piece, forward)
			if found is not None:
				_piece, _offset = found
	elif unit == "line":
		if forward:
			if _piece + 1 < len(_pieces):
				_piece += 1
				_offset = 0
		else:
			if _piece > 0:
				_piece -= 1
				_offset = 0

	_clamp()
	_last_report = report(unit)
	return _last_report


def move_paragraph(forward=True, style=None):
	"""Move by paragraph using an explicit style, for NVDA's paragraphHelper.

	Returns (moved, report). The style overrides the setting only for this move."""
	global _piece, _offset, _last_report
	import document_navigation

	if not _pieces:
		return False, port_i18n.t("review.paragraph_none")
	_clamp()
	before = (_piece, _offset)
	text = _current_piece()
	spans = document_navigation.paragraph_spans(text, style)
	moved = False
	if spans:
		current = document_navigation.paragraph_at(text, _offset, style) or (0, spans[0][0], spans[0][1])
		target = current[0] + (1 if forward else -1)
		if 0 <= target < len(spans):
			_offset = spans[target][0]
			moved = True
	if not moved:
		index = _piece
		while True:
			index += 1 if forward else -1
			if index < 0 or index >= len(_pieces):
				break
			other = document_navigation.paragraph_spans(_pieces[index], style)
			if other:
				_piece = index
				_offset = other[0][0]
				moved = True
				break
	if (_piece, _offset) == before:
		moved = False
		_clamp()
		_last_report = port_i18n.t("review.paragraph_none")
		return False, _last_report
	_clamp()
	_last_report = report("paragraph", style)
	return moved, _last_report


def report(unit="character", style=None):
	"""What the review cursor is on, at the given unit, the way NVDA reports it."""
	global _last_report
	if not _pieces:
		return port_i18n.t("review.no_text")
	_clamp()
	text = _current_piece()
	unit = str(unit)
	if unit == "word":
		start, end = _word_bounds(text, _offset)
		shown = text[start:end]
	elif unit == "paragraph":
		import document_navigation

		current = document_navigation.paragraph_at(text, _offset, style)
		shown = text[current[1]:current[2]] if current else ""
	elif unit == "line" or unit == "character" and not text:
		shown = text
	elif unit == "character":
		shown = text[_offset] if text else ""
	else:
		shown = text
	_last_report = shown
	return shown


def report_current():
	"""NVDA's "current line in review": the whole piece the cursor sits in."""
	return report("line")
