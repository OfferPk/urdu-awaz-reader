package pk.offer.urduawaz.core

import java.security.MessageDigest

/**
 * In-memory-only dedupe. Only SHA-256 hashes are kept, in a bounded set,
 * never the message text itself, and nothing is written to disk or log.
 * Shared across the notification path and the chat-reading path so the
 * same message arriving through both is spoken exactly once.
 */
class Dedupe(
    private val capacity: Int = 500,
    /**
     * If > 0, a hash expires after this long. The shared cross-path
     * dedupe uses 10 minutes: notification+chat duplicates arrive within
     * moments, but Muse legitimately sending the same words again later
     * must be spoken again. 0 = never expires (chat baseline logic).
     */
    private val ttlMillis: Long = 0,
    private val clock: () -> Long = { System.currentTimeMillis() }
) {

    private val seen = LinkedHashMap<String, Long>()

    fun hashOf(text: String): String {
        val normalized = TextLogic.normalize(text)
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(normalized.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    /** True if this text was already seen (and records it if it was not). */
    @Synchronized
    fun seenBefore(text: String): Boolean {
        val hash = hashOf(text)
        val at = seen[hash]
        if (at != null && (ttlMillis <= 0 || clock() - at < ttlMillis)) return true
        rememberHash(hash)
        return false
    }

    @Synchronized
    fun remember(text: String) = rememberHash(hashOf(text))

    @Synchronized
    fun rememberHash(hash: String) {
        seen.remove(hash)
        seen[hash] = clock()
        while (seen.size > capacity) {
            val oldest = seen.keys.iterator().next()
            seen.remove(oldest)
        }
    }

    /**
     * Forget a text that was marked but never actually spoken (engine
     * failed while it was held), so a later path may still speak it
     * instead of it being silently lost and blocked (v2.1 audit).
     */
    @Synchronized
    fun forget(text: String) {
        seen.remove(hashOf(text))
    }

    @Synchronized
    fun contains(text: String): Boolean {
        val at = seen[hashOf(text)] ?: return false
        return ttlMillis <= 0 || clock() - at < ttlMillis
    }

    @Synchronized
    fun size(): Int = seen.size
}

/** Process-wide instance shared by both reading paths. */
object SharedDedupe {
    val instance = Dedupe(ttlMillis = 10 * 60 * 1000L)
}
