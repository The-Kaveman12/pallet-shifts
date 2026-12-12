package com.thekaveman.myshifts

import com.thekaveman.myshifts.data.Schedule
import com.thekaveman.myshifts.data.Shift
import com.thekaveman.myshifts.data.WeekHistory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.LocalDate

class WeekHistoryTest {
    @get:Rule val tmp = TemporaryFolder()

    private val monday = LocalDate.of(2030, 6, 3)

    private fun week(start: LocalDate): Schedule {
        val s = start.atTime(9, 0)
        return Schedule(
            listOf(Shift(start.toEpochDay(), s, s.plusHours(8), "STOCKER", null, emptyList())),
            emptyList(), fetchedAt = 1234, rangeStart = start, rangeEnd = start.plusDays(6),
        )
    }

    @Test
    fun savesAndReadsBack() {
        val file = File(tmp.root, "history.json")
        WeekHistory(file).put(monday, week(monday))
        val back = WeekHistory(file).get(monday) // a fresh instance reads the file
        assertNotNull(back)
        assertEquals(week(monday), back)
        assertNull(WeekHistory(file).get(monday.minusWeeks(1)))
    }

    @Test
    fun keepsOnlyTheMostRecentWeeks() {
        val h = WeekHistory(File(tmp.root, "history.json"))
        repeat(WeekHistory.KEEP + 4) { i -> h.put(monday.minusWeeks(i.toLong()), week(monday.minusWeeks(i.toLong()))) }
        assertNotNull(h.get(monday))
        assertNotNull(h.get(monday.minusWeeks(WeekHistory.KEEP - 1L)))
        assertNull(h.get(monday.minusWeeks(WeekHistory.KEEP.toLong())))
    }

    @Test
    fun damagedFileIsTreatedAsEmpty() {
        val file = File(tmp.root, "history.json").apply { writeText("{not json") }
        val h = WeekHistory(file)
        assertNull(h.get(monday))
        h.put(monday, week(monday))
        assertNotNull(h.get(monday))
    }
}
