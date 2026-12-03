package com.kgyms.app.data.model

object PtBookingStatus {
    const val PENDING = "pending"
    const val CONFIRMED = "confirmed"
    const val REJECTED = "rejected"
    const val CANCELLED = "cancelled"
}

/** Lịch hẹn PT — ptBookings/{uid}/{id}. Chỉ server ghi. */
data class PtBooking(
    val id: String,
    val uid: String,
    val membershipId: String,
    val trainerUid: String,
    /** millis. */
    val scheduledAt: Long,
    val note: String = "",
    val status: String = PtBookingStatus.PENDING,
    val reason: String = ""
) {
    /** Còn giữ khung giờ và chưa tới giờ hẹn. */
    fun isUpcoming(now: Long): Boolean =
        (status == PtBookingStatus.PENDING || status == PtBookingStatus.CONFIRMED) && scheduledAt > now
}
