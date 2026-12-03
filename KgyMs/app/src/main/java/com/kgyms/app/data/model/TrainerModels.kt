package com.kgyms.app.data.model

/** Một lịch hẹn nhìn từ phía PT. */
data class TrainerBooking(val booking: PtBooking, val memberName: String)

/** Học viên có gói đang chạy được phân công cho PT. */
data class TrainerStudent(
    val uid: String,
    val name: String,
    val packageName: String,
    /** 0 = gói không ghi số buổi. */
    val sessions: Int,
    val sessionsUsed: Int,
    val endDate: String
)

data class TrainerOverview(
    val bookings: List<TrainerBooking> = emptyList(),
    val students: List<TrainerStudent> = emptyList()
)
