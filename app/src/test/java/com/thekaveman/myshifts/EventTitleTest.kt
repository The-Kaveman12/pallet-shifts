package com.thekaveman.myshifts

import com.thekaveman.myshifts.data.EventTitle
import com.thekaveman.myshifts.data.EventTitle.Style
import com.thekaveman.myshifts.data.Holiday
import com.thekaveman.myshifts.data.JobNames
import com.thekaveman.myshifts.data.Schedule
import com.thekaveman.myshifts.data.Shift
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class EventTitleTest {
    @Test
    fun defaultMatchesEarlierVersions() {
        assertEquals("Work: STOCKER", EventTitle().format("STOCKER"))
    }

    @Test
    fun styles() {
        assertEquals("Stocking", EventTitle.of("Work", Style.JOB).format("Stocking"))
        assertEquals("Shift: Stocking", EventTitle.of("Shift", Style.LABEL_AND_JOB).format("Stocking"))
        assertEquals("Shift", EventTitle.of("Shift", Style.LABEL).format("Stocking"))
        // No job known: the label, never an empty title or a dangling colon.
        assertEquals("Shift", EventTitle.of("Shift", Style.JOB).format(""))
        assertEquals("Shift", EventTitle.of("Shift", Style.LABEL_AND_JOB).format(" "))
    }

    @Test
    fun typedLabelsAreCleanedUp() {
        assertEquals("Work", EventTitle.of("   ", Style.LABEL).label)
        assertEquals("Night shift", EventTitle.of("  Night \n  shift ", Style.LABEL).label)
        assertEquals(EventTitle.MAX_LENGTH, EventTitle.of("x".repeat(100), Style.LABEL).label.length)
    }

    private fun shift(id: Long, job: String) =
        LocalDateTime.of(2030, 1, id.toInt(), 9, 0).let { Shift(id, it, it.plusHours(8), job, null, emptyList()) }

    private val schedule = Schedule(
        listOf(shift(1, "STOCKER"), shift(2, "CASHIER"), shift(3, "STOCKER")),
        emptyList<Holiday>(), 0, LocalDate.of(2030, 1, 1), LocalDate.of(2030, 1, 31),
    )

    @Test
    fun jobNamesApplyToEveryShiftOfThatJob() {
        val named = JobNames.apply(schedule, mapOf("STOCKER" to "Stocking"))
        assertEquals(listOf("Stocking", "CASHIER", "Stocking"), named.shifts.map { it.job })
        assertEquals(schedule.shifts.map { it.id }, named.shifts.map { it.id }) // ids untouched: calendar sync still matches
        assertSame(schedule, JobNames.apply(schedule, emptyMap()))
    }

    @Test
    fun onlyRealRenamesAreKept() {
        assertEquals(
            mapOf("STOCKER" to "Stocking"),
            JobNames.clean(mapOf("STOCKER" to "  Stocking ", "CASHIER" to "   ", "GREETER" to "GREETER")),
        )
    }

    @Test
    fun codesComeFromScheduleThenPastRenames() {
        assertEquals(
            listOf("STOCKER", "CASHIER", "GREETER"),
            JobNames.codes(schedule, mapOf("GREETER" to "Front door", "STOCKER" to "Stocking")),
        )
        assertEquals(listOf("GREETER"), JobNames.codes(null, mapOf("GREETER" to "Front door")))
    }
}
