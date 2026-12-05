package com.kgyms.app.viewmodel.booking

import com.kgyms.app.data.model.PtBooking
import com.kgyms.app.data.model.PtBookingStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PtBookingReservationTest {
    private val now = 1_795_059_000_000L
    private val hour = 3_600_000L

    private fun booking(id: String, status: String, at: Long, membership: String = "m1") =
        PtBooking(id = id, uid = "u", membershipId = membership, trainerUid = "t", scheduledAt = at, status = status)

    private fun option(remaining: Int?) =
        PtOption("m1", "PT 10", "t", "Coach", remaining, if (remaining == null) null else 10, Long.MAX_VALUE)

    @Test fun pendingAndConfirmedBookingsHoldSessionsLikeTheServer() {
        val state = PtBookingUiState(
            now = now,
            bookings = listOf(
                booking("a", PtBookingStatus.PENDING, now + hour),
                booking("b", PtBookingStatus.CONFIRMED, now - hour), // chưa ghi nhận vẫn giữ chỗ
                booking("c", PtBookingStatus.PENDING, now - hour),   // quá giờ chưa trả lời: không giữ
                booking("d", PtBookingStatus.COMPLETED, now - 2 * hour),
                booking("e", PtBookingStatus.CANCELLED, now + 2 * hour),
                booking("f", PtBookingStatus.PENDING, now + hour, membership = "m2"),
            )
        )
        assertEquals(2, state.reservedFor("m1"))
        assertEquals(1, state.bookableFor(option(3)))
        assertEquals(0, state.bookableFor(option(1)))
        assertNull(state.bookableFor(option(null)))
    }
}
