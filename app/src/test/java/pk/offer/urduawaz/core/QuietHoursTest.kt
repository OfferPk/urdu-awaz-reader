package pk.offer.urduawaz.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuietHoursTest {

    private fun mins(h: Int, m: Int = 0) = h * 60 + m

    @Test
    fun wrapMidnightWindow() {
        // 23:00 - 07:00
        assertTrue(QuietHours.isQuiet(mins(23, 30), mins(23), mins(7)))
        assertTrue(QuietHours.isQuiet(mins(2), mins(23), mins(7)))
        assertTrue(QuietHours.isQuiet(mins(6, 59), mins(23), mins(7)))
        assertFalse(QuietHours.isQuiet(mins(7), mins(23), mins(7)))
        assertFalse(QuietHours.isQuiet(mins(12), mins(23), mins(7)))
        assertFalse(QuietHours.isQuiet(mins(22, 59), mins(23), mins(7)))
    }

    @Test
    fun sameDayWindow() {
        assertTrue(QuietHours.isQuiet(mins(14), mins(13), mins(15)))
        assertFalse(QuietHours.isQuiet(mins(15), mins(13), mins(15)))
        assertFalse(QuietHours.isQuiet(mins(12, 59), mins(13), mins(15)))
    }

    @Test
    fun emptyWindowNeverQuiet() {
        assertFalse(QuietHours.isQuiet(mins(0), mins(0), mins(0)))
        assertFalse(QuietHours.isQuiet(mins(23), mins(23), mins(23)))
    }

    @Test
    fun hourLabelFormats() {
        assertEquals("23:00", QuietHours.hourLabel(23))
        assertEquals("07:00", QuietHours.hourLabel(7))
        assertEquals("00:00", QuietHours.hourLabel(24))
    }
}
