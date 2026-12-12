package com.thekaveman.myshifts.ui

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.thekaveman.myshifts.data.ShiftSummary
import java.time.LocalDate

/**
 * Past schedules, one week at a time: last week first, back up to [MAX_WEEKS_BACK] weeks.
 * Shows the copy saved on the phone at once and a fresh one when it arrives.
 */
@Composable
fun PastWeeksScreen(
    week: PastWeek,
    signedOut: Boolean,
    onWeek: (LocalDate) -> Unit,
    onSignIn: () -> Unit,
    onClose: () -> Unit,
) {
    val thisWeek = ShiftSummary.weekStart(LocalDate.now())
    val newest = thisWeek.minusWeeks(1)
    val oldest = thisWeek.minusWeeks(MAX_WEEKS_BACK.toLong())
    val schedule = week.schedule
    val days = remember(schedule, week.weekStart) { schedule?.let { weekDays(it, week.weekStart) }.orEmpty() }
    val useJobColors = remember(schedule) { schedule?.shifts?.map { it.job }?.distinct()?.size?.let { it > 1 } ?: false }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.safeDrawingPadding()) {
                Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                    Text("Past weeks", style = MaterialTheme.typography.titleLarge)
                }

                // Week switcher: older on the left, newer on the right.
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                ) {
                    Row(Modifier.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { onWeek(week.weekStart.minusWeeks(1)) }, enabled = week.weekStart > oldest) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Earlier week")
                        }
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                ShiftSummary.weekLabel(week.weekStart),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                when {
                                    schedule != null -> ShiftSummary.hoursText(ShiftSummary.weekHours(schedule, week.weekStart)) + " paid"
                                    week.loading -> "Loading…"
                                    else -> "Not saved on this phone"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { onWeek(week.weekStart.plusWeeks(1)) }, enabled = week.weekStart < newest) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Later week")
                        }
                    }
                }
                if (week.loading) {
                    LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp))
                }

                LazyColumn(contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp)) {
                    week.problem?.let { problem ->
                        item {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    if (schedule != null) "$problem. Showing the copy saved on this phone." else "$problem.",
                                    Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (signedOut) TextButton(onClick = onSignIn) { Text("Sign in") }
                            }
                        }
                    }
                    when {
                        schedule == null -> {}
                        days.isEmpty() -> item { EmptyState("No shifts this week.") }
                        else -> items(days, key = { it.date.toString() }) { day ->
                            DayRow(day, isToday = false, useJobColors = useJobColors)
                        }
                    }
                    if (schedule != null && !week.loading) {
                        item {
                            Text(
                                "Saved on this phone · updated " + run {
                                    val now = System.currentTimeMillis()
                                    if (now - schedule.fetchedAt < DateUtils.MINUTE_IN_MILLIS) "just now"
                                    else DateUtils.getRelativeTimeSpanString(schedule.fetchedAt, now, DateUtils.MINUTE_IN_MILLIS)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** How far back the page goes. UKG keeps older schedules, but a year covers every real question. */
const val MAX_WEEKS_BACK = 52
