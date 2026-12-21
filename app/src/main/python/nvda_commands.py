"""The commands a gesture can run, named the way NVDA names them.

The identifiers are internal; every label the user hears is translated by port_i18n into the
chosen language (English by default), from NVDA's own wording where NVDA has the command and
from this port's wording in NVDA's register where it does not.
Where the command needs an Android call, the work is done by ReaderBridge on the Kotlin side;
where NVDA itself can do it, NVDA does it here.
"""

import json
import traceback

import _diag
import port_i18n
from java import jclass

# id, label, where it comes from ("nvda" or "port"), and what it does on this port.
COMMANDS = [
	("PREVIOUS", "Move NVDA cursor to previous object", "nvda"),
	("NEXT", "Move NVDA cursor to next object", "nvda"),
	("FIRST_IN_SCREEN", "Move to first element on screen", "port"),
	("LAST_IN_SCREEN", "Move to last element on screen", "port"),
	("PREV_CONTAINER", "Move to previous container", "port"),
	("NEXT_CONTAINER", "Move to next container", "port"),
	("PREVIOUS_WINDOW", "Move to previous window", "port"),
	("NEXT_WINDOW", "Move to next window", "port"),
	("PERFORM_CLICK", "Perform default action on current element", "nvda"),
	("PERFORM_DOUBLE_CLICK", "Double-tap current element", "port"),
	("PERFORM_LONG_CLICK", "Long-tap current element", "port"),
	("READ_FROM_TOP", "Say all from top", "nvda"),
	("SAY_ALL_FROM_CURRENT", "Say all", "nvda"),
	("REVIEW_PREV_CHAR", "Move to previous character in review", "port"),
	("REVIEW_NEXT_CHAR", "Move to next character in review", "port"),
	("REVIEW_PREV_WORD", "Move to previous word in review", "port"),
	("REVIEW_NEXT_WORD", "Move to next word in review", "port"),
	("REVIEW_PREV_LINE", "Move to previous line in review", "port"),
	("REVIEW_NEXT_LINE", "Move to next line in review", "port"),
	("REVIEW_PREV_PARAGRAPH", "Move to previous paragraph in review", "port"),
	("REVIEW_NEXT_PARAGRAPH", "Move to next paragraph in review", "port"),
	("REVIEW_CURRENT_LINE", "Report current review line", "port"),
	("REVIEW_NEXT_MODE", "Switch to next review mode", "port"),
	("REVIEW_PREV_MODE", "Switch to previous review mode", "port"),
	("REPORT_FOCUS", "Report current focus", "nvda"),
	("READ_CLIPBOARD", "Report clipboard text", "nvda"),
	("EXPORT_LOG", "Export log to Downloads folder", "port"),
	("COPY_LAST_SPOKEN", "Copy last spoken text to clipboard", "nvda"),
	("READ_CURRENT_LINE", "Read current line", "nvda"),
	("READ_SELECTION", "Read current selection", "nvda"),
	("READ_FROM_CURRENT", "Read current element", "port"),
	("REPEAT_LAST_PHRASE", "Repeat last spoken message", "nvda"),
	("SPELL_LAST_PHRASE", "Spell last spoken message", "port"),
	("PAUSE_OR_RESUME_FEEDBACK", "Pause or resume speech", "port"),
	("CYCLE_SPEECH_MODE", "Cycle through speech modes", "nvda"),
	("TOGGLE_VOICE_FEEDBACK", "Toggle speech on or off", "port"),
	("SELECT_NEXT_SETTING", "Select next setting in settings ring", "port"),
	("SELECT_PREVIOUS_SETTING", "Select previous setting in settings ring", "port"),
	("SELECTED_SETTING_NEXT_ACTION", "Increase selected setting value", "port"),
	("SELECTED_SETTING_PREVIOUS_ACTION", "Decrease selected setting value", "port"),
	("SCROLL_FORWARD", "Scroll forward", "nvda"),
	("SCROLL_BACK", "Scroll back", "nvda"),
	("SCROLL_UP", "Scroll up", "port"),
	("SCROLL_DOWN", "Scroll down", "port"),
	("SCROLL_LEFT", "Scroll left", "port"),
	("SCROLL_RIGHT", "Scroll right", "port"),
	("HOME", "Home", "port"),
	("BACK", "Back", "port"),
	("OVERVIEW", "Recents", "port"),
	("NOTIFICATIONS", "Notification panel", "port"),
	("QUICK_SETTINGS", "Quick settings", "port"),
	("ANNOUNCE_CURRENT_TIME_AND_DATE", "Report current time and date", "port"),
	("ANNOUNCE_BATTERY_STATE", "Report battery state", "port"),
	("ANNOUNCE_CURRENT_TITLE", "Report current window title", "port"),
	("INCREASE_VOLUME", "Increase volume", "nvda"),
	("DECREASE_VOLUME", "Decrease volume", "nvda"),
	("COPY", "Copy", "nvda"),
	("CUT", "Cut", "nvda"),
	("PASTE", "Paste", "nvda"),
	("SAVE_CONFIGURATION", "Save configuration", "nvda"),
	("OPEN_NVDA_MENU", "Show NV Droid menu", "nvda"),
	("OPEN_TUTORIAL", "Open tutorial", "port"),
]

