package pk.offer.urduawaz

import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import pk.offer.urduawaz.core.CallLogic
import pk.offer.urduawaz.core.QueueLogic
import pk.offer.urduawaz.core.QuietHours
import pk.offer.urduawaz.core.SharedDedupe
import pk.offer.urduawaz.core.TextLogic
import pk.offer.urduawaz.core.VoiceLogic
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

    // Held while the engine starts. dedupeRaw is the original text whose
    // hash was marked, so it can be forgotten if the engine then fails
    // and the message was never actually spoken (v2.1 audit).
    private data class PendingMessage(val cleanText: String, val dedupeRaw: String?)
    private val pending = ArrayDeque<PendingMessage>()
    private val utteranceCounter = AtomicLong(0)

    @Volatile
    var urduVoiceStatus: UrduVoiceStatus = UrduVoiceStatus.UNKNOWN
        private set

    private var statusListener: ((UrduVoiceStatus) -> Unit)? = null

    // Speaking indicator (v1.6): counts only, never message text.
    private val queue = QueueLogic()
    private var speakingListener: ((Boolean, Int) -> Unit)? = null

    fun isSpeaking(): Boolean = queue.isSpeaking()
    fun isPaused(): Boolean = queue.isPaused()
    fun queuedParts(): Int = queue.activeCount() + pending.size

    // Incremented on pause/skip/stop so the utterance callback of the
    // interrupted chunk cannot advance the queue behind our back.
    private var generation = 0L

    // Call-state silence (v2.0): held by a call vs paused by babar.
    // A call ending must never undo babar's own pause.
    private var pausedByCall = false
    private var pausedByUser = false
    private val callHandler = Handler(Looper.getMainLooper())
    private var callPollScheduled = false

    private fun isCallActive(context: Context): Boolean = try {
        val am = context.getSystemService(AudioManager::class.java)
        am != null && CallLogic.isCallActive(am.mode)
    } catch (_: Exception) {
        false // Never crash or silence forever on an audio query failure.
    }

    /** Poll call state while speaking or held; auto-pause/resume. */
    @Synchronized
    private fun scheduleCallPoll() {
        if (callPollScheduled) return
        if (!queue.isSpeaking() && !pausedByCall) return
        callPollScheduled = true
        callHandler.postDelayed({
            synchronized(this) {
                callPollScheduled = false
                val context = ttsContext ?: return@synchronized
                val callActive = isCallActive(context)
                if (callActive && queue.isSpeaking() && !pausedByUser) {
                    queue.pause()
                    pausedByCall = true
                    generation++
                    tts?.stop()
                    notifySpeaking()
                } else if (!callActive && pausedByCall && !pausedByUser) {
                    pausedByCall = false
                    val chunk = queue.resume()
                    notifySpeaking()
                    if (chunk != null && ready) {
                        speakChunkOrAdvance(context, chunk, withBreath = false)
                    }
                }
                scheduleCallPoll()
            }
        }, CALL_POLL_MS)
    }

    fun setSpeakingListener(listener: ((Boolean, Int) -> Unit)?) {
        speakingListener = listener
        listener?.invoke(isSpeaking(), queuedParts())
    }

    private fun notifySpeaking() {
        speakingListener?.invoke(isSpeaking(), queuedParts())
    }

    // Last message actually spoken, MEMORY ONLY for "repeat last".
    // Never written to prefs, file, or log; gone when the process dies.
    @Volatile
    private var lastSpokenText: String? = null

    fun hasLastSpoken(): Boolean = !lastSpokenText.isNullOrBlank()

    /** Names of installed Urdu voices (empty until engine ready). */
    @Synchronized
    fun urduVoiceNames(): List<String> {
        val engine = tts ?: return emptyList()
        if (!ready) return emptyList()
        return try {
            VoiceLogic.urduVoices(engine.voices.map {
                VoiceLogic.VoiceInfo(it.name, it.locale.language, it.locale.country)
            }).map { it.name }
        } catch (_: Exception) { emptyList() }
    }

    /** Babar taps change-voice: cycle Urdu voices, save name, apply now. */
    @Synchronized
    fun cycleVoice(context: Context): String? {
        val engine = tts ?: return null
        if (!ready) return null
        return try {
            val infos = engine.voices.map {
                VoiceLogic.VoiceInfo(it.name, it.locale.language, it.locale.country)
            }
            val next = VoiceLogic.nextVoice(infos, Settings.voiceName(context)) ?: return null
            Settings.setVoiceName(context, next.name)
            applyVoice(context)
            next.name
        } catch (_: Exception) { null }
    }

    @Synchronized
    private fun applyVoice(context: Context) {
        val engine = tts ?: return
        try {
            val infos = engine.voices.map {
                VoiceLogic.VoiceInfo(it.name, it.locale.language, it.locale.country)
            }
            val chosen = VoiceLogic.chooseVoice(infos, Settings.voiceName(context)) ?: return
            engine.voices.firstOrNull { it.name == chosen.name }?.let { engine.voice = it }
        } catch (_: Exception) {
            // Keep engine default Urdu voice; never crash speaking.
        }
    }

    /** Explicit babar press: repeat last spoken message (memory only). */
    @Synchronized
    fun repeatLast(context: Context): Boolean {
        val text = lastSpokenText ?: return false
        if (text.isBlank()) return false
        init(context, force = true)
        return enqueue(context, text)
    }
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
        ttsContext = appContext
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
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) = onUtteranceEnded(utteranceId)
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) = onUtteranceEnded(utteranceId)
        })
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
        if (ready) applyVoice(appContext)
        if (ready) {
            // A chunk resumed/skipped-to while the engine restarted.
            val current = queue.currentChunk()
            if (current != null && !queue.isPaused()) {
                speakChunkOrAdvance(appContext, current, withBreath = false)
            }
            val queued = pending.toList()
            pending.clear()
            queued.forEach { speakNow(appContext, it.cleanText) }
        } else {
            // Held messages were never spoken: forget their dedupe
            // hashes so a later path can still speak them instead of
            // them being silently lost and blocked (v2.1 audit).
            pending.forEach { held ->
                held.dedupeRaw?.let { SharedDedupe.instance.forget(it) }
            }
            pending.clear()
            notifySpeaking()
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
        // Check without marking yet (v2.1 audit): marking before
        // acceptance meant a message rejected below (engine starting,
        // pending full) was silently lost AND blocked on both paths
        // for 10 minutes. This method is synchronized, so check-then-
        // mark below cannot race another speakMessage call.
        if (SharedDedupe.instance.contains(rawText)) return false
        // Quiet hours / Do Not Disturb: drop, and mark so it is not
        // batch-spoken when the window ends (intended drop).
        if (isQuietNow(context)) {
            SharedDedupe.instance.remember(rawText)
            return false
        }
        // Call-state silence: hold the queue (memory only) instead of
        // speaking over a phone/WhatsApp call; resumes when it ends.
        if (isCallActive(context) && !pausedByUser) {
            queue.hold()
            pausedByCall = true
            scheduleCallPoll()
        }
        // Only a message actually accepted for speaking becomes the
        // repeat-last text; a dropped one was never heard (v1.8 audit).
        // Mark dedupe only on acceptance (v2.1 audit).
        val accepted = enqueue(context, clean, dedupeRaw = rawText)
        if (accepted) {
            SharedDedupe.instance.remember(rawText)
            lastSpokenText = clean
        }
        return accepted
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

    /** True if accepted (speaking now or held while the engine starts). */
    private fun enqueue(
        context: Context,
        cleanText: String,
        dedupeRaw: String? = null
    ): Boolean {
        init(context)
        if (!ready) {
            // Engine still starting: hold a few messages, drop the rest
            // rather than building an unbounded backlog.
            if (pending.size < 5) {
                pending.addLast(PendingMessage(cleanText, dedupeRaw))
                notifySpeaking()
                return true
            }
            return false
        }
        speakNow(context, cleanText)
        return true
    }

    private fun speakNow(context: Context, cleanText: String) {
        ttsContext = context.applicationContext
        val chunks = TextLogic.chunkForSpeech(cleanText)
        val first = queue.enqueueChunks(chunks)
        notifySpeaking()
        if (first != null) speakChunkOrAdvance(context, first, withBreath = false)
        scheduleCallPoll()
    }

    /**
     * Speak [chunk]; if the engine refuses it (speak() returns ERROR,
     * e.g. engine died), advance the queue instead of wedging forever
     * behind a chunk whose callback will never arrive (v2.1 audit:
     * every later message would queue silently behind it).
     */
    private fun speakChunkOrAdvance(context: Context, chunk: String, withBreath: Boolean) {
        // Engine restarting: keep the chunk current; onEngineInit
        // re-speaks it. Advancing here would drop the whole report.
        if (!ready) return
        var next: String? = chunk
        var breath = withBreath
        while (next != null && !speakChunk(context, next, breath)) {
            // Invalidate any callback from the refused utterance, then
            // hand the queue to the following chunk.
            generation++
            next = queue.onChunkFinished()
            breath = false
            notifySpeaking()
        }
    }

    /** True if the engine accepted the utterance. */
    private fun speakChunk(context: Context, chunk: String, withBreath: Boolean): Boolean {
        val engine = tts ?: return false
        engine.setSpeechRate(Settings.speechRate(context))
        engine.setPitch(Settings.speechPitch(context))
        if (withBreath) {
            // Short breath between parts of a long report.
            engine.playSilentUtterance(
                350L, TextToSpeech.QUEUE_ADD,
                "urdu-awaz-pause-" + utteranceCounter.incrementAndGet()
            )
        }
        val id = "urdu-awaz-" + generation + "-" + utteranceCounter.incrementAndGet()
        return engine.speak(chunk, TextToSpeech.QUEUE_ADD, Bundle(), id) ==
            TextToSpeech.SUCCESS
    }

    @Synchronized
    private fun onUtteranceEnded(utteranceId: String?) {
        if (utteranceId == null || utteranceId.startsWith("urdu-awaz-pause-")) return
        val endedGeneration = utteranceId.removePrefix("urdu-awaz-")
            .substringBefore("-").toLongOrNull()
        // Callback of a chunk interrupted by pause/skip/stop: ignore it,
        // it must not advance the queue.
        if (endedGeneration != generation) return
        val appContext = ttsContext ?: return
        val next = queue.onChunkFinished()
        notifySpeaking()
        if (next != null) speakChunkOrAdvance(appContext, next, withBreath = true)
    }

    // Application context remembered for utterance callbacks, which
    // arrive without one. Settings reads only; no message text.
    @Volatile
    private var ttsContext: Context? = null

    /** Pause a long report; resume re-speaks the current part. */
    @Synchronized
    fun pause(): Boolean {
        if (!queue.pause()) return false
        pausedByUser = true
        // Babar's own pause supersedes a call hold (v2.1 audit):
        // leaving pausedByCall set made the call poll reschedule
        // every 4s forever, since call-end resume is (correctly)
        // blocked by pausedByUser and nothing ever cleared it.
        pausedByCall = false
        generation++
        tts?.stop()
        notifySpeaking()
        return true
    }

    @Synchronized
    fun resume(context: Context): Boolean {
        // Explicit press wins over a call hold too.
        pausedByUser = false
        pausedByCall = false
        init(context, force = true)
        val chunk = queue.resume() ?: run {
            notifySpeaking()
            return false
        }
        notifySpeaking()
        if (ready) speakChunkOrAdvance(context, chunk, withBreath = false)
        return true
    }

    /** Skip only the part being spoken; the rest continues. */
    @Synchronized
    fun skipCurrent(context: Context): Boolean {
        if (queue.activeCount() == 0) return false
        generation++
        tts?.stop()
        val next = queue.skipCurrent()
        notifySpeaking()
        if (next != null && ready) speakChunkOrAdvance(context, next, withBreath = false)
        return true
    }

    /** Immediate silence: stop current speech and clear the queue. */
    @Synchronized
    fun stop() {
        generation++
        pausedByCall = false
        pausedByUser = false
        pending.clear()
        queue.reset()
        tts?.stop()
        notifySpeaking()
    }

    private const val CALL_POLL_MS = 4_000L
}
