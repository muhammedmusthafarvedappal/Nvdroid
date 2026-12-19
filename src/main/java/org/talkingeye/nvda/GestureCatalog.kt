package org.talkingeye.nvda

import android.content.Context

/**
 * TalkBack's gesture catalogue, taken from its own sources and its Arabic translation.
 *
 * Source: github.com/google/talkback, commit 229212fdf5842191d0a93fc95d9ca1423b346866.
 * Gesture names, group names and the default assignments come from res/xml/gesture_preferences.xml
 * and its English and Arabic strings; the actions come from GestureShortcutMapping.TalkbackAction.
 * English is the default; the Arabic names are used when the app language is Arabic, and other
 * languages see the English names until a translation exists.
 */
internal data class GestureInfo(
    val id: String,
    val title: String,
    val titleAr: String,
    val group: Int,
    val defaultAction: String,
)

internal object GestureCatalog {

    private val groupsEn: List<String> = listOf(
        "One finger",
        "One-finger back-and-forth gestures",
        "One-finger angle gestures",
        "Two fingers",
        "Three fingers",
        "Four fingers",
        "Fingerprint sensor gestures",
    )

    private val groupsAr: List<String> = listOf(
        "إصبع واحد",
        "إيماءات يتم تنفيذها بالاتجاهين بإصبع واحد",
        "إيماءات على شكل زاوية وبإصبع واحد",
        "بإصبعين",
        "باستخدام 3 أصابع",
        "باستخدام 4 أصابع",
        "إيماءات بصمات الإصبع",
    )

    fun groups(context: Context?): List<String> =
        if (context != null && LanguagePrefs.current(context) == "ar") groupsAr else groupsEn

    val gestures: List<GestureInfo> = listOf(
        GestureInfo("up", "Swipe up", "التمرير للأعلى", 0, "SELECTED_SETTING_PREVIOUS_ACTION"),
        GestureInfo("down", "Swipe down", "التمرير للأسفل", 0, "SELECTED_SETTING_NEXT_ACTION"),
        GestureInfo("left", "Swipe right", "التمرير لليمين", 0, "NEXT"),
        GestureInfo("right", "Swipe left", "التمرير لليسار", 0, "PREVIOUS"),
        GestureInfo("up_and_down", "Swipe up then down", "التمرير للأعلى ثم للأسفل", 1, "SELECT_PREVIOUS_SETTING"),
        GestureInfo("down_and_up", "Swipe down then up", "التمرير للأسفل ثم للأعلى", 1, "SELECT_NEXT_SETTING"),
        GestureInfo("left_and_right", "Swipe right then left", "التمرير لليمين ثم لليسار", 1, "SCROLL_BACK"),
        GestureInfo("right_and_left", "Swipe left then right", "التمرير لليسار ثم لليمين", 1, "SCROLL_FORWARD"),
        GestureInfo("up_and_left", "Swipe up then right", "التمرير للأعلى ثم لليمين", 2, "HOME"),
        GestureInfo("up_and_right", "Swipe up then left", "التمرير للأعلى ثم لليسار", 2, "TALKBACK_BREAKOUT"),
        GestureInfo("down_and_left", "Swipe down then right", "التمرير للأسفل ثم لليمين", 2, "BACK"),
        GestureInfo("down_and_right", "Swipe down then left", "التمرير للأسفل ثم لليسار", 2, "TALKBACK_BREAKOUT"),
        GestureInfo("left_and_up", "Swipe right then up", "التمرير لليمين ثم للأعلى", 2, "OVERVIEW"),
        GestureInfo("left_and_down", "Swipe right then down", "التمرير لليمين ثم للأسفل", 2, "SCREEN SEARCH"),
        GestureInfo("right_and_up", "Swipe left then up", "التمرير لليسار ثم للأعلى", 2, "VOICE_COMMANDS"),
        GestureInfo("right_and_down", "Swipe left then down", "التمرير لليسار ثم للأسفل", 2, "NOTIFICATIONS"),
        GestureInfo("2finger_1tap", "Two-finger tap", "النقر بإصبعين", 3, "PAUSE_FEEDBACK"),
        GestureInfo("2finger_2tap", "Two-finger double tap", "النقر مرتين بإصبعين", 3, "MEDIA_CONTROL_OR_VOICE_INPUT"),
        GestureInfo("2finger_2tap_hold", "Two-finger double tap and hold", "استخدام إصبعين والنقر مرّتين مع الاستمرار", 3, "START_SELECTION_MODE"),
        GestureInfo("2finger_3tap", "Two-finger triple tap", "النقر ثلاث مرات بإصبعين", 3, "READ_FROM_CURRENT"),
        GestureInfo("2finger_3tap_hold", "Two-finger triple tap and hold", "النقر ثلاث مرات بإصبعين مع تثبيتهما", 3, "TOGGLE_VOICE_FEEDBACK"),
        GestureInfo("2finger_swipe_up", "Two-finger swipe up", "التمرير سريعًا للأعلى بإصبعين", 3, "SCROLL_UP"),
        GestureInfo("2finger_swipe_down", "Two-finger swipe down", "التمرير سريعًا للأسفل بإصبعين", 3, "SCROLL_DOWN"),
        GestureInfo("2finger_swipe_left", "Two-finger swipe right", "التمرير سريعًا لليمين بإصبعين", 3, "SCROLL_RIGHT"),
        GestureInfo("2finger_swipe_right", "Two-finger swipe left", "التمرير سريعًا لليسار بإصبعين", 3, "SCROLL_LEFT"),
        GestureInfo("3finger_1tap", "Three-finger tap", "النقر باستخدام 3 أصابع", 4, "TALKBACK_BREAKOUT"),
        GestureInfo("3finger_1tap_hold", "Three-finger tap and hold", "النقر مرتين مع الاستمرار باستخدام 3 أصابع", 4, "SCREEN SEARCH"),
        GestureInfo("3finger_2tap", "Three-finger double tap", "النقر مرتين باستخدام 3 أصابع", 4, "COPY"),
        GestureInfo("3finger_2tap_hold", "Three-finger double tap and hold", "النقر مرتين بثلاث أصابع مع تثبيتها", 4, "CUT"),
        GestureInfo("3finger_3tap", "Three-finger triple tap", "النقر ثلاث مرات باستخدام 3 أصابع", 4, "PASTE"),
        GestureInfo("3finger_3tap_hold", "Three-finger triple tap and hold", "النقر ثلاث مرات مع الاستمرار باستخدام 3 أصابع", 4, "UNASSIGNED"),
        GestureInfo("3finger_swipe_up", "Three-finger swipe up", "التمرير سريعًا للأعلى باستخدام 3 أصابع", 4, "SELECT_PREVIOUS_SETTING"),
        GestureInfo("3finger_swipe_down", "Three-finger swipe down", "التمرير سريعًا للأسفل باستخدام 3 أصابع", 4, "SELECT_NEXT_SETTING"),
        GestureInfo("3finger_swipe_left", "Three-finger swipe right", "التمرير سريعًا لليمين باستخدام 3 أصابع", 4, "SELECT_NEXT_SETTING"),
        GestureInfo("3finger_swipe_right", "Three-finger swipe left", "التمرير سريعًا لليسار باستخدام 3 أصابع", 4, "SELECT_PREVIOUS_SETTING"),
        GestureInfo("4finger_1tap", "Four-finger tap", "النقر باستخدام 4 أصابع", 5, "PRACTICE_GESTURES"),
        GestureInfo("4finger_2tap", "Four-finger double tap", "النقر مرتين باستخدام 4 أصابع", 5, "TUTORIAL"),
        GestureInfo("4finger_2tap_hold", "Four-finger double tap and hold", "النقر مرتين باستخدام 4 أصابع مع تثبيتها", 5, "ENABLE_PASS_THROUGH"),
        GestureInfo("4finger_3tap", "Four-finger triple tap", "النقر ثلاث مرات باستخدام 4 أصابع", 5, "UNASSIGNED"),
        GestureInfo("4finger_swipe_up", "Four-finger swipe up", "التمرير سريعًا للأعلى باستخدام 4 أصابع", 5, "PREVIOUS_WINDOW"),
        GestureInfo("4finger_swipe_down", "Four-finger swipe down", "التمرير سريعًا للأسفل باستخدام 4 أصابع", 5, "NEXT_WINDOW"),
        GestureInfo("4finger_swipe_left", "Four-finger swipe right", "التمرير سريعًا لليمين باستخدام 4 أصابع", 5, "NEXT_CONTAINER"),
        GestureInfo("4finger_swipe_right", "Four-finger swipe left", "التمرير سريعًا لليسار باستخدام 4 أصابع", 5, "PREV_CONTAINER"),
        GestureInfo("fingerprint_up", "Swipe up on fingerprint sensor", "التمرير للأعلى على مستشعر بصمات الإصبع", 6, "SELECT_PREVIOUS_SETTING"),
        GestureInfo("fingerprint_down", "Swipe down on fingerprint sensor", "التمرير للأسفل على مستشعر بصمات الإصبع", 6, "SELECT_NEXT_SETTING"),
        GestureInfo("fingerprint_left", "Swipe right on fingerprint sensor", "التمرير لليمين على مستشعر بصمات الإصبع", 6, "UNASSIGNED"),
        GestureInfo("fingerprint_right", "Swipe left on fingerprint sensor", "التمرير لليسار على مستشعر بصمات الإصبع", 6, "UNASSIGNED"),
    )

