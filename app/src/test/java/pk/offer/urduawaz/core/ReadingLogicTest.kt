package pk.offer.urduawaz.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadingLogicTest {

    // ---- Dedupe ----

    @Test
    fun dedupeSpeaksOnce() {
        val dedupe = Dedupe()
        assertFalse(dedupe.seenBefore("رپورٹ تیار ہے"))
        assertTrue(dedupe.seenBefore("رپورٹ تیار ہے"))
        assertTrue(dedupe.seenBefore("  رپورٹ   تیار ہے "))
        assertFalse(dedupe.seenBefore("دوسری رپورٹ"))
    }

    @Test
    fun dedupeIsBounded() {
        val dedupe = Dedupe(capacity = 10)
        repeat(50) { dedupe.remember("پیغام نمبر $it") }
        assertEquals(10, dedupe.size())
    }

    // ---- Notification selection ----

    @Test
    fun notificationHistoryNotSpokenOnlyNew() {
        val candidates = listOf(
            NotificationCandidate("پرانی رپورٹ", 1000),
            NotificationCandidate("نئی رپورٹ", 5000)
        )
        val selection = NotificationLogic.select(candidates, watermark = 3000)
        assertEquals(listOf("نئی رپورٹ"), selection.toSpeak)
        assertEquals(5000L, selection.newWatermark)
    }

    @Test
    fun severalNewMessagesAllSpokenInOrder() {
        val candidates = listOf(
            NotificationCandidate("دوسرا حصہ", 6000),
            NotificationCandidate("پہلا حصہ", 5000)
        )
        val selection = NotificationLogic.select(candidates, watermark = 3000)
        assertEquals(listOf("پہلا حصہ", "دوسرا حصہ"), selection.toSpeak)
    }

    @Test
    fun repostedNotificationSpeaksNothingTwice() {
        val candidates = listOf(NotificationCandidate("رپورٹ", 5000))
        val first = NotificationLogic.select(candidates, watermark = 3000)
        val second = NotificationLogic.select(candidates, watermark = first.newWatermark)
        assertEquals(listOf("رپورٹ"), first.toSpeak)
        assertEquals(emptyList<String>(), second.toSpeak)
    }

    @Test
    fun untimedNotificationSpeaksOnlyNewest() {
        val candidates = listOf(
            NotificationCandidate("پرانا", 0),
            NotificationCandidate("نیا", 0)
        )
        val selection = NotificationLogic.select(candidates, watermark = 3000)
        assertEquals(listOf("نیا"), selection.toSpeak)
    }

    @Test
    fun summaryPlaceholderNeverSpoken() {
        val selection = NotificationLogic.select(
            listOf(NotificationCandidate("5 new messages", 5000)), watermark = 0
        )
        assertEquals(emptyList<String>(), selection.toSpeak)
    }

    // ---- Chat reading state machine ----

    private fun incoming(text: String, bottom: Double) =
        BubbleCandidate(text, BubbleDirection.INCOMING, bottom)

    private fun outgoing(text: String, bottom: Double) =
        BubbleCandidate(text, BubbleDirection.OUTGOING, bottom)

    @Test
    fun enteringChatReadsNoHistory() {
        val logic = ChatReadingLogic()
        logic.onEnterChat(
            listOf(
                incoming("پرانی رپورٹ", 0.6),
                outgoing("میرا پرانا پیغام", 0.8)
            )
        )
        // Same screen again: nothing new, nothing spoken.
        assertEquals(
            emptyList<String>(),
            logic.onScreenChanged(
                listOf(incoming("پرانی رپورٹ", 0.6), outgoing("میرا پرانا پیغام", 0.8))
            )
        )
    }

    @Test
    fun newIncomingAtBottomIsSpoken() {
        val logic = ChatReadingLogic()
        logic.onEnterChat(listOf(incoming("پرانی رپورٹ", 0.7)))
        assertEquals(
            listOf("نئی رپورٹ آ گئی ہے"),
            logic.onScreenChanged(
                listOf(incoming("پرانی رپورٹ", 0.5), incoming("نئی رپورٹ آ گئی ہے", 0.85))
            )
        )
    }

    @Test
    fun ownOutgoingMessageNeverSpoken() {
        val logic = ChatReadingLogic()
        logic.onEnterChat(listOf(incoming("رپورٹ", 0.7)))
        assertEquals(
            emptyList<String>(),
            logic.onScreenChanged(
                listOf(incoming("رپورٹ", 0.5), outgoing("میرا نیا پیغام", 0.85))
            )
        )
    }

    @Test
    fun unknownBubbleNeverSpoken() {
        val logic = ChatReadingLogic()
        logic.onEnterChat(emptyList())
        assertEquals(
            emptyList<String>(),
            logic.onScreenChanged(
                listOf(BubbleCandidate("درمیان والا نوٹس", BubbleDirection.UNKNOWN, 0.85))
            )
        )
    }

    @Test
    fun scrolledUpHistoryNeverSpoken() {
        val logic = ChatReadingLogic()
        logic.onEnterChat(listOf(incoming("تازہ رپورٹ", 0.85)))
        // Scrolling up reveals old incoming messages at the top.
        assertEquals(
            emptyList<String>(),
            logic.onScreenChanged(
                listOf(incoming("بہت پرانی رپورٹ", 0.2), incoming("تازہ رپورٹ", 0.85))
            )
        )
        // Scrolling back down must not trigger them either.
        assertEquals(
            emptyList<String>(),
            logic.onScreenChanged(
                listOf(incoming("بہت پرانی رپورٹ", 0.6), incoming("تازہ رپورٹ", 0.85))
            )
        )
    }

    @Test
    fun leavingAndReenteringRebaselines() {
        val logic = ChatReadingLogic()
        logic.onEnterChat(listOf(incoming("پہلی رپورٹ", 0.85)))
        logic.onLeaveChat()
        // While away a message arrived; on re-entry it is history, not read
        // from the screen (the notification path already handled it).
        logic.onEnterChat(
            listOf(incoming("پہلی رپورٹ", 0.6), incoming("دوسری رپورٹ", 0.85))
        )
        assertEquals(
            emptyList<String>(),
            logic.onScreenChanged(
                listOf(incoming("پہلی رپورٹ", 0.6), incoming("دوسری رپورٹ", 0.85))
            )
        )
    }

    @Test
    fun sameMessageNotSpokenTwiceOnScreen() {
        val logic = ChatReadingLogic()
        logic.onEnterChat(emptyList())
        val screen = listOf(incoming("نئی رپورٹ", 0.85))
        assertEquals(listOf("نئی رپورٹ"), logic.onScreenChanged(screen))
        assertEquals(emptyList<String>(), logic.onScreenChanged(screen))
    }
}
