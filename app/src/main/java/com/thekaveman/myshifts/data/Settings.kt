package com.thekaveman.myshifts.data

import android.content.Context
import org.json.JSONObject
import java.time.LocalTime

data class ReminderSettings(
    /** How many days before the shift's date the reminder fires. */
    val daysBefore: Int = 1,
    /** Clock time the reminder fires on that day. */
    val time: LocalTime = LocalTime.of(19, 0),
)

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

    /** Calendar to export into, or null if none chosen yet. Once set, every refresh keeps it in sync. */
    var calendarId: Long?
        get() = prefs.getLong(KEY_CALENDAR, -1).takeIf { it >= 0 }
        set(v) {
            prefs.edit().putLong(KEY_CALENDAR, v ?: -1).apply()
        }

    /** UKG shift id -> calendar event id, so re-exporting updates events instead of duplicating them. */
    var exportedEvents: Map<Long, Long>
        get() {
            val o = JSONObject(prefs.getString(KEY_EVENTS, "{}")!!)
            return o.keys().asSequence().associate { it.toLong() to o.getLong(it) }
        }
        set(v) {
            val o = JSONObject()
            v.forEach { (shift, event) -> o.put(shift.toString(), event) }
            prefs.edit().putString(KEY_EVENTS, o.toString()).apply()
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
    }
}
