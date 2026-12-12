package com.thekaveman.myshifts.data

import android.content.Context
import java.io.File
import java.time.LocalDate

/** Downloads the schedule and keeps the last good copy on disk so it opens instantly and works offline. */
class ScheduleRepository(context: Context, private val client: KronosClient) {
    private val cacheFile = File(context.filesDir, "schedule.json")

    fun cached(): Schedule? =
        runCatching { ScheduleCodec.decode(cacheFile.readText()) }.getOrNull()

    /** Throws [SessionExpiredException] when the user needs to sign in again. */
    fun refresh(today: LocalDate = LocalDate.now()): Schedule {
        // Last week (for "what did I work") through about five weeks ahead (UKG posts a few weeks out).
        val schedule = client.fetchSchedule(today.minusDays(7), today.plusDays(41))
        cacheFile.writeText(ScheduleCodec.encode(schedule))
        return schedule
    }
}
