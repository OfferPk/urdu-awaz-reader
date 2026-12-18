package pk.offer.urduawaz.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** v1.1 robustness: right chat, right sender, right leaf, right tick. */
class RobustnessTest {

    // --- Chat title: tolerant of symbols/status, never loose-contains ---

    @Test
    fun titleMatchesSymbolAndStatusForms() {
        assertTrue(TextLogic.isChatTitleMatch("Muse ✓", "Muse"))
        assertTrue(TextLogic.isChatTitleMatch("Muse, online", "Muse"))
        assertTrue(TextLogic.isChatTitleMatch("Muse (online)", "Muse"))
        assertTrue(TextLogic.isChatTitleMatch("Muse, typing…", "Muse"))
    }

    @Test
    fun titleRejectsGroupAndSimilarNames() {
        assertFalse(TextLogic.isChatTitleMatch("Muse fans", "Muse"))
        assertFalse(TextLogic.isChatTitleMatch("Muse2", "Muse"))
        assertFalse(TextLogic.isChatTitleMatch("Family Muse", "Muse"))
        assertFalse(TextLogic.isChatTitleMatch("Muse - family", "Muse"))
    }

    // --- Notification sender guard ---

    @Test
    fun notificationFromOtherSenderIsDropped() {
        val sel = NotificationLogic.select(
            listOf(NotificationCandidate("یہ کسی اور کا پیغام ہے", 2000, sender = "Ahmed")),
            watermark = 1000, configuredName = "Muse"
        )
        assertTrue(sel.toSpeak.isEmpty())
    }

    @Test
    fun notificationFromClaudeSenderIsSpoken() {
        val sel = NotificationLogic.select(
            listOf(NotificationCandidate("رپورٹ تیار ہے", 2000, sender = "Muse")),
            watermark = 1000, configuredName = "Muse"
        )
        assertEquals(listOf("رپورٹ تیار ہے"), sel.toSpeak)
    }

    @Test
    fun notificationWithoutSenderStillWorks() {
        val sel = NotificationLogic.select(
            listOf(NotificationCandidate("رپورٹ تیار ہے", 2000)),
            watermark = 1000, configuredName = "Muse"
        )
        assertEquals(1, sel.toSpeak.size)
    }

    // --- Media / call / deleted placeholders ---

    @Test
    fun mediaAndCallPlaceholdersAreSilent() {
        assertTrue(TextLogic.isSystemPlaceholder("📷 Photo"))
        assertTrue(TextLogic.isSystemPlaceholder("Voice message (0:42)"))
        assertTrue(TextLogic.isSystemPlaceholder("تصویر"))
        assertTrue(TextLogic.isSystemPlaceholder("Incoming voice call"))
        assertTrue(TextLogic.isSystemPlaceholder("This message was deleted"))
        assertTrue(TextLogic.isSystemPlaceholder("یہ پیغام حذف کر دیا گیا"))
        assertFalse(TextLogic.isSystemPlaceholder("رپورٹ تیار ہے"))
    }

    @Test
    fun mediaCaptionIsSpokenWithoutLabel() {
        assertEquals("یہ تصویر دیکھیں", TextLogic.stripMediaPrefix("📷 Photo: یہ تصویر دیکھیں"))
        assertEquals("یہ تصویر دیکھیں", TextLogic.stripMediaPrefix("تصویر: یہ تصویر دیکھیں"))
        assertEquals("", TextLogic.stripMediaPrefix("📷 Photo"))
        assertEquals("عام پیغام", TextLogic.stripMediaPrefix("عام پیغام"))
    }

    @Test
    fun photoNotificationAdvancesWatermarkButStaysSilent() {
        val sel = NotificationLogic.select(
            listOf(NotificationCandidate("📷 Photo", 5000, sender = "Muse")),
            watermark = 1000, configuredName = "Muse"
        )
        assertTrue(sel.toSpeak.isEmpty())
        assertEquals(5000L, sel.newWatermark)
    }

