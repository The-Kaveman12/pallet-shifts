package com.thekaveman.myshifts.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.thekaveman.myshifts.data.EventTitle
import com.thekaveman.myshifts.data.EventTitle.Style

/**
 * Full-screen page for naming things: how calendar events are titled, and friendly names for the
 * job codes UKG uses. Changes save when leaving (Done or back); nothing is lost by accident.
 */
@Composable
fun NamesScreen(
    title: EventTitle,
    jobNames: Map<String, String>,
    jobCodes: List<String>,
    onDone: (EventTitle, Map<String, String>) -> Unit,
) {
    var style by remember { mutableStateOf(title.style) }
    var label by remember { mutableStateOf(title.label) }
    val names = remember { mutableStateMapOf<String, String>().apply { putAll(jobNames) } }

    fun shown(code: String) = EventTitle.cleanName(names[code].orEmpty()).ifEmpty { code }
    val result = EventTitle.of(label, style)
    val sampleJob = jobCodes.firstOrNull()?.let(::shown) ?: "Stocking"
    val save = { onDone(result, names.toMap()) }

    Dialog(
        onDismissRequest = save,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.safeDrawingPadding().imePadding()) {
                Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = save) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Save and go back") }
                    Text("Names", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    Button(onClick = save, modifier = Modifier.padding(end = 8.dp)) { Text("Done") }
                }
                Column(
                    Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Section(
                        heading = "Calendar event title",
                        note = "How each shift is named in your calendar.",
                    ) {
                        Column(Modifier.selectableGroup()) {
                            for (option in Style.entries) {
                                val preview = EventTitle.of(label, option).format(sampleJob)
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .selectable(selected = style == option, role = Role.RadioButton) { style = option }
                                        .padding(vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    RadioButton(selected = style == option, onClick = null)
                                    Column(Modifier.padding(start = 12.dp)) {
                                        Text(
                                            when (option) {
                                                Style.JOB -> "Job only"
                                                Style.LABEL_AND_JOB -> "Label and job"
                                                Style.LABEL -> "Label only"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Text("“$preview”", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                    }
                                }
                            }
                        }
                        if (style != Style.JOB) {
                            OutlinedTextField(
                                value = label,
                                onValueChange = { if (it.length <= EventTitle.MAX_LENGTH) label = it },
                                label = { Text("Label") },
                                placeholder = { Text(EventTitle.DEFAULT_LABEL) },
                                supportingText = { Text("For example Work, Shift or the store name") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    Section(
                        heading = "Job names",
                        note = "Give the job codes from your schedule a friendlier name. Used in the app, " +
                            "the widget and your calendar. Leave one blank to keep the code.",
                    ) {
                        if (jobCodes.isEmpty()) {
                            Text("Refresh your schedule to see your job codes here.")
                        }
                        jobCodes.forEachIndexed { i, code ->
                            if (i > 0) HorizontalDivider(Modifier.padding(vertical = 4.dp))
                            Text(code, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            OutlinedTextField(
                                value = names[code].orEmpty(),
                                onValueChange = { if (it.length <= EventTitle.MAX_LENGTH) names[code] = it },
                                placeholder = { Text("Same as code") },
                                singleLine = true,
                                trailingIcon = if (names[code].isNullOrEmpty()) null else {
                                    { IconButton(onClick = { names.remove(code) }) { Icon(Icons.Default.Clear, "Use the code") } }
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
}

@Composable
private fun Section(heading: String, note: String, content: @Composable () -> Unit) {
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(heading, style = MaterialTheme.typography.titleMedium)
            Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            content()
        }
    }
}
