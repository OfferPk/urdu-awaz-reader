package pk.offer.urduawaz.core

import java.security.MessageDigest

/**
 * In-memory-only dedupe. Only SHA-256 hashes are kept, in a bounded set,
 * never the message text itself, and nothing is written to disk or log.
 * Shared across the notification path and the chat-reading path so the
 * same message arriving through both is spoken exactly once.
 */
class Dedupe(private val capacity: Int = 500) {

    private val seen = LinkedHashSet<String>()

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
        if (seen.contains(hash)) return true
        rememberHash(hash)
        return false
    }

    @Synchronized
    fun remember(text: String) = rememberHash(hashOf(text))

    @Synchronized
    fun rememberHash(hash: String) {
        seen.add(hash)
        while (seen.size > capacity) {
            val oldest = seen.iterator().next()
            seen.remove(oldest)
        }
    }

    @Synchronized
    fun contains(text: String): Boolean = seen.contains(hashOf(text))

    @Synchronized
    fun size(): Int = seen.size
}

/** Process-wide instance shared by both reading paths. */
object SharedDedupe {
    val instance = Dedupe()
}
