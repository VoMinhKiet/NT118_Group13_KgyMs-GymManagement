package com.kgyms.app.data.util

import org.junit.Assert.assertEquals
import org.junit.Test

class BookingSlotsTest {
    /** 10:30 ngày 19/11/2026 giờ VN. */
    private val now = 1_795_059_000_000L

    @Test fun todayOnlyOffersSlotsAtLeastOneHourAhead() {
        val days = BookingSlots.days(now)
        assertEquals(15, days.size)
        assertEquals("12:00", BookingSlots.time(BookingSlots.slots(days[0], now).first()))
        assertEquals("06:00", BookingSlots.time(BookingSlots.slots(days[1], now).first()))
        assertEquals("20:00", BookingSlots.time(BookingSlots.slots(days[1], now).last()))
    }
}
