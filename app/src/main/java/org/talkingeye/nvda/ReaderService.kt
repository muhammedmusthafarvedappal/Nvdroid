package org.talkingeye.nvda

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.accessibilityservice.AccessibilityServiceInfo
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.provider.Settings
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.BatteryManager
import android.util.Log
import android.view.MotionEvent
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import com.chaquo.python.Python
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Android half of the reader. Everything Android-specific here comes from NV Droid:
 * the touch-exploration model, the event queue, typing echo and swipe navigation.
 * NVDA itself stays responsible for turning text into speech.
 */
class ReaderService : AccessibilityService() {

    private var speech: SpeechController? = null
    private var eventQueue: EventQueue? = null
    /** The NVDA start earcon, held so real speech can cut it off. */
    private var startSound: MediaPlayer? = null

    /** The NVDA exit earcon, held so it is not released before it has been heard. */
    private var exitSoundPlayer: MediaPlayer? = null

    /** Set once the exit earcon has been decided, so unbind and destroy do not both play it. */
    private var exitCueDone = false

    /** When the start earcon last played, so a system rebind does not replay it. */
    private var lastStartSoundAt = 0L

    private val typingTracker = TypingTracker()

    private var navThread: HandlerThread? = null
    private var navHandler: Handler? = null

    private var gestures: GestureEngine? = null
    private var ring: SettingsRing? = null

    @Volatile
    private var voiceFeedback = true
    private var sayAllThread: Thread? = null
    private var lastSelectionText = ""
    private var lastTypedChar = '\u0000'
    private var lastTypedAt = 0L

    @Volatile
    private var lastSpoken: String = ""

    @Volatile
    private var lastText: String? = null

    @Volatile
    private var lastAt = 0L

    /** Browse-mode settings from NVDA's [virtualBuffers] section, refreshed from Python. */
    @Volatile
    private var browse: JSONObject? = null
    private var browseAt = 0L

    /** True while automatic pass-through has put the reader in focus mode. */
    @Volatile
    private var focusMode = false
    private var lastWindowPackage: String? = null

    private val eventCounts = HashMap<String, Int>()

    override fun onServiceConnected() {
        super.onServiceConnected()

        // First thing: this run's log file, and the previous run kept beside it. Nothing is lost
        // when the app is closed without saving a report.
        DiagnosticLog.attach(this)

        val controller = SpeechController(this)
        speech = controller
        SpeechBridge.attach(controller)
        // attach() is what creates the speech engine. The callback is empty on purpose: the reader
        // must not announce that it started, but it still has to start the engine.
        controller.attach { }

        try {
            Python.getInstance().getModule("reader").callAttr("start")
        } catch (t: Throwable) {
            Log.e(TAG, "python start failed", t)
        }
        LanguagePrefs.syncPython(LanguagePrefs.current(this))
        reloadBrowseSettings()

        eventQueue?.shutdown()
        eventQueue = EventQueue(consumer = ::handleEvent)

        startNavigationThread()
        requestInteractiveWindows()
        logEnabledServices()

        ring = SettingsRing(this) { text -> speak(text) }
        SoundScheme.attach(this)
        ReaderBridge.attach(this)
        gestures = GestureEngine(this, { commandId -> runNvdaCommand(commandId) }) {
            browseBoolean("trapNonCommandGestures", true)
        }
        startupFeedback()
    }

    /** The startup sound and vibration chosen in Advanced settings. */
    private fun startupFeedback() {
        if (AdvancedPrefs.startupVibration(this)) {
            AdvancedPrefs.vibrate(this, 140L)
        }
        if (AdvancedPrefs.startupSound(this)) playStartSound()
    }

    /**
     * NVDA's start earcon, the moment the reader is switched on. The sound is decoded by the
     * audio hardware, so it plays before any engine or interpreter exists.
     */
    private fun playStartSound() {
        val now = SystemClock.elapsedRealtime()
        val sinceLast = now - lastStartSoundAt
        // The system also rebinds this service on its own, for instance after a crash. That is
        // not the user switching the reader on, so a start this close to the previous one stays
        // quiet.
        if (lastStartSoundAt != 0L && sinceLast < SOUND_DEBOUNCE_MS) {
            DiagnosticLog.add("start sound skipped: service restarted " + sinceLast + "ms after the last start")
            return
        }
        lastStartSoundAt = now
        startSound = playEarcon(R.raw.nvda_start, "start")
        DiagnosticLog.add("start sound played")
    }

    /**
     * NVDA's exit earcon. Only a real stop earns it: the service is also destroyed when the
     * system recycles it, and that restart must stay silent.
     */
    private fun playExitSound(reason: String) {
        if (exitCueDone) return
        exitCueDone = true
        if (!AdvancedPrefs.exitSound(this)) return
        stopStartSound()
        exitSoundPlayer = playEarcon(R.raw.nvda_exit, "exit")
        DiagnosticLog.add("exit sound played (" + reason + ")")
    }

    /**
     * One NVDA earcon, on the same audio usage as the reader's speech so it follows the reader's
     * own volume rather than the ringtone.
     */
    private fun playEarcon(resId: Int, name: String): MediaPlayer? {
        var player: MediaPlayer? = null
        try {
            player = MediaPlayer.create(this, resId)
            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            player.setOnCompletionListener { done ->
                try {
                    done.release()
                } catch (t: Throwable) {
                }
                if (startSound === done) startSound = null
                if (exitSoundPlayer === done) exitSoundPlayer = null
            }
            player.start()
        } catch (t: Throwable) {
            Log.w(TAG, name + " sound failed", t)
            DiagnosticLog.add(name + " sound failed: " + t)
            try {
                player?.release()
            } catch (x: Throwable) {
            }
            player = null
        }
        return player
    }

    /** The start earcon must never talk over the first thing the reader says. */
    private fun stopStartSound() {
        val player = startSound ?: return
        startSound = null
        try {
            if (player.isPlaying) player.stop()
            player.release()
        } catch (t: Throwable) {
        }
    }

