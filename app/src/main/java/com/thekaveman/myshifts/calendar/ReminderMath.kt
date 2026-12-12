package com.thekaveman.myshifts.calendar

import com.thekaveman.myshifts.data.ReminderSettings
import java.time.Duration
import java.time.LocalDateTime
import java.time.ZoneId

object ReminderMath {
    /**
     * Android calendar reminders are "N minutes before the event starts", so convert
     * "[daysBefore] days before, at [ReminderSettings.time]" into minutes for this shift.
     * Computed in [zone] so a daylight-saving change between the two moments is counted correctly.
     * Returns 0 when the chosen moment is at or after the start (e.g. same day, 7 PM, for a 3 PM shift).
     */
    fun minutesBefore(shiftStart: LocalDateTime, reminder: ReminderSettings, zone: ZoneId): Int {
        val start = shiftStart.atZone(zone)
        val alert = shiftStart.toLocalDate().minusDays(reminder.daysBefore.toLong())
            .atTime(reminder.time).atZone(zone)
        return Duration.between(alert, start).toMinutes().coerceAtLeast(0).toInt()
    }
}
