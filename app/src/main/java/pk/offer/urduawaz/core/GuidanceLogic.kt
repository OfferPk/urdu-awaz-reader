package pk.offer.urduawaz.core

/**
 * Setup guidance logic (v1.4): given what is already granted, which
 * step babar still needs, in order. Pure + unit-tested; seeds the
 * v1.5 checklist UI.
 */
object GuidanceLogic {

    enum class Step { NOTIFICATION_ACCESS, ACCESSIBILITY, URDU_VOICE, BATTERY, DONE }

    fun nextStep(
        notificationAccess: Boolean,
        accessibility: Boolean,
        urduVoiceReady: Boolean,
        batteryUnrestricted: Boolean
    ): Step = when {
        !notificationAccess -> Step.NOTIFICATION_ACCESS
        !accessibility -> Step.ACCESSIBILITY
        !urduVoiceReady -> Step.URDU_VOICE
        !batteryUnrestricted -> Step.BATTERY
        else -> Step.DONE
    }

    /** How many of the four setup items are complete (0..4). */
    fun completedCount(
        notificationAccess: Boolean,
        accessibility: Boolean,
        urduVoiceReady: Boolean,
        batteryUnrestricted: Boolean
    ): Int = listOf(
        notificationAccess, accessibility, urduVoiceReady, batteryUnrestricted
    ).count { it }
}
