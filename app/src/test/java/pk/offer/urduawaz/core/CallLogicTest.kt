package pk.offer.urduawaz.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CallLogicTest {

    @Test
    fun ringingAndCallsAreActive() {
        assertTrue(CallLogic.isCallActive(1)) // MODE_RINGTONE
        assertTrue(CallLogic.isCallActive(2)) // MODE_IN_CALL
        assertTrue(CallLogic.isCallActive(3)) // MODE_IN_COMMUNICATION (WhatsApp call)
    }

    @Test
    fun normalAndScreeningAreNotCalls() {
        assertFalse(CallLogic.isCallActive(0)) // MODE_NORMAL
        assertFalse(CallLogic.isCallActive(4)) // MODE_CALL_SCREENING
        assertFalse(CallLogic.isCallActive(-1))
    }

    @Test
    fun heldQueueWaitsUntilResume() {
        val q = QueueLogic()
        q.hold()
        assertNull(q.enqueueChunks(listOf("رپورٹ کا حصہ")))
        assertTrue(q.isPaused())
        assertFalse(q.isSpeaking())
        assertEquals("رپورٹ کا حصہ", q.resume())
        assertTrue(q.isSpeaking())
    }
}
