package com.thekaveman.myshifts.calendar

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.Color
import android.net.Uri
import android.provider.CalendarContract
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import android.provider.CalendarContract.Reminders
import com.thekaveman.myshifts.BuildConfig
import com.thekaveman.myshifts.data.Schedule
import com.thekaveman.myshifts.data.Settings
import com.thekaveman.myshifts.data.Shift
import java.time.ZoneId
import java.time.format.DateTimeFormatter

data class DeviceCalendar(val id: Long, val name: String, val account: String)

/** Name of the on-device calendar the app creates when the phone has no calendar to export into. */
const val LOCAL_CALENDAR_NAME = "Pallet Shifts"

data class ExportResult(val added: Int, val updated: Int, val removed: Int) {
    operator fun plus(o: ExportResult) = ExportResult(added + o.added, updated + o.updated, removed + o.removed)

    override fun toString() = buildList {
        if (added > 0) add("$added added")
        if (updated > 0) add("$updated updated")
        if (removed > 0) add("$removed removed")
    }.ifEmpty { listOf("Calendar up to date") }.joinToString(", ")
}

/**
 * Writes shifts into the phone's calendars (Google, Samsung, local...) with a reminder.
 * Callers must hold READ_CALENDAR and WRITE_CALENDAR. Call off the main thread.
 */
