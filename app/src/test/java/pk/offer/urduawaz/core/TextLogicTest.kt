package pk.offer.urduawaz.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TextLogicTest {

    @Test
    fun chatTitleExactMatch() {
        assertTrue(TextLogic.isChatTitleMatch("Muse", "Muse"))
        assertTrue(TextLogic.isChatTitleMatch("  muse ", "Muse"))
        assertTrue(TextLogic.isChatTitleMatch("Muse ✓", "Muse"))
    }

    @Test
    fun chatTitleRejectsOtherChats() {
        assertFalse(TextLogic.isChatTitleMatch("Ahmed", "Muse"))
        assertFalse(TextLogic.isChatTitleMatch("", "Muse"))
        assertFalse(TextLogic.isChatTitleMatch(null, "Muse"))
        assertFalse(TextLogic.isChatTitleMatch("Muse", ""))
    }

    @Test
    fun urduScriptDetection() {
        assertTrue(TextLogic.isMainlyUrduScript("آج کی رپورٹ تیار ہے، سب ایپس پر کام جاری ہے۔"))
        assertTrue(TextLogic.isMainlyUrduScript("ٹھیک ہے"))
        // Urdu report mentioning English identifiers still counts.
        assertTrue(TextLogic.isMainlyUrduScript("آج PR نمبر 123 merge ہو گیا اور CI سبز ہے، باقی کام جاری ہے۔"))
        assertFalse(TextLogic.isMainlyUrduScript("Aaj ki report tayyar hai"))
        assertFalse(TextLogic.isMainlyUrduScript("Hello, the build is green"))
        assertFalse(TextLogic.isMainlyUrduScript("12345"))
        assertFalse(TextLogic.isMainlyUrduScript(""))
    }

    @Test
    fun cleanForSpeechRemovesMarkdownAndLinks() {
        val cleaned = TextLogic.cleanForSpeech("**رپورٹ** تیار ہے https://example.com/x دیکھیں")
        assertFalse(cleaned.contains("**"))
        assertFalse(cleaned.contains("example.com"))
        assertTrue(cleaned.contains("رپورٹ"))
        assertTrue(cleaned.contains("لنک"))
    }

    @Test
    fun chunkingPreservesOrderAndLimit() {
        val sentence = "یہ ایک جملہ ہے جو رپورٹ کا حصہ ہے۔ "
        val long = sentence.repeat(120)
        val chunks = TextLogic.chunkForSpeech(long, maxChunk = 500)
        assertTrue(chunks.size > 1)
        assertTrue(chunks.all { it.length <= 500 })
        assertEquals(
            TextLogic.normalize(long).replace(" ", ""),
            chunks.joinToString("").replace(" ", "")
        )
    }

    @Test
    fun chunkingShortTextSingle() {
        assertEquals(listOf("ٹھیک ہے"), TextLogic.chunkForSpeech("ٹھیک ہے"))
        assertEquals(emptyList<String>(), TextLogic.chunkForSpeech("   "))
    }

    @Test
    fun summaryPlaceholdersRejected() {
        assertTrue(TextLogic.isSummaryPlaceholder("5 new messages"))
        assertTrue(TextLogic.isSummaryPlaceholder("3 messages from 2 chats"))
        assertFalse(TextLogic.isSummaryPlaceholder("آج کی رپورٹ تیار ہے"))
    }

    @Test
    fun clockAndDateLabels() {
        assertTrue(TextLogic.isClockLabel("1:10 AM"))
        assertTrue(TextLogic.isClockLabel("13:05"))
        assertFalse(TextLogic.isClockLabel("رپورٹ 1:10 پر آئی"))
        assertTrue(TextLogic.isDatePill("Today"))
        assertTrue(TextLogic.isDatePill("18/12/2026"))
        assertFalse(TextLogic.isDatePill("آج کی رپورٹ"))
    }
}
