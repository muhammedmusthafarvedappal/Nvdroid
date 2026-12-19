package org.talkingeye.nvda

import android.accessibilityservice.AccessibilityService
import android.os.SystemClock
import android.view.MotionEvent

/**
 * Turns a gesture into the action the user assigned to it.
 *
 * Two sources feed it:
 *  - AccessibilityService.onGesture is the primary source on every Android version (API 16+),
 *    including Android 10 through 17. Android's own AccessibilityGestureDetector recognises and
 *    reports the one-finger swipes, the multi-finger taps and swipes, the two-direction swipes
 *    (GESTURE_SWIPE_*_AND_*, ids 5-16) and the angle swipes, so all of TalkBack's gesture
 *    families are available on Android 10, 11, 12 and 13 as well as 14-17.
 *  - AccessibilityService.onMotionEvent, available from Android 14 (API 34) when the service asks
 *    for flagSendMotionEvents, gives the raw touch stream. It is used only as a backup when the
 *    platform recogniser did not report anything for the same touch sequence, so swipes the
 *    platform missed still fire, and a gesture the platform did report is never fired twice.
 *
 * TalkBack itself recognises everything from raw events, but the code that feeds it raw events is
 * not in its open source repository, so this file is our own equivalent, with TalkBack's gesture
 * names and defaults.
 */
