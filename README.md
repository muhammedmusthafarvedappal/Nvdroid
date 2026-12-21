© 2026 Muhammed Musthafa R V Edappal. All rights reserved.

NV Droid — NVDA for Android (beta 1.5.0)
========================================
(Other languages: README.ml.md · README.ar.md · README.hi.md · README.or.md · README.ru.md · README.uk.md · README.fa.md)

NV Droid is an Android screen reader made for blind and low-vision users, built by putting the
NVDA 2026.3.2 screen reader engine inside an embedded Python and replacing everything
Windows-specific with an Android equivalent. It reads the screen aloud, describes what is under
your finger, and lets you control the phone with touch gestures, hardware keys and keyboards.
The interface is written from scratch for Android with large focusable controls and clear spoken
labels. It is in beta: features may change and some parts may still be incomplete.

Contact
-------
- Email: muhammedmuthu888@gmail.com
- Telegram: https://t.me/Muhammed_musthafarvedappal
- NVDA Indian Community (Telegram): https://t.me/nvda11blindsexp11
- GitHub: https://github.com/muhammedmusthafarvedappal

Welcome to the NVDA Indian Community! The group is for everyone who uses NVDA and NV Droid, and
for anyone who wants to learn about screen readers. All members are warmly welcome.

How to build it
---------------
Open the project in Android Studio or in on-device Android tooling, then build the app module.
Toolchain it was written against: AGP 9.3.1, Gradle 9.6.1, Kotlin 2.3.21, Chaquopy 17.2.0 with
Python 3.13, compileSdk 36, minSdk 26, and the arm64-v8a architecture only. No NDK and no CMake are
needed: the eSpeak NG library is already in app/src/main/jniLibs/arm64-v8a and its data is already
in app/src/main/assets/espeak-ng-data.
There is no signing key here. A release build needs your own; without a release.properties file the
build is a debug build.
After installing, enable the app as a screen reader in the phone's accessibility settings. NVDA
itself does not need to be installed or turned on first.

What works today (1.5.0-beta)
------------------------------
- A complete touch screen reader: touch exploration, focus that follows the finger, and gestures it
  does not use are passed through to the system instead of being swallowed. Works from Android 8.0
  and up, tuned to stay fast and stable on older phones (Android 8.1 and newer).
- TalkBack-style gestures on Android 8 through Android 16: one-finger swipes (swipe right next
  item, swipe left previous item), two/three/four-finger taps and swipes, the two-direction and
  angle swipes, with the same gesture names and defaults as TalkBack.
- The settings ring (select previous/next setting, change the selected setting) speaks each step;
  with no setting selected the change gesture moves focus instead of silently speaking and changing
  the rate.
- Speech engine selection: every installed Android text-to-speech engine and every voice of every
  engine can be chosen from the speech settings, with utterance volume and a watchdog that stops a
  stuck utterance from blocking speech.
- Settings: a compact Material theme interface with the Back button at the top of every screen,
  a step-by-step Tutorial screen, and a detailed About page with the creator, community and
  contact details.
- Advanced settings: one master vibration switch with strength, sound schemes on/off, startup
  sound, exit sound, volume key shortcuts (each key assignable to volume, next/previous item, read
  from top or pause speech), speak usage hints ("Double tap to activate"), keyboard tap mode
  (single or double tap), and a button that stops a voice message recording without touching Send
  or Pause.
- Sound schemes: the Funny Sound Schemes add-on is bundled as the default cartoon sound scheme
  (controls play sounds by type). It can be turned off in Advanced settings.
- NVDA start and exit earcons play when the reader is switched on and switched off; an exit sound
  is played only when the user really stops the reader, not when Android recycles the service.
- 58 commands, every one of them assignable to a gesture.
- Continuous reading with a real stop, caret and selection announcements, and a review cursor with
  three modes.
- Copy, cut and paste are announced aloud ("Copied", "Cut", "Pasted"), and the focused element is
  described with its type and state.
- Five reading and reporting commands: current focus, clipboard, copy last spoken, current line,
  current selection.
- Voice typing and paste speak a whole multi-character phrase as words instead of spelling it
  character by character.
- The add-on manager and the add-on store with working search: install, update, disable, enable,
  remove, and an add-on's own item appearing in the NV Droid menu's Tools submenu. Tapping an
  .nvda-addon file in Files opens NV Droid's install dialog with the add-on details and an
  "About add-on" view, and installs it directly.
- NVDA's settings window with its 21 categories in NVDA's order, with the Speech and Keyboard
  panels working and the rest listed honestly.
- Language selection for all NVDA-supported languages; translated interface strings are included
  for Arabic, Malayalam, Odia, Russian, Ukrainian and Persian, and other languages fall back to
  English where a translation is missing.
- A diagnostic log in the app's private storage and a «Save diagnostic report» item that exports
  it to the Download folder; the report header identifies it as Original NV Droid.

What does not work, and is not here
-----------------------------------
- Braille. There is no display transport and no braille output path.
- Full browse mode and web navigation.
- Document formatting and document navigation.
- Reporting the formatting of the focused element: headings, links and lists are not announced, and
  links in particular cannot be detected reliably from Android's accessibility API.
- Add-ons whose work depends on Windows interfaces: they install and appear, and the part that needs
  a Windows interface does nothing. A Windows synthesizer add-on that needs a DLL cannot work here;
  Android text-to-speech engines and the bundled eSpeak NG are the synthesis backends.
- Object presentation, configuration profiles, remote access, math, the magnifier and input help.
- In the settings window, every category marked as not ported yet is one of the unported ones
  above. Nothing there is a fake control.

Licences
--------
- The code taken from NVDA is under the GNU GPL version 2, with NV Access and its authors credited.
- The eSpeak NG engine and its data are under the GNU GPL version 3, from nvaccess/espeak-ng at
  commit 3fa99a2dae33a7c61265d411c11eaf109ae69676, dated 2026-10-28. Upstream:
  https://github.com/nvaccess/espeak-ng
- The Kotlin application and the compatibility layer are under the same GPL v2 terms.
- Full texts and the notice are in LICENCES/: GPL-2.0.txt, GPL-3.0.txt, COPYING.APACHE.txt and
  NOTICE.txt. Redistribution and modification stay under the same licences.

If you continue this work
-------------------------
Take it, change it, publish it. Keep the licences and the notice with it, and say plainly what is
finished and what is not, because the next blind user deserves to know before installing it.
