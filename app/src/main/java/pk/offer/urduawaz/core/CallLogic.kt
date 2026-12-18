package pk.offer.urduawaz.core

/**
 * Call-state silence (v2.0): an hourly report must not speak over a
 * phone or WhatsApp call. While a call is ringing/active the speech
 * queue is held (memory only) and resumes when the call ends.
 *
 * Pure decision on AudioManager mode values (documented constants, so
 * this stays unit-testable without Android types):
 * MODE_NORMAL=0, MODE_RINGTONE=1, MODE_IN_CALL=2,
 * MODE_IN_COMMUNICATION=3 (WhatsApp/VoIP call), MODE_CALL_SCREENING=4,
 * MODE_CALL_REDIRECT=5, MODE_COMMUNICATION_REDIRECT=6.
 */
object CallLogic {

    fun isCallActive(audioMode: Int): Boolean =
        audioMode == 1 || audioMode == 2 || audioMode == 3
}
