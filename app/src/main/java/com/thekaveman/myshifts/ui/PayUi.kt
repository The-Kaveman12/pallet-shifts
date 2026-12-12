package com.thekaveman.myshifts.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.thekaveman.myshifts.data.FilingStatus
import com.thekaveman.myshifts.data.PayCalculator
import com.thekaveman.myshifts.data.PayEstimate
import com.thekaveman.myshifts.data.PaySettings
import com.thekaveman.myshifts.data.ShiftSummary
import java.text.NumberFormat
import java.util.Locale

private val CURRENCY: NumberFormat = NumberFormat.getCurrencyInstance(Locale.US)
private val WHOLE_CURRENCY: NumberFormat = NumberFormat.getCurrencyInstance(Locale.US).apply { maximumFractionDigits = 0 }

fun money(amount: Double): String = CURRENCY.format(amount)

/** "$3,646": for the card, where cents would be false precision. */
fun wholeMoney(amount: Double): String = WHOLE_CURRENCY.format(amount)

/** "18.5" -> 18.5; also accepts "$18.50", "18,50" and blanks (null). */
private fun parseNumber(text: String): Double? =
    text.replace("$", "").replace("%", "").replace(',', '.').trim().toDoubleOrNull()

private fun shown(n: Double) = if (n == 0.0) "" else if (n % 1.0 == 0.0) n.toLong().toString() else n.toString()

/** 0.0145 -> "1.45%". */
private fun percent(rate: Double): String = shown(Math.round(rate * 10_000) / 100.0) + "%"

/**
 * Hourly rate and how much to take out. Simple: one percentage. [showDetailed] (from Settings) also
 * offers the detailed estimate: filing status, state tax and other deductions instead of the percentage.
 */
@Composable
fun PaySetupDialog(current: PaySettings, showDetailed: Boolean, onSave: (PaySettings) -> Unit, onDismiss: () -> Unit) {
    var rate by remember { mutableStateOf(current.hourlyRate?.let(::shown).orEmpty()) }
    var tax by remember { mutableStateOf(shown(current.taxPercent)) }
    var detailed by remember { mutableStateOf(current.detailed) }
    var filing by remember { mutableStateOf(current.filing) }
    var state by remember { mutableStateOf(shown(current.stateTaxPercent)) }
    var other by remember { mutableStateOf(shown(current.otherPercent)) }

    val rateValue = parseNumber(rate)?.takeIf { it > 0 && it < 1000 }
    val taxValue = if (tax.isBlank()) 0.0 else parseNumber(tax)?.takeIf { it in 0.0..60.0 }
    val stateValue = if (state.isBlank()) 0.0 else parseNumber(state)?.takeIf { it in 0.0..20.0 }
    val otherValue = if (other.isBlank()) 0.0 else parseNumber(other)?.takeIf { it in 0.0..60.0 }
    val valid = rateValue != null && if (detailed) stateValue != null && otherValue != null else taxValue != null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pay estimate") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Estimates your take-home pay for the posted weeks. What you enter stays on this phone.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                NumberField(rate, { rate = it.take(8) }, "Hourly rate", prefix = "$", isError = rate.isNotBlank() && rateValue == null)
                if (!detailed) {
                    NumberField(
                        tax, { tax = it.take(5) }, "Taxes & deductions", suffix = "%", isError = taxValue == null,
                        supporting = "All taxes together. Around 20% is typical.",
                    )
                }
                if (showDetailed || detailed) {
                    HorizontalDivider()
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .toggleable(value = detailed, role = Role.Switch) { detailed = it },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Detailed taxes", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Figure federal tax by bracket, plus your state rate",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(checked = detailed, onCheckedChange = null)
                    }
                }
                if (detailed) {
                    Text("Tax filing status", style = MaterialTheme.typography.labelLarge)
                    Column(Modifier.selectableGroup()) {
                        for (option in FilingStatus.entries) {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .selectable(selected = filing == option, role = Role.RadioButton) { filing = option }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(selected = filing == option, onClick = null)
                                Text(option.label, Modifier.padding(start = 12.dp))
                            }
                        }
                    }
                    NumberField(
                        state, { state = it.take(6) }, "State income tax", suffix = "%", isError = stateValue == null,
                        supporting = "Leave blank if your state has none",
                    )
                    NumberField(
                        other, { other = it.take(6) }, "Other deductions", suffix = "%", isError = otherValue == null,
                        supporting = "401(k), insurance, dues… (optional)",
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = valid,
                onClick = {
                    onSave(
                        current.copy(
                            hourlyRate = rateValue,
                            taxPercent = if (detailed) current.taxPercent else taxValue ?: 0.0,
                            detailed = detailed,
                            filing = filing,
                            stateTaxPercent = if (detailed) stateValue ?: 0.0 else current.stateTaxPercent,
                            otherPercent = if (detailed) otherValue ?: 0.0 else current.otherPercent,
                        ),
                    )
                },
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun NumberField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    prefix: String? = null,
    suffix: String? = null,
    supporting: String? = null,
    isError: Boolean = false,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        prefix = prefix?.let { { Text(it) } },
        suffix = suffix?.let { { Text(it) } },
        placeholder = if (suffix == "%") ({ Text("0") }) else null,
        supportingText = supporting?.let { { Text(it) } },
        isError = isError,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
}

