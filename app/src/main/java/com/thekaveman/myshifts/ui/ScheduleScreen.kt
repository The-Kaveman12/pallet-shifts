package com.thekaveman.myshifts.ui

import android.content.Context
import android.content.Intent
import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.thekaveman.myshifts.data.Holiday
import com.thekaveman.myshifts.data.NextShift
import com.thekaveman.myshifts.data.Schedule
import com.thekaveman.myshifts.data.Shift
import com.thekaveman.myshifts.data.ShiftSummary
import com.thekaveman.myshifts.data.PayEstimate
import com.thekaveman.myshifts.data.PayCalculator
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.clickable
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters

private val TIME = DateTimeFormatter.ofPattern("h:mm a")
private val WEEKDAY = DateTimeFormatter.ofPattern("EEE")
private val MONTH_DAY = DateTimeFormatter.ofPattern("MMM d")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduleScreen(
    state: UiState,
    onRefresh: () -> Unit,
    onSignIn: () -> Unit,
    onSettings: () -> Unit,
    onExport: () -> Unit,
    onMessageShown: () -> Unit,
    onPaySetup: (detailed: Boolean) -> Unit,
    onPastWeeks: () -> Unit,
) {
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(state.message) {
        state.message?.let {
            snackbar.showSnackbar(it)
            onMessageShown()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { TappableLogo() },
                actions = {
                    state.schedule?.let { s ->
                        IconButton(onClick = { share(context, ShiftSummary.shareFrom(s, LocalDate.now())) }) {
                            Icon(Icons.Default.Share, contentDescription = "Share schedule")
                        }
                    }
                    IconButton(onClick = onRefresh, enabled = !state.loading) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh")
                    }
                    IconButton(onClick = onSettings) { Icon(Icons.Default.Settings, contentDescription = "Settings") }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            if (state.schedule != null) {
                ExtendedFloatingActionButton(
                    onClick = onExport,
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary,
                    icon = { Icon(Icons.Default.CalendarMonth, contentDescription = null) },
                    text = { Text(if (state.calendarIds.isEmpty()) "Export to calendar" else "Sync calendar") },
                )
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (state.signedOut) SignedOutBanner(hasCache = state.schedule != null, onSignIn = onSignIn)

            val schedule = state.schedule
            if (schedule == null) {
                if (!state.loading && !state.signedOut) EmptyState("No schedule yet. Tap refresh.")
            } else {
                ScheduleList(schedule, state, onPaySetup, onPastWeeks)
            }
        }
    }
}

@Composable
private fun SignedOutBanner(hasCache: Boolean, onSignIn: () -> Unit) {
    Card(
        Modifier.fillMaxWidth().padding(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (hasCache) "Signed out of UKG. Showing your saved schedule." else "Sign in to load your schedule.",
                Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.width(8.dp))
            Button(onClick = onSignIn) { Text("Sign in") }
        }
    }
}

@Composable
internal fun EmptyState(text: String) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(text, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
    }
}

/** A row in the list: a week header, or one day (with its shifts and holidays). */
internal sealed interface ListItem {
    data class Week(val start: LocalDate, val hours: Double) : ListItem
    data class Day(val date: LocalDate, val shifts: List<Shift>, val holidays: List<Holiday>) : ListItem
}

@Composable
private fun ScheduleList(
    schedule: Schedule,
    state: UiState,
    onPaySetup: (detailed: Boolean) -> Unit,
    onPastWeeks: () -> Unit,
) {
    var showPay by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val today = LocalDate.now()
    val rows = remember(schedule, today) { buildRows(schedule, today) }
    val next = remember(schedule) { NextShift.find(schedule, LocalDateTime.now()) }
    // UKG's job colors only help when there's more than one job; otherwise use the brand red.
    val useJobColors = remember(schedule) { schedule.shifts.map { it.job }.distinct().size > 1 }
    // Worked out once per schedule or pay change, not on every redraw. Simple mode needs no tax tables.
    val period = remember(schedule, today) { ShiftSummary.period(schedule, today) }
    val estimate = remember(schedule, today, state.payEnabled, state.pay, state.taxTables) {
        if (state.payEnabled) PayCalculator.estimate(schedule, today, state.pay, state.taxTables) else null
    }

    LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
        item {
            val now = System.currentTimeMillis()
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (now - schedule.fetchedAt < DateUtils.MINUTE_IN_MILLIS) "Updated just now"
                    else "Updated " + DateUtils.getRelativeTimeSpanString(
                        schedule.fetchedAt, now, DateUtils.MINUTE_IN_MILLIS,
                    ),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(onClick = onPastWeeks) {
                    Icon(Icons.Default.History, contentDescription = null, Modifier.size(18.dp))
                    Text("Past weeks", Modifier.padding(start = 6.dp))
                }
            }
        }
        if (next != null) item { NextShiftCard(next) }
        if (state.showPeriodTotal || state.payEnabled) {
            period?.let { p ->
                item {
                    PeriodCard(p, state.showPeriodTotal, state.payEnabled, state.pay.isSetUp, estimate, { onPaySetup(false) }) { showPay = true }
                    if (showPay && estimate != null) {
                        PayBreakdownDialog(
                            estimate, state.pay, p,
                            onEdit = { showPay = false; onPaySetup(true) },
                            onDismiss = { showPay = false },
                        )
                    }
                }
            }
        }
        if (rows.isEmpty()) item { EmptyState("No upcoming shifts posted yet.") }
        items(rows, key = { r ->
            when (r) {
                is ListItem.Week -> "w${r.start}"
                is ListItem.Day -> "d${r.date}"
            }
        }) { r ->
            when (r) {
                is ListItem.Week -> WeekHeader(r) { share(context, ShiftSummary.shareWeek(schedule, r.start)) }
                is ListItem.Day -> DayRow(r, isToday = r.date == today, useJobColors = useJobColors)
            }
        }
    }
}

