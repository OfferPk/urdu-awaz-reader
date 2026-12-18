package pk.offer.urduawaz.core

/** One message candidate extracted from a notification. Time may be 0 if unknown. */
data class NotificationCandidate(
    val text: String,
    val timeMillis: Long,
    /** Sender name from MessagingStyle, if WhatsApp provided one. */
    val sender: String? = null
)

/**
 * Which notification messages to speak. WhatsApp reposts a notification
 * with recent history attached; speaking all of it would read old messages
 * aloud. A watermark (newest message time already handled, starting at
 * service start) means only genuinely new messages are spoken, while
 * several messages arriving together are all spoken in order.
 */
object NotificationLogic {

    data class Selection(val toSpeak: List<String>, val newWatermark: Long)

    fun select(
        candidates: List<NotificationCandidate>,
        watermark: Long,
        configuredName: String = "Muse",
        nowMillis: Long = Long.MAX_VALUE
    ): Selection {
        // Sender guard: if WhatsApp names a sender and it is not the
        // configured chat itself, this is a group/other person — never
        // speak it, whatever the notification title said.
        val fromMuse = candidates.filter {
            it.sender.isNullOrBlank() ||
                TextLogic.isSenderMatch(it.sender, configuredName)
        }
        // Media label with caption -> speak the caption; bare media,
        // call, deleted and summary placeholders -> silence.
        val usable = fromMuse.mapNotNull { candidate ->
            val text = TextLogic.stripMediaPrefix(candidate.text)
            if (text.isEmpty() || TextLogic.isSystemPlaceholder(text)) null
            else candidate.copy(text = text)
        }
        // Watermark advances over everything from Muse (even a photo),
        // so a reposted notification never re-offers old items. It is
        // capped at now: a candidate timestamp ahead of the phone clock
        // must not poison the watermark into the future and silence
        // later real messages (v1.8 audit).
        val timedAll = fromMuse.filter { it.timeMillis > 0 }
        val advanced = if (timedAll.isNotEmpty()) {
            maxOf(watermark, minOf(timedAll.maxOf { it.timeMillis }, nowMillis))
        } else watermark
        if (usable.isEmpty()) return Selection(emptyList(), advanced)

        val timed = usable.filter { it.timeMillis > 0 }
        return if (timed.isNotEmpty()) {
            val fresh = timed.filter { it.timeMillis > watermark }
                .sortedBy { it.timeMillis }
            Selection(toSpeak = fresh.map { it.text }, newWatermark = advanced)
        } else {
            // No timestamps: only the newest (last) text, never the history.
            Selection(listOf(usable.last().text), watermark)
        }
    }
}

/** One visible bubble candidate from the open chat screen. */
data class BubbleCandidate(
    val text: String,
    val direction: BubbleDirection,
    /** Bubble bottom as a fraction of screen height, 0..1. */
    val bottomFraction: Double
)

/**
 * Chat-screen reading state machine.
 *
 * - On entering the Muse chat, everything already visible becomes the
 *   baseline and is never spoken (no old history).
 * - After that, only a NEW incoming bubble near the bottom of the chat
 *   (where a fresh message lands) is spoken. Old messages revealed by
 *   scrolling up appear at the top: they are silently marked seen, never
 *   spoken, so scrolling back down cannot trigger them either.
 * - Outgoing (babar's) and unknown/ambiguous bubbles are never spoken.
 *   When in doubt, silence is better than speaking the wrong message.
 * - Leaving the chat resets the baseline for the next entry.
 */
class ChatReadingLogic(
    private val dedupe: Dedupe = Dedupe(),
    /**
     * Shared cross-path dedupe. Non-speaking bubbles seen on screen
     * (outgoing/unknown/scrolled history) are remembered here so the
     * notification path cannot speak them later. Baseline and fresh
     * incoming bubbles are NOT remembered here — SpeechEngine marks a
     * message when it queues it, otherwise it would block its own
     * message (v2.1 audit: baseline shared-marking lost fresh ones).
     */
    private val sharedDedupe: Dedupe? = null
) {

    private var inChat = false

    fun isInChat(): Boolean = inChat

    /** Call when the Muse chat becomes visible. Returns nothing to speak. */
    fun onEnterChat(visible: List<BubbleCandidate>) {
        inChat = true
        // Baseline marks ONLY the local chat dedupe, never the shared
        // one (v2.1 audit): a message arriving just as babar opens the
        // chat lands in this baseline, and shared-remembering it would
        // also block its notification — the message would never be
        // spoken by either path. History needs no shared guard: the
        // notification watermark already refuses old messages, and a
        // message already spoken was marked by SpeechEngine itself.
        visible.forEach { dedupe.remember(it.text) }
    }

    fun onLeaveChat() {
        inChat = false
    }

    /**
     * Call on every screen change inside the chat.
     * Returns the texts to speak, top to bottom.
     */
    fun onScreenChanged(visible: List<BubbleCandidate>): List<String> {
        if (!inChat) return emptyList()
        val toSpeak = mutableListOf<String>()
        for (candidate in visible) {
            val alreadySeen = dedupe.seenBefore(candidate.text)
            if (alreadySeen) continue
            val isFreshIncomingAtBottom =
                candidate.direction == BubbleDirection.INCOMING &&
                    candidate.bottomFraction >= FRESH_BOTTOM_FRACTION
            if (isFreshIncomingAtBottom) {
                toSpeak.add(candidate.text)
            } else {
                sharedDedupe?.remember(candidate.text)
            }
            // Anything else (outgoing, unknown, or old history scrolled
            // into view at the top) is now marked seen and stays silent.
        }
        return toSpeak
    }

    companion object {
        /**
         * A fresh message lands just above the input box. With the
         * keyboard closed that is the bottom ~25% of the screen; with it
         * open the chat area shrinks, so the threshold is lower. Old
         * history scrolled into view sits above this line.
         */
        const val FRESH_BOTTOM_FRACTION = 0.45
    }
}
