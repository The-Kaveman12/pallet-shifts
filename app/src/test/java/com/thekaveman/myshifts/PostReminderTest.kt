package com.thekaveman.myshifts

import com.thekaveman.myshifts.data.PostReminder
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

class PostReminderTest {
    private val zone = ZoneId.of("America/Chicago")
    private val wed6pm = PostReminder(DayOfWeek.WEDNESDAY, LocalTime.of(18, 0))
    private fun at(text: String) = LocalDateTime.parse(text).atZone(zone)

    @Test
    fun laterThisWeek() = assertEquals(at("2030-06-05T18:00"), wed6pm.nextAt(at("2030-06-03T09:00"))) // Mon -> Wed

    @Test
    fun laterToday() = assertEquals(at("2030-06-05T18:00"), wed6pm.nextAt(at("2030-06-05T17:59")))

    @Test
    fun justPassedMeansNextWeek() = assertEquals(at("2030-06-12T18:00"), wed6pm.nextAt(at("2030-06-05T18:00")))

    @Test
    fun afterTheDayMeansNextWeek() = assertEquals(at("2030-06-12T18:00"), wed6pm.nextAt(at("2030-06-06T08:00")))

    @Test
    fun acrossClockChangeKeepsWallTime() {
        // US clocks fall back on Nov 3, 2030; the reminder stays at 6 PM local.
        val next = wed6pm.nextAt(at("2030-10-31T19:00"))
        assertEquals(at("2030-11-06T18:00"), next)
        assertEquals(LocalTime.of(18, 0), next.toLocalTime())
    }

    @Test
    fun describe() = assertEquals("Wednesdays at 6:00 PM", wed6pm.describe())
}