/** The days of one week (Monday [weekStart]) that have shifts or holidays, for the past-weeks page. */
internal fun weekDays(schedule: Schedule, weekStart: LocalDate): List<ListItem.Day> {
    val end = weekStart.plusDays(6)
    fun inWeek(d: LocalDate) = !d.isBefore(weekStart) && !d.isAfter(end)
    val shifts = schedule.shifts.filter { inWeek(it.start.toLocalDate()) }.sortedBy { it.start }.groupBy { it.start.toLocalDate() }
    val holidays = schedule.holidays.filter { inWeek(it.date) }.groupBy { it.date }
    return (shifts.keys + holidays.keys).sorted().map { ListItem.Day(it, shifts[it].orEmpty(), holidays[it].orEmpty()) }
}

private fun buildRows(schedule: Schedule, today: LocalDate): List<ListItem> {
    val shiftsByDay = schedule.shifts.filter { !it.start.toLocalDate().isBefore(today) }
        .groupBy { it.start.toLocalDate() }
    val holidaysByDay = schedule.holidays.filter { !it.date.isBefore(today) }.groupBy { it.date }
    val days = (shiftsByDay.keys + holidaysByDay.keys).sorted()
    val out = mutableListOf<ListItem>()
    var week: LocalDate? = null
    for (d in days) {
        val w = d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        if (w != week) {
            out += ListItem.Week(w, ShiftSummary.weekHours(schedule, w))
            week = w
        }
        out += ListItem.Day(d, shiftsByDay[d].orEmpty(), holidaysByDay[d].orEmpty())
    }
    return out
}

@Composable
private fun NextShiftCard(shift: Shift) {
    val whenText = NextShift.label(shift, LocalDateTime.now())
    Card(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text("Next shift · $whenText", style = MaterialTheme.typography.labelLarge)
            Text(
                "${WEEKDAY.format(shift.start)} ${MONTH_DAY.format(shift.start)}, ${TIME.format(shift.start)} – ${TIME.format(shift.end)}",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )
            Text(shift.job, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun WeekHeader(week: ListItem.Week, onShare: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, top = 8.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            ShiftSummary.weekLabel(week.start),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
        )
        if (week.hours > 0) {
            Text(
                "  ·  " + ShiftSummary.hoursText(week.hours) + " paid",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.weight(1f))
        IconButton(onClick = onShare) {
            Icon(
                Icons.Default.Share,
                contentDescription = "Share this week",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/**
 * The posted weeks at a glance: total paid hours, and estimated take-home pay (or a prompt to set it up).
 * Either half can be turned off in Settings.
 */
@Composable
private fun PeriodCard(
    p: ShiftSummary.Period,
    showTotal: Boolean,
    payEnabled: Boolean,
    paySetUp: Boolean,
    estimate: PayEstimate?,
    onSetUp: () -> Unit,
    onDetails: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(12.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Schedule total", style = MaterialTheme.typography.labelLarge)
                Text(
                    ShiftSummary.periodLabel(p),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (showTotal) {
                Text(ShiftSummary.hoursText(p.hours), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Text(" paid", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        // Set up but no estimate (tax tables still loading): nothing rather than a misleading prompt.
        if (payEnabled && (!paySetUp || estimate != null)) {
            if (showTotal) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            // One line either way: a prompt, or the estimate (tap for the breakdown).
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(onClick = if (estimate == null) onSetUp else onDetails)
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (estimate == null) "Estimate your take-home pay" else "Est. take-home",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (estimate == null) {
                    Text("Set up", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                } else {
                    Text(
                        "≈ " + wholeMoney(estimate.takeHome),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

/** Opens the share sheet with plain text (Messages, email, a notes app...). */
private fun share(context: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    context.startActivity(Intent.createChooser(send, "Share shifts"))
}

@Composable
internal fun DayRow(day: ListItem.Day, isToday: Boolean, useJobColors: Boolean) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
        Column(Modifier.width(52.dp).padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(WEEKDAY.format(day.date), style = MaterialTheme.typography.labelMedium)
            Text(
                day.date.dayOfMonth.toString(),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                color = if (isToday) MaterialTheme.colorScheme.secondary else Color.Unspecified,
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            day.holidays.forEach { h ->
                Row(
                    Modifier.padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        Icons.Default.Flag,
                        contentDescription = null,
                        Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.secondary,
                    )
                    Text(h.name, style = MaterialTheme.typography.bodyMedium)
                }
            }
            day.shifts.forEach { ShiftCard(it, useJobColor = useJobColors) }
        }
    }
}

@Composable
private fun ShiftCard(shift: Shift, useJobColor: Boolean) {
    val parsedColor = remember(shift.color, useJobColor) {
        if (!useJobColor) null
        else shift.color?.let { runCatching { Color(android.graphics.Color.parseColor(it)) }.getOrNull() }
    }
    val jobColor = parsedColor ?: MaterialTheme.colorScheme.secondary
    val timeText = remember(shift) {
        "${TIME.format(shift.start)} – ${TIME.format(shift.end)}  [%.2f]".format(shift.hours)
    }
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.height(IntrinsicSize.Min)) {
            Box(
                Modifier.width(6.dp).fillMaxHeight()
                    .background(jobColor, RoundedCornerShape(topStart = 12.dp, bottomStart = 12.dp))
            )
            Column(Modifier.padding(12.dp)) {
                Text(timeText, style = MaterialTheme.typography.titleMedium)
                Text(shift.job, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