    val gestureById: Map<String, GestureInfo> = gestures.associateBy { it.id }

    /** The gesture name in the app language; English unless the language is Arabic. */
    fun gestureTitle(id: String, context: Context?): String {
        val gesture = gestureById[id] ?: return id
        return title(gesture, context)
    }

    fun gestureTitle(id: String): String = gestureById[id]?.title ?: id

    fun title(gesture: GestureInfo, context: Context?): String =
        if (context != null && LanguagePrefs.current(context) == "ar" && gesture.titleAr.isNotEmpty()) {
            gesture.titleAr
        } else {
            gesture.title
        }

    const val UNASSIGNED = "UNASSIGNED_ACTION"
}

/**
 * Which gestures can fire on this device.
 *
 * The gesture names and the default assignments are what the catalogue records; the actions are
 * NVDA's commands, named in nvda_commands.py, so nothing user-visible carries another screen
 * reader's name.
 */
internal object GestureSupport {

    /**
     * Why a gesture cannot fire on this device, or null when it can.
     *
     * Android has delivered the one-finger, multi-finger, two-direction and angle gestures through
     * AccessibilityService.onGesture since API 16, so every gesture family except the fingerprint
     * sensor is available on Android 10 through 17. On Android 14 and newer the raw touch stream
     * (onMotionEvent) additionally backups the platform detector, so a swipe the platform missed
     * still fires.
     */
    private const val FINGERPRINT_GROUP = 6

    fun gestureReason(gesture: GestureInfo, sdk: Int, context: Context): String? {
        // Group 6 is the fingerprint sensor family, which depends on a sensor the phone may lack.
        if (gesture.group == FINGERPRINT_GROUP) {
            return context.getString(R.string.settings_gesture_reason_fingerprint)
        }
        return null
    }
}
