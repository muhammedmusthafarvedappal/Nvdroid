package org.talkingeye.nvda

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/**
 * The settings of the Advanced settings screen.
 *
 * They are the port's own extras, outside NVDA's config: touch feedback and what happens when
 * the reader starts. They are read on every use rather than cached, so a change on the screen
 * takes effect at the next gesture or start without restarting the service.
 */
object AdvancedPrefs {

    private const val PREFS = "talkingeye_advanced"
    private const val KEY_VIBRATION = "vibration"
    private const val KEY_EXPLORE_VIBRATION = "explore_vibration"
    private const val KEY_SCREEN_VIBRATION = "screen_change_vibration"
    private const val KEY_STARTUP_SOUND = "startup_sound"
    private const val KEY_STARTUP_VIBRATION = "startup_vibration"
    private const val KEY_EXIT_SOUND = "exit_sound"
    private const val KEY_STRENGTH = "vibration_strength"
    private const val KEY_SOUND_SCHEMES = "sound_schemes"
    private const val KEY_VOLUME_SHORTCUTS = "volume_key_shortcuts"
    private const val KEY_VOLUME_UP_ACTION = "volume_up_action"
    private const val KEY_VOLUME_DOWN_ACTION = "volume_down_action"
    private const val KEY_SPEAK_HINTS = "speak_hints"
    private const val KEY_KEYBOARD_TAP_MODE = "keyboard_tap_mode"
    private const val KEY_VOICE_RECORD_STOP = "voice_record_stop"

    const val STRENGTH_SHORT = "short"
    const val STRENGTH_MEDIUM = "medium"
    const val STRENGTH_LONG = "long"

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun vibration(context: Context): Boolean = prefs(context).getBoolean(KEY_VIBRATION, false)

    fun setVibration(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_VIBRATION, value).apply()
    }

    // One master vibration switch covers exploration, screen changes and startup. The old
    // per-item keys stay in prefs only so an old install does not crash on read; they no longer
    // control anything on their own.
    fun exploreVibration(context: Context): Boolean = vibration(context)

    fun screenChangeVibration(context: Context): Boolean = vibration(context)

    fun soundSchemes(context: Context): Boolean = prefs(context).getBoolean(KEY_SOUND_SCHEMES, true)

    fun setSoundSchemes(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_SOUND_SCHEMES, value).apply()
    }

    fun startupSound(context: Context): Boolean = prefs(context).getBoolean(KEY_STARTUP_SOUND, true)

    fun setStartupSound(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_STARTUP_SOUND, value).apply()
    }

    fun exitSound(context: Context): Boolean = prefs(context).getBoolean(KEY_EXIT_SOUND, true)

    fun setExitSound(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_EXIT_SOUND, value).apply()
    }

    fun startupVibration(context: Context): Boolean = vibration(context)

    fun volumeKeyShortcuts(context: Context): Boolean =
        prefs(context).getBoolean(KEY_VOLUME_SHORTCUTS, false)

    fun setVolumeKeyShortcuts(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_VOLUME_SHORTCUTS, value).apply()
    }

    const val VOLUME_ACTION_INCREASE = "INCREASE_VOLUME"
    const val VOLUME_ACTION_DECREASE = "DECREASE_VOLUME"
    const val VOLUME_ACTION_NEXT = "NEXT"
    const val VOLUME_ACTION_PREVIOUS = "PREVIOUS"
    const val VOLUME_ACTION_READ_TOP = "READ_FROM_TOP"
    const val VOLUME_ACTION_PAUSE = "PAUSE_OR_RESUME_FEEDBACK"

    val VOLUME_ACTIONS = listOf(
        VOLUME_ACTION_INCREASE,
        VOLUME_ACTION_DECREASE,
        VOLUME_ACTION_NEXT,
        VOLUME_ACTION_PREVIOUS,
        VOLUME_ACTION_READ_TOP,
        VOLUME_ACTION_PAUSE,
    )

    fun volumeUpAction(context: Context): String {
        val value = prefs(context).getString(KEY_VOLUME_UP_ACTION, VOLUME_ACTION_INCREASE) ?: VOLUME_ACTION_INCREASE
        return if (value in VOLUME_ACTIONS) value else VOLUME_ACTION_INCREASE
    }

    fun volumeDownAction(context: Context): String {
        val value = prefs(context).getString(KEY_VOLUME_DOWN_ACTION, VOLUME_ACTION_DECREASE) ?: VOLUME_ACTION_DECREASE
        return if (value in VOLUME_ACTIONS) value else VOLUME_ACTION_DECREASE
    }

    fun setVolumeUpAction(context: Context, value: String) {
        prefs(context).edit().putString(KEY_VOLUME_UP_ACTION, value).apply()
    }

    fun setVolumeDownAction(context: Context, value: String) {
        prefs(context).edit().putString(KEY_VOLUME_DOWN_ACTION, value).apply()
    }

    fun speakHints(context: Context): Boolean = prefs(context).getBoolean(KEY_SPEAK_HINTS, false)

    fun setSpeakHints(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_SPEAK_HINTS, value).apply()
    }

    const val TAP_SINGLE = "single"
    const val TAP_DOUBLE = "double"

    fun keyboardTapMode(context: Context): String {
        val value = prefs(context).getString(KEY_KEYBOARD_TAP_MODE, TAP_SINGLE) ?: TAP_SINGLE
        return if (value == TAP_DOUBLE) TAP_DOUBLE else TAP_SINGLE
    }

    fun setKeyboardTapMode(context: Context, value: String) {
        prefs(context).edit().putString(KEY_KEYBOARD_TAP_MODE, value).apply()
    }


    fun strength(context: Context): String {
        val value = prefs(context).getString(KEY_STRENGTH, STRENGTH_SHORT) ?: STRENGTH_SHORT
        return if (value in listOf(STRENGTH_SHORT, STRENGTH_MEDIUM, STRENGTH_LONG)) value else STRENGTH_SHORT
    }

    fun setStrength(context: Context, value: String) {
        prefs(context).edit().putString(KEY_STRENGTH, value).apply()
    }

    /** One pulse in milliseconds, following the chosen strength. */
    fun pulseMs(context: Context): Long = when (strength(context)) {
        STRENGTH_MEDIUM -> 60L
        STRENGTH_LONG -> 120L
        else -> 28L
    }

    /** One short-and-safe vibration pulse, if the device has a vibrator. */
    fun vibrate(context: Context, durationMs: Long = pulseMs(context)) {
        if (!vibration(context)) return
        val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            manager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        if (vibrator == null || !vibrator.hasVibrator()) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(durationMs)
            }
        } catch (ignored: Throwable) {
            // A device without a usable vibrator or with vibration disabled quietly skips this.
        }
    }
}
