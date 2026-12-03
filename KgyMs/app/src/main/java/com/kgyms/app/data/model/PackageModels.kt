package com.kgyms.app.data.model

/** Giá trị hợp lệ của packages/{id}/type (khớp database.rules.json). */
object PackageType {
    const val MEMBERSHIP = "membership"
    const val PT = "pt"

    val all = listOf(MEMBERSHIP, PT)
}

/** Một gói tập — node packages/{packageId} trên Firebase Realtime Database. */
data class GymPackage(
    val id: String = "",
    val name: String = "",
    val description: String = "",
    val type: String = PackageType.MEMBERSHIP,
    /** VNĐ. */
    val price: Long = 0,
    val durationDays: Int = 0,
    /** Số buổi với PT; gói hội viên cũng có thể kèm buổi PT. */
    val sessions: Int = 0,
    /** Chỉ dùng với gói PT: PT do admin phân công. */
    val trainerUid: String = "",
    val isActive: Boolean = true,
    val benefits: List<String> = emptyList(),
    /** Số ngày được bảo lưu; 0 = không. */
    val freezeDays: Int = 0,
    /** Số lần đo InBody mỗi tháng; 0 = không, -1 = không giới hạn. */
    val inbodyPerMonth: Int = 0
) {
    /** Gói này có buổi tập với PT (đặt lịch được, cần phân công PT). */
    val includesPt: Boolean get() = type == PackageType.PT || sessions > 0
}

/** PT có thể phân công cho gói (user có isStaff = true). */
data class TrainerOption(val uid: String, val name: String)
