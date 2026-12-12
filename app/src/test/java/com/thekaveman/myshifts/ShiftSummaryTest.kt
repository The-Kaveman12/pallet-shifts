package com.thekaveman.myshifts

import com.thekaveman.myshifts.data.Schedule
import com.thekaveman.myshifts.data.Segment
import com.thekaveman.myshifts.data.Shift
import com.thekaveman.myshifts.data.ShiftSummary
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class ShiftSummaryTest {
    // Mon Jun 3 2030 starts the first week.
    private fun shift(id: Long, day: Int, h: Int, m: Int, minutes: Long, job: String = "STOCKER") =
        LocalDateTime.of(2030, 6, day, h, m).let { Shift(id, it, it.plusMinutes(minutes), job, null, emptyList()) }

    private val schedule = Schedule(
        shifts = listOf(
            shift(1, 3, 10, 30, 510), // Mon 8.5 h
            shift(2, 5, 15, 0, 480, "Cashier"), // Wed 8 h
            shift(3, 9, 16, 0, 240), // Sun 4 h, still the first week
            shift(4, 11, 5, 0, 510), // next Tue 8.5 h
        ),
        holidays = emptyList(), fetchedAt = 0,
        rangeStart = LocalDate.of(2030, 6, 1), rangeEnd = LocalDate.of(2030, 6, 30),
    )
    private val week1 = LocalDate.of(2030, 6, 3)
    private val week2 = LocalDate.of(2030, 6, 10)

    @Test
    fun weeksRunMondayToSunday() {
        assertEquals(week1, ShiftSummary.weekStart(LocalDate.of(2030, 6, 9)))
        assertEquals(week2, ShiftSummary.weekStart(LocalDate.of(2030, 6, 10)))
    }

    @Test
    fun weeklyTotals() {
        assertEquals(20.5, ShiftSummary.weekHours(schedule, week1), 1e-9)
        assertEquals(8.5, ShiftSummary.weekHours(schedule, week2), 1e-9)
        assertEquals(0.0, ShiftSummary.weekHours(schedule, week2.plusWeeks(1)), 1e-9)
    }

    @Test
    fun paidHoursSubtractBreaks() {
        val start = LocalDateTime.of(2030, 6, 3, 10, 30)
        val lunch = Segment(start.plusHours(4), start.plusHours(4).plusMinutes(30), isBreak = true)
        val withLunch = Shift(9, start, start.plusMinutes(510), "STOCKER", null,
            listOf(Segment(start, lunch.start, false), lunch, Segment(lunch.end, start.plusMinutes(510), false)))
        assertEquals(8.5, withLunch.hours, 1e-9) // UKG's bracketed figure is unchanged
        assertEquals(8.0, withLunch.paidHours, 1e-9)
        val s = schedule.copy(shifts = schedule.shifts + withLunch)
        assertEquals(28.5, ShiftSummary.weekHours(s, week1), 1e-9) // 20.5 + 8 paid
    }

    @Test
    fun periodCoversEveryPostedWeekFromThisOne() {
        val p = ShiftSummary.period(schedule, LocalDate.of(2030, 6, 6))!!
        assertEquals(week1, p.start)
        assertEquals(LocalDate.of(2030, 6, 16), p.end)
        assertEquals(2, p.weeks)
        assertEquals(29.0, p.hours, 1e-9)
        assertEquals("Jun 3 – Jun 16 · 2 weeks", ShiftSummary.periodLabel(p))
        // From the second week on: just that week.
        assertEquals(8.5, ShiftSummary.period(schedule, LocalDate.of(2030, 6, 12))!!.hours, 1e-9)
        assertEquals(null, ShiftSummary.period(schedule, LocalDate.of(2030, 7, 1)))
    }

    @Test
    fun hoursText() {
        assertEquals("33 h", ShiftSummary.hoursText(33.0))
        assertEquals("20.5 h", ShiftSummary.hoursText(20.5))
        assertEquals("8.25 h", ShiftSummary.hoursText(8.25))
        assertEquals("8.75 h", ShiftSummary.hoursText(8.7499999))
    }

    @Test
    fun shareOneWeek() {
        assertEquals(
            """
            Shifts Jun 3 – Jun 9
            Mon, Jun 3: 10:30 AM – 7:00 PM
            Wed, Jun 5: 3:00 PM – 11:00 PM
            Sun, Jun 9: 4:00 PM – 8:00 PM
            """.trimIndent(),
            ShiftSummary.shareWeek(schedule, week1),
        )
    }

    @Test
    fun shareFromTodayStartsWithThisWholeWeek() {
        val text = ShiftSummary.shareFrom(schedule, LocalDate.of(2030, 6, 6))
        assertEquals(
            """
            My shifts

            Jun 3 – Jun 9
            Mon, Jun 3: 10:30 AM – 7:00 PM
            Wed, Jun 5: 3:00 PM – 11:00 PM
            Sun, Jun 9: 4:00 PM – 8:00 PM

            Jun 10 – Jun 16
            Tue, Jun 11: 5:00 AM – 1:30 PM
            """.trimIndent(),
            text,
        )
        assertEquals("No upcoming shifts posted yet.", ShiftSummary.shareFrom(schedule, LocalDate.of(2030, 7, 1)))
    }
}
