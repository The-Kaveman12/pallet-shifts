package com.thekaveman.myshifts.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/** Paid-hour totals (week and posted period) and the plain-text schedule for sharing. Weeks run Monday to Sunday. */
object ShiftSummary {
    private val MONTH_DAY = DateTimeFormatter.ofPattern("MMM d", Locale.US)
    private val DAY = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US)
    private val TIME = DateTimeFormatter.ofPattern("h:mm a", Locale.US)

    fun weekStart(date: LocalDate): LocalDate = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    /** Paid hours (breaks subtracted) for the week starting [weekStart]. */
    fun weekHours(schedule: Schedule, weekStart: LocalDate): Double =
        schedule.shifts.filter { weekStart(it.start.toLocalDate()) == weekStart }.sumOf { it.paidHours }

    /** All posted weeks from the one containing today: first Monday, last Sunday, and paid hours. */
    data class Period(val start: LocalDate, val end: LocalDate, val weeks: Int, val hours: Double)

    fun period(schedule: Schedule, today: LocalDate): Period? {
        val weeks = upcomingWeeks(schedule, today)
        if (weeks.isEmpty()) return null
        return Period(weeks.first(), weeks.last().plusDays(6), weeks.size, weeks.sumOf { weekHours(schedule, it) })
    }

    fun periodLabel(p: Period): String =
        "${MONTH_DAY.format(p.start)} – ${MONTH_DAY.format(p.end)} · ${p.weeks} week" + (if (p.weeks == 1) "" else "s")

    /** Week starts (Mondays) with shifts, from the week containing [today] on. */
    fun upcomingWeeks(schedule: Schedule, today: LocalDate): List<LocalDate> =
        schedule.shifts.map { weekStart(it.start.toLocalDate()) }
            .filter { !it.isBefore(weekStart(today)) }
            .distinct().sorted()

    /** "33 h", "33.5 h", "8.25 h". */
    fun hoursText(hours: Double): String {
        val quarters = Math.round(hours * 4) / 4.0
        val text = if (quarters % 1.0 == 0.0) quarters.toLong().toString()
        else "%.2f".format(Locale.US, quarters).trimEnd('0')
        return "$text h"
    }

    fun weekLabel(weekStart: LocalDate): String =
        "${MONTH_DAY.format(weekStart)} – ${MONTH_DAY.format(weekStart.plusDays(6))}"

    /** One week, e.g. for a text to family: a heading, then one line per shift (times only). */
    fun shareWeek(schedule: Schedule, weekStart: LocalDate): String =
        "Shifts " + weekBlock(schedule, weekStart)

    /** Every week from the one containing [today] onward. */
    fun shareFrom(schedule: Schedule, today: LocalDate): String {
        val weeks = upcomingWeeks(schedule, today)
        if (weeks.isEmpty()) return "No upcoming shifts posted yet."
        return "My shifts\n\n" + weeks.joinToString("\n\n") { weekBlock(schedule, it) }
    }

    private fun weekBlock(schedule: Schedule, weekStart: LocalDate): String {
        val shifts = schedule.shifts
            .filter { weekStart(it.start.toLocalDate()) == weekStart }
            .sortedBy { it.start }
        val lines = shifts.map { s ->
            "${DAY.format(s.start)}: ${TIME.format(s.start)} – ${TIME.format(s.end)}"
        }.ifEmpty { listOf("No shifts") }
        return weekLabel(weekStart) + "\n" + lines.joinToString("\n")
    }
}
