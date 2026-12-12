package com.thekaveman.myshifts.ui

import android.content.Intent
import android.text.format.DateFormat
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Summarize
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Today
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.thekaveman.myshifts.BuildConfig
import com.thekaveman.myshifts.data.PostReminder
import com.thekaveman.myshifts.data.ReminderSettings
import com.thekaveman.myshifts.notify.PostReminderReceiver
import com.thekaveman.myshifts.widget.NextShiftWidget
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/**
 * Full-screen settings, grouped like the system Settings app: Calendar, Schedule, Pay and App.
 * Every change applies at once, so there's only a back arrow.
 */
@Composable
fun SettingsScreen(
    state: UiState,
    onReminderChange: (ReminderSettings) -> Unit,
    onEditNames: () -> Unit,
    onChangeCalendar: () -> Unit,
    onStopExport: () -> Unit,
    onSignOut: () -> Unit,
    onCheckForUpdatesChange: (Boolean) -> Unit,
    onShowPeriodTotalChange: (Boolean) -> Unit,
    onPostReminderChange: (PostReminder?) -> Unit,
    onPayEnabledChange: (Boolean) -> Unit,
    onEditPay: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val r = state.reminder
    val exporting = state.calendarIds.isNotEmpty()
    var confirmStop by remember { mutableStateOf(false) }
    var confirmSignOut by remember { mutableStateOf(false) }
    var pickTime by remember { mutableStateOf<TimeTarget?>(null) }
    // Rechecked on return from the system's notification settings.
    var canNotify by remember { mutableStateOf(PostReminderReceiver.canNotify(context)) }
    LifecycleResumeEffect(Unit) {
        canNotify = PostReminderReceiver.canNotify(context)
        onPauseOrDispose {}
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.safeDrawingPadding()) {
                Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismiss) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                    Text("Settings", style = MaterialTheme.typography.titleLarge)
                }
                Column(
                    Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Group("Calendar") {
                        Item(
                            Icons.Default.CalendarMonth,
                            "Export shifts to",
                            when {
                                !exporting -> "Not exporting. Tap to choose calendars"
                                state.calendarNames.isNotEmpty() -> state.calendarNames.joinToString(", ")
                                else -> "Your chosen calendars"
                            },
                            onClick = onChangeCalendar,
                        )
                        Item(Icons.Default.Alarm, "Event reminder", r.describe()) {
                            Stepper(
                                value = r.daysBefore,
                                range = 0..7,
                                label = when (r.daysBefore) {
                                    0 -> "Same day"
                                    1 -> "1 day"
                                    else -> "${r.daysBefore} days"
                                },
                                onChange = { onReminderChange(r.copy(daysBefore = it)) },
                            )
                        }
                        Item(Icons.Default.AccessTime, "Reminder time", timeText(r.time), onClick = { pickTime = TimeTarget.EVENT })
                        val sampleJob = state.schedule?.shifts?.firstOrNull()?.job ?: "STOCKER"
                        Item(
                            Icons.Default.EditNote,
                            "Event and job names",
                            "Events look like “${state.eventTitle.format(sampleJob)}”",
                            onClick = onEditNames,
                        )
                        if (exporting) {
                            Item(
                                Icons.Default.DeleteSweep,
                                "Stop exporting",
                                "Removes the shifts this app added",
                                danger = true,
                                chevron = false,
                                onClick = { confirmStop = true },
                            )
                        }
                    }

                    Group("Schedule") {
                        SwitchItem(
                            Icons.Default.Summarize,
                            "Show schedule total",
                            "Paid hours for all posted weeks",
                            state.showPeriodTotal,
                            onShowPeriodTotalChange,
                        )
                        val post = state.postReminder
                        SwitchItem(
                            Icons.Default.NotificationsActive,
                            "New schedule reminder",
                            post?.describe() ?: "A weekly nudge to check for new shifts",
                            post != null,
                        ) { onPostReminderChange(if (it) PostReminder.DEFAULT else null) }
                        if (post != null) {
                            if (!canNotify) {
                                Item(
                                    Icons.Default.NotificationsOff,
                                    "Notifications are off",
                                    "Tap to allow them, or the reminder can't show",
                                    indent = true,
                                    danger = true,
                                    onClick = {
                                        context.startActivity(
                                            Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                                .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName),
                                        )
                                    },
                                )
                            }
                            var dayMenu by remember { mutableStateOf(false) }
                            Box {
                                Item(Icons.Default.Today, "Day", dayName(post.day), indent = true, onClick = { dayMenu = true })
                                DropdownMenu(expanded = dayMenu, onDismissRequest = { dayMenu = false }) {
                                    for (day in DayOfWeek.entries) {
                                        DropdownMenuItem(
                                            text = { Text(dayName(day)) },
                                            onClick = { dayMenu = false; onPostReminderChange(post.copy(day = day)) },
                                        )
                                    }
                                }
                            }
                            Item(Icons.Default.AccessTime, "Time", timeText(post.time), indent = true, onClick = { pickTime = TimeTarget.POST })
                        }
                        if (NextShiftWidget.canPin(context)) {
                            Item(Icons.Default.Widgets, "Add widget to home screen", "Shows your next shift", onClick = {
                                if (!NextShiftWidget.requestPin(context)) {
                                    Toast.makeText(context, "Your launcher can't add widgets this way", Toast.LENGTH_SHORT).show()
                                }
                            })
                        }
                    }

                    Group("Pay") {
                        SwitchItem(
                            Icons.Default.Payments,
                            "Pay estimate",
                            "Estimated take-home pay for the posted weeks",
                            state.payEnabled,
                            onPayEnabledChange,
                        )
                        if (state.payEnabled) {
                            val pay = state.pay
                            Item(
                                Icons.Default.Tune,
                                "Pay details",
                                when {
                                    !pay.isSetUp -> "Not set up yet"
                                    pay.detailed -> "${money(pay.hourlyRate ?: 0.0)}/h · detailed taxes"
                                    else -> "${money(pay.hourlyRate ?: 0.0)}/h · ${percentText(pay.taxPercent)} taxes"
                                },
                                indent = true,
                                onClick = onEditPay,
                            )
                        }
                    }

                    Group("App") {
                        SwitchItem(
                            Icons.Default.SystemUpdate,
                            "Check for updates",
                            "New app versions and tax rates",
                            state.checkForUpdates,
                            onCheckForUpdatesChange,
                        )
                        Item(
                            Icons.AutoMirrored.Filled.Logout,
                            "Sign out of UKG",
                            "Your saved schedule stays on this phone",
                            danger = true,
                            chevron = false,
                            onClick = { confirmSignOut = true },
                        )
                    }

                    Text(
                        "Pallet Shifts ${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    )
                    // Clear of the gesture bar when scrolled to the end (a full-screen dialog gets no bottom insets).
                    Spacer(Modifier.height(40.dp))
                }
            }
        }

        if (confirmStop) {
            // Removing every event is easy to tap by mistake, and hard to tell apart from "delete one".
            AlertDialog(
                onDismissRequest = { confirmStop = false },
                title = { Text("Remove all shift events?") },
                text = {
                    Text(
                        "This deletes every shift Pallet Shifts added to " +
                            (state.calendarNames.takeIf { it.isNotEmpty() }?.joinToString(", ") { "\"$it\"" } ?: "your calendars") +
                            " and stops exporting. Events you added yourself are not touched.",
                    )
                },
                confirmButton = { TextButton(onClick = { confirmStop = false; onStopExport() }) { Text("Remove all") } },
                dismissButton = { TextButton(onClick = { confirmStop = false }) { Text("Cancel") } },
            )
        }
        if (confirmSignOut) {
            AlertDialog(
                onDismissRequest = { confirmSignOut = false },
                title = { Text("Sign out of UKG?") },
                text = { Text("You'll need to sign in again to refresh your schedule.") },
                confirmButton = { TextButton(onClick = { confirmSignOut = false; onSignOut() }) { Text("Sign out") } },
                dismissButton = { TextButton(onClick = { confirmSignOut = false }) { Text("Cancel") } },
            )
        }
        pickTime?.let { target ->
            val initial = if (target == TimeTarget.EVENT) r.time else state.postReminder?.time ?: LocalTime.of(18, 0)
            TimePickDialog(
                title = if (target == TimeTarget.EVENT) "Reminder time" else "New schedule reminder",
                initial = initial,
                onPick = { time ->
                    pickTime = null
                    when (target) {
                        TimeTarget.EVENT -> onReminderChange(r.copy(time = time))
                        TimeTarget.POST -> state.postReminder?.let { onPostReminderChange(it.copy(time = time)) }
                    }
                },
                onDismiss = { pickTime = null },
            )
        }
    }
}

