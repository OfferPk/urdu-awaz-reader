package pk.offer.urduawaz.core

/**
 * Speaking queue (v1.6 indicator, v1.9 pause/resume/skip): the app owns
 * the chunk queue and feeds the voice engine one chunk at a time, so a
 * long report can be paused and resumed instead of only stopped and
 * lost. Chunks live in memory only — never stored, never logged, gone
 * when the process dies, exactly like the repeat-last text.
 *
 * Pure + unit-tested; SpeechEngine performs the actual TTS calls for
 * whichever chunk this logic hands back.
 */
class QueueLogic {

    private val waiting = ArrayDeque<String>()
    private var current: String? = null
    private var paused = false

    /**
     * Add chunks. Returns the chunk to speak right now when idle and not
     * paused, else null (it waits its turn — a second message never cuts
     * the first one off).
     */
    @Synchronized
    fun enqueueChunks(chunks: List<String>): String? {
        waiting.addAll(chunks.filter { it.isNotBlank() })
        return startNextIfIdle()
    }

    /** Current chunk finished/errored: hand back the next, if any. */
    @Synchronized
    fun onChunkFinished(): String? {
        current = null
        return startNextIfIdle()
    }

    private fun startNextIfIdle(): String? {
        if (paused || current != null || waiting.isEmpty()) return null
        current = waiting.removeFirst()
        return current
    }

    /** Pause: keep the current chunk and everything waiting. */
    @Synchronized
    fun pause(): Boolean {
        if (current == null && waiting.isEmpty()) return false
        paused = true
        return true
    }

    /**
     * Hold the queue before anything is queued (call-state silence):
     * chunks enqueued while held wait instead of speaking.
     */
    @Synchronized
    fun hold() {
        paused = true
    }

    /**
     * Resume: re-speak the paused chunk from its start (TTS cannot resume
     * mid-utterance), or start the next waiting chunk.
     */
    @Synchronized
    fun resume(): String? {
        if (!paused) return null
        paused = false
        return current ?: startNextIfIdle()
    }

    /** Skip only the current chunk; the rest of the queue continues. */
    @Synchronized
    fun skipCurrent(): String? {
        current = null
        return startNextIfIdle()
    }

    /** Immediate stop: nothing is speaking or queued any more. */
    @Synchronized
    fun reset() {
        waiting.clear()
        current = null
        paused = false
    }

    @Synchronized
    fun currentChunk(): String? = current

    @Synchronized
    fun activeCount(): Int = (if (current != null) 1 else 0) + waiting.size

    @Synchronized
    fun isSpeaking(): Boolean = current != null && !paused

    @Synchronized
    fun isPaused(): Boolean = paused && (current != null || waiting.isNotEmpty())
}
