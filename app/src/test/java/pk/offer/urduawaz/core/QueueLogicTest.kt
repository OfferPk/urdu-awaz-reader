package pk.offer.urduawaz.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QueueLogicTest {

    @Test
    fun silentAtStart() {
        val q = QueueLogic()
        assertFalse(q.isSpeaking())
        assertEquals(0, q.activeCount())
    }

    @Test
    fun queuedPartsCountDownAsTheyFinish() {
        val q = QueueLogic()
        q.onQueued(3)
        assertTrue(q.isSpeaking())
        q.onFinished()
        q.onFinished()
        assertEquals(1, q.activeCount())
        q.onFinished()
        assertFalse(q.isSpeaking())
    }

    @Test
    fun finishNeverGoesNegative() {
        val q = QueueLogic()
        q.onFinished()
        q.onQueued(0)
        q.onQueued(-2)
        assertEquals(0, q.activeCount())
    }

    @Test
    fun stopResetsQueue() {
        val q = QueueLogic()
        q.onQueued(5)
        q.reset()
        assertFalse(q.isSpeaking())
        // A late finish callback after stop must not break the count.
        q.onFinished()
        assertEquals(0, q.activeCount())
    }
}
