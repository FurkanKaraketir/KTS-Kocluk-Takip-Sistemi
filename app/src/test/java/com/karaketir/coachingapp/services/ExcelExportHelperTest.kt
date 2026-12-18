package com.karaketir.coachingapp.services

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar
import java.util.Date

class ExcelExportHelperTest {

    private fun at(year: Int, month: Int, day: Int, hour: Int, minute: Int = 0): Date =
        Calendar.getInstance().apply {
            clear()
            set(year, month, day, hour, minute)
        }.time

    @Test
    fun countReportDays_countsDistinctCalendarDays() {
        val dates = listOf(
            at(2026, Calendar.NOVEMBER, 24, 9),
            at(2026, Calendar.NOVEMBER, 24, 21),
            at(2026, Calendar.NOVEMBER, 26, 10),
            at(2026, Calendar.NOVEMBER, 29, 23, 59),
        )
        assertEquals(3, ExcelExportHelper.countReportDays(dates))
    }

    @Test
    fun countReportDays_sameDayOfYearInDifferentYears() {
        val dates = listOf(
            at(2025, Calendar.DECEMBER, 31, 12),
            at(2026, Calendar.DECEMBER, 31, 12),
        )
        assertEquals(2, ExcelExportHelper.countReportDays(dates))
    }

    @Test
    fun countReportDays_empty() {
        assertEquals(0, ExcelExportHelper.countReportDays(emptyList()))
    }

    @Test
    fun daysBetween_fullWeekIsSevenDays() {
        val start = at(2026, Calendar.DECEMBER, 7, 0)
        val end = at(2026, Calendar.DECEMBER, 14, 0)
        assertEquals(7.0, ExcelExportHelper.daysBetween(start, end), 0.0)
    }

    @Test
    fun daysBetween_singleDayIsOneDay() {
        val start = at(2026, Calendar.DECEMBER, 17, 0)
        val end = at(2026, Calendar.DECEMBER, 18, 0)
        assertEquals(1.0, ExcelExportHelper.daysBetween(start, end), 0.0)
    }

    @Test
    fun daysBetween_thirtyDays() {
        val start = at(2026, Calendar.NOVEMBER, 18, 0)
        val end = at(2026, Calendar.DECEMBER, 18, 0)
        assertEquals(30.0, ExcelExportHelper.daysBetween(start, end), 0.0)
    }

    @Test
    fun daysBetween_neverBelowOne() {
        val day = at(2026, Calendar.DECEMBER, 18, 0)
        assertEquals(1.0, ExcelExportHelper.daysBetween(day, day), 0.0)
    }
}
