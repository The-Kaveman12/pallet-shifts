package com.thekaveman.myshifts.data

import org.json.JSONObject
import java.util.SortedMap
import java.util.TreeMap
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToLong

/** Standard deduction and the top of each bracket but the last, for one filing status. */
data class FilingBrackets(val standardDeduction: Double, val bracketTops: List<Double>)

/**
 * One year's federal withholding figures, from a JSON file in assets/tax/ (bundled) or the same file
 * downloaded from the repo. [estimatedFrom] is set when the year had no official table yet and this one
 * was projected forward from an older year for inflation.
 */
data class TaxTable(
    val year: Int,
    val source: String,
    val socialSecurity: Double,
    val medicare: Double,
    /** Marginal rates, lowest first; [FilingBrackets.bracketTops] has one fewer entry. */
    val rates: List<Double>,
    val filing: Map<FilingStatus, FilingBrackets>,
    val estimatedFrom: Int? = null,
) {
    /** Federal income tax on a year's wages, by the percentage method for a W-4 with no adjustments. */
    fun federalAnnual(annualGross: Double, status: FilingStatus): Double {
        val b = filing.getValue(status)
        var taxable = max(0.0, annualGross - b.standardDeduction)
        var tax = 0.0
        var floor = 0.0
        for ((i, rate) in rates.withIndex()) {
            val top = b.bracketTops.getOrElse(i) { Double.MAX_VALUE }
            val inBracket = min(taxable, top - floor)
            if (inBracket <= 0) break
            tax += inBracket * rate
            taxable -= inBracket
            floor = top
        }
        return tax
    }

    /**
     * This table carried forward to [toYear]: deductions and brackets grown by [inflation] a year and
     * rounded to $50 like the IRS does; rates unchanged. Used until that year's official table exists.
     */
    fun projectedTo(toYear: Int, inflation: Double = DEFAULT_INFLATION): TaxTable {
        if (toYear <= year) return this
        val factor = (1 + inflation).pow(toYear - year)
        fun grow(x: Double) = ((x * factor) / 50).roundToLong() * 50.0
        return copy(
            year = toYear,
            filing = filing.mapValues { (_, b) -> FilingBrackets(grow(b.standardDeduction), b.bracketTops.map(::grow)) },
            estimatedFrom = estimatedFrom ?: year,
        )
    }

    companion object {
        const val SCHEMA = 1

        /** Typical yearly growth of the brackets (they're indexed to inflation). */
        const val DEFAULT_INFLATION = 0.027

        /** Parses and checks a table file; throws IllegalArgumentException if anything looks wrong. */
        fun parse(text: String): TaxTable {
            val o = try {
                JSONObject(text)
            } catch (e: Exception) {
                throw IllegalArgumentException("not JSON", e)
            }
            require(o.optInt("schema") == SCHEMA) { "unknown schema" }
            val year = o.getInt("year")
            require(year in 2020..2100) { "year out of range" }
            val ss = o.getDouble("socialSecurity")
            val medicare = o.getDouble("medicare")
            require(ss in 0.0..0.2 && medicare in 0.0..0.1) { "payroll tax rate out of range" }
            val ratesJson = o.getJSONArray("rates")
            val rates = (0 until ratesJson.length()).map { ratesJson.getDouble(it) }
            require(rates.isNotEmpty() && rates.all { it in 0.0..0.6 } && rates.zipWithNext().all { (a, b) -> a < b }) {
                "rates must rise and stay under 60%"
            }
            val filingJson = o.getJSONObject("filing")
            val filing = FilingStatus.entries.associateWith { status ->
                val f = filingJson.getJSONObject(status.name)
                val ded = f.getDouble("standardDeduction")
                val topsJson = f.getJSONArray("bracketTops")
                val tops = (0 until topsJson.length()).map { topsJson.getDouble(it) }
                require(ded in 0.0..200_000.0) { "${status.name}: standard deduction out of range" }
                require(tops.size == rates.size - 1) { "${status.name}: need one bracket top per rate but the last" }
                require(tops.first() > 0 && tops.zipWithNext().all { (a, b) -> a < b }) { "${status.name}: brackets must rise" }
                FilingBrackets(ded, tops)
            }
            return TaxTable(year, o.optString("source"), ss, medicare, rates, filing)
        }
    }
}

/** All known tables; picks the right one for a year, projecting forward when that year has none yet. */
class TaxTables(tables: Collection<TaxTable>) {
    private val byYear: SortedMap<Int, TaxTable> = TreeMap(tables.associateBy { it.year })

    init {
        require(byYear.isNotEmpty()) { "no tax tables" }
    }

    val years: Set<Int> get() = byYear.keys

    fun has(year: Int) = year in byYear

    fun forYear(year: Int): TaxTable {
        byYear[year]?.let { return it }
        val older = byYear.headMap(year)
        // Before the oldest table (shouldn't happen for schedules): the oldest is the best we have.
        return if (older.isEmpty()) byYear.getValue(byYear.firstKey())
        else older.getValue(older.lastKey()).projectedTo(year)
    }
}
