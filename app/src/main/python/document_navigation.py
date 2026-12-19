"""Document navigation: paragraphs and words, following NVDA's [documentNavigation] settings.

NVDA has two settings under Settings > Document Navigation and this module is the port of how
they work:

* Paragraph style (``paragraphStyle``, feature flag ParagraphNavigationFlag): how a paragraph is
  found. ``application`` hands the job to the application; on Android the accessibility node is
  the application's own unit, so each piece of text is one paragraph. ``single_line_break`` ends
  a paragraph at every line break. ``multi_line_break`` ends a paragraph at a blank line.
* Word segmentation standard (``wordSegmentationStandard``, feature flag WordNavigationUnitFlag):
  how a word is found: ``auto`` (the default behaviour), ``chinese``, ``icu`` and ``uniscribe``.

The port's text comes in as the flat list of pieces the accessibility service hands to the
review cursor, so the helpers here work on one piece at a time and return spans inside it.
"""

import re
import unicodedata

import port_i18n

PARAGRAPH_STYLES = ("default", "application", "single_line_break", "multi_line_break")
WORD_STANDARDS = ("default", "auto", "chinese", "icu", "uniscribe")

_BLANK_LINE = re.compile(r"\n[ \t]*\n+")
_LINE_BREAK = re.compile(r"\n")
_CJK_RANGES = (
	(0x2E80, 0x2FFF),  # radicals
	(0x3000, 0x303F),  # CJK punctuation
	(0x3040, 0x30FF),  # kana
	(0x3400, 0x4DBF),  # extension A
	(0x4E00, 0x9FFF),  # unified ideographs
	(0xAC00, 0xD7AF),  # hangul syllables
	(0xF900, 0xFAFF),  # compatibility ideographs
	(0x20000, 0x2FA1F),  # extensions B and later
)


def _flag(flag):
	"""A feature flag as the lowercase name of the behaviour it currently stands for."""
	calculated = getattr(flag, "calculated", None)
	if callable(calculated):
		try:
			flag = calculated()
		except Exception:
			pass
	name = getattr(flag, "name", None)
	if name:
		return str(name).strip().lower()
	return str(getattr(flag, "value", flag)).strip().lower()


def paragraph_style():
	"""The active paragraph style, resolved through NVDA's feature flag."""
	try:
		import config

		style = _flag(config.conf["documentNavigation"]["paragraphStyle"])
	except Exception:
		style = "application"
	return style if style in PARAGRAPH_STYLES else "application"


def word_standard():
	"""The active word segmentation standard, resolved through NVDA's feature flag."""
	try:
		import config

		standard = _flag(config.conf["documentNavigation"]["wordSegmentationStandard"])
	except Exception:
		standard = "auto"
	if standard == "default":
		# The flag's behaviour for Default is Automatic.
		return "auto"
	return standard if standard in WORD_STANDARDS else "auto"


def paragraph_spans(text, style=None):
	"""Every paragraph of one piece, as (start, end) offsets into the text, in order."""
	text = str(text)
	style = style or paragraph_style()
	if style == "application":
		# The accessibility node is the application's own paragraph.
		return [(0, len(text))] if text.strip() else []
	pattern = _LINE_BREAK if style == "single_line_break" else _BLANK_LINE
	spans = []
	position = 0
	for match in pattern.finditer(text):
		if text[position:match.start()].strip():
			spans.append((position, match.start()))
		position = match.end()
	if text[position:].strip():
		spans.append((position, len(text)))
	return spans


def paragraph_at(text, offset, style=None):
	"""The paragraph under an offset: (span_index, start, end), or None when there is none."""
	spans = paragraph_spans(text, style)
	if not spans:
		return None
	offset = int(offset)
	for index, (start, end) in enumerate(spans):
		if start <= offset < end or (index == len(spans) - 1 and offset >= end):
			return index, start, end
	return 0, spans[0][0], spans[0][1]


def step_paragraph(text, offset, forward, style=None):
	"""The offset of the next or previous paragraph in one piece, or None when there is none."""
	spans = paragraph_spans(text, style)
	if not spans:
		return None
	current = paragraph_at(text, offset, style)
	if current is None:
		return None
	index = current[0]
	target = index + 1 if forward else index - 1
	if target < 0 or target >= len(spans):
		return None
	return spans[target][0]


def _is_cjk(ch):
	code = ord(ch)
	return any(low <= code <= high for low, high in _CJK_RANGES)


def _is_word_char(ch):
	if ch == "_" or ch.isalnum():
		return True
	return unicodedata.category(ch).startswith("M")


def _word_bounds_icu(text, offset):
	start = offset
	while start > 0 and _is_word_char(text[start - 1]):
		start -= 1
	end = offset
	while end < len(text) and _is_word_char(text[end]):
		end += 1
	return start, end


def _word_bounds_chinese(text, offset):
	"""Each CJK character is a word of its own; other scripts group as ICU words."""
	ch = text[offset] if offset < len(text) else ""
	if ch and _is_cjk(ch):
		return offset, offset + 1
	start = offset
	while start > 0 and _is_word_char(text[start - 1]) and not _is_cjk(text[start - 1]):
		start -= 1
	end = offset
	while end < len(text) and _is_word_char(text[end]) and not _is_cjk(text[end]):
		end += 1
	return start, end


def _word_bounds_uniscribe(text, offset):
	"""The legacy rule: a word is a whitespace-separated token."""
	start = offset
	while start > 0 and not text[start - 1].isspace():
		start -= 1
	end = offset
	while end < len(text) and not text[end].isspace():
		end += 1
	return start, end


def word_bounds(text, offset, standard=None):
	"""The word under an offset according to the active word segmentation standard."""
	text = str(text)
	standard = standard or word_standard()
	if not text:
		return 0, 0
	offset = min(max(int(offset), 0), len(text) - 1)
	if standard == "chinese":
		return _word_bounds_chinese(text, offset)
	if standard == "uniscribe":
		return _word_bounds_uniscribe(text, offset)
	if standard == "auto":
		if any(_is_cjk(ch) for ch in text):
			return _word_bounds_chinese(text, offset)
		return _word_bounds_icu(text, offset)
	return _word_bounds_icu(text, offset)


def describe():
	"""The two options as JSON, for diagnostics."""
	import json

	return json.dumps(
		{
			"paragraphStyle": paragraph_style(),
			"wordSegmentationStandard": word_standard(),
			"paragraphStyles": list(PARAGRAPH_STYLES),
			"wordStandards": list(WORD_STANDARDS),
			"language": port_i18n.get_language(),
		},
	)
