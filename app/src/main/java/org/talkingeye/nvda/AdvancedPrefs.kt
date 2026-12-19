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

    const val STRENGTH_SHORT = "short"
    const val STRENGTH_MEDIUM = "medium"
    const val STRENGTH_LONG = "long"

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun vibration(context: Context): Boolean = prefs(context).getBoolean(KEY_VIBRATION, false)

    fun setVibration(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_VIBRATION, value).apply()
    }

    fun exploreVibration(context: Context): Boolean =
        prefs(context).getBoolean(KEY_EXPLORE_VIBRATION, false)

    fun setExploreVibration(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_EXPLORE_VIBRATION, value).apply()
    }

    fun screenChangeVibration(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SCREEN_VIBRATION, false)

    fun setScreenChangeVibration(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_SCREEN_VIBRATION, value).apply()
    }

    fun startupSound(context: Context): Boolean = prefs(context).getBoolean(KEY_STARTUP_SOUND, true)

    fun setStartupSound(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_STARTUP_SOUND, value).apply()
    }

    fun exitSound(context: Context): Boolean = prefs(context).getBoolean(KEY_EXIT_SOUND, true)

    fun setExitSound(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_EXIT_SOUND, value).apply()
    }

    fun startupVibration(context: Context): Boolean =
        prefs(context).getBoolean(KEY_STARTUP_VIBRATION, false)

    fun setStartupVibration(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_STARTUP_VIBRATION, value).apply()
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
