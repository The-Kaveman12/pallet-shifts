package com.thekaveman.myshifts.calendar

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import android.provider.CalendarContract.Reminders
import com.thekaveman.myshifts.data.Schedule
import com.thekaveman.myshifts.data.Settings
import com.thekaveman.myshifts.data.Shift
import java.time.ZoneId
import java.time.format.DateTimeFormatter

data class DeviceCalendar(val id: Long, val name: String, val account: String)

data class ExportResult(val added: Int, val updated: Int, val removed: Int) {
    override fun toString() = buildList {
        if (added > 0) add("$added added")
        if (updated > 0) add("$updated updated")
        if (removed > 0) add("$removed removed")
    }.ifEmpty { listOf("Calendar up to date") }.joinToString(", ")
}

/**
 * Writes shifts into one of the phone's calendars (Google, Samsung, local...) with a reminder.
 * Callers must hold READ_CALENDAR and WRITE_CALENDAR. Call off the main thread.
 */
class CalendarExporter(context: Context, private val settings: Settings) {
    private val resolver = context.contentResolver
    private val zone: ZoneId get() = ZoneId.systemDefault()

    /** Calendars the user can add events to. */
    fun writableCalendars(): List<DeviceCalendar> {
        val out = mutableListOf<DeviceCalendar>()
        resolver.query(
            Calendars.CONTENT_URI,
            arrayOf(Calendars._ID, Calendars.CALENDAR_DISPLAY_NAME, Calendars.ACCOUNT_NAME),
            "${Calendars.CALENDAR_ACCESS_LEVEL} >= ? AND ${Calendars.VISIBLE} = 1",
            arrayOf(Calendars.CAL_ACCESS_CONTRIBUTOR.toString()),
            "${Calendars.ACCOUNT_NAME}, ${Calendars.CALENDAR_DISPLAY_NAME}",
        )?.use { c ->
            while (c.moveToNext()) out += DeviceCalendar(c.getLong(0), c.getString(1) ?: "Calendar", c.getString(2) ?: "")
        }
        return out
    }

    /**
     * Makes the calendar match [schedule]: adds new shifts, updates changed ones (time, job, reminder),
     * and removes events for shifts that disappeared from the downloaded date range.
     */
    fun sync(calendarId: Long, schedule: Schedule): ExportResult {
        val map = settings.exportedEvents.toMutableMap()
        var added = 0
        var updated = 0
        var removed = 0

        for (shift in schedule.shifts) {
            val values = eventValues(calendarId, shift)
            val existing = map[shift.id]
            val eventId = if (existing != null && resolver.update(eventUri(existing), values, null, null) > 0) {
                updated++
                existing
            } else {
                added++
                ContentUris.parseId(resolver.insert(Events.CONTENT_URI, values)!!)
            }
            map[shift.id] = eventId
            setReminder(eventId, ReminderMath.minutesBefore(shift.start, settings.reminder, zone))
        }

        // Shifts that were exported before but are no longer on the schedule (cancelled or moved).
        val current = schedule.shifts.map { it.id }.toSet()
        val rangeStart = schedule.rangeStart.atStartOfDay(zone).toInstant().toEpochMilli()
        val rangeEnd = schedule.rangeEnd.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        for ((shiftId, eventId) in map.entries.toList()) {
            if (shiftId in current) continue
            val start = eventStart(eventId)
            when {
                start == null -> map.remove(shiftId) // user already deleted it
                start in rangeStart until rangeEnd -> {
                    resolver.delete(eventUri(eventId), null, null)
                    map.remove(shiftId)
                    removed++
                }
                // Outside the downloaded range: we don't know, so leave it alone.
            }
        }

        settings.exportedEvents = map
        return ExportResult(added, updated, removed)
    }

    /** Deletes every event this app created (used when switching calendars or turning export off). */
    fun removeAll(): Int {
        var n = 0
        for (eventId in settings.exportedEvents.values) n += resolver.delete(eventUri(eventId), null, null)
        settings.exportedEvents = emptyMap()
        return n
    }

    private fun eventValues(calendarId: Long, shift: Shift) = ContentValues().apply {
        put(Events.CALENDAR_ID, calendarId)
        put(Events.TITLE, "Work: ${shift.job}")
        put(Events.DESCRIPTION, describe(shift))
        put(Events.DTSTART, shift.start.atZone(zone).toInstant().toEpochMilli())
        put(Events.DTEND, shift.end.atZone(zone).toInstant().toEpochMilli())
        put(Events.EVENT_TIMEZONE, zone.id)
        put(Events.HAS_ALARM, 1)
        put(Events.AVAILABILITY, Events.AVAILABILITY_BUSY)
    }

    private fun describe(shift: Shift): String = buildString {
        append("${fmt(shift)} (%.2f h)".format(shift.hours))
        shift.breaks.forEach { append("\nBreak ${TIME.format(it.start)} – ${TIME.format(it.end)}") }
        append("\n\nAdded by Pallet Shifts. Changes here are overwritten on the next sync.")
    }

    private fun fmt(shift: Shift) = "${TIME.format(shift.start)} – ${TIME.format(shift.end)}"

    private fun setReminder(eventId: Long, minutes: Int) {
        resolver.delete(Reminders.CONTENT_URI, "${Reminders.EVENT_ID} = ?", arrayOf(eventId.toString()))
        resolver.insert(Reminders.CONTENT_URI, ContentValues().apply {
            put(Reminders.EVENT_ID, eventId)
            put(Reminders.MINUTES, minutes)
            put(Reminders.METHOD, Reminders.METHOD_ALERT)
        })
    }

    private fun eventStart(eventId: Long): Long? =
        resolver.query(eventUri(eventId), arrayOf(Events.DTSTART, Events.DELETED), null, null, null)?.use { c ->
            if (c.moveToFirst() && c.getInt(1) == 0) c.getLong(0) else null
        }

    private fun eventUri(id: Long) = ContentUris.withAppendedId(Events.CONTENT_URI, id)

    private companion object {
        val TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a")
    }
}
