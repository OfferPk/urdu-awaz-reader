package pk.offer.urduawaz.core

/**
 * Is the visible WhatsApp screen really the open Muse chat?
 *
 * A title match alone is not enough (v1.8 audit): a pinned "Muse" row on
 * the chat LIST, or a short "Muse" bubble at the top of some other chat,
 * sits in the same top strip as a real chat title. False-matching there
 * would baseline preview/other-chat text into the shared dedupe (blocking
 * the real notification) and in the worst case read another chat — the
 * one thing this app must never do.
 *
 * A real open-chat screen has a back button in its header; the chat list
 * does not. So: title match AND (back button present OR the matching
 * title sits in the true toolbar strip, bottom within the top 11% of the
 * screen — a message bubble starts below the toolbar). Anything else is
 * doubt, and doubt means silence; the notification path still works.
 */
object ChatHeaderLogic {

    /** Matching title bottom at or above this screen fraction = toolbar. */
    const val TOOLBAR_BOTTOM_FRACTION = 0.11

    private val BACK_DESCRIPTIONS = setOf(
        "back", "navigate up", "go back",
        "واپس", "پیچھے", "رجوع",
        "वापस", "पीछे जाएं",
        "رجوع إلى الخلف", "العودة",
        "পিছনে", "ফিরে যান"
    )

    fun isBackDescription(description: String?): Boolean =
        TextLogic.normalize(description ?: "").lowercase() in BACK_DESCRIPTIONS

    /**
     * [titleMatchBottomFraction] is the bottom edge (0..1 of screen
     * height) of the highest header node matching the configured chat
     * name, or null when nothing matched. [hasBackButton] says a header
     * node carried a back-button description.
     */
    fun isOpenClaudeChat(
        titleMatchBottomFraction: Double?,
        hasBackButton: Boolean
    ): Boolean {
        if (titleMatchBottomFraction == null) return false
        if (hasBackButton) return true
        return titleMatchBottomFraction <= TOOLBAR_BOTTOM_FRACTION
    }
}
