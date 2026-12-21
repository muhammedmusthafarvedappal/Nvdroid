package org.talkingeye.nvda

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.RadioButton
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.Switch
import android.widget.ToggleButton
import java.io.File

/**
 * The funny sound scheme: plays a short cartoon sound for the type of control that is touched
 * or focused. The sound files live in assets/sound_schemes; the switch in Advanced settings
 * turns the whole scheme on or off.
 */
object SoundScheme {

    private const val DIR = "sound_schemes"
    private var pool: SoundPool? = null
    private val ids = HashMap<String, Int>()
    private var lastKey: String? = null
    private var lastAt = 0L

    fun attach(context: Context) {
        if (pool != null) return
        try {
            val p = SoundPool.Builder()
                .setMaxStreams(4)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .build()
            val names = listOf(
                "boing", "double_boing", "boing_down", "slide_whistle_up", "quack",
                "sneaky_shh", "bonk", "squeaky_toy", "kazoo", "spring_wobble", "bubbles",
                "bubble_pop", "cuckoo", "coo", "honk", "double_honk", "sad_trombone",
                "whoosh", "ta_da", "slide_whistle_up_down", "bloop", "tiptoe",
                "camera_pop", "raspberry", "sparkle_squeak", "rubber_band", "pop",
            )
            val assets = context.assets
            for (name in names) {
                try {
                    val path = "$DIR/$name.wav"
                    val afd = assets.openFd(path)
                    val id = p.load(afd, 1)
                    try { afd.close() } catch (_: Throwable) {}
                    if (id > 0) ids[name] = id
                } catch (_: Throwable) {
                    // If assets are compressed, copy to cache and load from the file path.
                    try {
                        val cache = File(context.cacheDir, "sound_schemes")
                        cache.mkdirs()
                        val out = File(cache, "$name.wav")
                        if (!out.exists()) {
                            context.assets.open("$DIR/$name.wav").use { input ->
                                out.outputStream().use { output -> input.copyTo(output) }
                            }
                        }
                        val id = p.load(out.absolutePath, 1)
                        if (id > 0) ids[name] = id
                    } catch (_: Throwable) {
                    }
                }
            }
            pool = p
        } catch (_: Throwable) {
            pool = null
        }
    }

    fun release() {
        try { pool?.release() } catch (_: Throwable) {}
        pool = null
        ids.clear()
        lastKey = null
        lastAt = 0L
    }

    /** Play the sound for a node, if the scheme is enabled. */
    fun play(context: Context, node: AccessibilityNodeInfo?) {
        if (node == null) return
        if (!AdvancedPrefs.soundSchemes(context)) return
        attach(context)
        val p = pool ?: return
        val name = soundFor(node)
        val id = ids[name] ?: ids["pop"] ?: return
        val key = name + ":" + (node.className?.toString() ?: "") + ":" +
            (node.contentDescription?.toString() ?: node.text?.toString() ?: "")
        val now = SystemClock.elapsedRealtime()
        if (key == lastKey && now - lastAt < 300L) return
        lastKey = key
        lastAt = now
        try {
            p.play(id, 1f, 1f, 1, 0, 1f)
        } catch (_: Throwable) {
        }
    }

    /** Reset the duplicate filter when the user moves to a different item. */
    fun reset() {
        lastKey = null
    }

    private fun soundFor(node: AccessibilityNodeInfo): String {
        val cls = node.className?.toString().orEmpty()
        if (node.isPassword) return "sneaky_shh"
        if (node.isEditable) return "quack"
        return when {
            cls.contains("CheckBox") || cls.contains("CheckBoxPreference") -> "squeaky_toy"
            cls.contains("RadioButton") -> "kazoo"
            cls.contains("Switch") || cls.contains("ToggleButton") -> "double_boing"
            cls.contains("EditText") || cls.contains("SearchView") -> "quack"
            cls.contains("Spinner") || cls.contains("ComboBox") -> "spring_wobble"
            cls.contains("SeekBar") || cls.contains("ProgressBar") ||
                cls.contains("Slider") || cls.contains("RatingBar") -> "slide_whistle_up_down"
            cls.contains("Tab") -> "honk"
            cls.contains("MenuItem") -> "coo"
            cls.contains("Menu") -> "cuckoo"
            cls.contains("Toolbar") -> "double_honk"
            cls.contains("AlertDialog") || cls.contains("Dialog") -> "sad_trombone"
            cls.contains("ImageView") || cls.contains("ImageButton") || cls.contains("Image") -> "camera_pop"
            cls.contains("ListView") || cls.contains("RecyclerView") ||
                cls.contains("List") -> "bubbles"
            cls.contains("Button") -> "boing"
            cls.contains("TextView") && node.isHeading -> "ta_da"
            cls.contains("WebView") || cls.contains("Html") -> "bonk"
            node.isScrollable -> "bubbles"
            node.isClickable && node.isLongClickable -> "boing"
            else -> "pop"
        }
    }
}
