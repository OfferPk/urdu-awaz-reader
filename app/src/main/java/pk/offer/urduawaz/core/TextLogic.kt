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
     * Tolerant of case, spacing, a trailing verified tick / symbol, and a
     * trailing presence status ("Muse, online", "Muse (typing…)"), but
     * NOT a loose contains: a group called "Muse fans" or a contact
     * "Muse2" must never match, because reading another chat is exactly
     * what this app must not do. An empty configured name matches
     * nothing — never read every chat.
     */
    fun isChatTitleMatch(title: String?, configuredName: String): Boolean {
        val wanted = normalize(configuredName).lowercase()
        if (wanted.isEmpty()) return false
        var actual = normalize(title ?: "").lowercase()
        if (actual.isEmpty()) return false
        // Strip a trailing presence status in its common forms.
        for (suffix in listOf(
            ", online", " (online)", ", typing…", ", typing...",
            " (typing…)", " (typing...)", "، آن لائن", " (آن لائن)"
        )) {
            if (actual.endsWith(suffix)) {
                actual = actual.dropLast(suffix.length).trim()
                break
            }
        }
        if (actual == wanted) return true
        // "Muse ✓" / "Muse ✔" / "Muse •": name plus symbols only.
        if (actual.startsWith(wanted)) {
            val rest = actual.substring(wanted.length).trim()
            if (rest.isNotEmpty() && rest.none { it.isLetterOrDigit() }) return true
        }
        return false
    }

    /** Sender of a notification message must be the configured chat itself. */
    fun isSenderMatch(sender: String?, configuredName: String): Boolean =
        isChatTitleMatch(sender, configuredName)

    private fun isUrduLetter(c: Char): Boolean =
        c in '\u0600'..'\u06FF' || c in '\u0750'..'\u077F' || c in '\uFB50'..'\uFDFF' || c in '\uFE70'..'\uFEFF'

    /**
     * Is this text mainly Urdu script? Babar's reports are Urdu script;
     * speaking Roman Urdu with an ur-PK voice sounds wrong, so by default
     * only Urdu-script text is spoken (a setting can turn this off).
     * Rule: at least 2 Urdu letters (a short reply like "جی" is a real
     * message; v1.8 audit found >=3 silently dropped it), and Urdu
     * letters are at least 20% of all letters (so a report mentioning
     * "PR 123" still counts as Urdu).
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
        if (urdu < 2 || letters == 0) return false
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
                // + = < > carry meaning ("+92", "5 > 3"); dropping them
                // silently changed what the report said (v1.8 audit).
                c in "۔؟!،؛:.-()/%+=<>" -> sb.append(c)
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
        val limit = maxChunk.coerceAtLeast(50)
        val clean = normalize(text)
        if (clean.isEmpty()) return emptyList()
        if (clean.length <= limit) return listOf(clean)
        val chunks = mutableListOf<String>()
        var rest = clean
        while (rest.length > limit) {
            val window = rest.substring(0, limit)
            // Latest sentence cut in the window (fullest chunk, fewest
            // pauses), not the first separator type that appears; a
            // plain space is only the fallback (v1.8 audit).
            var cut = -1
            for (sep in listOf("۔ ", "? ", "؟ ", "! ", ". ", "، ", ", ")) {
                val idx = window.lastIndexOf(sep)
                if (idx > limit / 3) cut = maxOf(cut, idx + sep.length)
            }
            if (cut <= 0) {
                val idx = window.lastIndexOf(' ')
                if (idx > limit / 3) cut = idx + 1
            }
            if (cut <= 0) cut = limit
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

    private val MEDIA_LABELS = listOf(
        "photo", "video", "gif", "sticker", "document", "audio",
        "voice message", "image", "تصویر", "ویڈیو", "آواز کا پیغام",
        "اسٹیکر", "دستاویز", "فوٹو"
    )

    /**
     * WhatsApp system/media/call placeholders that are not a message from
     * Muse and must never be spoken ("📷 Photo", "Voice message (0:42)",
     * "Incoming voice call", "This message was deleted", ...). A media
     * label WITH a caption is handled by [stripMediaPrefix] instead.
     */
    fun isSystemPlaceholder(text: String): Boolean {
        if (isSummaryPlaceholder(text)) return true
        // Drop leading emoji/symbols WhatsApp prefixes media labels with.
        val t = normalize(text).lowercase()
            .replace(Regex("^[^\\p{L}\\p{N}]+"), "").trim()
        if (t.isEmpty()) return true
        if (t in MEDIA_LABELS) return true
        if (MEDIA_LABELS.any { t.matches(Regex("^" + Regex.escape(it) + "\\s*\\([0-9:]+\\)$")) }) return true
        val patterns = listOf(
            Regex("^(incoming|outgoing|missed) (voice|video) call.*$"),
            Regex("^voice call.*$"), Regex("^video call.*$"),
            Regex("^this message was deleted.*$"),
            Regex("^you deleted this message.*$"),
            Regex("^waiting for this message.*$"),
            Regex("^messages (to this chat )?are end-to-end encrypted.*$"),
            Regex("^یہ پیغام حذف کر دیا گیا.*$"),
            Regex("^آپ نے یہ پیغام حذف کر دیا.*$"),
            Regex("^اس پیغام کا انتظار.*$"),
            Regex("^پیغامات اینڈ ٹو اینڈ خفیہ ہیں.*$"),
            Regex("^وائس کال.*$"), Regex("^ویڈیو کال.*$")
        )
        return patterns.any { it.matches(t) }
    }

    /**
     * "📷 Photo: caption" / "تصویر: caption" -> "caption" (the caption is
     * Muse's words and should be spoken). A bare media label -> "".
     * Ordinary text is returned unchanged.
     */
    fun stripMediaPrefix(text: String): String {
        val t = normalize(text)
        val lower = t.lowercase()
        for (label in MEDIA_LABELS) {
            for (prefix in listOf(label + ":", label + " :", "📷 " + label + ":", "📹 " + label + ":")) {
                if (lower.startsWith(prefix)) {
                    return t.substring(prefix.length).trim()
                }
            }
        }
        return if (isSystemPlaceholder(t)) "" else t
    }

    /** Bubble chrome labels (not message text): edited/forwarded markers. */
    fun isBubbleChromeLabel(text: String): Boolean {
        val t = normalize(text).lowercase()
        return t in setOf(
            "edited", "forwarded", "forwarded many times",
            "ترمیم شدہ", "آگے بھیجا گیا", "online", "typing…", "typing...",
            "آن لائن", "لکھ رہا ہے…", "لکھ رہی ہے…"
        )
    }

    private fun isDomainLike(text: String): Boolean =
        normalize(text).matches(Regex("^(https?://)?[\\w-]+(\\.[\\w-]+)+(/\\S*)?$"))

    /** One text leaf inside a bubble, with its vertical position. */
    data class BubbleLeaf(val text: String, val top: Int, val bottom: Int)

    /**
     * Which leaf of a bubble is the message itself? NOT the longest: in a
     * quoted reply the quoted block sits at the TOP of the bubble and can
     * be longer than the reply — and the quote may be babar's own words,
     * which must never be spoken. The message is the bottom-most real
     * leaf (sender name, forwarded label and quoted text are all above
     * it). Clock, date, chrome labels, system placeholders and a bare
     * link-preview domain are skipped when a real leaf exists.
     */
    fun chooseBubbleText(leaves: List<BubbleLeaf>): String {
        val real = leaves.filter { leaf ->
            val t = leaf.text.trim()
            // A reaction emoji pill sits at the bubble bottom; an
            // emoji/symbol-only leaf is never the message (v2.1 audit:
            // bottom-most rule would otherwise speak the reaction and
            // lose the actual message).
            t.length >= 2 && t.any { it.isLetterOrDigit() } &&
                !isClockLabel(t) && !isDatePill(t) &&
                !isBubbleChromeLabel(t) && !isSystemPlaceholder(t)
        }
        if (real.isEmpty()) return ""
        val nonDomain = real.filter { !isDomainLike(it.text.trim()) }
        val pool = if (nonDomain.isNotEmpty()) nonDomain else real
        return pool.maxWithOrNull(
            compareBy<BubbleLeaf> { it.bottom }.thenBy { it.text.length }
        )?.text?.trim().orEmpty()
    }
}
