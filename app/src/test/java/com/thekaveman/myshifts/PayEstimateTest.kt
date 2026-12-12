package com.thekaveman.myshifts

import com.thekaveman.myshifts.data.FilingStatus
import com.thekaveman.myshifts.data.PayCalculator
import com.thekaveman.myshifts.data.PaySettings
import com.thekaveman.myshifts.data.Schedule
import com.thekaveman.myshifts.data.Shift
import com.thekaveman.myshifts.data.TaxTable
import com.thekaveman.myshifts.data.TaxTables
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.time.LocalDate

class PayEstimateTest {
    private val assetDir = File("src/main/assets/tax")
    private val t2026 = TaxTable.parse(File(assetDir, "2026.json").readText())
    private val tables = TaxTables(listOf(t2026))

    /** [days] shifts of [hours] each, no breaks, from [start]. */
    private fun shifts(start: LocalDate, days: Int, hours: Long) = Schedule(
        shifts = (0 until days).map { d ->
            val s = start.plusDays(d.toLong()).atTime(8, 0)
            Shift(d.toLong(), s, s.plusHours(hours), "STOCKER", null, emptyList())
        },
        holidays = emptyList(), fetchedAt = 0, rangeStart = start, rangeEnd = start.plusDays(13),
    )

    private val monday = LocalDate.of(2026, 6, 1)

    @Test
    fun everyBundledTableIsValid() {
        val files = assetDir.listFiles { f -> f.name.endsWith(".json") }.orEmpty()
        assertTrue("no tax tables bundled", files.isNotEmpty())
        for (f in files) {
            val t = TaxTable.parse(f.readText())
            assertEquals("${f.name} has the wrong year", f.nameWithoutExtension.toInt(), t.year)
        }
    }

    @Test
    fun federalAnnualFollowsBrackets() {
        // Single, $60,000: taxable 43,900 = 1,240 (10% of 12,400) + 3,780 (12% of 31,500).
        assertEquals(5_020.0, t2026.federalAnnual(60_000.0, FilingStatus.SINGLE), 0.01)
        assertEquals(0.0, t2026.federalAnnual(15_000.0, FilingStatus.SINGLE), 0.01)
        // Married filing jointly: 60,000 - 32,200 = 27,800 = 2,480 + 360.
        assertEquals(2_840.0, t2026.federalAnnual(60_000.0, FilingStatus.MARRIED), 0.01)
    }

    @Test
    fun grossAndPayrollTaxes() {
        val e = PayCalculator.estimate(shifts(monday, 4, 8), monday, PaySettings(20.0, detailed = true, stateTaxPercent = 4.0, otherPercent = 5.0), tables)!!
        assertEquals(32.0, e.regularHours, 1e-9)
        assertEquals(640.0, e.gross, 1e-9)
        assertEquals(39.68, e.socialSecurity, 1e-9)
        assertEquals(9.28, e.medicare, 1e-9)
        assertEquals(25.60, e.state, 1e-9)
        assertEquals(32.00, e.other, 1e-9)
        // 640/week = 33,280/year; taxable 17,180 = 1,240 + 573.60.
        assertEquals(1_813.60 / 52, e.federal, 1e-6)
        assertEquals(listOf(2026), e.taxTables.map { it.year })
    }

    @Test
    fun simpleModeTakesOneFlatPercentage() {
        val e = PayCalculator.estimate(shifts(monday, 4, 8), monday, PaySettings(20.0, taxPercent = 18.0), null)!!
        assertEquals(640.0, e.gross, 1e-9)
        assertEquals(115.20, e.flatTax, 1e-9)
        assertEquals(524.80, e.takeHome, 1e-9)
        assertEquals(0.0, e.federal + e.socialSecurity + e.medicare + e.state + e.other, 0.0)
        assertTrue(e.taxTables.isEmpty())
        // The default is 20%.
        assertEquals(512.0, PayCalculator.estimate(shifts(monday, 4, 8), monday, PaySettings(20.0), null)!!.takeHome, 1e-9)
        // Detailed mode needs the tax tables.
        assertNull(PayCalculator.estimate(shifts(monday, 4, 8), monday, PaySettings(20.0, detailed = true), null))
    }

    @Test
    fun overtimeOverFortyHoursAWeek() {
        val e = PayCalculator.estimate(shifts(monday, 5, 9), monday, PaySettings(20.0), tables)!!
        assertEquals(40.0, e.regularHours, 1e-9)
        assertEquals(5.0, e.overtimeHours, 1e-9)
        assertEquals(20.0 * 40 + 30.0 * 5, e.gross, 1e-9)
    }

    @Test
    fun noRateNoEstimate() {
        assertNull(PayCalculator.estimate(shifts(monday, 4, 8), monday, PaySettings(), tables))
        assertNull(PayCalculator.estimate(shifts(monday, 4, 8), monday.plusWeeks(3), PaySettings(20.0), tables))
    }

    @Test
    fun missingYearIsProjectedFromTheLatest() {
        val t = tables.forYear(2028)
        assertEquals(2028, t.year)
        assertEquals(2026, t.estimatedFrom)
        val single = t.filing.getValue(FilingStatus.SINGLE)
        // Two years at 2.7%, rounded to $50.
        assertEquals(16_100 * 1.027 * 1.027, single.standardDeduction, 50.0)
        assertEquals(0.0, single.standardDeduction % 50, 0.0)
        assertTrue(single.bracketTops.zipWithNext().all { (a, b) -> a < b })
        assertEquals(t2026.rates, t.rates)
        // A real table for the year wins over a projection.
        assertNull(tables.forYear(2026).estimatedFrom)
    }

    @Test
    fun weekSpanningNewYearUsesNextYearsTable() {
        val dec28 = LocalDate.of(2026, 12, 28) // Monday; the week ends Jan 3, 2027
        val e = PayCalculator.estimate(shifts(LocalDate.of(2026, 12, 21), 10, 8), LocalDate.of(2026, 12, 21), PaySettings(20.0, detailed = true), tables)!!
        assertEquals(listOf(2026, 2027), e.taxTables.map { it.year })
        assertEquals(2026, e.taxTables[1].estimatedFrom)
        assertTrue(dec28.dayOfWeek == java.time.DayOfWeek.MONDAY)
    }

    @Test
    fun badFilesAreRejected() {
        val good = File(assetDir, "2026.json").readText()
        val bad = listOf(
            "not json",
            good.replace("\"schema\": 1", "\"schema\": 9"),
            good.replace("0.062", "0.62"),
            good.replace("[0.10, 0.12,", "[0.12, 0.10,"),
            good.replace("[12400, 50400,", "[50400, 12400,"),
            good.replace("[12400, 50400, 105700, 201775, 256225, 640600]", "[12400, 50400]"),
            good.replace("\"HEAD\"", "\"OTHER\""),
        )
        for (text in bad) {
            try {
                TaxTable.parse(text)
                fail("accepted: ${text.take(80)}")
            } catch (e: IllegalArgumentException) {
                // expected
            } catch (e: org.json.JSONException) {
                // expected: a missing key
            }
        }
    }
}
