package pk.offer.urduawaz.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VoiceLogicTest {

    private val voices = listOf(
        VoiceLogic.VoiceInfo("en-us-1", "en", "US"),
        VoiceLogic.VoiceInfo("ur-in-1", "ur", "IN"),
        VoiceLogic.VoiceInfo("ur-pk-2", "ur", "PK"),
        VoiceLogic.VoiceInfo("ur-pk-1", "ur", "PK"),
        VoiceLogic.VoiceInfo("hi-in-1", "hi", "IN")
    )

    @Test
    fun pitchClamped() {
        assertEquals(0.8f, VoiceLogic.clampPitch(0.1f), 0.001f)
        assertEquals(1.2f, VoiceLogic.clampPitch(3f), 0.001f)
        assertEquals(1.0f, VoiceLogic.clampPitch(Float.NaN), 0.001f)
        assertEquals(1.05f, VoiceLogic.clampPitch(1.05f), 0.001f)
    }

    @Test
    fun onlyUrduVoicesPkFirst() {
        assertEquals(
            listOf("ur-pk-1", "ur-pk-2", "ur-in-1"),
            VoiceLogic.urduVoices(voices).map { it.name }
        )
    }

    @Test
    fun savedVoiceChosenIfStillUrdu() {
        assertEquals("ur-in-1", VoiceLogic.chooseVoice(voices, "ur-in-1")?.name)
        // Saved voice gone / not Urdu: fall back to first ur-PK, never English.
        assertEquals("ur-pk-1", VoiceLogic.chooseVoice(voices, "en-us-1")?.name)
        assertEquals("ur-pk-1", VoiceLogic.chooseVoice(voices, null)?.name)
        assertNull(VoiceLogic.chooseVoice(listOf(voices[0]), null))
    }

    @Test
    fun nextVoiceCyclesUrduOnly() {
        assertEquals("ur-pk-1", VoiceLogic.nextVoice(voices, null)?.name)
        assertEquals("ur-pk-2", VoiceLogic.nextVoice(voices, "ur-pk-1")?.name)
        assertEquals("ur-pk-1", VoiceLogic.nextVoice(voices, "ur-in-1")?.name)
        assertNull(VoiceLogic.nextVoice(emptyList(), null))
    }
}
