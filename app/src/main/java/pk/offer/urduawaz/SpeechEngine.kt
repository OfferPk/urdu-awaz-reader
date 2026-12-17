package pk.offer.urduawaz

import android.content.Context
import android.app.NotificationManager
import android.media.AudioAttributes
import android.os.Bundle
import android.speech.tts.TextToSpeech
import pk.offer.urduawaz.core.QuietHours
import pk.offer.urduawaz.core.SharedDedupe
import pk.offer.urduawaz.core.TextLogic
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

enum class UrduVoiceStatus { UNKNOWN, READY, MISSING_DATA, NOT_SUPPORTED, ENGINE_FAILED }

/**
 * On-device Urdu text-to-speech with a queue: a second message arriving
 * while one is being spoken waits its turn (QUEUE_ADD), it never cuts the
 * first one off. Turning the app off stops speech immediately.
 *
 * No message text is stored or logged here; dedupe keeps hashes only.
 */
object SpeechEngine {

    private var tts: TextToSpeech? = null
    private var ready = false
    private val pending = ArrayDeque<String>()
    private val utteranceCounter = AtomicLong(0)

    @Volatile
    var urduVoiceStatus: UrduVoiceStatus = UrduVoiceStatus.UNKNOWN
        private set

    private var statusListener: ((UrduVoiceStatus) -> Unit)? = null
    private var lastInitAttemptMillis = 0L

    fun setStatusListener(listener: ((UrduVoiceStatus) -> Unit)?) {
        statusListener = listener
        listener?.invoke(urduVoiceStatus)
    }

    private fun setStatus(status: UrduVoiceStatus) {
        urduVoiceStatus = status
        statusListener?.invoke(status)
    }

    /**
     * Start the engine. If it previously failed or Urdu data was missing
     * (babar may have just downloaded the voice), retry — throttled so a
     * stream of messages cannot spin up engines in a loop. [force] is
     * for the explicit voice-test button.
     */
    @Synchronized
    fun init(context: Context, force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (tts != null) {
            val broken = urduVoiceStatus == UrduVoiceStatus.ENGINE_FAILED ||
                urduVoiceStatus == UrduVoiceStatus.MISSING_DATA ||
                urduVoiceStatus == UrduVoiceStatus.NOT_SUPPORTED
            if (!broken) return
            val minGap = if (force) 3_000L else 60_000L
            if (now - lastInitAttemptMillis < minGap) return
            tts?.shutdown()
            tts = null
            ready = false
            setStatus(UrduVoiceStatus.UNKNOWN)
        }
        lastInitAttemptMillis = now
        val appContext = context.applicationContext
        tts = TextToSpeech(appContext) { result -> onEngineInit(appContext, result) }
    }

    @Synchronized
    private fun onEngineInit(appContext: Context, result: Int) {
        if (result != TextToSpeech.SUCCESS) {
            setStatus(UrduVoiceStatus.ENGINE_FAILED)
            return
        }
        val engine = tts ?: return
        engine.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        )
        val urduPakistan = Locale("ur", "PK")
        when (engine.isLanguageAvailable(urduPakistan)) {
            TextToSpeech.LANG_AVAILABLE,
            TextToSpeech.LANG_COUNTRY_AVAILABLE,
            TextToSpeech.LANG_COUNTRY_VAR_AVAILABLE -> {
                engine.language = urduPakistan
                setStatus(UrduVoiceStatus.READY)
            }
            TextToSpeech.LANG_MISSING_DATA -> {
                // Try plain Urdu; the voice data may still cover it.
                if (engine.isLanguageAvailable(Locale("ur")) >= TextToSpeech.LANG_AVAILABLE) {
                    engine.language = Locale("ur")
                    setStatus(UrduVoiceStatus.READY)
                } else {
                    setStatus(UrduVoiceStatus.MISSING_DATA)
                }
            }
            else -> setStatus(UrduVoiceStatus.NOT_SUPPORTED)
        }
        ready = urduVoiceStatus == UrduVoiceStatus.READY
        if (ready) {
            val queued = pending.toList()
            pending.clear()
            queued.forEach { speakNow(appContext, it) }
        } else {
            pending.clear()
        }
    }

    /**
     * Speak a Muse message if the app is on, the text passes the
     * Urdu-script setting, and it has not been spoken before.
     * Returns true if it was queued.
     */
    @Synchronized
    fun speakMessage(context: Context, rawText: String): Boolean {
        if (!Settings.isEnabled(context)) return false
        if (Settings.urduOnly(context) && !TextLogic.isMainlyUrduScript(rawText)) return false
        val clean = TextLogic.cleanForSpeech(rawText)
        if (clean.isEmpty()) return false
        if (SharedDedupe.instance.seenBefore(rawText)) return false
        // Quiet hours / Do Not Disturb: drop (already dedupe-marked, so
        // it is not batch-spoken when the window ends).
        if (isQuietNow(context)) return false
        enqueue(context, clean)
        return true
    }

    /** Quiet-hours window or phone Do Not Disturb currently silencing us? */
    fun isQuietNow(context: Context): Boolean {
        if (Settings.quietEnabled(context)) {
            val cal = Calendar.getInstance()
            val nowMinutes = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
            if (QuietHours.isQuiet(
                    nowMinutes,
                    Settings.quietStartHour(context) * 60,
                    Settings.quietEndHour(context) * 60
                )
            ) return true
        }
        if (Settings.respectDnd(context)) {
            try {
                val nm = context.getSystemService(NotificationManager::class.java)
                val filter = nm?.currentInterruptionFilter
                if (filter != null &&
                    filter != NotificationManager.INTERRUPTION_FILTER_ALL &&
                    filter != NotificationManager.INTERRUPTION_FILTER_UNKNOWN
                ) return true
            } catch (_: Exception) {
                // No policy access: treat as not-DND, never crash speaking.
            }
        }
        return false
    }

    /** Explicit user test: speaks even if off / quiet (babar pressed it). */
    @Synchronized
    fun speakTest(context: Context, text: String) {
        init(context, force = true)
        enqueue(context, TextLogic.cleanForSpeech(text))
    }

    private fun enqueue(context: Context, cleanText: String) {
        init(context)
        if (!ready) {
            // Engine still starting: hold a few messages, drop the rest
            // rather than building an unbounded backlog.
            if (pending.size < 5) pending.addLast(cleanText)
            return
        }
        speakNow(context, cleanText)
    }

    private fun speakNow(context: Context, cleanText: String) {
        val engine = tts ?: return
        engine.setSpeechRate(Settings.speechRate(context))
        val chunks = TextLogic.chunkForSpeech(cleanText)
        for (chunk in chunks) {
            val id = "urdu-awaz-" + utteranceCounter.incrementAndGet()
            engine.speak(chunk, TextToSpeech.QUEUE_ADD, Bundle(), id)
        }
    }

    /** Immediate silence: stop current speech and clear the queue. */
    @Synchronized
    fun stop() {
        pending.clear()
        tts?.stop()
    }
}
