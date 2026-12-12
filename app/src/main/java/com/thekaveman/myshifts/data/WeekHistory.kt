package com.thekaveman.myshifts.data

import org.json.JSONObject
import java.io.File
import java.time.LocalDate

/**
 * Past weeks the user has opened, saved on the phone so they show instantly and offline. One
 * [Schedule] per week (Monday start); only the most recent [KEEP] weeks are kept.
 */
class WeekHistory(private val file: File) {
    @Synchronized
    fun get(weekStart: LocalDate): Schedule? =
        read().optString(weekStart.toString()).takeIf { it.isNotEmpty() }
            ?.let { runCatching { ScheduleCodec.decode(it) }.getOrNull() }

    @Synchronized
    fun put(weekStart: LocalDate, week: Schedule) {
        val all = read()
        all.put(weekStart.toString(), ScheduleCodec.encode(week))
        val keys = all.keys().asSequence().toList().sortedDescending()
        keys.drop(KEEP).forEach { all.remove(it) }
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(all.toString())
        if (!tmp.renameTo(file)) {
            file.delete()
            tmp.renameTo(file)
        }
    }

    private fun read(): JSONObject =
        if (!file.exists()) JSONObject() else runCatching { JSONObject(file.readText()) }.getOrElse { JSONObject() }

    companion object {
        const val KEEP = 26
    }
}
