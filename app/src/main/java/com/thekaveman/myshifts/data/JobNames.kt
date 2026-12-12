package com.thekaveman.myshifts.data

import android.content.Context

/**
 * Friendly names for UKG job codes ("STOCKER" -> "Stocking"). The cache keeps the codes; names are
 * applied when a schedule is shown, so renaming never loses the original and works offline.
 */
object JobNames {
    /** Only real renames: trimmed, non-blank, and different from the code. */
    fun clean(names: Map<String, String>): Map<String, String> = names
        .mapValues { (_, name) -> EventTitle.cleanName(name) }
        .filter { (code, name) -> name.isNotEmpty() && name != code }

    /** [schedule] with each shift's job shown by its friendly name. */
    fun apply(schedule: Schedule, names: Map<String, String>): Schedule =
        if (names.isEmpty()) schedule
        else schedule.copy(shifts = schedule.shifts.map { s -> names[s.job]?.let { s.copy(job = it) } ?: s })

    /** Job codes to offer for renaming: those in [schedule] (in order), then ones renamed before. */
    fun codes(schedule: Schedule?, names: Map<String, String>): List<String> =
        (schedule?.shifts.orEmpty().map { it.job } + names.keys).filter { it.isNotBlank() }.distinct()

    /** The saved schedule with friendly job names, for the widget. */
    fun cachedSchedule(context: Context): Schedule? =
        ScheduleRepository.cached(context)?.let { apply(it, Settings(context).jobNames) }
}