private enum class TimeTarget { EVENT, POST }

private fun dayName(day: DayOfWeek) = day.getDisplayName(TextStyle.FULL, Locale.getDefault())

private fun timeText(time: LocalTime) = time.format(DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault()))

private fun percentText(p: Double) = (if (p % 1.0 == 0.0) p.toLong().toString() else p.toString()) + "%"

/** A titled group of rows on one rounded card. */
@Composable
private fun Group(title: String, content: @Composable () -> Unit) {
    Text(
        title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp),
    )
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(vertical = 4.dp)) { content() }
    }
}

/**
 * One settings row: icon, title and a one-line summary. Tappable rows show a chevron unless they
 * act at once; [trailing] replaces the chevron with a control.
 */
@Composable
private fun Item(
    icon: ImageVector,
    title: String,
    summary: String,
    indent: Boolean = false,
    danger: Boolean = false,
    chevron: Boolean = true,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val accent = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(start = if (indent) 32.dp else 16.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = if (indent) MaterialTheme.colorScheme.onSurfaceVariant else accent, modifier = Modifier.size(24.dp))
        Column(Modifier.weight(1f).padding(start = 16.dp, end = 8.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = if (danger) accent else Color.Unspecified)
            Text(summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        when {
            trailing != null -> trailing()
            onClick != null && chevron -> Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SwitchItem(icon: ImageVector, title: String, summary: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
        Column(Modifier.weight(1f).padding(start = 16.dp, end = 8.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

/** − value + with tonal buttons, for small counts. */
@Composable
private fun Stepper(value: Int, range: IntRange, label: String, onChange: (Int) -> Unit) {
    // Navy on a neutral tone, not the accent red (which reads as a warning here).
    val colors = IconButtonDefaults.filledTonalIconButtonColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        contentColor = MaterialTheme.colorScheme.primary,
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
        FilledTonalIconButton(onClick = { onChange(value - 1) }, enabled = value > range.first, colors = colors, modifier = Modifier.size(36.dp)) {
            Icon(Icons.Default.Remove, contentDescription = "Fewer days")
        }
        Text(label, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 6.dp).width(64.dp))
        FilledTonalIconButton(onClick = { onChange(value + 1) }, enabled = value < range.last, colors = colors, modifier = Modifier.size(36.dp)) {
            Icon(Icons.Default.Add, contentDescription = "More days")
        }
    }
}

/** The app's own clock picker, in the app's colors (the platform one ignores the theme). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimePickDialog(title: String, initial: LocalTime, onPick: (LocalTime) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val picker = rememberTimePickerState(initial.hour, initial.minute, DateFormat.is24HourFormat(context))
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            TimePicker(
                state = picker,
                colors = TimePickerDefaults.colors(
                    clockDialColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    periodSelectorSelectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    periodSelectorSelectedContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    periodSelectorBorderColor = MaterialTheme.colorScheme.outline,
                ),
            )
        },
        confirmButton = { TextButton(onClick = { onPick(LocalTime.of(picker.hour, picker.minute)) }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
