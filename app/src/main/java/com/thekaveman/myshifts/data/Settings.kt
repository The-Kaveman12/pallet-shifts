package com.thekaveman.myshifts.data

import android.content.Context
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalTime

data class ReminderSettings(
    /** How many days before the shift's date the reminder fires. */
    val daysBefore: Int = 1,
    /** Clock time the reminder fires on that day. */
    val time: LocalTime = LocalTime.of(19, 0),
)

/**
 * How exported calendar events are titled, from a label ("Work") and the job (as renamed in [JobNames]):
 * "Bakery", "Work: Bakery" or just "Work".
 */
data class EventTitle(val label: String = DEFAULT_LABEL, val style: Style = Style.LABEL_AND_JOB) {
    enum class Style { JOB, LABEL_AND_JOB, LABEL }

    fun format(job: String): String = when {
        style == Style.LABEL || job.isBlank() -> label
        style == Style.JOB -> job
        else -> "$label: $job"
    }

    companion object {
        const val DEFAULT_LABEL = "Work"
        const val MAX_LENGTH = 40

        /** From what the user typed: single-line, trimmed, capped; blank means the default label. */
        fun of(label: String, style: Style) = EventTitle(cleanName(label).ifEmpty { DEFAULT_LABEL }, style)

        fun cleanName(text: String): String = text.replace(Regex("\\s+"), " ").trim().take(MAX_LENGTH).trim()
    }
}