    // --- Quoted bubble: bottom leaf, never the quoted top leaf ---

    @Test
    fun quotedBubbleSpeaksReplyNotQuote() {
        val leaves = listOf(
            // Quoted block at top: longer, and could be babar's own words.
            TextLogic.BubbleLeaf("یہ بابا کا پرانا لمبا پیغام ہے جو نقل ہوا ہے", top = 100, bottom = 180),
            TextLogic.BubbleLeaf("جی ٹھیک ہے", top = 190, bottom = 230),
            TextLogic.BubbleLeaf("1:10 AM", top = 230, bottom = 250)
        )
        assertEquals("جی ٹھیک ہے", TextLogic.chooseBubbleText(leaves))
    }

    @Test
    fun bubbleChromeAndDomainLeavesAreSkipped() {
        val leaves = listOf(
            TextLogic.BubbleLeaf("Forwarded", top = 100, bottom = 120),
            TextLogic.BubbleLeaf("رپورٹ کا لنک یہ ہے", top = 130, bottom = 170),
            TextLogic.BubbleLeaf("github.com", top = 180, bottom = 200),
            TextLogic.BubbleLeaf("Edited", top = 200, bottom = 220)
        )
        assertEquals("رپورٹ کا لنک یہ ہے", TextLogic.chooseBubbleText(leaves))
    }

    @Test
    fun senderNameLeafAboveMessageIsNotSpoken() {
        val leaves = listOf(
            TextLogic.BubbleLeaf("Muse", top = 100, bottom = 125),
            TextLogic.BubbleLeaf("آج کی رپورٹ تیار ہے", top = 130, bottom = 180)
        )
        assertEquals("آج کی رپورٹ تیار ہے", TextLogic.chooseBubbleText(leaves))
    }

    // --- Tick strict vs loose ---

    @Test
    fun strictTickOnlyExactDescriptions() {
        assertTrue(BubbleClassifier.isStrictTickDescription("Read"))
        assertTrue(BubbleClassifier.isStrictTickDescription("پڑھا گیا"))
        assertTrue(BubbleClassifier.isStrictTickDescription("تمت القراءة"))
        assertFalse(BubbleClassifier.isStrictTickDescription("Read ✓"))
        assertFalse(BubbleClassifier.isStrictTickDescription("Message read"))
        assertFalse(BubbleClassifier.isStrictTickDescription("رپورٹ"))
    }

    @Test
    fun looseTickSilencesButNeverCalibrates() {
        assertTrue(BubbleClassifier.isDeliveryTickDescription("Message read"))
        assertTrue(BubbleClassifier.isDeliveryTickDescription("✓✓"))
        assertFalse(BubbleClassifier.isStrictTickDescription("✓✓"))
        assertFalse(BubbleClassifier.isDeliveryTickDescription("رپورٹ تیار ہے"))
    }

    // --- Shared dedupe expiry / baseline sharing ---

    @Test
    fun sharedDedupeExpiresSoRepeatIsSpokenAgain() {
        var now = 0L
        val dedupe = Dedupe(ttlMillis = 600_000, clock = { now })
        assertFalse(dedupe.seenBefore("جی"))
        assertTrue(dedupe.seenBefore("جی"))
        now = 601_000
        assertFalse(dedupe.seenBefore("جی"))
    }

    @Test
    fun baselineIsNotRememberedInSharedDedupe() {
        // v2.1 audit: a message arriving just as babar opens the chat
        // lands in baseline; shared-marking it also blocked its
        // notification, so neither path ever spoke it. Baseline is
        // local-only; the notification watermark guards history.
        val shared = Dedupe()
        val logic = ChatReadingLogic(sharedDedupe = shared)
        logic.onEnterChat(
            listOf(BubbleCandidate("پرانی رپورٹ", BubbleDirection.INCOMING, 0.9))
        )
        assertFalse(shared.contains("پرانی رپورٹ"))
        // And the chat path itself still never speaks baseline history.
        val toSpeak = logic.onScreenChanged(
            listOf(BubbleCandidate("پرانی رپورٹ", BubbleDirection.INCOMING, 0.9))
        )
        assertTrue(toSpeak.isEmpty())
    }

