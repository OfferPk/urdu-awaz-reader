package pk.offer.urduawaz.core

/**
 * Pure text decisions. No Android types here so every rule is unit-testable.
 * Nothing in this file stores or logs message text.
 */
object TextLogic {

    /** Collapse whitespace and trim. Used before hashing and speaking. */
    fun normalize(text: String): String =
        text.replace(Regex("\\s+"), " ").trim()

    /**
     * Does a WhatsApp chat title belong to the configured Muse chat?
     * Tolerant: case-insensitive, trimmed, exact match OR the title contains
     * the configured name (so "Muse" also matches a title like "Muse ✓").
     * An empty configured name matches nothing — never read every chat.
     */
    fun isChatTitleMatch(title: String?, configuredName: String): Boolean {
        val wanted = normalize(configuredName).lowercase()
        if (wanted.isEmpty()) return false
        val actual = normalize(title ?: "").lowercase()
        if (actual.isEmpty()) return false
        return actual == wanted || actual.contains(wanted)
    }

    private fun isUrduLetter(c: Char): Boolean =
        c in '\u0600'..'\u06FF' || c in '\u0750'..'\u077F' || c in '\uFB50'..'\uFDFF' || c in '\uFE70'..'\uFEFF'

    /**
     * Is this text mainly Urdu script? Babar's reports are Urdu script;
     * speaking Roman Urdu with an ur-PK voice sounds wrong, so by default
     * only Urdu-script text is spoken (a setting can turn this off).
     * Rule: at least 3 Urdu letters, and Urdu letters are at least 20% of
     * all letters (so a report mentioning "PR 123" still counts as Urdu).
     */
    fun isMainlyUrduScript(text: String): Boolean {
        var urdu = 0
        var letters = 0
        for (c in text) {
            if (c.isLetter()) {
                letters++
                if (isUrduLetter(c)) urdu++
            }
        }
        if (urdu < 3 || letters == 0) return false
        return urdu * 5 >= letters
    }

    fun containsUrduScript(text: String): Boolean = text.any { isUrduLetter(it) }

    /**
     * Make a message speakable: drop markdown markers, turn links into the
     * word "لنک" instead of spelling a URL letter by letter, drop emoji and
     * other symbols the Urdu voice would choke on or read as noise.
     */
    fun cleanForSpeech(text: String): String {
        var t = text
        t = t.replace(Regex("https?://\\S+"), " لنک ")
        t = t.replace(Regex("www\\.\\S+"), " لنک ")
        t = t.replace("**", " ").replace("__", " ").replace("`", " ")
        t = t.replace(Regex("(?m)^\\s*#{1,6}\\s*"), " ")
        t = t.replace(Regex("(?m)^\\s*[-*•]\\s+"), " ")
        val sb = StringBuilder()
        for (c in t) {
            when {
                c == '\n' || c == '\r' -> sb.append("۔ ")
                isUrduLetter(c) || c.isLetterOrDigit() || c.isWhitespace() -> sb.append(c)
                c in "۔؟!،؛:.-()/%" -> sb.append(c)
                else -> sb.append(' ')
            }
        }
        return normalize(sb.toString())
            .replace(Regex("(۔\\s*){2,}"), "۔ ")
            .trim()
    }

    /**
     * Split a long message into TTS-safe chunks (Android TTS caps one
     * utterance around 4000 chars), preferring sentence boundaries, always
     * preserving order so the queue reads the report start to finish.
     */
    fun chunkForSpeech(text: String, maxChunk: Int = 1500): List<String> {
        val clean = normalize(text)
        if (clean.isEmpty()) return emptyList()
        if (clean.length <= maxChunk) return listOf(clean)
        val chunks = mutableListOf<String>()
        var rest = clean
        while (rest.length > maxChunk) {
            val window = rest.substring(0, maxChunk)
            var cut = -1
            for (sep in listOf("۔ ", "? ", "؟ ", "! ", ". ", "، ", ", ", " ")) {
                val idx = window.lastIndexOf(sep)
                if (idx > maxChunk / 3) {
                    cut = idx + sep.length
                    break
                }
            }
            if (cut <= 0) cut = maxChunk
            chunks.add(rest.substring(0, cut).trim())
            rest = rest.substring(cut).trim()
        }
        if (rest.isNotEmpty()) chunks.add(rest)
        return chunks.filter { it.isNotEmpty() }
    }

    /** WhatsApp summary placeholders that must never be spoken as a message. */
    fun isSummaryPlaceholder(text: String): Boolean {
        val t = normalize(text).lowercase()
        if (t.isEmpty()) return true
        val patterns = listOf(
            Regex("^\\d+ new messages?$"),
            Regex("^\\d+ messages? from \\d+ chats?$"),
            Regex("^\\d+ نئے پیغامات$"),
            Regex("^checking for new messages.*$"),
            Regex("^whatsapp web is currently active.*$")
        )
        return patterns.any { it.matches(t) }
    }

    /** Clock labels inside bubbles ("1:10 AM", "13:05") are not messages. */
    fun isClockLabel(text: String): Boolean =
        normalize(text).matches(Regex("^\\d{1,2}:\\d{2}(\\s?[AaPp][Mm])?$"))

    /** Date pills inside the chat ("Today", "Yesterday", "18/12/2026"). */
    fun isDatePill(text: String): Boolean {
        val t = normalize(text)
        if (t in setOf("Today", "Yesterday", "آج", "کل")) return true
        return t.matches(Regex("^\\d{1,2}[/-]\\d{1,2}[/-]\\d{2,4}$")) ||
            t.matches(Regex("^\\d{1,2} (January|February|March|April|May|June|July|August|September|October|November|December) \\d{4}$"))
    }
}