/** Small persisted settings: reminder choice, target calendar, and which calendar event belongs to which shift. */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var reminder: ReminderSettings
        get() = ReminderSettings(
            daysBefore = prefs.getInt(KEY_DAYS, 1),
            time = LocalTime.ofSecondOfDay(prefs.getInt(KEY_TIME, 19 * 3600).toLong()),
        )
        set(v) {
            prefs.edit().putInt(KEY_DAYS, v.daysBefore).putInt(KEY_TIME, v.time.toSecondOfDay()).apply()
        }

    /** Whether the schedule shows a paid-hours total for all posted weeks. */
    var showPeriodTotal: Boolean
        get() = prefs.getBoolean(KEY_PERIOD_TOTAL, true)
        set(v) {
            prefs.edit().putBoolean(KEY_PERIOD_TOTAL, v).apply()
        }

    /** When tax tables were last fetched from the repo (epoch millis). */
    var lastTaxCheck: Long
        get() = prefs.getLong(KEY_TAX_CHECKED, 0)
        set(v) {
            prefs.edit().putLong(KEY_TAX_CHECKED, v).apply()
        }

    /** Whether the take-home pay estimate is shown (it asks for an hourly rate first). */
    var payEnabled: Boolean
        get() = prefs.getBoolean(KEY_PAY_ENABLED, true)
        set(v) {
            prefs.edit().putBoolean(KEY_PAY_ENABLED, v).apply()
        }

    /** Hourly rate and tax details for the pay estimate. */
    var pay: PaySettings
        get() = PaySettings(
            hourlyRate = prefs.getString(KEY_PAY_RATE, null)?.toDoubleOrNull(),
            taxPercent = prefs.getString(KEY_PAY_TAX, null)?.toDoubleOrNull() ?: PaySettings.DEFAULT_TAX_PERCENT,
            detailed = prefs.getBoolean(KEY_PAY_DETAILED, false),
            filing = prefs.getString(KEY_PAY_FILING, null)
                ?.let { s -> FilingStatus.entries.firstOrNull { it.name == s } } ?: FilingStatus.SINGLE,
            stateTaxPercent = prefs.getString(KEY_PAY_STATE, null)?.toDoubleOrNull() ?: 0.0,
            otherPercent = prefs.getString(KEY_PAY_OTHER, null)?.toDoubleOrNull() ?: 0.0,
        )
        set(v) {
            prefs.edit()
                .putString(KEY_PAY_RATE, v.hourlyRate?.toString())
                .putString(KEY_PAY_TAX, v.taxPercent.toString())
                .putBoolean(KEY_PAY_DETAILED, v.detailed)
                .putString(KEY_PAY_FILING, v.filing.name)
                .putString(KEY_PAY_STATE, v.stateTaxPercent.toString())
                .putString(KEY_PAY_OTHER, v.otherPercent.toString())
                .apply()
        }

    /** How exported events are titled. */
    var eventTitle: EventTitle
        get() {
            val style = prefs.getString(KEY_TITLE_STYLE, null)
                ?.let { s -> EventTitle.Style.entries.firstOrNull { it.name == s } }
                ?: if (prefs.getBoolean(KEY_TITLE_JOB, true)) EventTitle.Style.LABEL_AND_JOB else EventTitle.Style.LABEL
            return EventTitle.of(prefs.getString(KEY_TITLE_NAME, null).orEmpty(), style)
        }
        set(v) {
            prefs.edit().putString(KEY_TITLE_NAME, v.label).putString(KEY_TITLE_STYLE, v.style.name).remove(KEY_TITLE_JOB).apply()
        }

    /** Job code -> the name the user gave it, e.g. "STOCKER" -> "Stocking". Shown everywhere instead of the code. */
    var jobNames: Map<String, String>
        get() {
            val o = JSONObject(prefs.getString(KEY_JOB_NAMES, "{}")!!)
            return o.keys().asSequence().associateWith { o.getString(it) }
        }
        set(v) {
            prefs.edit().putString(KEY_JOB_NAMES, JSONObject(v).toString()).apply()
        }

    /** Weekly "new schedule posted?" notification, or null when off. */
    var postReminder: PostReminder?
        get() {
            val day = prefs.getInt(KEY_POST_DAY, 0).takeIf { it in 1..7 } ?: return null
            val minute = prefs.getInt(KEY_POST_MINUTE, 18 * 60).coerceIn(0, 24 * 60 - 1)
            return PostReminder(DayOfWeek.of(day), LocalTime.of(minute / 60, minute % 60))
        }
        set(v) {
            prefs.edit()
                .putInt(KEY_POST_DAY, v?.day?.value ?: 0)
                .putInt(KEY_POST_MINUTE, v?.let { it.time.hour * 60 + it.time.minute } ?: (18 * 60))
                .apply()
        }

    /** Calendars to export into (empty: not exporting). Every refresh keeps each of them in sync. */
    var calendarIds: Set<Long>
        get() {
            migrateSingleCalendar()
            return prefs.getString(KEY_CALENDARS, "")!!.split(',').mapNotNull { it.trim().toLongOrNull() }.toSet()
        }
        set(v) {
            migrateSingleCalendar()
            prefs.edit().putString(KEY_CALENDARS, v.sorted().joinToString(",")).apply()
        }

    /** For one calendar: UKG shift id -> event id, so re-exporting updates events instead of duplicating them. */
    fun exportedEvents(calendarId: Long): Map<Long, Long> {
        val o = eventsByCalendar().optJSONObject(calendarId.toString()) ?: return emptyMap()
        return o.keys().asSequence().associate { it.toLong() to o.getLong(it) }
    }

    fun setExportedEvents(calendarId: Long, events: Map<Long, Long>) {
        val all = eventsByCalendar()
        if (events.isEmpty()) {
            all.remove(calendarId.toString())
        } else {
            val o = JSONObject()
            events.forEach { (shift, event) -> o.put(shift.toString(), event) }
            all.put(calendarId.toString(), o)
        }
        prefs.edit().putString(KEY_EVENTS_BY_CALENDAR, all.toString()).apply()
    }

    /** Every tracked event id, in every calendar. */
    fun allExportedEvents(): Set<Long> {
        val all = eventsByCalendar()
        return all.keys().asSequence().flatMap { cal ->
            val o = all.getJSONObject(cal)
            o.keys().asSequence().map { o.getLong(it) }
        }.toSet()
    }

    fun clearExportedEvents() {
        prefs.edit().remove(KEY_EVENTS_BY_CALENDAR).apply()
    }

    private fun eventsByCalendar(): JSONObject {
        migrateSingleCalendar()
        return JSONObject(prefs.getString(KEY_EVENTS_BY_CALENDAR, "{}")!!)
    }

    /** Before 0.1.2 there was one calendar and one event map; move them into the per-calendar form. */
    private fun migrateSingleCalendar() {
        if (!prefs.contains(KEY_CALENDAR) && !prefs.contains(KEY_EVENTS)) return
        val id = prefs.getLong(KEY_CALENDAR, -1)
        val edit = prefs.edit().remove(KEY_CALENDAR).remove(KEY_EVENTS)
        if (id >= 0) {
            edit.putString(KEY_CALENDARS, id.toString())
            val events = JSONObject(prefs.getString(KEY_EVENTS, "{}")!!)
            if (events.length() > 0) edit.putString(KEY_EVENTS_BY_CALENDAR, JSONObject().put(id.toString(), events).toString())
        }
        edit.apply()
    }

    /** Whether to ask GitHub for a newer release on launch. */
    var checkForUpdates: Boolean
        get() = prefs.getBoolean(KEY_UPDATES, true)
        set(v) {
            prefs.edit().putBoolean(KEY_UPDATES, v).apply()
        }

    /** Epoch millis of the last update check, so launches don't ask GitHub more than twice a day. */
    var lastUpdateCheck: Long
        get() = prefs.getLong(KEY_UPDATE_CHECKED, 0)
        set(v) {
            prefs.edit().putLong(KEY_UPDATE_CHECKED, v).apply()
        }

    /** Latest release version GitHub reported at the last check (e.g. "0.2"), or null. */
    var latestVersion: String?
        get() = prefs.getString(KEY_LATEST, null)
        set(v) {
            prefs.edit().putString(KEY_LATEST, v).apply()
        }

    private companion object {
        const val KEY_UPDATES = "check_for_updates"
        const val KEY_UPDATE_CHECKED = "last_update_check"
        const val KEY_LATEST = "latest_version"
        const val KEY_DAYS = "reminder_days_before"
        const val KEY_TIME = "reminder_time_seconds"
        const val KEY_CALENDAR = "calendar_id"
        const val KEY_EVENTS = "exported_events"
        const val KEY_CALENDARS = "calendar_ids"
        const val KEY_POST_DAY = "post_reminder_day"
        const val KEY_POST_MINUTE = "post_reminder_minute"
        const val KEY_EVENTS_BY_CALENDAR = "exported_events_by_calendar"
        const val KEY_TITLE_NAME = "event_title_name"
        const val KEY_TITLE_JOB = "event_title_include_job"
        const val KEY_TITLE_STYLE = "event_title_style"
        const val KEY_JOB_NAMES = "job_names"
        const val KEY_PERIOD_TOTAL = "show_period_total"
        const val KEY_PAY_ENABLED = "pay_enabled"
        const val KEY_TAX_CHECKED = "last_tax_check"
        const val KEY_PAY_RATE = "pay_hourly_rate"
        const val KEY_PAY_TAX = "pay_tax_percent"
        const val KEY_PAY_DETAILED = "pay_detailed"
        const val KEY_PAY_FILING = "pay_filing_status"
        const val KEY_PAY_STATE = "pay_state_tax_percent"
        const val KEY_PAY_OTHER = "pay_other_percent"
    }
}
