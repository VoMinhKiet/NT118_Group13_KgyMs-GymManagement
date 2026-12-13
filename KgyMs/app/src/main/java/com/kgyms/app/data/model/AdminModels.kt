package com.kgyms.app.data.model

/*
 * ================================================================
 * DATA
 * ================================================================
 */

/** Giá trị hợp lệ của activityLogs/{id}/action (khớp database.rules.json). */
object ActivityLogAction {
    const val ACCOUNT = "account"
    const val ASSET = "asset"
    const val MEMBERSHIP = "membership"
    const val PACKAGE = "package"
    const val PAYMENT = "payment"
    const val CHECK_IN = "check_in"
    const val WORKOUT = "workout"
    const val NOTIFICATION = "notification"
    const val STAFF = "staff"
    /** Lịch PT, giáo án và tiến độ do PT ghi. */
    const val BOOKING = "booking"
    const val COMPLAINT = "complaint"

    val all = listOf(ACCOUNT, ASSET, MEMBERSHIP, PACKAGE, PAYMENT, CHECK_IN, WORKOUT, NOTIFICATION, STAFF, BOOKING, COMPLAINT)
}

/** Một dòng nhật ký — node activityLogs/{logId} trên Firebase Realtime Database. */
data class ActivityLog(
    val id: String = "",
    val title: String = "",
    val actorUid: String = "",
    val action: String = "",
    /** Định dạng "HH:mm dd/MM/yyyy". */
    val createdAt: String = ""
)

/*
 * ============================
 * ASSET DATA
 * ============================
 */

/** Giá trị hợp lệ của assets/{id}/category (khớp database.rules.json). */
object AssetCategory {
    const val CARDIO = "cardio"
    const val STRENGTH = "strength"
    const val OTHER = "other"

    val all = listOf(CARDIO, STRENGTH, OTHER)
}

/** Giá trị hợp lệ của assets/{id}/status (khớp database.rules.json). */
object AssetStatus {
    const val WORKING = "working"
    const val MAINTENANCE = "maintenance"
    const val BROKEN = "broken"

    val all = listOf(WORKING, MAINTENANCE, BROKEN)
}

/** Một máy cụ thể, đánh số trong loại của nó. */
data class AssetUnit(
    val number: Int,
    val status: String = AssetStatus.WORKING,
    /** Máy đang bị gì; trống khi hoạt động bình thường. */
    val note: String = ""
)

object AssetUnits {
    /**
     * Dữ liệu cũ chỉ có một trạng thái chung: "bảo trì" áp cho cả loại,
     * "hỏng" gán cho máy #1.
     */
    fun resolve(quantity: Int, status: String, stored: List<AssetUnit>): List<AssetUnit> {
        val byNumber = stored.associateBy { it.number }
        val count = maxOf(quantity, stored.maxOfOrNull { it.number } ?: 0)
        return (1..count).map { number ->
            byNumber[number] ?: AssetUnit(
                number,
                when {
                    stored.isNotEmpty() -> AssetStatus.WORKING
                    status == AssetStatus.MAINTENANCE -> AssetStatus.MAINTENANCE
                    status == AssetStatus.BROKEN && number == 1 -> AssetStatus.BROKEN
                    else -> AssetStatus.WORKING
                }
            )
        }
    }

    /** Trạng thái chung của cả loại: có máy hỏng > có máy bảo trì > bình thường. */
    fun overall(units: List<AssetUnit>): String = when {
        units.any { it.status == AssetStatus.BROKEN } -> AssetStatus.BROKEN
        units.any { it.status == AssetStatus.MAINTENANCE } -> AssetStatus.MAINTENANCE
        else -> AssetStatus.WORKING
    }
}

/** Một loại máy/thiết bị — node assets/{assetId} trên Firebase Realtime Database. */
data class Asset(
    val id: String = "",
    val name: String = "",
    val category: String = AssetCategory.OTHER,
    val brand: String = "",
    val quantity: Int = 0,
    val status: String = AssetStatus.WORKING,
    val location: String = "",
    val purchaseDate: String = "",
    val lastMaintenanceDate: String = "",
    val nextMaintenanceDate: String = "",
    val warrantyMonths: Int = 0,
    val imageUrl: String = "",
    val description: String = "",
    /** Từng máy của loại này (assets/{id}/units). Trống = dữ liệu cũ, xem [machines]. */
    val units: List<AssetUnit> = emptyList()
) {
    /** Danh sách máy đánh số 1..[quantity]. */
    val machines: List<AssetUnit> get() = AssetUnits.resolve(quantity, status, units)
}
