package pk.offer.urduawaz.core

/**
 * Speaking-queue counter (v1.6): how many speech parts are queued or
 * being spoken right now, so the main screen can show "بول رہی ہے"
 * versus "خاموش ہے". Counts only — never message text. Pure +
 * unit-tested; SpeechEngine feeds it utterance callbacks.
 */
class QueueLogic {

    private var active = 0

    /** [count] speech parts were handed to the voice engine. */
    @Synchronized
    fun onQueued(count: Int) {
        if (count > 0) active += count
    }

    /** One part finished (or errored): it leaves the queue. */
    @Synchronized
    fun onFinished() {
        if (active > 0) active--
    }

    /** Immediate stop: nothing is speaking or queued any more. */
    @Synchronized
    fun reset() {
        active = 0
    }

    @Synchronized
    fun activeCount(): Int = active

    @Synchronized
    fun isSpeaking(): Boolean = active > 0
}
