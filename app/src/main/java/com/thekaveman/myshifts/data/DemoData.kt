package com.thekaveman.myshifts.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * Made-up schedule for the demo build (BuildConfig.DEMO): no sign-in, no network. Generated relative
 * to today so the next-shift card, week headers and "today" always have something to show.
 * Each refresh moves a few shifts, so calendar sync has updates and removals to do.
 */
object DemoData {
    private data class Pattern(val start: LocalTime, val hours: Double, val job: String, val color: String)

    private val OPEN = Pattern(LocalTime.of(5, 0), 8.5, "STOCKER", "#3f6fd8")
    private val MID = Pattern(LocalTime.of(10, 30), 8.5, "STOCKER", "#3f6fd8")
    private val CLOSE = Pattern(LocalTime.of(14, 0), 8.0, "CASHIER", "#2e9e6a")
    private val SHORT = Pattern(LocalTime.of(16, 0), 4.0, "CASHIER", "#2e9e6a")

    fun schedule(today: LocalDate, refreshCount: Int): Schedule =
        range(today.minusDays(7), today.plusDays(41), refreshCount, holidays = listOf(Holiday(today.plusDays(10), "Example Holiday")))

    /** Fake shifts for any dates, like the app downloads for [start]..[end]. */
    fun range(start: LocalDate, end: LocalDate, refreshCount: Int = 0, holidays: List<Holiday> = emptyList()): Schedule {
        val shifts = mutableListOf<Shift>()
        var day = start
        while (!day.isAfter(end)) {
            pattern(day, refreshCount)?.let { p ->
                val s = LocalDateTime.of(day, p.start)
                val e = s.plusMinutes((p.hours * 60).toLong())
                // A 30-minute break in the middle of longer shifts, like UKG returns.
                val segments = if (p.hours >= 6) {
                    val b = s.plusHours(4)
                    listOf(Segment(s, b, false), Segment(b, b.plusMinutes(30), true), Segment(b.plusMinutes(30), e, false))
                } else listOf(Segment(s, e, false))
                // Stable id per date, so re-syncing updates events instead of duplicating them.
                shifts += Shift(900_000L + day.toEpochDay(), s, e, p.job, p.color, segments)
            }
            day = day.plusDays(1)
        }
        return Schedule(shifts, holidays, System.currentTimeMillis(), start, end)
    }

    /** Five shifts a week, Wednesday and Thursday off. Odd refreshes drop or move a couple of shifts. */
    private fun pattern(day: LocalDate, refreshCount: Int): Pattern? {
        val odd = refreshCount % 2 == 1
        val week = (day.toEpochDay() / 7).toInt()
        return when (day.dayOfWeek) {
            DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY -> null
            DayOfWeek.MONDAY -> if (week % 2 == 0) OPEN else MID
            DayOfWeek.TUESDAY -> if (odd && week % 3 == 0) null else MID
            DayOfWeek.FRIDAY -> if (odd) MID else CLOSE
            DayOfWeek.SATURDAY -> CLOSE
            DayOfWeek.SUNDAY -> if (week % 2 == 0) SHORT else OPEN
        }
    }
}
