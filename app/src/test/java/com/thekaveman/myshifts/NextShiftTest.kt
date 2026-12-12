package com.thekaveman.myshifts

import com.thekaveman.myshifts.data.NextShift
import com.thekaveman.myshifts.data.Schedule
import com.thekaveman.myshifts.data.Shift
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class NextShiftTest {
    private fun shift(id: Long, start: LocalDateTime, hours: Long = 8) =
        Shift(id, start, start.plusHours(hours), "STOCKER", null, emptyList())

    private val mon9 = LocalDateTime.of(2030, 6, 3, 9, 0)
    private val schedule = Schedule(
        shifts = listOf(shift(1, mon9), shift(2, mon9.plusDays(1)), shift(3, mon9.plusDays(4))),
        holidays = emptyList(), fetchedAt = 0,
        rangeStart = LocalDate.of(2030, 6, 1), rangeEnd = LocalDate.of(2030, 6, 30),
    )

    @Test
    fun findsShiftInProgressThenTheNextOne() {
        assertEquals(1L, NextShift.find(schedule, mon9.minusHours(3))?.id)
        assertEquals(1L, NextShift.find(schedule, mon9.plusHours(2))?.id) // in progress
        assertEquals(2L, NextShift.find(schedule, mon9.plusHours(8))?.id) // just ended
        assertNull(NextShift.find(schedule, mon9.plusDays(10)))
    }

    @Test
    fun labels() {
        val s = schedule.shifts[0]
        assertEquals("Now", NextShift.label(s, mon9.plusMinutes(1)))
        assertEquals("Today", NextShift.label(s, mon9.minusHours(2)))
        assertEquals("Tomorrow", NextShift.label(s, mon9.minusDays(1).withHour(23)))
        assertEquals("In 3 days", NextShift.label(s, mon9.minusDays(3)))
    }

    @Test
    fun nextChangeIsStartEndOrMidnight() {
        val s = schedule.shifts[0]
        assertEquals(mon9, NextShift.nextChange(s, mon9.minusHours(2)))                 // Today -> Now
        assertEquals(mon9.plusHours(8), NextShift.nextChange(s, mon9.plusHours(1)))     // Now -> next shift
        assertEquals(LocalDate.of(2030, 6, 3).atStartOfDay(), NextShift.nextChange(s, mon9.minusHours(12))) // Tomorrow -> Today
        assertEquals(LocalDate.of(2030, 6, 4).atStartOfDay(), NextShift.nextChange(null, mon9))
    }
}
