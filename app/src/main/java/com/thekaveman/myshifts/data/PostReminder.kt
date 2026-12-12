package com.thekaveman.myshifts.data

import java.time.DayOfWeek
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/** A weekly nudge to check for a newly posted schedule: every [day] at [time], phone time. */
data class PostReminder(val day: DayOfWeek, val time: LocalTime) {
    /** "Wednesdays at 6:00 PM". */
    fun describe(): String =
        day.getDisplayName(TextStyle.FULL, Locale.getDefault()) + "s at " +
            time.format(DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault()))

    /** The first time it's due strictly after [now]. */
    fun nextAt(now: ZonedDateTime): ZonedDateTime {
        val thisWeek = now.with(TemporalAdjusters.nextOrSame(day)).with(time).withSecond(0).withNano(0)
        return if (thisWeek.isAfter(now)) thisWeek else thisWeek.plusWeeks(1).with(time)
    }

    companion object {
        val DEFAULT = PostReminder(DayOfWeek.WEDNESDAY, LocalTime.of(18, 0))
    }
}
