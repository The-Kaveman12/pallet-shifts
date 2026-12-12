package com.thekaveman.myshifts

import com.thekaveman.myshifts.data.Schedule
import com.thekaveman.myshifts.data.ScheduleCodec
import com.thekaveman.myshifts.data.ScheduleParser
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

/** Fixture follows the shape of UKG's /myschedule/events response; every value is made up. */
class ScheduleParserTest {
    private val response = JSONObject(
        """
        {
          "holidayList": [{"date": "2030-07-04", "holidays": [{"holiday": {"id": 1, "qualifier": "Example Holiday"}}]}],
          "regularShifts": [
            {
              "id": 111, "startDateTime": "2030-06-08T09:00:00", "endDateTime": "2030-06-08T17:30:00",
              "deleted": false,
              "segments": [
                {"type": "REGULAR_SEGMENT", "startDateTime": "2030-06-08T09:00:00", "endDateTime": "2030-06-08T12:00:00",
                 "orgJobRef": {"qualifier": "00000/A/000/-/0000 STOCKER"}, "orgJobProperties": {"color": "#3366cc"}},
                {"segmentTypeRef": {"qualifier": "BREAK_SEGMENT"}, "startDateTime": "2030-06-08T12:00:00", "endDateTime": "2030-06-08T12:30:00"},
                {"type": "REGULAR_SEGMENT", "startDateTime": "2030-06-08T12:30:00", "endDateTime": "2030-06-08T17:30:00",
                 "orgJobRef": {"qualifier": "00000/A/000/-/0000 STOCKER"}}
              ]
            },
            {"id": 222, "startDateTime": "2030-06-09T09:00:00", "endDateTime": "2030-06-09T13:00:00", "deleted": true, "segments": []}
          ]
        }
        """
    )

    @Test
    fun parsesShiftWithBreakAndJob() {
        val shifts = ScheduleParser.parseShifts(response)
        assertEquals("deleted shifts are skipped", 1, shifts.size)
        val s = shifts[0]
        assertEquals(111L, s.id)
        assertEquals(LocalDateTime.of(2030, 6, 8, 9, 0), s.start)
        assertEquals("STOCKER", s.job)
        assertEquals("#3366cc", s.color)
        assertEquals(8.5, s.hours, 0.001)
        assertEquals(1, s.breaks.size)
        assertEquals(LocalDateTime.of(2030, 6, 8, 12, 0), s.breaks[0].start)
    }

    @Test
    fun parsesHolidays() {
        val h = ScheduleParser.parseHolidays(response)
        assertEquals(1, h.size)
        assertEquals(LocalDate.of(2030, 7, 4), h[0].date)
        assertEquals("Example Holiday", h[0].name)
    }

    @Test
    fun toleratesMissingFields() {
        assertTrue(ScheduleParser.parseShifts(JSONObject("{}")).isEmpty())
        assertEquals("Shift", ScheduleParser.shortJobName(null))
        assertEquals("CASHIER", ScheduleParser.shortJobName("CASHIER"))
    }

    @Test
    fun cacheRoundTrips() {
        val original = Schedule(
            shifts = ScheduleParser.parseShifts(response),
            holidays = ScheduleParser.parseHolidays(response),
            fetchedAt = 1_900_000_000_000,
            rangeStart = LocalDate.of(2030, 6, 1),
            rangeEnd = LocalDate.of(2030, 7, 12),
        )
        assertEquals(original, ScheduleCodec.decode(ScheduleCodec.encode(original)))
    }
}
