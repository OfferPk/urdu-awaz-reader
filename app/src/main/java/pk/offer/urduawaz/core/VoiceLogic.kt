package pk.offer.urduawaz.core

/**
 * Pure voice-choice logic (v1.3): pitch clamping and picking an Urdu
 * voice from the engine's installed voices. Kept Android-free so it is
 * unit-testable. A voice is described by name + locale language/country
 * only — never message text.
 */
object VoiceLogic {

    const val MIN_PITCH = 0.8f
    const val MAX_PITCH = 1.2f

    fun clampPitch(pitch: Float): Float =
        if (pitch.isNaN()) 1.0f else pitch.coerceIn(MIN_PITCH, MAX_PITCH)

    data class VoiceInfo(val name: String, val language: String, val country: String)

    /** Only Urdu voices are ever offered/chosen. */
    fun urduVoices(voices: List<VoiceInfo>): List<VoiceInfo> =
        voices.filter { it.language.equals("ur", ignoreCase = true) }
            .sortedWith(compareBy({ if (it.country.equals("PK", true)) 0 else 1 }, { it.name }))

    /**
     * Choose: babar's saved voice if still installed, else first ur-PK,
     * else first Urdu, else null (engine default language voice).
     * A saved name that is no longer an Urdu voice is never chosen.
     */
    fun chooseVoice(voices: List<VoiceInfo>, savedName: String?): VoiceInfo? {
        val urdu = urduVoices(voices)
        if (urdu.isEmpty()) return null
        if (!savedName.isNullOrBlank()) {
            urdu.firstOrNull { it.name == savedName }?.let { return it }
        }
        return urdu.first()
    }

    /** Next voice when babar taps "change voice"; wraps around. */
    fun nextVoice(voices: List<VoiceInfo>, currentName: String?): VoiceInfo? {
        val urdu = urduVoices(voices)
        if (urdu.isEmpty()) return null
        val idx = urdu.indexOfFirst { it.name == currentName }
        return urdu[(idx + 1) % urdu.size]
    }
}
