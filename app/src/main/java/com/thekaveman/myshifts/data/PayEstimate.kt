package com.thekaveman.myshifts.data

import java.time.LocalDate
import kotlin.math.max
import kotlin.math.min

enum class FilingStatus(val label: String) {
    SINGLE("Single"),
    MARRIED("Married filing jointly"),
    HEAD("Head of household"),
}

/** What the user entered for the pay estimate. Stored only on the phone. */
data class PaySettings(
    val hourlyRate: Double? = null,
    /** Simple mode: everything taken out, as one percentage of gross. */
    val taxPercent: Double = DEFAULT_TAX_PERCENT,
    /** Detailed mode: federal brackets, Social Security, Medicare, state and other, instead of [taxPercent]. */
    val detailed: Boolean = false,
    val filing: FilingStatus = FilingStatus.SINGLE,
    /** State (and local) income tax as a flat percentage of gross; 0 where there is none. */
    val stateTaxPercent: Double = 0.0,
    /** Anything else taken out, as a percentage of gross: 401(k), insurance, dues. */
    val otherPercent: Double = 0.0,
) {
    val isSetUp: Boolean get() = (hourlyRate ?: 0.0) > 0.0

    companion object {
        /** A typical total for federal, state, Social Security and Medicare on hourly pay. */
        const val DEFAULT_TAX_PERCENT = 20.0
    }
}

data class PayEstimate(
    val regularHours: Double,
    val overtimeHours: Double,
    val gross: Double,
    val federal: Double,
    val socialSecurity: Double,
    val medicare: Double,
    val state: Double,
    val other: Double,
    /** Simple mode's one deduction ([PaySettings.taxPercent] of gross); 0 in detailed mode. */
    val flatTax: Double,
    /** Detailed mode: the tables used, one per calendar year the weeks fall in (projected ones say so). */
    val taxTables: List<TaxTable>,
) {
    val takeHome: Double get() = gross - federal - socialSecurity - medicare - state - other - flatTax
}

/**
 * A rough take-home estimate for the posted weeks. Weekly: paid hours over 40 are overtime at 1.5x.
 * Simple mode takes one flat percentage off the gross. Detailed mode:
 * federal income tax follows the IRS percentage method for a W-4 with no adjustments (weekly pay
 * annualized, standard deduction, brackets), using the [TaxTable] for the year each week is paid in;
 * Social Security and Medicare at that table's employee rates; state and other deductions as the flat
 * percentages entered. Real paychecks differ (W-4 choices, premiums, benefits, pay-period boundaries).
 */
object PayCalculator {
    private const val OVERTIME_AFTER = 40.0
    const val OVERTIME_RATE = 1.5

    fun estimate(schedule: Schedule, today: LocalDate, pay: PaySettings, tables: TaxTables?): PayEstimate? {
        val rate = pay.hourlyRate?.takeIf { it > 0 } ?: return null
        if (pay.detailed && tables == null) return null
        val weeks = ShiftSummary.upcomingWeeks(schedule, today)
        if (weeks.isEmpty()) return null
        var regular = 0.0
        var overtime = 0.0
        var gross = 0.0
        var federal = 0.0
        var socialSecurity = 0.0
        var medicare = 0.0
        val used = linkedMapOf<Int, TaxTable>()
        for (week in weeks) {
            val hours = ShiftSummary.weekHours(schedule, week)
            val reg = min(hours, OVERTIME_AFTER)
            val ot = max(0.0, hours - OVERTIME_AFTER)
            val weekGross = rate * (reg + ot * OVERTIME_RATE)
            regular += reg
            overtime += ot
            gross += weekGross
            if (!pay.detailed || tables == null) continue
            // Paid after the week ends, so a week spanning New Year's uses the new year's table.
            val year = week.plusDays(6).year
            val table = used.getOrPut(year) { tables.forYear(year) }
            federal += table.federalAnnual(weekGross * 52, pay.filing) / 52
            socialSecurity += weekGross * table.socialSecurity
            medicare += weekGross * table.medicare
        }
        return PayEstimate(
            regularHours = regular,
            overtimeHours = overtime,
            gross = gross,
            federal = federal,
            socialSecurity = socialSecurity,
            medicare = medicare,
            state = if (pay.detailed) gross * pay.stateTaxPercent / 100 else 0.0,
            other = if (pay.detailed) gross * pay.otherPercent / 100 else 0.0,
            flatTax = if (pay.detailed) 0.0 else gross * pay.taxPercent / 100,
            taxTables = used.values.toList(),
        )
    }
}