class CalendarExporter(context: Context, private val settings: Settings) {
    private val resolver = context.contentResolver
    private val pkg = context.packageName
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
     * Which of [ids] still exist on the phone, hidden or not. Only a calendar that's really gone (its
     * account removed) should stop being synced; [writableCalendars] skips hidden ones.
     */
    fun existingCalendarIds(ids: Collection<Long>): Set<Long> {
        if (ids.isEmpty()) return emptySet()
        val out = mutableSetOf<Long>()
        resolver.query(
            Calendars.CONTENT_URI,
            arrayOf(Calendars._ID),
            "${Calendars._ID} IN (${ids.joinToString(",") { "?" }})",
            ids.map { it.toString() }.toTypedArray(),
            null,
        )?.use { c -> while (c.moveToNext()) out += c.getLong(0) }
            ?: return ids.toSet() // Provider unavailable: assume nothing was removed.
        return out
    }

    /**
     * Creates (or finds) a calendar stored only on this phone, for phones with no calendar account.
     * It isn't synced anywhere; calendar apps that show on-device calendars display it.
     */
    fun createLocalCalendar(): DeviceCalendar {
        localCalendarId()?.let { return DeviceCalendar(it, LOCAL_CALENDAR_NAME, LOCAL_CALENDAR_NAME) }
        val values = ContentValues().apply {
            put(Calendars.ACCOUNT_NAME, LOCAL_CALENDAR_NAME)
            put(Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL)
            put(Calendars.NAME, LOCAL_CALENDAR_NAME)
            put(Calendars.CALENDAR_DISPLAY_NAME, LOCAL_CALENDAR_NAME)
            put(Calendars.CALENDAR_COLOR, Color.rgb(0xC6, 0x2F, 0x3A))
            put(Calendars.CALENDAR_ACCESS_LEVEL, Calendars.CAL_ACCESS_OWNER)
            put(Calendars.OWNER_ACCOUNT, LOCAL_CALENDAR_NAME)
            put(Calendars.VISIBLE, 1)
            put(Calendars.SYNC_EVENTS, 1)
            put(Calendars.CALENDAR_TIME_ZONE, zone.id)
        }
        val id = ContentUris.parseId(resolver.insert(asSyncAdapter(Calendars.CONTENT_URI), values)!!)
        return DeviceCalendar(id, LOCAL_CALENDAR_NAME, LOCAL_CALENDAR_NAME)
    }

    /** Deletes the on-device calendar this app created, if [calendarId] is it. Its events go with it. */
    fun deleteLocalCalendarIfOurs(calendarId: Long): Boolean {
        if (localCalendarId() != calendarId) return false
        val uri = asSyncAdapter(ContentUris.withAppendedId(Calendars.CONTENT_URI, calendarId))
        return resolver.delete(uri, null, null) > 0
    }

    private fun localCalendarId(): Long? = resolver.query(
        Calendars.CONTENT_URI,
        arrayOf(Calendars._ID),
        "${Calendars.ACCOUNT_TYPE} = ? AND ${Calendars.ACCOUNT_NAME} = ?",
        arrayOf(CalendarContract.ACCOUNT_TYPE_LOCAL, LOCAL_CALENDAR_NAME),
        null,
    )?.use { c -> if (c.moveToFirst()) c.getLong(0) else null }

    private fun asSyncAdapter(uri: Uri): Uri = uri.buildUpon()
        .appendQueryParameter(CalendarContract.CALLER_IS_SYNCADAPTER, "true")
        .appendQueryParameter(Calendars.ACCOUNT_NAME, LOCAL_CALENDAR_NAME)
        .appendQueryParameter(Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL)
        .build()

    /**
     * Makes the calendar match [schedule]: adds new shifts, updates changed ones (time, job, reminder),
     * and removes events for shifts that disappeared from the downloaded date range.
     * Events that already match are left alone and not counted.
     */
    fun sync(calendarId: Long, schedule: Schedule): ExportResult = synchronized(LOCK) {
        val map = settings.exportedEvents(calendarId).toMutableMap()
        var added = 0
        var updated = 0
        var removed = 0

        // Our events, found by their tag. Copies the record lost track of (two syncs that overlapped
        // before 0.1.2, or app data cleared) are tracked again, and extra copies of a shift deleted.
        for ((shiftId, events) in taggedEvents(calendarId)) {
            val tracked = map[shiftId]?.takeIf { it in events || eventStart(it) != null }
            val keep = tracked ?: events.first()
            map[shiftId] = keep
            for (e in events) if (e != keep) removed += resolver.delete(eventUri(e), null, null)
        }

        for (shift in schedule.shifts) {
            val values = eventValues(calendarId, shift)
            val minutes = ReminderMath.minutesBefore(shift.start, settings.reminder, zone)
            val existing = map[shift.id]
            val stored = existing?.let { storedEvent(it) }
            if (existing == null || stored == null) {
                // New shift, or the user deleted the event: (re)create it.
                val eventId = ContentUris.parseId(resolver.insert(Events.CONTENT_URI, values)!!)
                setReminder(eventId, minutes)
                map[shift.id] = eventId
                added++
                continue
            }
            var changed = false
            if (!stored.matches(values)) {
                resolver.update(eventUri(existing), values, null, null)
                changed = true
            }
            if (reminderMinutes(existing) != listOf(minutes)) {
                setReminder(existing, minutes)
                changed = true
            }
            if (changed) updated++
        }

        removed += deleteLegacyCopies(calendarId, schedule, map)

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

        settings.setExportedEvents(calendarId, map)
        ExportResult(added, updated, removed)
    }

    /** Deletes every event this app created in [calendarId], tracked or not (the calendar was unchecked). */
    fun removeFrom(calendarId: Long): Int = synchronized(LOCK) {
        val ids = settings.exportedEvents(calendarId).values.toSet() + taggedEvents(calendarId).values.flatten()
        var n = 0
        for (eventId in ids) n += resolver.delete(eventUri(eventId), null, null)
        settings.setExportedEvents(calendarId, emptyMap())
        n
    }

    /** Deletes every event this app created, in any calendar, including untracked copies (export turned off). */
    fun removeAll(): Int = synchronized(LOCK) {
        val ids = settings.allExportedEvents() + taggedEvents(null).values.flatten()
        var n = 0
        for (eventId in ids) n += resolver.delete(eventUri(eventId), null, null)
        settings.clearExportedEvents()
        n
    }

    /**
     * Copies made by versions before 0.1.2 have no tag. Delete ones that are unmistakably ours (our title
     * and note) and duplicate the exact times of a shift whose tracked event exists.
     */
    private fun deleteLegacyCopies(calendarId: Long, schedule: Schedule, map: Map<Long, Long>): Int {
        val tracked = schedule.shifts.filter { it.id in map }.associate { shift ->
            (shift.start.atZone(zone).toInstant().toEpochMilli() to shift.end.atZone(zone).toInstant().toEpochMilli()) to map.getValue(shift.id)
        }
        if (tracked.isEmpty()) return 0
        val ours = map.values.toSet()
        var n = 0
        resolver.query(
            Events.CONTENT_URI,
            arrayOf(Events._ID, Events.DTSTART, Events.DTEND, Events.TITLE),
            "${Events.CALENDAR_ID} = ? AND ${Events.DELETED} = 0 AND ${Events.CUSTOM_APP_PACKAGE} IS NULL AND ${Events.DESCRIPTION} LIKE ?",
            arrayOf(calendarId.toString(), "%$NOTE%"),
            null,
        )?.use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                if (id in ours || !c.getString(3).orEmpty().startsWith(LEGACY_TITLE_PREFIX)) continue
                if ((c.getLong(1) to c.getLong(2)) in tracked) n += resolver.delete(eventUri(id), null, null)
            }
        }
        return n
    }

    /** Live events carrying this app's tag, by shift id: in [calendarId], or in every calendar if null. */
    private fun taggedEvents(calendarId: Long?): Map<Long, List<Long>> {
        var where = "${Events.CUSTOM_APP_PACKAGE} = ? AND ${Events.DELETED} = 0"
        val args = mutableListOf(pkg)
        if (calendarId != null) {
            where += " AND ${Events.CALENDAR_ID} = ?"
            args += calendarId.toString()
        }
        val out = mutableMapOf<Long, MutableList<Long>>()
        resolver.query(Events.CONTENT_URI, arrayOf(Events._ID, Events.CUSTOM_APP_URI), where, args.toTypedArray(), Events._ID)
            ?.use { c ->
                while (c.moveToNext()) {
                    val shiftId = c.getString(1)?.removePrefix(TAG_URI)?.toLongOrNull() ?: continue
                    out.getOrPut(shiftId) { mutableListOf() } += c.getLong(0)
                }
            }
        return out
    }

    private fun eventValues(calendarId: Long, shift: Shift) = ContentValues().apply {
        put(Events.CALENDAR_ID, calendarId)
        put(Events.TITLE, DEMO_PREFIX + settings.eventTitle.format(shift.job))
        put(Events.DESCRIPTION, describe(shift))
        put(Events.DTSTART, shift.start.atZone(zone).toInstant().toEpochMilli())
        put(Events.DTEND, shift.end.atZone(zone).toInstant().toEpochMilli())
        put(Events.EVENT_TIMEZONE, zone.id)
        put(Events.HAS_ALARM, 1)
        put(Events.AVAILABILITY, Events.AVAILABILITY_BUSY)
        // Tag: lets sync find its own events even if its record of them is incomplete.
        put(Events.CUSTOM_APP_PACKAGE, pkg)
        put(Events.CUSTOM_APP_URI, TAG_URI + shift.id)
    }

    private fun describe(shift: Shift): String = buildString {
        append("${fmt(shift)} (%.2f h)".format(shift.hours))
        shift.breaks.forEach { append("\nBreak ${TIME.format(it.start)} – ${TIME.format(it.end)}") }
        append("\n\n$NOTE Changes here are overwritten on the next sync.")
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

    /** The fields [eventValues] writes, as currently stored; null if the event is gone. */
    private fun storedEvent(eventId: Long): StoredEvent? =
        resolver.query(eventUri(eventId), COMPARED + Events.DELETED, null, null, null)?.use { c ->
            if (!c.moveToFirst() || c.getInt(COMPARED.size) != 0) null
            else StoredEvent(COMPARED.indices.associate { COMPARED[it] to c.getString(it) })
        }

    private class StoredEvent(val fields: Map<String, String?>) {
        fun matches(values: ContentValues) = COMPARED.all { fields[it] == values.getAsString(it) }
    }

    private fun reminderMinutes(eventId: Long): List<Int> =
        resolver.query(
            Reminders.CONTENT_URI, arrayOf(Reminders.MINUTES),
            "${Reminders.EVENT_ID} = ?", arrayOf(eventId.toString()), null,
        )?.use { c -> buildList { while (c.moveToNext()) add(c.getInt(0)) } }.orEmpty()

    private fun eventStart(eventId: Long): Long? =
        resolver.query(eventUri(eventId), arrayOf(Events.DTSTART, Events.DELETED), null, null, null)?.use { c ->
            if (c.moveToFirst() && c.getInt(1) == 0) c.getLong(0) else null
        }

    private fun eventUri(id: Long) = ContentUris.withAppendedId(Events.CONTENT_URI, id)

    private companion object {
        /** One sync or removal at a time, across the app: overlapping ones each added missing events. */
        val LOCK = Any()
        const val TAG_URI = "palletshifts://shift/"
        val DEMO_PREFIX = if (BuildConfig.DEMO) "[Demo] " else ""

        /** Every title before 0.1.2, when events couldn't be renamed yet. */
        val LEGACY_TITLE_PREFIX = DEMO_PREFIX + "Work: "
        const val NOTE = "Added by Pallet Shifts."

        val TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a")

        /** Event fields compared to decide whether an event needs rewriting. */
        val COMPARED = arrayOf(
            Events.CALENDAR_ID, Events.TITLE, Events.DESCRIPTION, Events.DTSTART, Events.DTEND, Events.EVENT_TIMEZONE,
            Events.CUSTOM_APP_PACKAGE, Events.CUSTOM_APP_URI,
        )
    }
}
