"""NVDA's own menu, as this port can offer it.

The structure and every name come from NVDA: the main menu holds Preferences, Tools and Help, the
preferences hold NVDA's settings categories, the tools hold NVDA's tools, and the help holds
NVDA's help items. The names are translated by port_i18n into the chosen language. Anything NVDA has that this port cannot do is listed with the reason instead
of being dropped, so the menu never pretends.
"""

import json

import port_i18n

# Every item: id, title, depth, kind, target, reason.
# kind is one of: section (open a screen here), command (run a command), info (speak something),
# unavailable (say why), header (a group title).
ITEMS = [
	('menu', 'NV Droid menu', 0, 'header', '', ''),
	('preferences', 'Preferences', 1, 'header', 'preferences', ''),
	('settings_speech', 'Speech', 2, 'section', 'settings_speech', ''),
	('settings_gestures', 'Input gestures...', 2, 'section', 'gestures', ''),
	('settings_keyboard', 'Keyboard', 2, 'section', 'settings_keyboard', ''),
	('settings_general', 'General', 2, 'section', 'settings_general', ''),
	('settings_braille', 'Braille', 2, 'unavailable', '', ''),
	('settings_mouse', 'Mouse', 2, 'unavailable', '', ''),
	('settings_review', 'Review Cursor', 2, 'unavailable', '', ''),
	('settings_object', 'Object Presentation', 2, 'unavailable', '', ''),
	('settings_browse', 'Browse Mode', 2, 'section', 'settings_browse', ''),
	('settings_formatting', 'Document Formatting', 2, 'unavailable', '', ''),
	('settings_audio', 'Audio', 2, 'unavailable', '', ''),
	('settings_touch', 'Touch Interaction', 2, 'unavailable', '', ''),
	('settings_advanced', 'Advanced', 2, 'unavailable', '', ''),
	('settings_addonstore', 'Add-on Store...', 2, 'section', 'store', ''),
	('tools', 'Tools', 1, 'header', '', ''),
	('tools_log', 'Log Viewer', 2, 'section', 'report', ''),
	('tools_exportlog', 'Export log', 2, 'command', 'EXPORT_LOG', ''),
	('tools_addons', 'Manage add-ons', 2, 'section', 'addons', ''),
	('tools_saveconfig', 'Save configuration', 2, 'command', 'SAVE_CONFIGURATION', ''),
	('tools_braillekb', 'Braille keyboard', 2, 'unavailable', '', ''),
	('tools_portable', 'Create portable copy', 2, 'unavailable', '', ''),
	('tools_exit', 'Exit', 2, 'unavailable', '', ''),
	('help', 'Help', 1, 'header', '', ''),
	('help_guide', 'User Guide', 2, 'unavailable', '', ''),
	('help_commands', 'Commands quick reference', 2, 'section', 'gestures', ''),
	('help_whatsnew', "What's new", 2, 'unavailable', '', ''),
	('help_about', 'About', 2, 'info', 'about', ''),
]


def menu():
	"""The whole menu as a flat list with a depth, so a phone screen can draw it in order."""
	items = []
	for identifier, title, depth, kind, target, reason in ITEMS:
		reason_key = "menureason." + identifier
		if reason:
			shown_reason = port_i18n.t(reason_key) if reason_key in port_i18n._EN else reason
		else:
			shown_reason = ""
		items.append(
			{
				"id": identifier,
				"title": port_i18n.t("menu." + identifier) or title,
				"depth": depth,
				"kind": kind,
				"target": target,
				"reason": shown_reason,
			},
		)
		if identifier == "tools_addons":
			# NVDA puts an add-on's own menu items in the Tools menu, right after the manager.
			for item in _addon_items():
				items.append(
					{
						"id": "addon_" + str(item["id"]),
						"title": item["label"],
						"depth": 2,
						"kind": "command",
						"target": "ADDON_MENU_" + str(item["id"]),
						"reason": "",
					},
				)
	return json.dumps({"items": items})


def _addon_items():
	try:
		import android_menu

		return android_menu.contributions()
	except Exception:
		return []


def about():
	"""What NVDA's about box would say here, in the same words."""
	import platform
	import buildVersion

	parts = [
		port_i18n.t("menu.help_about"),
		port_i18n.t("about.nvda_version") % str(getattr(buildVersion, "version", "?")),
		port_i18n.t("about.python") % platform.python_version(),
	]
	return "\n".join(parts)
