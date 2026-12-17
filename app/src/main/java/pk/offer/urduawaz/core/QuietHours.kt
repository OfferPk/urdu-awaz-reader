package pk.offer.urduawaz.core

/**
 * Quiet hours: a daily window in which Muse's messages are not spoken
 * aloud (e.g. at night, so the hourly report does not wake the house).
 * Off by default — babar turns it on himself, so a report is never
 * silently missed by a default he did not choose. Messages arriving in
 * the window are dropped, not batch-spoken later.
 */
object QuietHours {

    /**
     * Is [nowMinutes] (0..1439) inside the quiet window
     * [startMinutes, endMinutes)? Handles windows wrapping midnight
     * (23:00-07:00). Start == end means no quiet window.
     */
    fun isQuiet(nowMinutes: Int, startMinutes: Int, endMinutes: Int): Boolean {
        val now = ((nowMinutes % 1440) + 1440) % 1440
        val start = ((startMinutes % 1440) + 1440) % 1440
        val end = ((endMinutes % 1440) + 1440) % 1440
        if (start == end) return false
        return if (start < end) {
            now in start until end
        } else {
            now >= start || now < end
        }
    }

    /** "23:00" style label for an hour 0..23. */
    fun hourLabel(hour: Int): String {
        val h = ((hour % 24) + 24) % 24
        return "%02d:00".format(h)
    }
}
