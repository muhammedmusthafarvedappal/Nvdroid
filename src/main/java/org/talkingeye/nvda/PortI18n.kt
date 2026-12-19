package org.talkingeye.nvda

import com.chaquo.python.Python

/**
 * Bridge to the Python port's translations (port_i18n.py) for Kotlin code that has no Context.
 *
 * The Python side follows the same language preference, so asking it for a key gives the text
 * in the language the app is set to, with English for anything not translated yet.
 */
object PortI18n {

    fun t(key: String, fallback: String = key): String = try {
        if (!Python.isStarted()) fallback
        else Python.getInstance().getModule("port_i18n").callAttr("t", key).toString()
    } catch (_: Throwable) {
        fallback
    }
}