_BY_ID = {command[0]: command for command in COMMANDS}


def _android(action):
	try:
		return bool(jclass("org.talkingeye.nvda.ReaderBridge").run(action))
	except Exception:
		_diag.log("ReaderBridge." + str(action) + " failed: " + traceback.format_exc())
		return False


def _pause_or_resume():
	"""NVDA's own speech pause, not an Android call."""
	try:
		import reader

		return reader.toggle_pause() == "paused"
	except Exception:
		_diag.log("pause failed: " + traceback.format_exc())
		return False


def _save_configuration():
	"""NVDA's own save, the same one its Tools menu item calls."""
	try:
		import config

		config.conf.save()
		return True
	except Exception:
		_diag.log("save configuration failed: " + traceback.format_exc())
		return False


def _cycle_speech_mode():
	"""NVDA's NVDA+s: step to the next speech mode and say which one is now active.

	The mode names are NVDA's own Arabic strings, and the announcement goes through the speech
	layer after the mode changed, so the new mode is the one that says its own name.
	"""
	try:
		import speech_settings

		name = speech_settings.cycle_speech_mode()
		import reader

		reader.on_focus(speech_settings.speech_mode_label(name))
		return True
	except Exception:
		_diag.log("cycle speech mode failed: " + traceback.format_exc())
		return False


def _review_content():
	"""Ask the accessibility service for the text on screen, in reading order.

	The review cursor does not read the screen itself: the service owns the accessibility tree, so
	the content is fetched when a review command runs and the cursor is put at its start.
	"""
	try:
		from java import jclass

		payload = jclass("org.talkingeye.nvda.ReaderBridge").reviewContent()
		if isinstance(payload, str) and payload.strip() and payload.strip() != "[]":
			import review_cursor

			review_cursor.set_content(payload)
	except Exception:
		_diag.log("review content failed: " + traceback.format_exc())


def _review_move(unit, forward=True):
	try:
		_review_content()
		import review_cursor
		import reader

		reader.on_focus(review_cursor.move(unit, forward))
		return True
	except Exception:
		_diag.log("review move failed: " + traceback.format_exc())
		return False


def _review_report():
	try:
		_review_content()
		import review_cursor
		import reader

		reader.on_focus(review_cursor.report_current())
		return True
	except Exception:
		_diag.log("review report failed: " + traceback.format_exc())
		return False


def _review_mode(forward=True):
	try:
		import review_cursor
		import reader
		import json as _json

		review_cursor.next_mode(forward)
		mode = _json.loads(review_cursor.state()).get("mode", "")
		reader.on_focus(port_i18n.t("review.mode_" + mode))
		return True
	except Exception:
		_diag.log("review mode failed: " + traceback.format_exc())
		return False


_NVDA_SIDE = {
	"PAUSE_OR_RESUME_FEEDBACK": _pause_or_resume,
	"CYCLE_SPEECH_MODE": _cycle_speech_mode,
	"REVIEW_PREV_CHAR": lambda: _review_move("character", False),
	"REVIEW_NEXT_CHAR": lambda: _review_move("character", True),
	"REVIEW_PREV_WORD": lambda: _review_move("word", False),
	"REVIEW_NEXT_WORD": lambda: _review_move("word", True),
	"REVIEW_PREV_LINE": lambda: _review_move("line", False),
	"REVIEW_NEXT_LINE": lambda: _review_move("line", True),
	"REVIEW_CURRENT_LINE": _review_report,
	"REVIEW_NEXT_MODE": lambda: _review_mode(True),
	"REVIEW_PREV_MODE": lambda: _review_mode(False),
	"REVIEW_PREV_PARAGRAPH": lambda: _review_move("paragraph", False),
	"REVIEW_NEXT_PARAGRAPH": lambda: _review_move("paragraph", True),
	"SAVE_CONFIGURATION": _save_configuration,
}


def commands():
	"""Every command, ready for the assignment screen."""
	out = []
	for identifier, label, source in COMMANDS:
		out.append(
			{
				"id": identifier,
				"label": port_i18n.t("cmd." + identifier) or label,
				"source": source,
				"available": True,
			},
		)
	return out


def describe():
	return json.dumps({"commands": commands()})


def run_command(identifier):
	"""Run one command. NVDA does it where NVDA can; otherwise ReaderBridge does the Android part."""
	identifier = str(identifier)
	if identifier.startswith("ADDON_MENU_"):
		# An item an add-on put in the Tools menu: run the handler it bound to that item.
		try:
			import android_menu

			done = android_menu.invoke(identifier[len("ADDON_MENU_") :])
		except Exception:
			_diag.log("add-on menu item failed: " + identifier)
			return "failed"
		_diag.log("command " + identifier + " done=" + str(done))
		return "ok" if done else "failed"
	if identifier not in _BY_ID:
		_diag.log("unknown command: " + identifier)
		return "unknown command: " + identifier
	handler = _NVDA_SIDE.get(identifier)
	done = handler() if handler is not None else _android(identifier)
	_diag.log("command " + identifier + " done=" + str(done))
	return "ok" if done else "failed"
