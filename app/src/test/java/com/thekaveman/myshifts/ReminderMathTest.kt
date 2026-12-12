package com.thekaveman.myshifts

import com.thekaveman.myshifts.calendar.ReminderMath
import com.thekaveman.myshifts.data.ReminderSettings
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

class ReminderMathTest {
    // Any US zone with daylight saving works; the dates below are arbitrary examples.
    private val zone = ZoneId.of("America/New_York")

    @Test
    fun defaultIsSevenPmTheDayBefore() {
        // 3:00 PM shift: 7 PM the evening before is 20 hours earlier.
        val start = LocalDateTime.of(2030, 6, 4, 15, 0)
        assertEquals(20 * 60, ReminderMath.minutesBefore(start, ReminderSettings(), zone))
    }

    @Test
    fun morningShift() {
        // 9:00 AM shift: 7 PM the day before is 14 hours earlier.
        val start = LocalDateTime.of(2030, 6, 5, 9, 0)
        assertEquals(14 * 60, ReminderMath.minutesBefore(start, ReminderSettings(), zone))
    }

    @Test
    fun countsDaylightSavingChange() {
        // US clocks spring forward at 2 AM on 2030-03-10, so 7 PM Mar 9 -> 3 PM Mar 10 is 19 real hours, not 20.
        val start = LocalDateTime.of(2030, 3, 10, 15, 0)
        assertEquals(19 * 60, ReminderMath.minutesBefore(start, ReminderSettings(), zone))
    }

    @Test
    fun reminderAfterStartClampsToZero() {
        val start = LocalDateTime.of(2030, 6, 4, 15, 0)
        val sameDay7pm = ReminderSettings(daysBefore = 0, time = LocalTime.of(19, 0))
        assertEquals(0, ReminderMath.minutesBefore(start, sameDay7pm, zone))
    }

    @Test
    fun customDaysAndTime() {
        val start = LocalDateTime.of(2030, 6, 4, 15, 0)
        val twoDays8am = ReminderSettings(daysBefore = 2, time = LocalTime.of(8, 0))
        assertEquals((48 + 7) * 60, ReminderMath.minutesBefore(start, twoDays8am, zone))
    }
}
