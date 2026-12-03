package com.kgyms.app.data.util

import java.util.Calendar
import java.util.TimeZone

/** Khung giờ đặt lịch PT theo giờ Việt Nam; giới hạn khớp server/src/services/bookings.ts. */
object BookingSlots {
    const val FIRST_HOUR = 6
    const val LAST_HOUR = 20
    const val DAYS_AHEAD = 14
    private const val MIN_LEAD_MS = 3_600_000L

    private fun vnCalendar(millis: Long) =
        Calendar.getInstance(TimeZone.getTimeZone("Asia/Ho_Chi_Minh")).apply { timeInMillis = millis }

    /** 00:00 (giờ VN) của hôm nay và [DAYS_AHEAD] ngày tới. */
    fun days(now: Long): List<Long> {
        val calendar = vnCalendar(now).apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        return List(DAYS_AHEAD + 1) { calendar.timeInMillis.also { calendar.add(Calendar.DAY_OF_MONTH, 1) } }
    }

    /** Các giờ bắt đầu trong ngày còn đặt được (cách hiện tại ít nhất 1 giờ). */
    fun slots(day: Long, now: Long): List<Long> =
        (FIRST_HOUR..LAST_HOUR).map { day + it * 3_600_000L }.filter { it >= now + MIN_LEAD_MS }

    /** Calendar.DAY_OF_WEEK theo giờ VN. */
    fun dayOfWeek(millis: Long): Int = vnCalendar(millis).get(Calendar.DAY_OF_WEEK)

    fun dayOfMonth(millis: Long): Int = vnCalendar(millis).get(Calendar.DAY_OF_MONTH)

    fun month(millis: Long): Int = vnCalendar(millis).get(Calendar.MONTH) + 1

    /** "18:00" */
    fun time(millis: Long): String =
        vnCalendar(millis).let { "%02d:%02d".format(it.get(Calendar.HOUR_OF_DAY), it.get(Calendar.MINUTE)) }

    /** "18:00 05/12" */
    fun label(millis: Long): String = "${time(millis)} ${"%02d/%02d".format(dayOfMonth(millis), month(millis))}"
}
