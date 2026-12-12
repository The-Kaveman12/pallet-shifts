package com.thekaveman.myshifts

import com.thekaveman.myshifts.data.DemoData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class DemoDataTest {
    private val today = LocalDate.of(2030, 6, 5)

    @Test
    fun coversThePastWeekAndFiveWeeksAhead() {
        val s = DemoData.schedule(today, 0)
        assertEquals(today.minusDays(7), s.rangeStart)
        assertEquals(today.plusDays(41), s.rangeEnd)
        assertTrue(s.shifts.size in 30..40)
        assertTrue(s.shifts.all { !it.start.toLocalDate().isBefore(s.rangeStart) && !it.start.toLocalDate().isAfter(s.rangeEnd) })
        assertEquals(2, s.shifts.map { it.job }.distinct().size)
        assertEquals(1, s.holidays.size)
    }

    @Test
    fun idsAreStableAndRefreshesChangeSomething() {
        val first = DemoData.schedule(today, 0)
        val second = DemoData.schedule(today, 1)
        assertEquals(first.shifts.map { it.id }.toSet().size, first.shifts.size)
        val sameDay = first.shifts.first()
        assertEquals(sameDay.id, second.shifts.first { it.start.toLocalDate() == sameDay.start.toLocalDate() }.id)
        assertNotEquals(first.shifts.map { it.start }, second.shifts.map { it.start })
    }
}
