package com.thekaveman.myshifts.data

import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/** "Next shift" logic shared by the in-app card and the home-screen widget, so they always agree. */
object NextShift {
    /** The shift in progress, or else the next one to start; null if none is saved. */
    fun find(schedule: Schedule, now: LocalDateTime): Shift? =
        schedule.shifts.filter { it.end.isAfter(now) }.minByOrNull { it.start }

    /** Up to [count] shifts after [next], in order (for the larger widget sizes). */
    fun after(schedule: Schedule, next: Shift, count: Int): List<Shift> =
        schedule.shifts.filter { it.start.isAfter(next.start) }.sortedBy { it.start }.take(count)

    /** "Now", "Today", "Tomorrow" or "In N days". */
    fun label(shift: Shift, now: LocalDateTime): String {
        val days = ChronoUnit.DAYS.between(now.toLocalDate(), shift.start.toLocalDate())
        return when {
            !shift.start.isAfter(now) -> "Now"
            days == 0L -> "Today"
            days == 1L -> "Tomorrow"
            else -> "In $days days"
        }
    }

    /** The next moment [label] or [find] would give a different answer: the shift's start or end, or midnight. */
    fun nextChange(shift: Shift?, now: LocalDateTime): LocalDateTime =
        listOfNotNull(shift?.start, shift?.end, now.toLocalDate().plusDays(1).atStartOfDay())
            .filter { it.isAfter(now) }
            .min()
}
