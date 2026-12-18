package pk.offer.urduawaz.core

import org.junit.Assert.assertEquals
import org.junit.Test

class GuidanceLogicTest {

    @Test
    fun stepsInOrder() {
        assertEquals(
            GuidanceLogic.Step.NOTIFICATION_ACCESS,
            GuidanceLogic.nextStep(false, false, false, false)
        )
        assertEquals(
            GuidanceLogic.Step.ACCESSIBILITY,
            GuidanceLogic.nextStep(true, false, false, false)
        )
        assertEquals(
            GuidanceLogic.Step.URDU_VOICE,
            GuidanceLogic.nextStep(true, true, false, false)
        )
        assertEquals(
            GuidanceLogic.Step.BATTERY,
            GuidanceLogic.nextStep(true, true, true, false)
        )
        assertEquals(
            GuidanceLogic.Step.DONE,
            GuidanceLogic.nextStep(true, true, true, true)
        )
    }

    @Test
    fun batteryAloneMissingIsLastStep() {
        // Even if battery is done early, earlier steps still come first.
        assertEquals(
            GuidanceLogic.Step.NOTIFICATION_ACCESS,
            GuidanceLogic.nextStep(false, true, true, true)
        )
    }

    @Test
    fun completedCount() {
        assertEquals(0, GuidanceLogic.completedCount(false, false, false, false))
        assertEquals(2, GuidanceLogic.completedCount(true, false, true, false))
        assertEquals(4, GuidanceLogic.completedCount(true, true, true, true))
    }
}
