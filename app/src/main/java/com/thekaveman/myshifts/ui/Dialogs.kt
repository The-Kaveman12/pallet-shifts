package com.thekaveman.myshifts.ui

import android.app.TimePickerDialog
import android.text.format.DateFormat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import android.widget.Toast
import com.thekaveman.myshifts.BuildConfig
import com.thekaveman.myshifts.widget.NextShiftWidget
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.thekaveman.myshifts.calendar.DeviceCalendar
import com.thekaveman.myshifts.data.ReminderSettings
import java.time.LocalTime
import java.time.format.DateTimeFormatter

fun ReminderSettings.describe(): String {
    val t = DateTimeFormatter.ofPattern("h:mm a").format(time)
    return when (daysBefore) {
        0 -> "Same day at $t"
        1 -> "1 day before at $t"
        else -> "$daysBefore days before at $t"
    }
}

@Composable
fun SettingsDialog(
    state: UiState,
    onReminderChange: (ReminderSettings) -> Unit,
    onChangeCalendar: () -> Unit,
    onStopExport: () -> Unit,
    onSignOut: () -> Unit,
    onCheckForUpdatesChange: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val r = state.reminder
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
        title = { Text("Settings") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Calendar reminder", style = MaterialTheme.typography.titleSmall)
                Text(r.describe())
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { onReminderChange(r.copy(daysBefore = r.daysBefore - 1)) },
                        enabled = r.daysBefore > 0,
                    ) { Text("−") }
                    Text("${r.daysBefore} day(s)")
                    OutlinedButton(
                        onClick = { onReminderChange(r.copy(daysBefore = r.daysBefore + 1)) },
                        enabled = r.daysBefore < 7,
                    ) { Text("+") }
                }
                OutlinedButton(onClick = {
                    TimePickerDialog(
                        context,
                        { _, h, m -> onReminderChange(r.copy(time = LocalTime.of(h, m))) },
                        r.time.hour, r.time.minute, DateFormat.is24HourFormat(context),
                    ).show()
                }) { Text("Change time") }

                HorizontalDivider()
                Text("Export calendar", style = MaterialTheme.typography.titleSmall)
                Text(
                    when {
                        state.calendarId == null -> "Not exporting"
                        state.calendarName != null -> "${state.calendarName} (kept in sync on every refresh)"
                        else -> "Exporting (kept in sync on every refresh)"
                    }
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onChangeCalendar) {
                        Text(if (state.calendarId == null) "Choose" else "Change")
                    }
                    if (state.calendarId != null) {
                        OutlinedButton(onClick = onStopExport) { Text("Stop & remove") }
                    }
                }

                if (NextShiftWidget.canPin(context)) {
                    HorizontalDivider()
                    Text("Home screen widget", style = MaterialTheme.typography.titleSmall)
                    Text("Shows your next saved shift", style = MaterialTheme.typography.bodySmall)
                    OutlinedButton(onClick = {
                        if (!NextShiftWidget.requestPin(context)) {
                            Toast.makeText(context, "Your launcher can't add widgets this way", Toast.LENGTH_SHORT).show()
                        }
                    }) { Text("Add to home screen") }
                }

                HorizontalDivider()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Check for updates", style = MaterialTheme.typography.titleSmall)
                        Text("Asks GitHub for a newer version on launch", style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(checked = state.checkForUpdates, onCheckedChange = onCheckForUpdatesChange)
                }

                HorizontalDivider()
                TextButton(onClick = onSignOut) { Text("Sign out of UKG") }
                Text(
                    "Version ${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
    )
}

@Composable
fun UpdateDialog(version: String, onDownload: () -> Unit, onLater: () -> Unit) {
    AlertDialog(
        onDismissRequest = onLater,
        confirmButton = { TextButton(onClick = onDownload) { Text("Download") } },
        dismissButton = { TextButton(onClick = onLater) { Text("Later") } },
        title = { Text("Update available") },
        text = {
            Text(
                "Pallet Shifts $version is out (you have ${BuildConfig.VERSION_NAME}). " +
                    "Download the APK from GitHub and open it to install over this version. " +
                    "Your sign-in, settings and calendar export are kept."
            )
        },
    )
}

@Composable
fun CalendarPickerDialog(
    calendars: List<DeviceCalendar>,
    selectedId: Long?,
    onPick: (DeviceCalendar) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        title = { Text("Export shifts to") },
        text = {
            LazyColumn {
                items(calendars, key = { it.id }) { cal ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onPick(cal) }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = cal.id == selectedId, onClick = { onPick(cal) })
                        Column {
                            Text(cal.name)
                            if (cal.account.isNotEmpty() && cal.account != cal.name) {
                                Text(cal.account, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        },
    )
}
