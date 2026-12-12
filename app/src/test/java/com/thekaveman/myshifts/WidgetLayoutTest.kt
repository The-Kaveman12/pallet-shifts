package com.thekaveman.myshifts

import com.thekaveman.myshifts.data.Schedule
import com.thekaveman.myshifts.data.Shift
import com.thekaveman.myshifts.widget.Line
import com.thekaveman.myshifts.widget.WidgetContent
import com.thekaveman.myshifts.widget.WidgetLayout
import com.thekaveman.myshifts.widget.WidgetPlan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class WidgetLayoutTest {
    private val now = LocalDateTime.of(2030, 6, 4, 12, 0) // a Tuesday
    private fun shift(id: Long, day: Int, h: Int, m: Int, hours: Long, job: String = "STOCKER") =
        LocalDateTime.of(2030, 6, day, h, m).let { Shift(id, it, it.plusHours(hours), job, null, emptyList()) }

    private val schedule = Schedule(
        shifts = listOf(
            shift(1, 5, 10, 30, 8, "MERCHANDISE STOCKER LONG NAME"), shift(2, 6, 17, 0, 5),
            shift(3, 8, 5, 0, 8), shift(4, 9, 13, 30, 9), shift(5, 11, 9, 0, 8), shift(6, 12, 9, 0, 8),
        ),
        holidays = emptyList(), fetchedAt = 0,
        rangeStart = LocalDate.of(2030, 6, 1), rangeEnd = LocalDate.of(2030, 6, 30),
    )
    private val content = WidgetContent.of(schedule, now)
    private val empty = WidgetContent.of(null, now)

    private fun lines(p: WidgetPlan): List<Line> = listOfNotNull(p.label, p.date, p.time, p.job) + p.upcoming

    /** Estimated height of a plan, the same way the planner measures it. */
    private fun height(p: WidgetPlan, fontScale: Float) =
        lines(p).sumOf { (it.sp * fontScale * WidgetLayout.LINE).toDouble() } +
            (if (p.upcoming.isNotEmpty()) WidgetLayout.UPCOMING_GAP_DP.toDouble() else 0.0)

    @Test
    fun everySizeFitsVertically() {
        for (scale in listOf(0.85f, 1f, 1.15f, 1.3f)) for (c in listOf(content, empty)) {
            for (w in 40..420 step 5) for (h in 40..420 step 5) {
                val p = WidgetLayout.plan(w.toFloat(), h.toFloat(), scale, c)
                val avail = h - 2 * p.paddingDp
                val single = lines(p).size == 1
                // One line is the floor: below ~9sp it'd be unreadable, so that alone may exceed tiny heights.
                if (!single) assertTrue("${w}x$h @$scale: ${height(p, scale)} > $avail", height(p, scale) <= avail + 0.01)
                assertTrue("${w}x$h shows nothing", lines(p).isNotEmpty())
            }
        }
    }

    @Test
    fun chosenWordingsFitTheWidth() {
        for (w in 40..420 step 5) for (h in 40..420 step 5) {
            val p = WidgetLayout.plan(w.toFloat(), h.toFloat(), 1f, content)
            val availW = w - 2 * p.paddingDp - (if (p.stripe) WidgetLayout.STRIPE_DP else 0f)
            fun check(line: Line?, factor: Float, options: List<String>) {
                if (line == null || line.text == options.last()) return // the shortest wording is the floor
                assertTrue("${w}x$h '${line.text}'", line.text.length * line.sp * factor <= availW + 0.01)
            }
            check(p.label, WidgetLayout.CAPS, if (p.date == null) content.labelWithDate else content.label)
            check(p.date, WidgetLayout.BOLD, content.date)
        }
    }

    @Test
    fun smallestSizeIsOneShortLine() {
        val p = WidgetLayout.plan(60f, 60f, 1f, content)
        assertNull(p.label); assertNull(p.date)
        assertEquals("10:30a", p.time?.text)
    }

    @Test
    fun defaultSizeIsTheFullCard() {
        val p = WidgetLayout.plan(250f, 110f, 1f, content)
        assertEquals("Next shift · Tomorrow", p.label?.text)
        assertEquals("Wednesday, Jun 5", p.date?.text)
        assertEquals("Wed, Jun 5", WidgetLayout.plan(200f, 110f, 1f, content).date?.text) // narrower
        assertEquals("10:30 AM – 6:30 PM", p.time?.text)
        assertTrue(p.upcoming.isEmpty())
    }

    @Test
    fun wideShortSizeUsesTwoLines() {
        val p = WidgetLayout.plan(300f, 75f, 1f, content)
        assertEquals("Tomorrow · Wed, Jun 5", p.label?.text)
        assertNull(p.date)
        assertNotNull(p.time)
    }

    @Test
    fun tallSizeAddsComingUp() {
        val p = WidgetLayout.plan(250f, 320f, 1f, content)
        assertEquals("Coming up", p.upcoming.first().text)
        assertEquals(5, p.upcoming.size) // header + 4 shifts
        assertEquals("Thu 6   5 PM – 10 PM", p.upcoming[1].text)
        assertEquals("Thu, Jun 6   5:00 PM – 10:00 PM", WidgetLayout.plan(330f, 320f, 1f, content).upcoming[1].text)
    }

    @Test
    fun timeWordings() {
        val t = WidgetContent.times(LocalDateTime.of(2030, 1, 1, 17, 0), LocalDateTime.of(2030, 1, 1, 22, 0))
        assertEquals(listOf("5:00 PM – 10:00 PM", "5 PM – 10 PM", "5 – 10 PM", "5 PM"), t)
        val u = WidgetContent.times(LocalDateTime.of(2030, 1, 1, 10, 30), LocalDateTime.of(2030, 1, 1, 19, 0))
        assertEquals(listOf("10:30 AM – 7:00 PM", "10:30 AM – 7 PM", "10:30 AM"), u)
    }
}
