package com.kgyms.app.viewmodel.admin

import java.util.Calendar
import java.util.GregorianCalendar
import org.junit.Assert.assertEquals
import org.junit.Test

class AdminInsightsTest {

    private fun millis(year: Int, month: Int, day: Int, hour: Int = 12) =
        GregorianCalendar(year, month - 1, day, hour, 0).timeInMillis

    private fun dayOf(value: Long) = Calendar.getInstance().apply { timeInMillis = value }
        .let { (it.get(Calendar.MONTH) + 1) to it.get(Calendar.DAY_OF_MONTH) }

    @Test fun samePeriodStopsAtTheSameDayOfLastMonth() {
        val range = AdminInsights.lastMonthSamePeriod(millis(2026, 12, 2))
        assertEquals(11 to 1, dayOf(range.first))
        assertEquals(11 to 2, dayOf(range.last))
    }

    @Test fun samePeriodNeverLeaksIntoTheCurrentMonth() {
        val range = AdminInsights.lastMonthSamePeriod(millis(2026, 3, 31))
        assertEquals(2 to 28, dayOf(range.last))
    }

    @Test fun revenueSentenceDescribesDirection() {
        assertEquals("Doanh thu tăng 50% so với cùng kỳ tháng trước.", AdminInsights.revenue(150, 100))
        assertEquals("Doanh thu giảm 25% so với cùng kỳ tháng trước.", AdminInsights.revenue(75, 100))
        assertEquals("Tháng này chưa thu được khoản nào.", AdminInsights.revenue(0, 0))
    }
}
