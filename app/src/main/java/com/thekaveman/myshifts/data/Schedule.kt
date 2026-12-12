package com.thekaveman.myshifts.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

/** One piece of a shift: work time or a break. */
data class Segment(
    val start: LocalDateTime,
    val end: LocalDateTime,
    val isBreak: Boolean,
)

data class Shift(
    /** UKG's shift id; stable across refreshes, used to update calendar events instead of duplicating them. */
    val id: Long,
    val start: LocalDateTime,
    val end: LocalDateTime,
    /** Short job name, e.g. "STOCKER". */
    val job: String,
    /** Job color from UKG as #RRGGBB, or null. */
    val color: String?,
    val segments: List<Segment>,
) {
    val breaks: List<Segment> get() = segments.filter { it.isBreak }

    /** Shift length in hours, start to end, the same figure UKG shows in brackets, e.g. [8.50]. */
    val hours: Double get() = Duration.between(start, end).toMinutes() / 60.0

    /** Paid hours: the shift minus its scheduled breaks (UKG's break segments are unpaid meal breaks). */
    val paidHours: Double
        get() = (Duration.between(start, end).toMinutes() - breaks.sumOf { Duration.between(it.start, it.end).toMinutes() })
            .coerceAtLeast(0) / 60.0
}

data class Holiday(val date: LocalDate, val name: String)

data class Schedule(
    val shifts: List<Shift>,
    val holidays: List<Holiday>,
    /** Epoch millis of the last successful download. */
    val fetchedAt: Long,
    /** The date range that was downloaded; shifts outside it are unknown, not absent. */
    val rangeStart: LocalDate,
    val rangeEnd: LocalDate,
)

/**
 * Parses the JSON returned by POST /myschedule/events. Only the fields this app needs are read,
 * and every one is optional, so an unexpected change in UKG's response degrades instead of crashing.
 */
object ScheduleParser {

    fun parseShifts(json: JSONObject): List<Shift> {
        val arr = json.optJSONArray("regularShifts") ?: return emptyList()
        return arr.objects().mapNotNull { s ->
            if (s.optBoolean("deleted", false)) return@mapNotNull null
            val start = s.dateTime("startDateTime") ?: return@mapNotNull null
            val end = s.dateTime("endDateTime") ?: return@mapNotNull null
            val segments = (s.optJSONArray("segments") ?: JSONArray()).objects().mapNotNull { seg ->
                val ss = seg.dateTime("startDateTime") ?: return@mapNotNull null
                val se = seg.dateTime("endDateTime") ?: return@mapNotNull null
                val type = seg.optString("type").ifEmpty {
                    seg.optJSONObject("segmentTypeRef")?.optString("qualifier").orEmpty()
                }
                Segment(ss, se, isBreak = type.contains("BREAK", ignoreCase = true))
            }
            val work = (s.optJSONArray("segments") ?: JSONArray()).objects()
                .firstOrNull { it.has("orgJobRef") }
            Shift(
                id = s.optLong("id"),
                start = start,
                end = end,
                job = shortJobName(work?.optJSONObject("orgJobRef")?.optString("qualifier")),
                color = work?.optJSONObject("orgJobProperties")?.optString("color")?.takeIf { it.startsWith("#") },
                segments = segments,
            )
        }
    }

    fun parseHolidays(json: JSONObject): List<Holiday> {
        val arr = json.optJSONArray("holidayList") ?: return emptyList()
        return arr.objects().flatMap { day ->
            val date = runCatching { LocalDate.parse(day.optString("date")) }.getOrNull()
                ?: return@flatMap emptyList()
            (day.optJSONArray("holidays") ?: JSONArray()).objects().map { h ->
                Holiday(date, h.optJSONObject("holiday")?.optString("qualifier").orEmpty().ifEmpty { "Holiday" })
            }
        }
    }

    /** "00000/A/000/-/0000 STOCKER" -> "STOCKER" (last path segment, minus its leading code). */
    fun shortJobName(qualifier: String?): String {
        if (qualifier.isNullOrBlank()) return "Shift"
        val last = qualifier.substringAfterLast('/').trim()
        val withoutCode = last.replace(Regex("^\\d+\\s+"), "")
        return withoutCode.ifEmpty { last }
    }

    private fun JSONObject.dateTime(key: String): LocalDateTime? =
        runCatching { LocalDateTime.parse(optString(key)) }.getOrNull()

    private fun JSONArray.objects(): List<JSONObject> = (0 until length()).mapNotNull { optJSONObject(it) }
}

/** Serializes a [Schedule] to the app's own cache format so it still shows when offline or signed out. */
object ScheduleCodec {
    fun encode(s: Schedule): String = JSONObject().apply {
        put("fetchedAt", s.fetchedAt)
        put("rangeStart", s.rangeStart.toString())
        put("rangeEnd", s.rangeEnd.toString())
        put("shifts", JSONArray(s.shifts.map { sh ->
            JSONObject().apply {
                put("id", sh.id)
                put("start", sh.start.toString())
                put("end", sh.end.toString())
                put("job", sh.job)
                put("color", sh.color ?: JSONObject.NULL)
                put("segments", JSONArray(sh.segments.map { seg ->
                    JSONObject().put("start", seg.start.toString()).put("end", seg.end.toString())
                        .put("break", seg.isBreak)
                }))
            }
        }))
        put("holidays", JSONArray(s.holidays.map {
            JSONObject().put("date", it.date.toString()).put("name", it.name)
        }))
    }.toString()

    fun decode(text: String): Schedule {
        val o = JSONObject(text)
        val shifts = o.getJSONArray("shifts").let { arr ->
            (0 until arr.length()).map { i ->
                val sh = arr.getJSONObject(i)
                val segs = sh.getJSONArray("segments")
                Shift(
                    id = sh.getLong("id"),
                    start = LocalDateTime.parse(sh.getString("start")),
                    end = LocalDateTime.parse(sh.getString("end")),
                    job = sh.getString("job"),
                    color = if (sh.isNull("color")) null else sh.getString("color"),
                    segments = (0 until segs.length()).map { j ->
                        val g = segs.getJSONObject(j)
                        Segment(
                            LocalDateTime.parse(g.getString("start")),
                            LocalDateTime.parse(g.getString("end")),
                            g.getBoolean("break"),
                        )
                    },
                )
            }
        }
        val holidays = o.getJSONArray("holidays").let { arr ->
            (0 until arr.length()).map { i ->
                val h = arr.getJSONObject(i)
                Holiday(LocalDate.parse(h.getString("date")), h.getString("name"))
            }
        }
        return Schedule(
            shifts = shifts,
            holidays = holidays,
            fetchedAt = o.getLong("fetchedAt"),
            rangeStart = LocalDate.parse(o.getString("rangeStart")),
            rangeEnd = LocalDate.parse(o.getString("rangeEnd")),
        )
    }
}