    @Test
    fun reactionEmojiLeafBelowMessageIsNotTheMessage() {
        // WhatsApp reaction pill sits at the bubble bottom; the
        // bottom-most-leaf rule must not speak it instead of the text.
        val leaves = listOf(
            TextLogic.BubbleLeaf("آج کی رپورٹ تیار ہے", top = 130, bottom = 180),
            TextLogic.BubbleLeaf("❤️", top = 175, bottom = 205),
            TextLogic.BubbleLeaf("1:10 AM", top = 180, bottom = 200)
        )
        assertEquals("آج کی رپورٹ تیار ہے", TextLogic.chooseBubbleText(leaves))
    }

    @Test
    fun dedupeForgetLetsUnspokenMessageSpeakLater() {
        val dedupe = Dedupe()
        assertFalse(dedupe.seenBefore("رپورٹ تیار ہے"))
        assertTrue(dedupe.contains("رپورٹ تیار ہے"))
        dedupe.forget("رپورٹ تیار ہے")
        assertFalse(dedupe.contains("رپورٹ تیار ہے"))
        assertFalse(dedupe.seenBefore("رپورٹ تیار ہے"))
    }

    @Test
    fun calibrationDroppedWhenBackButtonSideChanges() {
        // Learned under LTR (back left): still valid while back stays left.
        assertTrue(
            BubbleClassifier.calibrationStillValid(ScreenSide.LEFT, ScreenSide.LEFT)
        )
        // UI language/layout flipped (back now right): calibration may
        // be flipped too — drop it rather than risk reading babar.
        assertFalse(
            BubbleClassifier.calibrationStillValid(ScreenSide.LEFT, ScreenSide.RIGHT)
        )
        // Legitimate RTL disagreement pair (back right, outgoing right)
        // is preserved while the back side is unchanged.
        assertTrue(
            BubbleClassifier.calibrationStillValid(ScreenSide.RIGHT, ScreenSide.RIGHT)
        )
        // No evidence of change: keep calibration.
        assertTrue(BubbleClassifier.calibrationStillValid(ScreenSide.LEFT, null))
        assertTrue(BubbleClassifier.calibrationStillValid(null, ScreenSide.RIGHT))
        assertEquals(ScreenSide.LEFT, BubbleClassifier.backButtonSide(40, 1080))
        assertEquals(ScreenSide.RIGHT, BubbleClassifier.backButtonSide(1040, 1080))
        assertEquals(null, BubbleClassifier.backButtonSide(null, 1080))
    }

    @Test
    fun freshIncomingIsNotPreMarkedInSharedDedupe() {
        val shared = Dedupe()
        val logic = ChatReadingLogic(sharedDedupe = shared)
        logic.onEnterChat(emptyList())
        val toSpeak = logic.onScreenChanged(
            listOf(BubbleCandidate("نئی رپورٹ", BubbleDirection.INCOMING, 0.9))
        )
        assertEquals(listOf("نئی رپورٹ"), toSpeak)
        // SpeechEngine marks it when queueing; logic must not block it.
        assertFalse(shared.contains("نئی رپورٹ"))
    }

    @Test
    fun outgoingBubbleIsRememberedInSharedDedupe() {
        val shared = Dedupe()
        val logic = ChatReadingLogic(sharedDedupe = shared)
        logic.onEnterChat(emptyList())
        val toSpeak = logic.onScreenChanged(
            listOf(BubbleCandidate("میرا اپنا پیغام", BubbleDirection.OUTGOING, 0.9))
        )
        assertTrue(toSpeak.isEmpty())
        assertTrue(shared.contains("میرا اپنا پیغام"))
    }
}