    /**
     * True while the user still has this reader switched on. The setting is written before the
     * service is unbound, so it already tells the truth by the time unbind and destroy run.
     */
    private fun isReaderEnabled(): Boolean = try {
        val enabled = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        )
        if (enabled == null) {
            true
        } else {
            val full = packageName + "/" + ReaderService::class.java.name
            val short = packageName + "/." + ReaderService::class.java.simpleName
            enabled.split(':').any { it.equals(full, true) || it.equals(short, true) }
        }
    } catch (t: Throwable) {
        true
    }

    private fun startNavigationThread() {
        val thread = HandlerThread(NAV_THREAD_NAME)
        thread.start()
        navThread = thread
        navHandler = Handler(thread.looper)
    }

    private fun stopNavigationThread() {
        navHandler?.removeCallbacksAndMessages(null)
        navThread?.quitSafely()
        navThread = null
        navHandler = null
    }

    /** The windows the user can see, so swipe navigation can walk across them. */
    private fun requestInteractiveWindows() {
        val info = serviceInfo ?: return
        info.flags = info.flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
        serviceInfo = info
    }

    /** Read NVDA's browse-mode settings from Python, keeping the last good copy on failure. */
    private fun reloadBrowseSettings() {
        try {
            val json = Python.getInstance().getModule("reader")
                .callAttr("get_browse_settings").toString()
            browse = JSONObject(json)
        } catch (t: Throwable) {
            Log.w(TAG, "browse settings unavailable", t)
        }
        browseAt = SystemClock.uptimeMillis()
    }

    private fun browse(): JSONObject {
        val now = SystemClock.uptimeMillis()
        if (browse == null || now - browseAt > BROWSE_REFRESH_MS) reloadBrowseSettings()
        return browse ?: JSONObject()
    }

    private fun browseBoolean(key: String, fallback: Boolean): Boolean =
        try { browse().optBoolean(key, fallback) } catch (t: Throwable) { fallback }

    private fun browseInt(key: String, fallback: Int): Int =
        try { browse().optInt(key, fallback) } catch (t: Throwable) { fallback }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val e = event ?: return

        val type = e.eventType
        val name = eventName(type)
        val count = (eventCounts[name] ?: 0) + 1
        eventCounts[name] = count

        if (type == AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED) {
            announceTyping(e)
            return
        }

        if (type !in HANDLED_TYPES) {
            // Every event type is counted, so a report shows what the service really receives.
            if (count <= 3) {
                Log.i(TAG, "other event " + name)
            }
            return
        }

        eventQueue?.offer(e)
    }

    private fun handleEvent(event: AccessibilityEvent) {
        when (event.eventType) {
            AccessibilityEvent.TYPE_VIEW_HOVER_ENTER -> onHover(event)
            AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED -> onFocusLanded(event)
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> onWindow(event)
            AccessibilityEvent.TYPE_VIEW_TEXT_SELECTION_CHANGED -> onSelectionChanged(event)
        }
    }

    /**
     * A finger landed on something. Find the element that can actually be focused, put focus on
     * it and stay quiet: the focus event speaks. If the element is focused already, or focus was
     * refused, speak here, once.
     */
    private fun onHover(event: AccessibilityEvent) {
        val source = sourceOf(event) ?: return

        if (isStatusBarItem(source)) {
            Log.i(TAG, "event hoverEnter [" + classNameOf(source) + "] -> status bar, silent")
            return
        }

        val target = findFocusTarget(source)

        if (target == null) {
            Log.i(TAG, "event hoverEnter [" + classNameOf(source) + "] -> none")
            return
        }

        if (AdvancedPrefs.exploreVibration(this)) AdvancedPrefs.vibrate(this)
        SoundScheme.play(this, target)

        val label = describeNode(target)

        // With browse mode disabled on page load, touch exploration only reads what is under the
        // finger and leaves accessibility focus alone.
        if (!browseBoolean("enableOnPageLoad", true)) {
            Log.i(TAG, "event hoverEnter [" + classNameOf(target) + "] -> " + label + " (browse mode off)")
            speak(label)
            return
        }

        if (target.isAccessibilityFocused) {
            Log.i(TAG, "event hoverEnter [" + classNameOf(target) + "] -> " + label + " (already focused)")
            speak(label)
            return
        }

        val focused = try {
            target.performAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS)
        } catch (t: Throwable) {
            Log.w(TAG, "accessibility focus failed", t)
            false
        }

        Log.i(TAG, "event hoverEnter [" + classNameOf(target) + "] -> " + label + " focus=" + focused)

        if (!focused) {
            speak(label)
        }
    }

    private fun onFocusLanded(event: AccessibilityEvent) {
        val node = sourceOf(event) ?: return

        if (isStatusBarItem(node)) {
            Log.i(TAG, "event accessibilityFocused [" + classNameOf(node) + "] -> status bar, silent")
            return
        }

        SoundScheme.play(this, node)
        val label = describeNode(node)
        val indication = updateFocusMode(node)
        val spoken = if (indication != null) label + SEPARATOR + indication else label
        Log.i(TAG, "event accessibilityFocused [" + classNameOf(node) + "] -> " + spoken)
        speak(spoken)
    }

    /**
     * NVDA's automatic focus mode: an editable field takes typing, so pass-through turns on when
     * focus lands on one. Returns the pass-through indication to speak, or null when the mode did
     * not change or the indication is disabled.
     */
    private fun updateFocusMode(node: AccessibilityNodeInfo): String? {
        val editable = node.isEditable ||
            (node.className?.toString()?.contains("EditText") == true)
        val browseOn = browseBoolean("enableOnPageLoad", true)
        val autoFocus = editable && (
            browseBoolean("autoPassThroughOnFocusChange", true) ||
                browseBoolean("autoPassThroughOnCaretMove", false)
            )
        val newMode = !browseOn || autoFocus
        if (newMode == focusMode) return null
        focusMode = newMode
        if (!browseBoolean("passThroughAudioIndication", true)) return null
        return getString(if (focusMode) R.string.reader_focus_mode else R.string.reader_browse_mode)
    }

    private fun onWindow(event: AccessibilityEvent) {
        val node = sourceOf(event)
        val windowPackage = event.packageName?.toString().orEmpty()
        if (windowPackage.isNotEmpty() && lastWindowPackage != null &&
            windowPackage != lastWindowPackage && AdvancedPrefs.screenChangeVibration(this)
        ) {
            AdvancedPrefs.vibrate(this)
        }
        val title = firstNonBlank(
            node?.paneTitle?.toString(),
            node?.contentDescription?.toString(),
            event.text?.joinToString(" ")?.trim()
        )

        val dialog = node != null && looksLikeDialog(node, 0)
        val body = if (dialog) dialogBody(node, title) else null

        val text = firstNonBlank(body, title) ?: return
        Log.i(TAG, "event windowStateChanged [" + (node?.let { classNameOf(it) } ?: "none") + "] -> " + text)
        speak(text)

        val packageName = event.packageName?.toString().orEmpty()
        val isInputMethod = packageName.contains("inputmethod", ignoreCase = true) ||
            (node?.className?.toString()?.contains("InputMethod", ignoreCase = true) == true)
        if (!isInputMethod && packageName.isNotEmpty() && packageName != lastWindowPackage &&
            browseBoolean("enableOnPageLoad", true) &&
            browseBoolean("autoSayAllOnPageLoad", true)
        ) {
            startSayAll(fromStart = true)
        }
        if (!isInputMethod && packageName.isNotEmpty()) lastWindowPackage = packageName
    }

    /**
     * Every gesture goes through the assignment the user made, the way TalkBack does it.
     * The defaults are TalkBack's own defaults, so out of the box a swipe right is next and a
     * swipe left is previous.
     */
    override fun onGesture(gestureId: Int): Boolean {
        Log.i(TAG, "gesture id=" + gestureId)
        val handled = gestures?.onSystemGesture(gestureId) ?: false
        if (!handled) {
            Log.i(TAG, "gesture id=" + gestureId + " has no action")
        }
        return handled
    }

    /**
     * Raw touches, used on Android 14 and newer as a backup for the gestures the platform
     * recogniser missed (two-direction and angle swipes, straight swipes, the three-finger tap).
     * On Android 10 through 13 this callback is never called; there every gesture arrives through
     * onGesture, which has carried the one-finger, multi-finger and two-direction ids since
     * Android 4.1.
     */
    override fun onMotionEvent(event: MotionEvent) {
        gestures?.onTouchEvent(event)
    }

    /**
     * Hand a gesture's command to NVDA. Python owns which command a gesture means and how it is
     * named; the Android work comes back through ReaderBridge.run.
     */
    private fun runNvdaCommand(commandId: String): Boolean {
        try {
            Python.getInstance().getModule("reader").callAttr("run_command", commandId)
            return true
        } catch (t: Throwable) {
            Log.e(TAG, "run_command failed: " + commandId, t)
            return false
        }
    }

    /** Called by ReaderBridge from Python, on the gesture thread. */
    fun runCommand(actionId: String): Boolean {
        val handler = navHandler ?: return false
        handler.post {
            try {
                runGestureAction(actionId)
            } catch (t: Throwable) {
                Log.e(TAG, "command failed: " + actionId, t)
            }
        }
        return true
    }

    /**
     * Run the action a gesture is assigned to. Everything happens on the navigation thread, because
     * a gesture callback must return quickly or Android drops the next touch.
     */
    /** True when something under the focus can actually scroll right now. */
    private fun canScrollNow(): Boolean {
        val anchor = currentFocused() ?: collectItems().firstOrNull() ?: return false
        return findScrollContainer(anchor) != null
    }

    private fun performGestureAction(actionId: String): Boolean {
        val handler = navHandler ?: return false
        // A scroll command with nothing to scroll must not eat the gesture: the system's own
        // two-finger swipe is how the notification shade opens, and swallowing it made that
        // gesture dead. The check is synchronous because a gesture callback has to answer now.
        if (actionId in SCROLL_COMMANDS && !canScrollNow()) {
            DiagnosticLog.add("gesture passed to the system: nothing to scroll for " + actionId)
            return false
        }
        handler.post {
            try {
                runGestureAction(actionId)
            } catch (t: Throwable) {
                Log.e(TAG, "gesture action failed: " + actionId, t)
            }
        }
        return true
    }

    private fun runGestureAction(actionId: String) {
        when (actionId) {
            "PREVIOUS" -> moveFocus(false)
            "NEXT" -> moveFocus(true)
            "PERFORM_CLICK" -> performOnFocus(AccessibilityNodeInfo.ACTION_CLICK)
            "PERFORM_LONG_CLICK" -> performOnFocus(AccessibilityNodeInfo.ACTION_LONG_CLICK)
            "PERFORM_DOUBLE_CLICK" -> {
                performOnFocus(AccessibilityNodeInfo.ACTION_CLICK)
                Thread.sleep(120)
                performOnFocus(AccessibilityNodeInfo.ACTION_CLICK)
            }
            "FIRST_IN_SCREEN" -> focusItem(0)
            "LAST_IN_SCREEN" -> focusItem(-1)
            "PREV_CONTAINER" -> moveContainer(false)
            "NEXT_CONTAINER" -> moveContainer(true)
            "PREVIOUS_WINDOW" -> cycleWindow(false)
            "NEXT_WINDOW" -> cycleWindow(true)
            "SCROLL_FORWARD" -> scroll(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
            "SCROLL_BACK" -> scroll(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)
            "SCROLL_UP" -> scroll(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_UP.id)
            "SCROLL_DOWN" -> scroll(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_DOWN.id)
            "SCROLL_LEFT" -> scroll(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_LEFT.id)
            "SCROLL_RIGHT" -> scroll(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_RIGHT.id)
            "HOME" -> performGlobalAction(GLOBAL_ACTION_HOME)
            "BACK" -> performGlobalAction(GLOBAL_ACTION_BACK)
            "OVERVIEW" -> performGlobalAction(GLOBAL_ACTION_RECENTS)
            "NOTIFICATIONS" -> performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
            "QUICK_SETTINGS" -> performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)
            "READ_FROM_TOP" -> startSayAll(fromStart = true)
            "SAY_ALL_FROM_CURRENT" -> startSayAll(fromStart = false)
            "READ_FROM_CURRENT" -> {
                val focused = currentFocused()
                if (focused == null) say(NO_ELEMENT) else say(describeNode(focused))
            }
            "REPEAT_LAST_PHRASE" -> if (lastSpoken.isNotEmpty()) say(lastSpoken)
            "SPELL_LAST_PHRASE" -> spellLastPhrase()
            "PAUSE_OR_RESUME_FEEDBACK" -> togglePause()
            "TOGGLE_VOICE_FEEDBACK" -> {
                voiceFeedback = !voiceFeedback
                say(if (voiceFeedback) VOICE_ON else VOICE_OFF)
            }
            "OPEN_NVDA_MENU" -> openNvdaMenu()
            "SELECT_NEXT_SETTING" -> ring?.next()
            "SELECT_PREVIOUS_SETTING" -> ring?.previous()
            "SELECTED_SETTING_NEXT_ACTION" ->
                if (ring?.hasSelection == true) ring?.change(true) else moveFocus(true)
            "SELECTED_SETTING_PREVIOUS_ACTION" ->
                if (ring?.hasSelection == true) ring?.change(false) else moveFocus(false)
            "ANNOUNCE_CURRENT_TIME_AND_DATE" -> say(clockText())
            "ANNOUNCE_BATTERY_STATE" -> say(batteryText())
            "REPORT_FOCUS" -> {
                val focused = currentFocused()
                if (focused == null) say(NO_ELEMENT) else say(describeNode(focused))
            }
            "READ_CLIPBOARD" -> say(clipboardText() ?: getString(R.string.reader_clipboard_empty))
            // The log leaves the app only when the user asks for it, and says where it went.
            "EXPORT_LOG" -> say(DiagnosticLog.exportToDownloads(this))
            "COPY_LAST_SPOKEN" -> copyLastSpoken()
            "READ_CURRENT_LINE" -> {
                val focused = currentFocused()
                val text = focused?.let { nodeText(it) }
                if (text.isNullOrBlank()) say(NO_ELEMENT) else say(limit(text))
            }
            "READ_SELECTION" -> say(selectionText() ?: getString(R.string.reader_no_selection))
            "ANNOUNCE_CURRENT_TITLE" -> {
                val active = safeWindows().firstOrNull { it.isActive }?.root
                if (active == null) say(NO_ELEMENT) else say(describeNode(active))
            }
            "INCREASE_VOLUME" -> adjustVolume(true)
            "DECREASE_VOLUME" -> adjustVolume(false)
            "OPEN_TUTORIAL" -> openTutorial()
            "COPY" -> performClipboardAction(AccessibilityNodeInfo.ACTION_COPY, R.string.reader_copied)
            "CUT" -> performClipboardAction(AccessibilityNodeInfo.ACTION_CUT, R.string.reader_cut)
            "PASTE" -> performClipboardAction(AccessibilityNodeInfo.ACTION_PASTE, R.string.reader_pasted)
            else -> {
                DiagnosticLog.add("gesture action not available here: " + actionId)
                say(UNAVAILABLE)
            }
        }
    }

    /** NVDA's menu, opened from a gesture the same way its own command opens it. */
    private fun openNvdaMenu() {
        try {
            val intent = Intent(this, SettingsActivity::class.java)
            intent.putExtra(SettingsActivity.EXTRA_SECTION, SettingsActivity.SECTION_MENU)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
        } catch (t: Throwable) {
            Log.e(TAG, "open menu failed", t)
        }
    }

    private fun openTutorial() {
        try {
            val intent = Intent(this, TutorialActivity::class.java)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
        } catch (t: Throwable) {
            Log.e(TAG, "open tutorial failed", t)
        }
    }

    /**
     * Copy, cut and paste through the focused control, then say what happened. NVDA on Windows
     * says nothing after these keys; here the result is announced so the user knows it worked.
     */
    private fun performClipboardAction(action: Int, messageRes: Int) {
        val node = currentFocused() ?: run {
            say(NO_ELEMENT)
            return
        }
        val done = try {
            node.performAction(action)
        } catch (t: Throwable) {
            Log.w(TAG, "clipboard action " + action + " failed", t)
            false
        }
        if (!done) say(NO_ELEMENT) else say(getString(messageRes))
    }

    /** Stops a voice message that keeps recording without touching Send or Pause. */
    fun stopVoiceRecording(): Boolean {
        val stopped = try {
            performGlobalAction(GLOBAL_ACTION_BACK)
        } catch (t: Throwable) {
            Log.w(TAG, "stop recording back failed", t)
            false
        }
        try {
            speech?.stop()
        } catch (t: Throwable) {
        }
        try {
            Python.getInstance().getModule("reader").callAttr("cancel_speech")
        } catch (t: Throwable) {
            Log.w(TAG, "stop recording cancel failed", t)
        }
        say(getString(R.string.reader_voice_stopped))
        return stopped
    }

    private fun performOnFocus(action: Int) {
        val node = currentFocused() ?: run {
            say(NO_ELEMENT)
            return
        }
        val done = try {
            node.performAction(action)
        } catch (t: Throwable) {
            Log.w(TAG, "action " + action + " failed", t)
            false
        }
        if (!done) say(NO_ELEMENT)
    }

    private fun focusItem(index: Int) {
        val items = collectItems()
        if (items.isEmpty()) {
            say(NO_ELEMENT)
            return
        }
        val target = if (index < 0) items.last() else items[index.coerceIn(0, items.lastIndex)]
        val moved = try {
            target.performAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS)
        } catch (t: Throwable) {
            false
        }
        if (!moved) speak(describeNode(target))
    }

    /**
     * Say all, the way NVDA does it: start at the current position, read each piece, move along,
     * and stop the moment the user interrupts.
     *
     * The content is the screen's text in reading order, from the same flattened item list the
     * object navigation uses. Reading runs on its own thread so a stopping gesture can arrive
     * while it is going, and Python owns the loop (reader.say_all), so the pacing follows the
     * audio sink rather than a guess.
     */
    private fun startSayAll(fromStart: Boolean) {
        val items = collectItems()
        if (items.isEmpty()) {
            say(NO_ELEMENT)
            return
        }
        val current = currentFocused()
        val focusIndex = if (current == null) -1 else items.indexOfFirst { it == current }
        val start = when {
            fromStart -> 0
            focusIndex >= 0 -> focusIndex
            else -> 0
        }
        val maxLine = browseInt("maxLineLength", 100)
        val pieces = ArrayList<String>()
        for (index in start until items.size) {
            val text = describeNode(items[index])
            if (text.isNotBlank()) pieces.add(wrapLine(text, maxLine))
        }
        if (pieces.isEmpty()) {
            say(NO_ELEMENT)
            return
        }
        val running = sayAllThread
        if (running != null && running.isAlive) return
        val payload = org.json.JSONArray(pieces).toString()
        sayAllThread = Thread({
            try {
                val result = Python.getInstance().getModule("reader")
                    .callAttr("say_all", payload).toString()
                DiagnosticLog.add("say all: " + result)
            } catch (t: Throwable) {
                DiagnosticLog.add("say all failed: " + t)
            }
        }, SAY_ALL_THREAD_NAME).also { it.start() }
    }

    /** The text on screen in reading order, for the review cursor and say all. */
    fun reviewContentJson(): String {
        val items = collectItems()
        val maxLine = browseInt("maxLineLength", 100)
        val texts = ArrayList<String>(items.size)
        for (item in items) {
            val text = describeNode(item)
            if (text.isNotBlank()) texts.add(wrapLine(text, maxLine))
        }
        return org.json.JSONArray(texts).toString()
    }

    private fun moveContainer(forward: Boolean) {
        val current = currentFocused() ?: run {
            say(NO_ELEMENT)
            return
        }
        val next = if (forward) {
            var child = if (current.childCount > 0) current.getChild(0) else null
            var depth = 0
            while (child != null && !isActionable(child) && depth < MAX_CLIMB) {
                child = if (child.childCount > 0) child.getChild(0) else null
                depth++
            }
            child
        } else {
            var parent = current.parent
            var depth = 0
            while (parent != null && !isActionable(parent) && depth < MAX_CLIMB) {
                parent = parent.parent
                depth++
            }
            parent
        }
        if (next == null) {
            say(NO_ELEMENT)
            return
        }
        if (!next.performAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS)) {
            speak(describeNode(next))
        }
    }

    private fun cycleWindow(forward: Boolean) {
        val windows = safeWindows()
        if (windows.size < 2) {
            say(NO_ELEMENT)
            return
        }
        val activeIndex = windows.indexOfFirst { it.isActive }
        val nextIndex = if (activeIndex < 0) 0 else
            (activeIndex + (if (forward) 1 else -1) + windows.size) % windows.size
        val root = windows[nextIndex].root ?: return
        val items = collectItems()
        val first = items.firstOrNull { item ->
            var parent = item.parent
            var found = false
            var depth = 0
            while (parent != null && depth < MAX_CLIMB) {
                if (parent == root) {
                    found = true
                    break
                }
                parent = parent.parent
                depth++
            }
            found
        }
        if (first == null) {
            speak(describeNode(root))
            return
        }
        if (!first.performAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS)) {
            speak(describeNode(first))
        }
    }

    private fun scroll(action: Int) {
        val anchor = currentFocused() ?: collectItems().firstOrNull() ?: run {
            say(NO_ELEMENT)
            return
        }
        val container = findScrollContainer(anchor)
        if (container == null) {
            say(NO_SCROLL)
            return
        }
        val done = try {
            container.performAction(action)
        } catch (t: Throwable) {
            false
        }
        if (!done) say(NO_SCROLL)
    }

    private fun spellLastPhrase() {
        if (lastSpoken.isEmpty()) {
            say(NO_ELEMENT)
            return
        }
        say(lastSpoken.map { it.toString() }.joinToString(" "))
    }

    private fun togglePause() {
        try {
            val result = Python.getInstance().getModule("reader").callAttr("toggle_pause").toString()
            say(if (result == "paused") PAUSED else RESUMED)
        } catch (t: Throwable) {
            Log.e(TAG, "toggle_pause failed", t)
        }
    }

    private fun adjustVolume(up: Boolean) {
        val manager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        manager.adjustStreamVolume(
            AudioManager.STREAM_MUSIC,
            if (up) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER,
            0,
        )
        val max = manager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val now = manager.getStreamVolume(AudioManager.STREAM_MUSIC)
        say(VOLUME + ": " + (now * 100 / max))
    }

    private fun clockText(): String {
        val locale = resources.configuration.locales[0]
        val format = SimpleDateFormat("EEEE d MMMM yyyy HH:mm", locale)
        return TIME + ": " + format.format(Date())
    }

    private fun batteryText(): String {
        val status = try {
            registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        } catch (t: Throwable) {
            null
        }
        val level = status?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = status?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        if (level < 0 || scale <= 0) return BATTERY + ": ?"
        return BATTERY + ": " + (level * 100 / scale)
    }

    /** Speak a message the user asked for, even if it repeats the last one. */
    private fun say(text: String) {
        lastSpoken = text
        if (!voiceFeedback) return
        try {
            speech?.stop()
        } catch (t: Throwable) {
            Log.w(TAG, "stop failed", t)
        }
        try {
            Python.getInstance().getModule("reader").callAttr("on_focus", text)
        } catch (t: Throwable) {
            Log.e(TAG, "on_focus failed", t)
        }
    }

    private fun requestMove(forward: Boolean) {
        navHandler?.post {
            try {
                moveFocus(forward)
            } catch (t: Throwable) {
                Log.e(TAG, "moveFocus failed", t)
            }
        }
    }

    private fun moveFocus(forward: Boolean) {
        var items = collectItems()
        if (items.isEmpty()) return

        val current = currentFocused()
        var index = if (current == null) -1 else items.indexOfFirst { it == current }
        var targetIndex = when {
            index < 0 -> if (forward) 0 else items.lastIndex
            forward -> index + 1
            else -> index - 1
        }

        if (targetIndex !in items.indices) {
            val anchor = items.getOrNull(index.coerceIn(0, items.lastIndex)) ?: return
            val scroller = findScrollContainer(anchor) ?: return
            val action = if (forward) {
                AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
            } else {
                AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
            }
            if (!scroller.performAction(action)) return

            Thread.sleep(SCROLL_SETTLE_MS)

            items = collectItems()
            if (items.isEmpty()) return
            val after = currentFocused()
            index = if (after == null) -1 else items.indexOfFirst { it == after }
            targetIndex = when {
                index < 0 -> if (forward) 0 else items.lastIndex
                forward -> index + 1
                else -> index - 1
            }
            if (targetIndex !in items.indices) return
        }

        val target = items[targetIndex]
        val label = describeNode(target)
        val moved = try {
            target.performAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS)
        } catch (t: Throwable) {
            false
        }
        Log.i(TAG, "move forward=" + forward + " [" + classNameOf(target) + "] -> " + label + " focus=" + moved)
        if (!moved) {
            speak(label)
        }
    }

    private fun currentFocused(): AccessibilityNodeInfo? {
        for (window in safeWindows()) {
            val root = window.root ?: continue
            val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_ACCESSIBILITY)
            if (focused != null) return focused
        }
        return null
    }

    private fun collectItems(): List<AccessibilityNodeInfo> {
        val result = ArrayList<AccessibilityNodeInfo>()
        val budget = intArrayOf(0)
        val screenLayout = browseBoolean("useScreenLayout", true)
        for (window in safeWindows()) {
            val root = window.root ?: continue
            val items = ArrayList<AccessibilityNodeInfo>()
            collect(root, items, false, 0, budget)
            if (screenLayout && items.size > 1) sortByScreenLayout(items)
            result.addAll(items)
        }
        return result
    }

    /** NVDA's "use screen layout": reading order follows where elements sit on the screen. */
    private fun sortByScreenLayout(items: MutableList<AccessibilityNodeInfo>) {
        val bounds = HashMap<AccessibilityNodeInfo, Rect>(items.size)
        for (node in items) {
            val rect = Rect()
            try {
                node.getBoundsInScreen(rect)
            } catch (t: Throwable) {
                rect.setEmpty()
            }
            bounds[node] = rect
        }
        items.sortWith { first, second ->
            val a = bounds[first] ?: return@sortWith 0
            val b = bounds[second] ?: return@sortWith 0
            when {
                a.top != b.top -> a.top.compareTo(b.top)
                a.left != b.left -> a.left.compareTo(b.left)
                else -> a.bottom.compareTo(b.bottom)
            }
        }
    }

    /** Break a long text into lines of at most [max] characters, as NVDA's max line length does. */
    private fun wrapLine(text: String, max: Int): String {
        if (max <= 0 || text.length <= max) return text
        val out = StringBuilder(text.length + 8)
        var lineLength = 0
        for (word in text.split(" ")) {
            if (lineLength > 0 && lineLength + 1 + word.length > max) {
                out.append('\n')
                lineLength = 0
            }
            if (lineLength > 0) {
                out.append(' ')
                lineLength++
            }
            out.append(word)
            lineLength += word.length
        }
        return out.toString()
    }

    private fun collect(
        node: AccessibilityNodeInfo,
        out: MutableList<AccessibilityNodeInfo>,
        insideActionable: Boolean,
        depth: Int,
        budget: IntArray
    ) {
        if (depth >= MAX_SEARCH_DEPTH) return
        if (!node.isVisibleToUser) return
        if (isStatusBarItem(node)) return

        val actionable = isActionable(node)
        if (actionable) {
            out.add(node)
        } else if (!insideActionable && ownLabel(node) != null) {
            out.add(node)
        }

        for (index in 0 until node.childCount) {
            if (budget[0] >= MAX_NODES) return
            val child = try {
                node.getChild(index)
            } catch (t: Throwable) {
                null
            } ?: continue
            budget[0]++
            collect(child, out, insideActionable || actionable, depth + 1, budget)
        }
    }

    private fun findScrollContainer(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var ancestor: AccessibilityNodeInfo? = node
        var climbed = 0
        while (ancestor != null && climbed < MAX_CLIMB) {
            if (ancestor.isScrollable) return ancestor
            ancestor = ancestor.parent
            climbed++
        }
        return null
    }

    /**
     * The status bar shows the clock, the battery and the signal. Those belong to the notification
     * shade, not to touch exploration, so they stay silent until the shade is actually open.
     */
    private fun isStatusBarItem(node: AccessibilityNodeInfo): Boolean {
        val window = try {
            node.window
        } catch (t: Throwable) {
            null
        } ?: return false

        if (window.type != AccessibilityWindowInfo.TYPE_SYSTEM) return false

        val bounds = Rect()
        window.getBoundsInScreen(bounds)
        val limit = resources.displayMetrics.heightPixels / STATUS_BAR_DIVISOR
        // Only the strip along the top is the status bar. The navigation bar sits at the bottom
        // and must stay reachable: back, home and recents are how the user gets out of anything.
        return bounds.height() < limit && bounds.top < limit
    }

    private fun safeWindows(): List<AccessibilityWindowInfo> = try {
        windows ?: emptyList()
    } catch (t: Throwable) {
        emptyList()
    }

    /**
     * Typing echo. Android gives us the field's text, so we work out what was typed and hand the
     * characters to NVDA, which owns the echo rules: characters, whole words, and in which fields.
     */
    private fun announceTyping(event: AccessibilityEvent) {
        if (event.isPassword) {
            typingTracker.reset()
            return
        }

        val newText = event.text?.firstOrNull()?.toString().orEmpty()
        val key = event.windowId.toString() + ":" + event.className
        val change = typingTracker.update(key, event.beforeText?.toString(), newText)

        if (change.isEmpty) return

        val typed = if (change.inserted.isNotEmpty()) {
            change.inserted
        } else {
            // A backspace tells NVDA to drop the last character from its typed-word buffer.
            BACKSPACE.repeat(minOf(change.deleted.length, MAX_TYPING_ECHO))
        }

        if (typed.isNotEmpty() && typed != BACKSPACE) {
            lastTypedChar = typed.last()
            lastTypedAt = System.currentTimeMillis()
        }
        Log.i(TAG, "typing echo length=" + typed.length)
        try {
            Python.getInstance().getModule("reader").callAttr("on_typed", typed)
        } catch (t: Throwable) {
            Log.e(TAG, "on_typed failed", t)
        }
    }

    /**
     * The caret moved, or text was selected or unselected.
     *
     * NVDA announces both: the character or word the caret passes over, and the text a selection
     * covers. Typing is already announced by the typing echo, so a caret step that is simply the
     * echo of the character just typed is skipped rather than said twice.
     */
    private fun onSelectionChanged(event: AccessibilityEvent) {
        val node = event.source ?: return
        if (node.isPassword) return
        val content = nodeText(node) ?: return

        // Automatic pass-through on caret movement: moving the caret inside an editable field
        // turns focus mode on for the same field.
        if (!focusMode && node.isEditable && browseBoolean("enableOnPageLoad", true) &&
            browseBoolean("autoPassThroughOnCaretMove", false)
        ) {
            val indication = updateFocusMode(node)
            if (indication != null) {
                say(indication)
                return
            }
        }

        var start = event.fromIndex
        var end = event.toIndex
        if (start < 0 || end < 0) {
            start = node.textSelectionStart
            end = node.textSelectionEnd
        }
        if (start < 0 || end < 0) return

        if (start != end) {
            val from = minOf(start, end).coerceIn(0, content.length)
            val to = maxOf(start, end).coerceIn(0, content.length)
            if (to <= from) return
            val chosen = content.substring(from, to)
            if (chosen == lastSelectionText) return
            lastSelectionText = chosen
            say(limit(chosen))
            return
        }

        lastSelectionText = ""
        if (!echoCharacters()) return
        // The character the caret just passed, the way a reader announces a caret step.
        val index = start - 1
        if (index !in content.indices) return
        val character = content[index]
        if (character.isWhitespace()) return
        val typedRecently = character == lastTypedChar &&
            System.currentTimeMillis() - lastTypedAt < TYPING_DEDUPE_MS
        if (typedRecently) return
        say(character.toString())
    }

    /** The editable text of a node, or its label when the node carries no text of its own. */
    private fun nodeText(node: AccessibilityNodeInfo): String? {
        node.text?.toString()?.let { if (it.isNotEmpty()) return it }
        node.contentDescription?.toString()?.let { if (it.isNotEmpty()) return it }
        return ownLabel(node)
    }

    /** NVDA's "Speak typed characters" setting, read from NVDA's config rather than kept here. */
    private fun echoCharacters(): Boolean = try {
        val values = org.json.JSONObject(
            Python.getInstance().getModule("reader").callAttr("get_settings").toString(),
        )
        values.optBoolean("echoChars", true)
    } catch (t: Throwable) {
        true
    }

    /** The clipboard's text, if it holds any. */
    private fun clipboardText(): String? = try {
        val manager = getSystemService(CLIPBOARD_SERVICE) as? android.content.ClipboardManager
        val clip = manager?.primaryClip
        if (clip == null || clip.itemCount == 0) null else clip.getItemAt(0).coerceToText(this)?.toString()
    } catch (t: Throwable) {
        DiagnosticLog.add("clipboard read failed: " + t)
        null
    }

    /** NVDA's "copy last spoken information": put it back on the clipboard, no speech. */
    private fun copyLastSpoken() {
        if (lastSpoken.isEmpty()) {
            say(getString(R.string.reader_clipboard_empty))
            return
        }
        try {
            val manager = getSystemService(CLIPBOARD_SERVICE) as? android.content.ClipboardManager
            manager?.setPrimaryClip(android.content.ClipData.newPlainText(CLIP_LABEL, lastSpoken))
            DiagnosticLog.add("copied last spoken, " + lastSpoken.length + " chars")
            say(getString(R.string.reader_copied))
        } catch (t: Throwable) {
            DiagnosticLog.add("copy last spoken failed: " + t)
        }
    }

    /** The text currently selected in the focused field, if there is a selection. */
    private fun selectionText(): String? {
        val focused = currentFocused() ?: return null
        val text = nodeText(focused) ?: return null
        val start = focused.textSelectionStart
        val end = focused.textSelectionEnd
        if (start < 0 || end < 0 || start == end) return null
        val from = minOf(start, end).coerceIn(0, text.length)
        val to = maxOf(start, end).coerceIn(0, text.length)
        if (to <= from) return null
        return limit(text.substring(from, to))
    }

    private fun speak(text: String?) {
        if (text.isNullOrBlank()) return
        lastSpoken = text
        if (!voiceFeedback) return
        if (isRepeat(text)) return

        // A new element interrupts whatever is still being spoken: the finger must win.
        try {
            speech?.stop()
        } catch (t: Throwable) {
            Log.w(TAG, "stop failed", t)
        }

        try {
            Python.getInstance().getModule("reader").callAttr("on_focus", text)
        } catch (t: Throwable) {
            Log.e(TAG, "on_focus failed", t)
        }
    }

    /**
     * The element under the finger is often a container with no actions of its own. Climb to the
     * nearest ancestor that can be focused, and stop at a scrolling container so a list does not
     * turn into one announcement for the whole screen.
     */
    private fun findFocusTarget(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (isActionable(node)) return node

        var ancestor = node.parent
        var climbed = 0
        while (ancestor != null && climbed < MAX_CLIMB) {
            if (ancestor.isScrollable) break
            if (isActionable(ancestor)) return ancestor
            ancestor = ancestor.parent
            climbed++
        }

        return if (ownLabel(node) != null) node else null
    }

    /** Label, then role, then state: "حفظ، زر" reads better than a bare word. */
    private fun describeNode(node: AccessibilityNodeInfo): String {
        val label = if (node.isPassword) {
            getString(R.string.reader_password)
        } else {
            ownLabel(node) ?: descendantText(node)
        }

        val parts = ArrayList<String>(3)
        if (!label.isNullOrBlank()) parts.add(label)

        // Some apps already say the role in the label. Saying it again is what made it read
        // "زر، زر": the element keeps its own words, and we only add what is missing.
        val role = roleOf(node)
        if (role != null && !mentions(label, role)) {
            parts.add(role)
        } else if (parts.isEmpty() && node.isClickable) {
            parts.add(getString(R.string.reader_role_button))
        }

        if (node.isCheckable) {
            val checked = getString(R.string.reader_state_checked)
            val unchecked = getString(R.string.reader_state_unchecked)
            if (!mentions(label, checked) && !mentions(label, unchecked)) {
                parts.add(if (node.isChecked) checked else unchecked)
            }
        }
        if (!node.isEnabled && !mentions(label, getString(R.string.reader_state_disabled))) {
            parts.add(getString(R.string.reader_state_disabled))
        }
        if (AdvancedPrefs.speakHints(this) && node.isClickable && node.isEnabled &&
            !node.isEditable && !node.isPassword &&
            !mentions(label, getString(R.string.hint_double_tap))) {
            parts.add(getString(R.string.hint_double_tap))
        }

        return limit(parts.joinToString(SEPARATOR))
    }

    /** Text of the children, used only when the node has no label of its own. */
    private fun descendantText(node: AccessibilityNodeInfo): String? {
        val parts = ArrayList<String>()
        gather(node, parts, 0, intArrayOf(0))
        return if (parts.isEmpty()) null else parts.joinToString(SEPARATOR)
    }

    private fun gather(
        node: AccessibilityNodeInfo,
        parts: MutableList<String>,
        depth: Int,
        budget: IntArray
    ) {
        if (depth >= MAX_SEARCH_DEPTH) return

        for (index in 0 until node.childCount) {
            if (budget[0] >= MAX_NODES) return
            val child = try {
                node.getChild(index)
            } catch (t: Throwable) {
                null
            } ?: continue
            budget[0]++

            if (!child.isVisibleToUser) continue
            if (isActionable(child)) continue

            val label = ownLabel(child)
            if (label != null) parts.add(label)
            gather(child, parts, depth + 1, budget)
        }
    }

    /** A dialog is read whole: its text and its buttons, in order, so nothing is left out. */
    private fun looksLikeDialog(node: AccessibilityNodeInfo, depth: Int): Boolean {
        if (depth > MAX_DIALOG_DEPTH) return false

        val name = node.className?.toString() ?: ""
        if (name.contains("Dialog") || name.contains("PopupWindow")) return true

        for (index in 0 until node.childCount) {
            val child = try {
                node.getChild(index)
            } catch (t: Throwable) {
                null
            } ?: continue
            if (looksLikeDialog(child, depth + 1)) return true
        }
        return false
    }

    private fun dialogBody(node: AccessibilityNodeInfo, title: String?): String? {
        val parts = ArrayList<String>()
        collectDialog(node, parts, title, 0, intArrayOf(0))
        return if (parts.isEmpty()) null else limit(parts.joinToString(SEPARATOR), MAX_DIALOG_CHARS)
    }

    private fun collectDialog(
        node: AccessibilityNodeInfo,
        parts: MutableList<String>,
        title: String?,
        depth: Int,
        budget: IntArray
    ) {
        if (depth >= MAX_SEARCH_DEPTH + 2) return

        for (index in 0 until node.childCount) {
            if (budget[0] >= MAX_NODES) return
            val child = try {
                node.getChild(index)
            } catch (t: Throwable) {
                null
            } ?: continue
            budget[0]++

            if (!child.isVisibleToUser) continue

            val label = if (child.isPassword) getString(R.string.reader_password) else ownLabel(child)
            if (label != null && label != title && !parts.contains(label)) {
                parts.add(label)
            }
            collectDialog(child, parts, title, depth + 1, budget)
        }
    }

    private fun mentions(label: String?, word: String): Boolean =
        label != null && word.isNotEmpty() && label.contains(word)

    private fun ownLabel(node: AccessibilityNodeInfo): String? = firstNonBlank(
        node.contentDescription?.toString(),
        node.text?.toString(),
        node.hintText?.toString()
    )

    private fun isActionable(node: AccessibilityNodeInfo): Boolean =
        node.isClickable || node.isLongClickable || node.isCheckable || node.isEditable

    private fun roleOf(node: AccessibilityNodeInfo): String? {
        val name = node.className?.toString()
        if (name != null) {
            when {
                name.contains("CheckBox") -> return getString(R.string.reader_role_checkbox)
                name.contains("RadioButton") -> return getString(R.string.reader_role_radio)
                name.contains("Switch") || name.contains("ToggleButton") ->
                    return getString(R.string.reader_role_switch)
                name.contains("EditText") -> return getString(R.string.reader_role_edit)
                name.endsWith("Button") -> return getString(R.string.reader_role_button)
            }
        }
        return if (node.isEditable) getString(R.string.reader_role_edit) else null
    }

    private fun classNameOf(node: AccessibilityNodeInfo): String =
        node.className?.toString()?.substringAfterLast('.') ?: "none"

    private fun sourceOf(event: AccessibilityEvent): AccessibilityNodeInfo? = try {
        event.source
    } catch (t: Throwable) {
        null
    }

    private fun firstNonBlank(vararg values: String?): String? {
        for (value in values) {
            if (!value.isNullOrBlank()) {
                return value.trim()
            }
        }
        return null
    }

    /** One announcement should be one thing: anything longer is cut at a word boundary. */
    private fun limit(text: String, max: Int = MAX_ANNOUNCEMENT): String {
        if (text.length <= max) {
            return text
        }
        val cut = text.substring(0, max)
        val space = cut.lastIndexOf(' ')
        return if (space > 0) cut.substring(0, space) else cut
    }

    private fun isRepeat(text: String): Boolean {
        val now = SystemClock.elapsedRealtime()
        val repeat = text == lastText && now - lastAt < REPEAT_WINDOW_MS
        lastText = text
        lastAt = now
        return repeat
    }

    /** What Android says is enabled right now, so a report can show who else is running. */
    private fun logEnabledServices() {
        val manager = getSystemService(AccessibilityManager::class.java) ?: return
        val list = try {
            manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
                .joinToString("; ") { info ->
                    val service = info.resolveInfo?.serviceInfo
                    (service?.packageName ?: "?") + " feedback=" + info.feedbackType
                }
        } catch (t: Throwable) {
            "failed: " + t
        }
        Log.i(TAG, "enabled services: " + list)
    }

    private fun eventName(type: Int): String = when (type) {
        AccessibilityEvent.TYPE_VIEW_FOCUSED -> "focused"
        AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED -> "accessibilityFocused"
        AccessibilityEvent.TYPE_VIEW_HOVER_ENTER -> "hoverEnter"
        AccessibilityEvent.TYPE_VIEW_HOVER_EXIT -> "hoverExit"
        AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED -> "textChanged"
        AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> "windowStateChanged"
        else -> type.toString()
    }

    /**
     * Android interrupts us when something else takes the audio, an incoming call for instance.
     * Speech must stop through NVDA's own cancel path, so its queue and the sink agree afterwards,
     * and the Android engine must stop too because both can be talking.
     */
    /**
     * Volume keys as reader shortcuts, when the switch in Advanced settings is on. The key is
     * consumed so it does not also change the phone's media volume unless the user mapped it to
     * volume up or down.
     */
    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (!AdvancedPrefs.volumeKeyShortcuts(this)) return super.onKeyEvent(event)
        val action = when (event.keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP -> AdvancedPrefs.volumeUpAction(this)
            KeyEvent.KEYCODE_VOLUME_DOWN -> AdvancedPrefs.volumeDownAction(this)
            else -> return super.onKeyEvent(event)
        }
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            navHandler?.post {
                try {
                    runGestureAction(action)
                } catch (t: Throwable) {
                    Log.e(TAG, "volume shortcut failed: " + action, t)
                }
            }
        }
        return true
    }

    override fun onInterrupt() {
        DiagnosticLog.add("reader interrupted, cancelling speech")
        try {
            speech?.stop()
        } catch (t: Throwable) {
            Log.w(TAG, "stop failed", t)
        }
        navHandler?.post {
            try {
                Python.getInstance().getModule("reader").callAttr("cancel_speech")
            } catch (t: Throwable) {
                Log.e(TAG, "cancel_speech failed", t)
            }
        }
    }

    /**
     * Android unbinds the service both when the user switches the reader off and when the system
     * recycles it. The exit earcon belongs to the first case only.
     */
    override fun onUnbind(intent: Intent?): Boolean {
        val enabled = isReaderEnabled()
        DiagnosticLog.add(
            "unbind: reader " + (if (enabled) "still enabled, so no exit sound" else "switched off")
        )
        if (!enabled) playExitSound("unbound")
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        if (!isReaderEnabled()) playExitSound("destroyed")
        stopStartSound()
        SoundScheme.release()
        eventQueue?.shutdown()
        eventQueue = null
        stopNavigationThread()
        // ReaderBridge holds this service: leaving it set would run commands against a dead one.
        ReaderBridge.detach(this)
        SpeechBridge.detach()
        speech?.shutdown()
        speech = null
        super.onDestroy()
    }

    // What a gesture says when it has nothing to report, in the app language.
    private val SEPARATOR: String get() = getString(R.string.reader_separator)
    private val NO_ELEMENT: String get() = getString(R.string.reader_no_element)
    private val NO_SCROLL: String get() = getString(R.string.reader_no_scroll)
    private val UNAVAILABLE: String get() = getString(R.string.reader_gesture_unavailable)
    private val VOICE_ON: String get() = getString(R.string.reader_voice_on)
    private val VOICE_OFF: String get() = getString(R.string.reader_voice_off)
    private val PAUSED: String get() = getString(R.string.reader_paused)
    private val RESUMED: String get() = getString(R.string.reader_resumed)
    private val VOLUME: String get() = getString(R.string.reader_volume)
    private val TIME: String get() = getString(R.string.reader_time)
    private val BATTERY: String get() = getString(R.string.reader_battery)

    private companion object {
        // Same tag as SpeechController so both kinds of line reach the same log report.
        const val TAG = "NVDroid"

        const val NAV_THREAD_NAME = "nvdroid-nav"
        const val SAY_ALL_THREAD_NAME = "nvda-say-all"
        const val TYPING_DEDUPE_MS = 700L
        const val CLIP_LABEL = "NV Droid"
        val SCROLL_COMMANDS = setOf(
            "SCROLL_FORWARD",
            "SCROLL_BACK",
            "SCROLL_UP",
            "SCROLL_DOWN",
            "SCROLL_LEFT",
            "SCROLL_RIGHT",
        )

        const val MAX_ANNOUNCEMENT = 200
        const val MAX_DIALOG_CHARS = 400
        const val MAX_TYPING_ECHO = 200
        const val BACKSPACE = "\b"
        const val MAX_SEARCH_DEPTH = 40
        const val MAX_DIALOG_DEPTH = 3
        const val MAX_NODES = 800
        const val MAX_CLIMB = 6
        const val REPEAT_WINDOW_MS = 300L
        const val SCROLL_SETTLE_MS = 150L
        const val SOUND_DEBOUNCE_MS = 2000L
        const val STATUS_BAR_DIVISOR = 8

        const val BROWSE_REFRESH_MS = 1000L

        val HANDLED_TYPES = intArrayOf(
            AccessibilityEvent.TYPE_VIEW_HOVER_ENTER,
            AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED,
            AccessibilityEvent.TYPE_VIEW_TEXT_SELECTION_CHANGED,
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
        )
    }
}
