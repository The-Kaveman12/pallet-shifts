package com.thekaveman.myshifts.widget

import com.thekaveman.myshifts.data.NextShift
import com.thekaveman.myshifts.data.Schedule
import com.thekaveman.myshifts.data.Shift
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * What the widget can say, longest wording first. [WidgetLayout.plan] picks the longest that fits.
 */
data class WidgetContent(
    val label: List<String>,
    /** Label and date in one line, for sizes too short for both. */
    val labelWithDate: List<String>,
    val date: List<String>,
    val time: List<String>,
    val job: String?,
    /** Everything in one line, for the smallest sizes. */
    val oneLine: List<String>,
    /** The following shifts, each with its own wordings. */
    val upcoming: List<List<String>>,
) {
    companion object {
        private val LONG_DATE = DateTimeFormatter.ofPattern("EEEE, MMM d")
        private val DATE = DateTimeFormatter.ofPattern("EEE, MMM d")
        private val SHORT_DATE = DateTimeFormatter.ofPattern("EEE d")
        private val DAY = DateTimeFormatter.ofPattern("EEE")
        private val TIME = DateTimeFormatter.ofPattern("h:mm a")
        private val HOUR = DateTimeFormatter.ofPattern("h a")
        private val CLOCK = DateTimeFormatter.ofPattern("h:mm")
        private val HOUR_ONLY = DateTimeFormatter.ofPattern("h")

        /** "5 PM" on the hour, else "5:30 PM". */
        private fun short(t: LocalTime) = if (t.minute == 0) HOUR.format(t) else TIME.format(t)

        /** "5p" or "5:30p", for the very smallest size. */
        private fun tiny(t: LocalTime) = short(t).replace(" PM", "p").replace(" AM", "a")

        /** "5:00 PM – 10:00 PM", "5 PM – 10 PM", "5 – 10 PM", "5 PM". */
        fun times(start: LocalDateTime, end: LocalDateTime): List<String> {
            val s = start.toLocalTime()
            val e = end.toLocalTime()
            val sameHalf = (s.hour < 12) == (e.hour < 12)
            val bare = (if (s.minute == 0) HOUR_ONLY else CLOCK).format(s)
            return listOfNotNull(
                "${TIME.format(s)} – ${TIME.format(e)}",
                "${short(s)} – ${short(e)}",
                if (sameHalf) "$bare – ${short(e)}" else null,
                short(s),
            ).distinct()
        }

        fun of(schedule: Schedule?, now: LocalDateTime, maxUpcoming: Int = 4): WidgetContent {
            val next = schedule?.let { NextShift.find(it, now) } ?: return empty()
            val label = NextShift.label(next, now)
            val day = next.start
            val times = times(next.start, next.end)
            return WidgetContent(
                label = listOf("Next shift · $label", label),
                labelWithDate = listOf(
                    "$label · ${DATE.format(day)}", "$label · ${SHORT_DATE.format(day)}", label,
                ).distinct(),
                date = listOf(LONG_DATE.format(day), DATE.format(day), SHORT_DATE.format(day), DAY.format(day)),
                time = times,
                job = next.job.ifBlank { null },
                oneLine = listOf(
                    "$label · ${times[1]}", "$label · ${times.last()}",
                    "${DAY.format(day)} ${times.last()}", times.last(), tiny(next.start.toLocalTime()),
                ).distinct(),
                upcoming = NextShift.after(schedule, next, maxUpcoming).map { s -> upcomingLine(s) },
            )
        }

        private fun upcomingLine(s: Shift): List<String> {
            val t = times(s.start, s.end)
            return listOf(
                "${DATE.format(s.start)}   ${t.first()}",
                "${SHORT_DATE.format(s.start)}   ${t[1]}",
                "${SHORT_DATE.format(s.start)}  ${t.last()}",
                SHORT_DATE.format(s.start),
            ).distinct()
        }

        private fun empty() = WidgetContent(
            label = listOf("Next shift", "Next"),
            labelWithDate = listOf("No upcoming shifts", "No shifts", "None"),
            date = listOf("No upcoming shifts", "None saved", "None"),
            time = listOf("Open the app to refresh", "Open the app", "Open app"),
            job = null,
            oneLine = listOf("No upcoming shifts", "No shifts", "None"),
            upcoming = emptyList(),
        )
    }
}

/** A line of text and the size to draw it at. */
data class Line(val text: String, val sp: Float)

/** How to draw the widget at one size: padding, whether the red stripe shows, and each line (null = hidden). */
data class WidgetPlan(
    val paddingDp: Float,
    val stripe: Boolean,
    val label: Line?,
    val date: Line?,
    val time: Line?,
    val job: Line?,
    /** Empty, or the "Coming up" header followed by one line per following shift. */
    val upcoming: List<Line>,
)

