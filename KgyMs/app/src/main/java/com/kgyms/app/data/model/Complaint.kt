package com.kgyms.app.data.model

/** Một khiếu nại tại complaints/{complaintId}. */
data class Complaint(
    val id: String = "",
    val uid: String = "",
    val title: String = "",
    val description: String = "",
    /** Xem [ComplaintCategory]. */
    val category: String = ComplaintCategory.SERVICE,
    /** low | medium | high */
    val priority: String = "medium",
    /** Xem [ComplaintStatus]. */
    val status: String = ComplaintStatus.OPEN,
    /** Phản hồi của phòng tập. */
    val response: String = "",
    /** HH:mm dd/MM/yyyy */
    val createdAt: String = ""
) {
    /** Mã ngắn để hai bên đối chiếu, vd "#K3F9". */
    val code: String get() = "#" + id.takeLast(4).uppercase()
}

object ComplaintCategory {
    const val SERVICE = "service"
    const val PT = "pt"
    const val PAYMENT = "payment"
    const val EQUIPMENT = "equipment"
    val all = listOf(SERVICE, PT, PAYMENT, EQUIPMENT)

    fun label(value: String, english: Boolean = false): String = when (value) {
        PT -> if (english) "PT schedule" else "Lịch PT"
        PAYMENT -> if (english) "Payment" else "Thanh toán"
        EQUIPMENT -> if (english) "Equipment" else "Thiết bị hỏng"
        else -> if (english) "Service" else "Dịch vụ"
    }
}

object ComplaintStatus {
    const val OPEN = "open"
    const val IN_PROGRESS = "in_progress"
    const val RESOLVED = "resolved"

    fun label(value: String, english: Boolean = false): String = when (value) {
        IN_PROGRESS -> if (english) "In progress" else "Đang xử lý"
        RESOLVED -> if (english) "Resolved" else "Đã giải quyết"
        else -> if (english) "Sent" else "Mới"
    }
}
