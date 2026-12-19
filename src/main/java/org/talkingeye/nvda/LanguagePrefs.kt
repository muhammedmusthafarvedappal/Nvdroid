package org.talkingeye.nvda

import android.content.Context
import android.content.SharedPreferences
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.chaquo.python.Python

/**
 * The app language, shared by the Android resources and the Python port.
 *
 * The choice is stored twice for one value: in the "talkingeye_language" preference file under
 * "tag", which both Kotlin and Python read, and as the AppCompat per-app locale, which makes
 * Android pick the matching values-<locale> resources. English is the default. A language whose
 * resources or port strings are not complete yet falls back to English automatically.
 */
object LanguagePrefs {

    const val PREFS = "talkingeye_language"
    const val KEY = "tag"
    const val DEFAULT = "en"

    data class Language(val code: String, val native: String, val english: String)

    /** The languages the app offers, in the order of the picker. English first as the default. */
    val languages: List<Language> = listOf(
        Language("en", "English", "English"),
        Language("ar", "العربية", "Arabic"),
        Language("ml", "മലയാളം", "Malayalam"),
        Language("or", "ଓଡ଼ିଆ", "Odia"),
        Language("ru", "Русский", "Russian"),
        Language("fa", "فارسی", "Persian"),
        Language("uk", "Українська", "Ukrainian"),
    )

    private val known = languages.map { it.code }.toSet()

    fun normalize(tag: String?): String {
        val base = tag.orEmpty().trim().lowercase().substringBefore('-').substringBefore('_')
        return if (base in known) base else DEFAULT
    }

    fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** The language chosen in the settings, English when none was chosen. */
    fun current(context: Context): String {
        val saved = try {
            prefs(context).getString(KEY, null)
        } catch (problem: Throwable) {
            null
        }
        if (!saved.isNullOrEmpty()) return normalize(saved)
        val app = AppCompatDelegate.getApplicationLocales()
        val tag = if (app.isEmpty) "" else app.toLanguageTags().split(",").firstOrNull().orEmpty()
        return normalize(tag)
    }

    /** The language code the speech engine and formatting should use. */
    fun localeTag(context: Context): String = current(context)

    fun label(context: Context, code: String): String {
        val language = languages.firstOrNull { it.code == normalize(code) } ?: languages.first()
        return if (language.native == language.english) {
            language.native
        } else {
            language.native + " (" + language.english + ")"
        }
    }

    /**
     * Change the language: remember it for Python, apply the per-app locale so the resources
     * switch, and tell the running reader. Each step is guarded so a failure in one does not
     * leave the choice unsaved.
     */
    fun apply(context: Context, tag: String) {
        val code = normalize(tag)
        prefs(context).edit().putString(KEY, code).apply()
        val locales = LocaleListCompat.forLanguageTags(code)
        if (normalize(AppCompatDelegate.getApplicationLocales().toLanguageTags()) != code ||
            AppCompatDelegate.getApplicationLocales().isEmpty
        ) {
            try {
                AppCompatDelegate.setApplicationLocales(locales)
            } catch (_: Throwable) {
            }
        }
        syncPython(code)
    }

    /** Tell the Python side the current choice, when it is loaded. */
    fun syncPython(code: String = DEFAULT) {
        try {
            if (Python.isStarted()) {
                Python.getInstance().getModule("reader").callAttr("set_language", code)
            }
        } catch (_: Throwable) {
        }
    }

    /**
     * Called from each activity's onCreate: make the stored choice the active per-app locale
     * and hand it to Python. English is also applied explicitly so that a device set to Arabic
     * still starts in English, as the default asks.
     */
    fun syncOnCreate(context: Context) {
        val code = current(context)
        val active = AppCompatDelegate.getApplicationLocales()
        val activeTag = if (active.isEmpty) "" else active.toLanguageTags()
        if (activeTag != code) {
            try {
                AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(code))
            } catch (_: Throwable) {
            }
        }
        try {
            prefs(context).edit().putString(KEY, code).apply()
        } catch (_: Throwable) {
        }
        syncPython(code)
    }
}