/**
 * Picks what fits in a widget of a given size, so nothing is cropped at any size the launcher allows.
 * Text is measured by estimate (characters × size × an average glyph width), kept on the generous side;
 * every line also ends in "…" in the layout, as a backstop. Pure Kotlin so it can be unit-tested.
 */
object WidgetLayout {
    /** Line height as a multiple of the text size, with font padding. */
    const val LINE = 1.35f

    /** Average glyph width as a multiple of the text size. */
    // Measured on the emulator at ~0.57 / 0.46 / 0.50; these leave room for wider fonts and digits.
    const val CAPS = 0.70f // bold, all caps, letter-spaced labels
    const val BOLD = 0.58f
    const val REGULAR = 0.54f
    const val UPPERCASE = 0.66f // job names (UKG sends them in capitals)
    const val SHORT_WORDS = 0.68f // one-word, one-line text at the smallest sizes

    const val STRIPE_DP = 12f // 4dp stripe + 8dp gap
    const val UPCOMING_GAP_DP = 8f
    private const val UPCOMING_SP = 13f
    private const val HEADER_SP = 11f

    private data class Sizes(val label: Float, val date: Float, val time: Float, val job: Float)

    /** Largest first; the first that fits is used. The extra-large one is for big, tall widgets. */
    private val FULL = listOf(Sizes(14f, 30f, 20f, 15f), Sizes(12f, 22f, 16f, 13f), Sizes(11f, 18f, 14f, 12f))
    private val TWO_LINE = listOf(11f to 15f, 10f to 13f)

    fun plan(widthDp: Float, heightDp: Float, fontScale: Float, c: WidgetContent): WidgetPlan {
        val pad = when {
            widthDp < 90 || heightDp < 64 -> 8f
            widthDp < 150 || heightDp < 100 -> 11f
            else -> 14f
        }
        val stripe = widthDp >= 80
        val availW = widthDp - 2 * pad - (if (stripe) STRIPE_DP else 0f)
        val availH = heightDp - 2 * pad

        fun lh(sp: Float) = sp * fontScale * LINE
        fun fits(text: String, sp: Float, factor: Float) = text.length * sp * fontScale * factor <= availW
        fun pick(options: List<String>, sp: Float, factor: Float) = options.firstOrNull { fits(it, sp, factor) }

        // Full card: label, date, time, then job and following shifts if there's room.
        for (s in FULL) {
            var used = lh(s.label) + lh(s.date) + lh(s.time)
            if (used > availH) continue
            val label = pick(c.label, s.label, CAPS) ?: continue
            val date = pick(c.date, s.date, BOLD) ?: continue
            val time = pick(c.time, s.time, REGULAR) ?: continue
            // Job names vary in length: shrink to fit (down to 10sp), and only then end in "…".
            val job = c.job?.takeIf { used + lh(s.job) <= availH }?.let {
                Line(it, (availW / (it.length * fontScale * UPPERCASE)).coerceIn(10f, s.job))
            }
            if (job != null) used += lh(s.job)

            val header = lh(HEADER_SP) + UPCOMING_GAP_DP
            val rows = ((availH - used - header) / lh(UPCOMING_SP)).toInt().coerceIn(0, c.upcoming.size)
            val upcoming = if (rows == 0) emptyList() else
                listOf(Line("Coming up", HEADER_SP)) + c.upcoming.take(rows).map { options ->
                    Line(pick(options, UPCOMING_SP, REGULAR) ?: options.last(), UPCOMING_SP)
                }
            return WidgetPlan(
                pad, stripe, Line(label, s.label), Line(date, s.date), Line(time, s.time), job, upcoming,
            )
        }

        // Two lines: "TOMORROW · TUE 15" over the time.
        for ((ls, ts) in TWO_LINE) {
            if (lh(ls) + lh(ts) > availH) continue
            val label = pick(c.labelWithDate, ls, CAPS) ?: continue
            val time = pick(c.time, ts, REGULAR) ?: continue
            return WidgetPlan(pad, stripe, Line(label, ls), null, Line(time, ts), null, emptyList())
        }

        // One line, as large as the height allows; the shortest wording shrinks to fit the width too.
        // These words are short, and short words skew wide ("None", "2 PM"), so assume wider glyphs.
        val sp = (availH / (fontScale * LINE)).coerceIn(9f, 15f)
        val text = pick(c.oneLine, sp, SHORT_WORDS)
        if (text != null) return WidgetPlan(pad, stripe, null, null, Line(text, sp), null, emptyList())
        val last = c.oneLine.last()
        val shrunk = (availW / (last.length * fontScale * SHORT_WORDS)).coerceIn(8f, sp)
        return WidgetPlan(pad, stripe, null, null, Line(last, shrunk), null, emptyList())
    }
}
