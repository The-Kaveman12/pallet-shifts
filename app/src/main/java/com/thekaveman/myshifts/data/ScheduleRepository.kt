package com.thekaveman.myshifts.data

import android.content.Context
import com.thekaveman.myshifts.BuildConfig
import java.io.File
import java.time.LocalDate

/** Downloads the schedule and keeps the last good copy on disk so it opens instantly and works offline. */
class ScheduleRepository(context: Context, private val client: KronosClient) {
    private val cacheFile = cacheFile(context)
    private val history = WeekHistory(File(context.filesDir, "history.json"))
    private var demoRefreshes = 0

    fun cached(): Schedule? = readCache(cacheFile)

    companion object {
        private fun cacheFile(context: Context) = File(context.filesDir, "schedule.json")
        private fun readCache(f: File): Schedule? = runCatching { ScheduleCodec.decode(f.readText()) }.getOrNull()

        /** The last saved schedule, for readers without a network client (the home-screen widget). */
        fun cached(context: Context): Schedule? = readCache(cacheFile(context))
    }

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

    /** A past week as last saved on this phone, or null if it was never opened. */
    fun savedWeek(weekStart: LocalDate): Schedule? = history.get(weekStart)

    /**
     * Downloads one past week (Monday [weekStart] to Sunday) and saves it for offline viewing.
     * Throws [SessionExpiredException] when the user needs to sign in again.
     */
    fun fetchWeek(weekStart: LocalDate): Schedule {
        val end = weekStart.plusDays(6)
        val week = if (BuildConfig.DEMO) {
            Thread.sleep(500)
            DemoData.range(weekStart, end)
        } else {
            client.fetchSchedule(weekStart, end)
        }
        // Saving is a convenience: a full disk mustn't hide the week that was just downloaded.
        runCatching { history.put(weekStart, week) }
        return week
    }
}
