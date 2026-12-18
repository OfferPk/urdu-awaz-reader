package pk.offer.urduawaz.core

/**
 * Setup checklist logic (v1.5): the four setup steps as live rows, so
 * babar sees a tick/cross per step and which step is next. Pure +
 * unit-tested; the Activity only renders these rows.
 */
object UiLogic {

    /** Minimum touch target height (dp) for buttons and switches. */
    const val MIN_TOUCH_DP = 64

    /** Minimum touch target height (dp) for sliders. */
    const val MIN_SLIDER_DP = 56

    data class Row(
        val step: GuidanceLogic.Step,
        val done: Boolean,
        val isNext: Boolean
    )

    /**
     * Checklist rows in setup order. Exactly one row is marked next:
     * the first incomplete step; none when everything is done.
     */
    fun checklist(
        notificationAccess: Boolean,
        accessibility: Boolean,
        urduVoiceReady: Boolean,
        batteryUnrestricted: Boolean
    ): List<Row> {
        val states = listOf(
            GuidanceLogic.Step.NOTIFICATION_ACCESS to notificationAccess,
            GuidanceLogic.Step.ACCESSIBILITY to accessibility,
            GuidanceLogic.Step.URDU_VOICE to urduVoiceReady,
            GuidanceLogic.Step.BATTERY to batteryUnrestricted
        )
        val next = GuidanceLogic.nextStep(
            notificationAccess, accessibility, urduVoiceReady, batteryUnrestricted
        )
        return states.map { (step, done) -> Row(step, done, step == next) }
    }

    /** Setup progress as a percentage (0, 25, 50, 75, 100). */
    fun progressPercent(
        notificationAccess: Boolean,
        accessibility: Boolean,
        urduVoiceReady: Boolean,
        batteryUnrestricted: Boolean
    ): Int = GuidanceLogic.completedCount(
        notificationAccess, accessibility, urduVoiceReady, batteryUnrestricted
    ) * 25
}
