package pk.offer.urduawaz

import android.content.Context
import android.content.SharedPreferences

/**
 * App settings only (on/off, rate, chat name, Urdu-only, floating button).
 * Message text is never stored anywhere in this app.
 */
object Settings {
    private const val PREFS = "urdu_awaz_settings"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_RATE = "speech_rate"
    private const val KEY_CHAT_NAME = "chat_name"
    private const val KEY_URDU_ONLY = "urdu_only"
    private const val KEY_FLOATING = "floating_button"

    const val DEFAULT_CHAT_NAME = "Muse"

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ENABLED, true)

    fun setEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply()
        if (!enabled) SpeechEngine.stop()
    }

    fun speechRate(context: Context): Float =
        prefs(context).getFloat(KEY_RATE, 1.0f).coerceIn(0.6f, 1.6f)

    fun setSpeechRate(context: Context, rate: Float) {
        prefs(context).edit().putFloat(KEY_RATE, rate.coerceIn(0.6f, 1.6f)).apply()
    }

    fun chatName(context: Context): String =
        prefs(context).getString(KEY_CHAT_NAME, DEFAULT_CHAT_NAME)
            ?.trim()?.ifEmpty { DEFAULT_CHAT_NAME } ?: DEFAULT_CHAT_NAME

    fun setChatName(context: Context, name: String) {
        prefs(context).edit()
            .putString(KEY_CHAT_NAME, name.trim().ifEmpty { DEFAULT_CHAT_NAME })
            .apply()
    }

    /** Default true: Roman text spoken by an Urdu voice sounds wrong. */
    fun urduOnly(context: Context): Boolean =
        prefs(context).getBoolean(KEY_URDU_ONLY, true)

    fun setUrduOnly(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_URDU_ONLY, value).apply()
    }

    fun floatingButton(context: Context): Boolean =
        prefs(context).getBoolean(KEY_FLOATING, false)

    fun setFloatingButton(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_FLOATING, value).apply()
    }
}
