package pk.offer.urduawaz.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UiLogicTest {

    @Test
    fun nothingDoneFirstStepIsNext() {
        val rows = UiLogic.checklist(false, false, false, false)
        assertEquals(4, rows.size)
        assertTrue(rows.none { it.done })
        assertEquals(GuidanceLogic.Step.NOTIFICATION_ACCESS, rows.single { it.isNext }.step)
        assertEquals(0, UiLogic.progressPercent(false, false, false, false))
    }

    @Test
    fun ticksAndNextMoveInOrder() {
        val rows = UiLogic.checklist(true, true, false, true)
        assertEquals(listOf(true, true, false, true), rows.map { it.done })
        // Battery done early does not jump the queue: voice is next.
        assertEquals(GuidanceLogic.Step.URDU_VOICE, rows.single { it.isNext }.step)
        assertEquals(75, UiLogic.progressPercent(true, true, false, true))
    }

    @Test
    fun allDoneNoNextRow() {
        val rows = UiLogic.checklist(true, true, true, true)
        assertTrue(rows.all { it.done })
        assertFalse(rows.any { it.isNext })
        assertEquals(100, UiLogic.progressPercent(true, true, true, true))
    }

    @Test
    fun touchTargetsAreLarge() {
        // Babar sets up from the phone alone: targets stay finger-sized.
        assertTrue(UiLogic.MIN_TOUCH_DP >= 56)
        assertTrue(UiLogic.MIN_SLIDER_DP >= 48)
    }
}
