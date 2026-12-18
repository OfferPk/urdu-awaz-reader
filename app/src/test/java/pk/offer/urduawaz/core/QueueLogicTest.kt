package pk.offer.urduawaz.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QueueLogicTest {

    @Test
    fun silentAtStart() {
        val q = QueueLogic()
        assertFalse(q.isSpeaking())
        assertFalse(q.isPaused())
        assertEquals(0, q.activeCount())
    }

    @Test
    fun chunksSpeakInOrderOneAtATime() {
        val q = QueueLogic()
        assertEquals("پہلا حصہ", q.enqueueChunks(listOf("پہلا حصہ", "دوسرا حصہ")))
        assertTrue(q.isSpeaking())
        assertEquals(2, q.activeCount())
        // A second message waits; it never cuts the first off.
        assertNull(q.enqueueChunks(listOf("تیسرا حصہ")))
        assertEquals("دوسرا حصہ", q.onChunkFinished())
        assertEquals("تیسرا حصہ", q.onChunkFinished())
        assertNull(q.onChunkFinished())
        assertFalse(q.isSpeaking())
        assertEquals(0, q.activeCount())
    }

    @Test
    fun pauseKeepsQueueAndResumeRespeaksCurrent() {
        val q = QueueLogic()
        q.enqueueChunks(listOf("پہلا حصہ", "دوسرا حصہ"))
        assertTrue(q.pause())
        assertTrue(q.isPaused())
        assertFalse(q.isSpeaking())
        assertEquals(2, q.activeCount())
        // New message while paused waits behind the paused report.
        assertNull(q.enqueueChunks(listOf("نیا پیغام")))
        assertEquals("پہلا حصہ", q.resume())
        assertTrue(q.isSpeaking())
        assertEquals("دوسرا حصہ", q.onChunkFinished())
        assertEquals("نیا پیغام", q.onChunkFinished())
    }

    @Test
    fun pauseWhenSilentDoesNothing() {
        val q = QueueLogic()
        assertFalse(q.pause())
        assertNull(q.resume())
    }

    @Test
    fun skipDropsOnlyCurrentChunk() {
        val q = QueueLogic()
        q.enqueueChunks(listOf("پہلا حصہ", "دوسرا حصہ", "تیسرا حصہ"))
        assertEquals("دوسرا حصہ", q.skipCurrent())
        assertEquals(2, q.activeCount())
        assertEquals("تیسرا حصہ", q.skipCurrent())
        assertNull(q.skipCurrent())
        assertEquals(0, q.activeCount())
    }

    @Test
    fun skipWhilePausedStaysPaused() {
        val q = QueueLogic()
        q.enqueueChunks(listOf("پہلا حصہ", "دوسرا حصہ"))
        q.pause()
        assertNull(q.skipCurrent())
        assertTrue(q.isPaused())
        assertEquals("دوسرا حصہ", q.resume())
    }

    @Test
    fun stopResetsQueue() {
        val q = QueueLogic()
        q.enqueueChunks(listOf("پہلا حصہ", "دوسرا حصہ"))
        q.pause()
        q.reset()
        assertFalse(q.isSpeaking())
        assertFalse(q.isPaused())
        assertEquals(0, q.activeCount())
        assertNull(q.onChunkFinished())
    }

    @Test
    fun blankChunksIgnored() {
        val q = QueueLogic()
        assertNull(q.enqueueChunks(listOf("", "   ")))
        assertEquals(0, q.activeCount())
    }
}