internal class GestureEngine(
    private val service: AccessibilityService,
    private val perform: (commandId: String) -> Boolean,
    /** Whether a non-command single-finger gesture is consumed (NVDA's trapNonCommandGestures). */
    private val trapGestures: () -> Boolean = { true },
) {

    /** Raw touch tracking: fallback for the gestures the platform detector missed. */
    private val path = ArrayList<FloatArray>()
    private var tracking = false
    private var maxPointers = 0
    private var downAt = 0L
    private var travel = 0f
    private var lastSystemGestureAt = 0L
    private val lastFired = HashMap<String, Long>()

    private val density: Float
        get() = service.resources.displayMetrics.density

    fun onSystemGesture(gestureId: Int): Boolean {
        // The platform recognised this touch sequence; the raw backup steps aside until the
        // fingers lift so one swipe cannot produce two actions.
        lastSystemGestureAt = SystemClock.uptimeMillis()
        val name = gestureNameForSystemId(gestureId) ?: return false
        return fire(name)
    }

    fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                path.clear()
                tracking = true
                maxPointers = 1
                downAt = event.eventTime
                travel = 0f
                path.add(floatArrayOf(event.x, event.y))
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                maxPointers = maxOf(maxPointers, event.pointerCount)
            }
            MotionEvent.ACTION_MOVE -> if (tracking) {
                path.add(floatArrayOf(event.x, event.y))
                if (path.size > 1) {
                    val previous = path[path.size - 2]
                    travel += Math.hypot(
                        (event.x - previous[0]).toDouble(),
                        (event.y - previous[1]).toDouble(),
                    ).toFloat()
                }
            }
            MotionEvent.ACTION_UP -> {
                if (!tracking) return false
                tracking = false
                path.add(floatArrayOf(event.x, event.y))
                // If the platform recogniser delivered a gesture for this touch sequence, it owns
                // the gesture; the raw recogniser only fills in what the platform missed.
                if (lastSystemGestureAt >= downAt) return false
                val duration = event.eventTime - downAt
                // A three-finger tap: the platform usually reports this itself, but an OEM build
                // that does not would leave the gesture dead, so we recognise it from the raw path
                // too. The debounce keeps the two paths from firing it twice.
                if (maxPointers == 3 && duration <= TAP_MS && travel <= TAP_SLOP_DP * density) {
                    return fire("3finger_1tap")
                }
                if (maxPointers != 1) return false
                val name = twoDirectionGesture(duration) ?: straightSwipeGesture(duration) ?: return false
                return fire(name)
            }
            MotionEvent.ACTION_CANCEL -> {
                tracking = false
                maxPointers = 0
            }
        }
        return false
    }

    private fun fire(gestureId: String): Boolean {
        // One gesture, one action: the platform id and our own recogniser must not both fire.
        val now = System.currentTimeMillis()
        val previous = lastFired[gestureId] ?: 0L
        if (now - previous < DEBOUNCE_MS) return true
        lastFired[gestureId] = now
        val commandId = GesturePrefs.commandFor(service, gestureId)
        if (commandId == GestureCatalog.UNASSIGNED) {
            // An unassigned multi-finger gesture belongs to the system, not to us: returning true
            // would swallow it, which is how the notification shade stopped opening. Single-finger
            // gestures are still consumed, so a stray swipe never reaches the system as a back
            // gesture.
            val multiFinger = gestureId.startsWith("2finger") ||
                gestureId.startsWith("3finger") ||
                gestureId.startsWith("4finger")
            val trapped = !multiFinger && trapGestures()
            DiagnosticLog.add(
                "gesture " + GestureCatalog.gestureTitle(gestureId, service) +
                    ": unassigned, passed to system=" + !trapped,
            )
            return trapped
        }
        if (AdvancedPrefs.vibration(service)) AdvancedPrefs.vibrate(service)
        val done = perform(commandId)
        DiagnosticLog.add(
            "gesture " + GestureCatalog.gestureTitle(gestureId, service) + " -> " + commandId + " done=" + done,
        )
        return done
    }

    /**
     * A single stroke that goes one way and then the other, which is the gesture family TalkBack
     * calls back-and-forth. TalkBack's ids name the content direction, which is the mirror of the
     * finger's physical direction: finger moving right is the id "left", moving left is "right".
     * Runs shorter than [RUN_DP] are treated as finger jitter and dropped, so an ordinary slightly
     * curved swipe is not mistaken for a two-direction gesture.
     */
    private fun twoDirectionGesture(durationMs: Long): String? {
        if (durationMs > TWO_DIRECTION_MAX_MS) return null
        if (path.size < 4) return null
        val step = STEP_DP * density
        val segments = ArrayList<Pair<String, Float>>()
        for (index in 1 until path.size) {
            val dx = path[index][0] - path[index - 1][0]
            val dy = path[index][1] - path[index - 1][1]
            if (Math.abs(dx) < step && Math.abs(dy) < step) continue
            val horizontal = Math.abs(dx) >= Math.abs(dy)
            val direction = if (horizontal) {
                if (dx > 0) "left" else "right"
            } else {
                if (dy > 0) "down" else "up"
            }
            val length = if (horizontal) Math.abs(dx) else Math.abs(dy)
            if (segments.isNotEmpty() && segments.last().first == direction) {
                val lastIndex = segments.lastIndex
                segments[lastIndex] = Pair(direction, segments[lastIndex].second + length)
            } else {
                segments.add(Pair(direction, length))
            }
        }
        val minRun = RUN_DP * density
        val runs = ArrayList<Pair<String, Float>>()
        for (segment in segments) {
            if (segment.second < minRun) continue
            if (runs.isNotEmpty() && runs.last().first == segment.first) {
                val lastIndex = runs.lastIndex
                runs[lastIndex] = Pair(segment.first, runs[lastIndex].second + segment.second)
            } else {
                runs.add(segment)
            }
        }
        if (runs.size != 2 || runs[0].first == runs[1].first) return null
        val candidate = runs[0].first + "_and_" + runs[1].first
        return if (GestureCatalog.gestureById.containsKey(candidate)) candidate else null
    }

    /**
     * A straight single-finger swipe, read from the raw path as a backup for the platform's own
     * onGesture delivery. A straight stroke is one whose path stays close to the line between its
     * ends (travel close to the end-to-end distance), so a back-and-forth gesture is left to
     * [twoDirectionGesture] and a near-diagonal swipe is left to the platform's angle gestures.
     * The direction names follow TalkBack's ids: finger moving right is "left" (next item),
     * moving left is "right" (previous item), up is "up" and down is "down".
     */
    private fun straightSwipeGesture(durationMs: Long): String? {
        if (path.size < 2) return null
        if (durationMs > SWIPE_MAX_MS) return null
        val start = path.first()
        val end = path.last()
        val dx = end[0] - start[0]
        val dy = end[1] - start[1]
        val distance = Math.hypot(dx.toDouble(), dy.toDouble()).toFloat()
        if (distance < STRAIGHT_SWIPE_DP * density) return null
        if (travel > distance * STRAIGHT_RATIO) return null
        val absX = Math.abs(dx)
        val absY = Math.abs(dy)
        if (minOf(absX, absY) > maxOf(absX, absY) * DIAGONAL_REJECT) return null
        val name = if (absX > absY) {
            if (dx > 0) "left" else "right"
        } else {
            if (dy > 0) "down" else "up"
        }
        return if (GestureCatalog.gestureById.containsKey(name)) name else null
    }

    companion object {
        private const val STEP_DP = 4f
        private const val RUN_DP = 24f
        private const val TAP_MS = 300L
        private const val TAP_SLOP_DP = 16f
        private const val DEBOUNCE_MS = 400L
        private const val SWIPE_MAX_MS = 1200L
        private const val TWO_DIRECTION_MAX_MS = 1500L
        private const val STRAIGHT_SWIPE_DP = 48f
        private const val STRAIGHT_RATIO = 1.9f
        private const val DIAGONAL_REJECT = 0.6f

        /**
         * Android's own gesture ids mapped to TalkBack's gesture names. Ids that Android reports
         * and TalkBack has no name for are left out on purpose.
         *
         * The two-direction ids are named by the finger's physical directions. TalkBack's ids name
         * the content direction, so every horizontal direction is mirrored: Android's
         * GESTURE_SWIPE_LEFT_AND_RIGHT (finger left, then right) is "right_and_left", the id whose
         * screen title is "Swipe left then right".
         */
        fun gestureNameForSystemId(systemId: Int): String? = when (systemId) {
            AccessibilityService.GESTURE_SWIPE_UP -> "up"
            AccessibilityService.GESTURE_SWIPE_DOWN -> "down"
            AccessibilityService.GESTURE_SWIPE_RIGHT -> "left"
            AccessibilityService.GESTURE_SWIPE_LEFT -> "right"
            AccessibilityService.GESTURE_SWIPE_LEFT_AND_RIGHT -> "right_and_left"
            AccessibilityService.GESTURE_SWIPE_RIGHT_AND_LEFT -> "left_and_right"
            AccessibilityService.GESTURE_SWIPE_UP_AND_DOWN -> "up_and_down"
            AccessibilityService.GESTURE_SWIPE_DOWN_AND_UP -> "down_and_up"
            AccessibilityService.GESTURE_SWIPE_LEFT_AND_UP -> "right_and_up"
            AccessibilityService.GESTURE_SWIPE_LEFT_AND_DOWN -> "right_and_down"
            AccessibilityService.GESTURE_SWIPE_RIGHT_AND_UP -> "left_and_up"
            AccessibilityService.GESTURE_SWIPE_RIGHT_AND_DOWN -> "left_and_down"
            AccessibilityService.GESTURE_SWIPE_UP_AND_LEFT -> "up_and_right"
            AccessibilityService.GESTURE_SWIPE_UP_AND_RIGHT -> "up_and_left"
            AccessibilityService.GESTURE_SWIPE_DOWN_AND_LEFT -> "down_and_right"
            AccessibilityService.GESTURE_SWIPE_DOWN_AND_RIGHT -> "down_and_left"
            AccessibilityService.GESTURE_2_FINGER_SINGLE_TAP -> "2finger_1tap"
            AccessibilityService.GESTURE_2_FINGER_DOUBLE_TAP -> "2finger_2tap"
            AccessibilityService.GESTURE_2_FINGER_DOUBLE_TAP_AND_HOLD -> "2finger_2tap_hold"
            AccessibilityService.GESTURE_2_FINGER_TRIPLE_TAP -> "2finger_3tap"
            AccessibilityService.GESTURE_2_FINGER_TRIPLE_TAP_AND_HOLD -> "2finger_3tap_hold"
            AccessibilityService.GESTURE_2_FINGER_SWIPE_UP -> "2finger_swipe_up"
            AccessibilityService.GESTURE_2_FINGER_SWIPE_DOWN -> "2finger_swipe_down"
            AccessibilityService.GESTURE_2_FINGER_SWIPE_RIGHT -> "2finger_swipe_left"
            AccessibilityService.GESTURE_2_FINGER_SWIPE_LEFT -> "2finger_swipe_right"
            AccessibilityService.GESTURE_3_FINGER_SINGLE_TAP -> "3finger_1tap"
            AccessibilityService.GESTURE_3_FINGER_SINGLE_TAP_AND_HOLD -> "3finger_1tap_hold"
            AccessibilityService.GESTURE_3_FINGER_DOUBLE_TAP -> "3finger_2tap"
            AccessibilityService.GESTURE_3_FINGER_DOUBLE_TAP_AND_HOLD -> "3finger_2tap_hold"
            AccessibilityService.GESTURE_3_FINGER_TRIPLE_TAP -> "3finger_3tap"
            AccessibilityService.GESTURE_3_FINGER_TRIPLE_TAP_AND_HOLD -> "3finger_3tap_hold"
            AccessibilityService.GESTURE_3_FINGER_SWIPE_UP -> "3finger_swipe_up"
            AccessibilityService.GESTURE_3_FINGER_SWIPE_DOWN -> "3finger_swipe_down"
            AccessibilityService.GESTURE_3_FINGER_SWIPE_RIGHT -> "3finger_swipe_left"
            AccessibilityService.GESTURE_3_FINGER_SWIPE_LEFT -> "3finger_swipe_right"
            AccessibilityService.GESTURE_4_FINGER_SINGLE_TAP -> "4finger_1tap"
            AccessibilityService.GESTURE_4_FINGER_DOUBLE_TAP -> "4finger_2tap"
            AccessibilityService.GESTURE_4_FINGER_DOUBLE_TAP_AND_HOLD -> "4finger_2tap_hold"
            AccessibilityService.GESTURE_4_FINGER_TRIPLE_TAP -> "4finger_3tap"
            AccessibilityService.GESTURE_4_FINGER_SWIPE_UP -> "4finger_swipe_up"
            AccessibilityService.GESTURE_4_FINGER_SWIPE_DOWN -> "4finger_swipe_down"
            AccessibilityService.GESTURE_4_FINGER_SWIPE_RIGHT -> "4finger_swipe_left"
            AccessibilityService.GESTURE_4_FINGER_SWIPE_LEFT -> "4finger_swipe_right"
            else -> null
        }
    }
}