/** Where the estimate comes from, line by line. */
@Composable
fun PayBreakdownDialog(
    estimate: PayEstimate,
    pay: PaySettings,
    period: ShiftSummary.Period,
    onEdit: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Estimated pay") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(ShiftSummary.periodLabel(period), color = MaterialTheme.colorScheme.onSurfaceVariant)
                val rate = pay.hourlyRate ?: 0.0
                Line("${ShiftSummary.hoursText(estimate.regularHours)} × ${money(rate)}", estimate.regularHours * rate)
                if (estimate.overtimeHours > 0) {
                    val otRate = rate * PayCalculator.OVERTIME_RATE
                    Line("${ShiftSummary.hoursText(estimate.overtimeHours)} overtime × ${money(otRate)}", estimate.overtimeHours * otRate)
                }
                Line("Before taxes", estimate.gross, bold = true)
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                if (!pay.detailed) {
                    Line("Taxes & deductions (${shown(pay.taxPercent).ifEmpty { "0" }}%)", -estimate.flatTax)
                } else {
                    val table = estimate.taxTables.first()
                    Line("Federal income tax", -estimate.federal)
                    Line("Social Security (${percent(table.socialSecurity)})", -estimate.socialSecurity)
                    Line("Medicare (${percent(table.medicare)})", -estimate.medicare)
                    if (estimate.state > 0) Line("State tax (${shown(pay.stateTaxPercent)}%)", -estimate.state)
                    if (estimate.other > 0) Line("Other (${shown(pay.otherPercent)}%)", -estimate.other)
                }
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                Line("Take-home", estimate.takeHome, bold = true)
                Text(
                    if (!pay.detailed) {
                        "A rough estimate, with overtime over 40 hours a week at 1.5×. For a closer one, turn on " +
                            "detailed taxes in Settings."
                    } else {
                        estimate.taxTables.joinToString(" ") { t ->
                            if (t.estimatedFrom == null) "Uses the ${t.year} federal tax rates."
                            else "${t.year} rates aren't out yet, so ${t.estimatedFrom}'s are adjusted for inflation."
                        } + " A rough estimate for a standard W-4, with overtime over 40 hours a week at 1.5×."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        dismissButton = { TextButton(onClick = onEdit) { Text("Edit") } },
    )
}

@Composable
private fun Line(label: String, amount: Double, bold: Boolean = false) {
    val weight = if (bold) FontWeight.SemiBold else FontWeight.Normal
    Row(Modifier.fillMaxWidth()) {
        Text(label, Modifier.weight(1f), fontWeight = weight)
        Text(if (amount < 0) "−" + money(-amount) else money(amount), fontWeight = weight)
    }
}
