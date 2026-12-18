package pk.offer.urduawaz.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** v1.8 audit edge cases: dangerous first, pattern-fake Urdu only. */
class EdgeCasesTest {

    // ---- Chat header: title match alone must not open another screen ----

    @Test
    fun chatListPinnedRowIsNotOpenChat() {
        // Pinned "Muse" row on the chat list: title matches low in the
        // top strip and there is no back button -> not the open chat.
        assertFalse(ChatHeaderLogic.isOpenClaudeChat(0.17, hasBackButton = false))
    }

    @Test
    fun openChatWithBackButtonMatches() {
        assertTrue(ChatHeaderLogic.isOpenClaudeChat(0.09, hasBackButton = true))
        // Even if a large-font title sits lower, the back button proves it.
        assertTrue(ChatHeaderLogic.isOpenClaudeChat(0.15, hasBackButton = true))
    }

    @Test
    fun toolbarTitleWithoutBackDescriptionStillMatches() {
        // Back description in an unknown language: a title inside the
        // true toolbar strip is still trusted.
        assertTrue(ChatHeaderLogic.isOpenClaudeChat(0.08, hasBackButton = false))
        assertTrue(ChatHeaderLogic.isOpenClaudeChat(0.11, hasBackButton = false))
    }

    @Test
    fun noTitleMatchNeverOpens() {
        assertFalse(ChatHeaderLogic.isOpenClaudeChat(null, hasBackButton = true))
        assertFalse(ChatHeaderLogic.isOpenClaudeChat(null, hasBackButton = false))
    }

    @Test
    fun backDescriptionsRecognised() {
        assertTrue(ChatHeaderLogic.isBackDescription("Back"))
        assertTrue(ChatHeaderLogic.isBackDescription(" واپس "))
        assertTrue(ChatHeaderLogic.isBackDescription("Navigate up"))
        assertFalse(ChatHeaderLogic.isBackDescription("Muse"))
        assertFalse(ChatHeaderLogic.isBackDescription(null))
        assertFalse(ChatHeaderLogic.isBackDescription(""))
    }

    // ---- Notification watermark future-poisoning ----

    @Test
    fun futureTimestampDoesNotPoisonWatermark() {
        val now = 100_000L
        val selection = NotificationLogic.select(
            listOf(NotificationCandidate("نئی رپورٹ", now + 3_600_000L)),
            watermark = 50_000L, nowMillis = now
        )
        assertEquals(listOf("نئی رپورٹ"), selection.toSpeak)
        assertEquals(now, selection.newWatermark)
        // A later real message is still spoken, not silenced by the
        // poisoned future watermark.
        val next = NotificationLogic.select(
            listOf(NotificationCandidate("اگلی رپورٹ", now + 5_000L)),
            watermark = selection.newWatermark, nowMillis = now + 5_000L
        )
        assertEquals(listOf("اگلی رپورٹ"), next.toSpeak)
    }

    // ---- Short Urdu replies ----

    @Test
    fun shortUrduReplyCountsAsUrdu() {
        assertTrue(TextLogic.isMainlyUrduScript("جی"))
        assertTrue(TextLogic.isMainlyUrduScript("ہاں"))
        assertFalse(TextLogic.isMainlyUrduScript("ok"))
        assertFalse(TextLogic.isMainlyUrduScript("؟"))
    }

    // ---- cleanForSpeech keeps meaning-bearing symbols ----

    @Test
    fun cleanKeepsPlusAndComparisons() {
        val cleaned = TextLogic.cleanForSpeech("نمبر +92 ہے اور 5 > 3 ہے")
        assertTrue(cleaned.contains("+92"))
        assertTrue(cleaned.contains(">"))
    }

    // ---- Chunking: latest cut, fuller chunks, guarded limit ----

    @Test
    fun chunkingUsesLatestSentenceCut() {
        // Sentence end early AND late in the window: the late cut must
        // win so chunks stay full instead of pausing needlessly.
        val early = "پہلا جملہ۔ "
        val filler = "لفظ ".repeat(60)
        val late = "دوسرا جملہ۔ "
        val tail = "باقی ".repeat(60)
        val chunks = TextLogic.chunkForSpeech(early + filler + late + tail, maxChunk = 300)
        assertTrue(chunks.all { it.length <= 300 })
        assertTrue(chunks[0].contains("دوسرا جملہ"))
    }

    @Test
    fun chunkingGuardedLimitNeverCrashes() {
        val chunks = TextLogic.chunkForSpeech("یہ ایک لمبا جملہ ہے جو کٹنا چاہیے۔ ".repeat(10), maxChunk = 0)
        assertTrue(chunks.isNotEmpty())
        assertTrue(chunks.all { it.length <= 50 })
    }

    // ---- chooseBubbleText: chrome below the message is not the message ----

    @Test
    fun editedLabelBelowMessageNotChosen() {
        val leaves = listOf(
            TextLogic.BubbleLeaf("اصل جواب یہ ہے", top = 100, bottom = 160),
            TextLogic.BubbleLeaf("edited", top = 165, bottom = 185)
        )
        assertEquals("اصل جواب یہ ہے", TextLogic.chooseBubbleText(leaves))
    }

    @Test
    fun reactionEmojiBelowMessageNotChosen() {
        val leaves = listOf(
            TextLogic.BubbleLeaf("اصل جواب یہ ہے", top = 100, bottom = 160),
            TextLogic.BubbleLeaf("❤️", top = 165, bottom = 190)
        )
        assertEquals("اصل جواب یہ ہے", TextLogic.chooseBubbleText(leaves))
    }

    @Test
    fun domainOnlyBubbleSpeaksNothingReal() {
        // A bare link-preview domain with no message leaf: the domain is
        // the only candidate, and cleanForSpeech turns links into لنک;
        // here we only assert no crash and a single stable choice.
        val leaves = listOf(TextLogic.BubbleLeaf("example.com", top = 100, bottom = 130))
        assertEquals("example.com", TextLogic.chooseBubbleText(leaves))
    }
}
