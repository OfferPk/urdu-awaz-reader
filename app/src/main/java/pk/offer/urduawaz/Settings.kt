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
    private const val KEY_QUIET_ENABLED = "quiet_enabled"
    private const val KEY_QUIET_START = "quiet_start_hour"
    private const val KEY_QUIET_END = "quiet_end_hour"
    private const val KEY_RESPECT_DND = "respect_dnd"
    private const val KEY_PITCH = "speech_pitch"
    private const val KEY_VOICE_NAME = "voice_name"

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

    /** Quiet hours default OFF: babar opts in, a report is never missed by default. */
    fun quietEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_QUIET_ENABLED, false)

    fun setQuietEnabled(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_QUIET_ENABLED, value).apply()
    }

    fun quietStartHour(context: Context): Int =
        prefs(context).getInt(KEY_QUIET_START, 23).coerceIn(0, 23)

    fun quietEndHour(context: Context): Int =
        prefs(context).getInt(KEY_QUIET_END, 7).coerceIn(0, 23)

    fun setQuietStartHour(context: Context, hour: Int) {
        prefs(context).edit().putInt(KEY_QUIET_START, ((hour % 24) + 24) % 24).apply()
    }

    fun setQuietEndHour(context: Context, hour: Int) {
        prefs(context).edit().putInt(KEY_QUIET_END, ((hour % 24) + 24) % 24).apply()
    }

    /** Respect phone Do Not Disturb by default: it is babar's explicit state. */
    fun respectDnd(context: Context): Boolean =
        prefs(context).getBoolean(KEY_RESPECT_DND, true)

    fun setRespectDnd(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_RESPECT_DND, value).apply()
    }

    fun speechPitch(context: Context): Float =
        pk.offer.urduawaz.core.VoiceLogic.clampPitch(prefs(context).getFloat(KEY_PITCH, 1.0f))

    fun setSpeechPitch(context: Context, pitch: Float) {
        prefs(context).edit()
            .putFloat(KEY_PITCH, pk.offer.urduawaz.core.VoiceLogic.clampPitch(pitch)).apply()
    }

    /** Installed Urdu voice name babar chose (a setting, not message text). */
    fun voiceName(context: Context): String? =
        prefs(context).getString(KEY_VOICE_NAME, null)?.ifBlank { null }

    fun setVoiceName(context: Context, name: String?) {
        prefs(context).edit().putString(KEY_VOICE_NAME, name).apply()
    }
}
