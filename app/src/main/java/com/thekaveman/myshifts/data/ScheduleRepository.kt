package com.thekaveman.myshifts.data

import android.content.Context
import com.thekaveman.myshifts.BuildConfig
import java.io.File
import java.time.LocalDate

/** Downloads the schedule and keeps the last good copy on disk so it opens instantly and works offline. */
class ScheduleRepository(context: Context, private val client: KronosClient) {
    private val cacheFile = File(context.filesDir, "schedule.json")
    private var demoRefreshes = 0

    fun cached(): Schedule? =
        runCatching { ScheduleCodec.decode(cacheFile.readText()) }.getOrNull()

    /** Throws [SessionExpiredException] when the user needs to sign in again. */
    fun refresh(today: LocalDate = LocalDate.now()): Schedule {
        val schedule = if (BuildConfig.DEMO) {
            Thread.sleep(700) // Look like a network request, so the progress bar shows.
            DemoData.schedule(today, demoRefreshes++)
        } else {
            // Last week (for "what did I work") through about five weeks ahead (UKG posts a few weeks out).
            client.fetchSchedule(today.minusDays(7), today.plusDays(41))
        }
        cacheFile.writeText(ScheduleCodec.encode(schedule))
        return schedule
    }
}
