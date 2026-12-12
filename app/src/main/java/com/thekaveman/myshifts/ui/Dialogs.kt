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
import java.util.Locale
import java.time.DayOfWeek
import com.thekaveman.myshifts.data.PostReminder
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.thekaveman.myshifts.calendar.DeviceCalendar
import com.thekaveman.myshifts.data.EventTitle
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

/**
 * Pick any number of calendars to export into. Unchecking one that was exported to removes the
 * shifts this app added there (said in the dialog, since it happens on Save).
 */
@Composable
fun CalendarPickerDialog(
    calendars: List<DeviceCalendar>,
    selectedIds: Set<Long>,
    onSave: (List<DeviceCalendar>) -> Unit,
    onDismiss: () -> Unit,
) {
    var checked by remember { mutableStateOf(selectedIds.filter { id -> calendars.any { it.id == id } }.toSet()) }
    val dropping = selectedIds.any { it !in checked && calendars.any { c -> c.id == it } }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                enabled = checked.isNotEmpty(),
                onClick = { onSave(calendars.filter { it.id in checked }) },
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        title = { Text("Export shifts to") },
        text = {
            Column {
                Text(
                    "Choose one or more calendars. Each one is kept in sync.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LazyColumn(Modifier.weight(1f, fill = false).padding(top = 8.dp)) {
                    items(calendars, key = { it.id }) { cal ->
                        val on = cal.id in checked
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .toggleable(value = on, role = Role.Checkbox) {
                                    checked = if (it) checked + cal.id else checked - cal.id
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = on, onCheckedChange = null)
                            Column(Modifier.padding(start = 12.dp)) {
                                Text(cal.name)
                                if (cal.account.isNotEmpty() && cal.account != cal.name) {
                                    Text(cal.account, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
                if (dropping) {
                    Text(
                        "Shifts this app added to unchecked calendars will be removed.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        },
    )
}


