package com.kgyms.app.data.model

object PtBookingStatus {
    const val PENDING = "pending"
    const val CONFIRMED = "confirmed"
    const val REJECTED = "rejected"
    const val CANCELLED = "cancelled"
    /** PT đề xuất giờ khác, chờ hội viên trả lời. */
    const val PROPOSED = "proposed"
    const val COMPLETED = "completed"
    const val ABSENT = "absent"
    /** Không ai trả lời trước giờ hẹn. */
    const val EXPIRED = "expired"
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
    val reason: String = "",
    /** Giờ PT đề xuất (millis), chỉ dùng khi status = proposed. */
    val proposedAt: Long = 0,
    /** Đã trừ 1 buổi của gói. */
    val charged: Boolean = false,
    val createdAtMillis: Long = 0
) {
    /** Còn giữ khung giờ và chưa tới giờ hẹn. */
    fun isUpcoming(now: Long): Boolean =
        when (status) {
            PtBookingStatus.PENDING, PtBookingStatus.CONFIRMED -> scheduledAt > now
            PtBookingStatus.PROPOSED -> proposedAt > now
            else -> false
        }

    /** Huỷ lúc này thì vẫn bị trừ buổi (khớp LATE_CANCEL_MS ở server). */
    fun isLateCancel(now: Long): Boolean =
        status == PtBookingStatus.CONFIRMED && scheduledAt - now < 3 * 3_600_000L

    /** Admin được duyệt thay: PT chưa trả lời sau 12 giờ hoặc còn dưới 3 giờ tới hẹn. */
    fun adminCanDecide(now: Long): Boolean = status == PtBookingStatus.PENDING && scheduledAt > now &&
        (now - createdAtMillis >= 12 * 3_600_000L || scheduledAt - now < 3 * 3_600_000L)

    /** Đã tới giờ nhưng chưa ghi hoàn thành hay vắng. */
    fun awaitsRecord(now: Long): Boolean = status == PtBookingStatus.CONFIRMED && scheduledAt <= now
}
