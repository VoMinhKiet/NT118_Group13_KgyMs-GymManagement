package com.kgyms.app.data.repository

import com.google.firebase.auth.FirebaseAuth
import com.kgyms.app.data.firebase.ComplaintService
import com.kgyms.app.data.model.ActivityLogAction
import com.kgyms.app.data.model.Complaint
import com.kgyms.app.data.model.ComplaintCategory
import com.kgyms.app.data.model.ComplaintStatus
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

/** Khiếu nại kèm tên người gửi, dùng cho admin. */
data class ComplaintWithSender(val complaint: Complaint, val senderName: String)

class ComplaintRepository(
    private val service: ComplaintService = ComplaintService(),
    private val activityLogRepository: ActivityLogRepository = ActivityLogRepository(),
) {
    val currentUid: String? get() = FirebaseAuth.getInstance().currentUser?.uid

    /** Mới nhất lên đầu. */
    fun observeMine(uid: String): Flow<List<Complaint>> = service.observeByUser(uid).map { list -> list.newestFirst() }

    fun observeAll(): Flow<List<ComplaintWithSender>> =
        combine(service.observeAll(), service.observeUserNames()) { list, names ->
            list.newestFirst().map { ComplaintWithSender(it, names[it.uid] ?: "Không rõ người gửi") }
        }

    suspend fun send(uid: String, category: String, title: String, description: String) {
        service.create(
            Complaint(
                uid = uid,
                category = category,
                title = title,
                description = description,
                createdAt = SimpleDateFormat(TIME_PATTERN, Locale.ROOT).format(Date())
            )
        )
        activityLogRepository.log(ActivityLogAction.COMPLAINT, "gửi khiếu nại \"$title\" (${ComplaintCategory.label(category)})")
    }

    /** @param label mô tả khiếu nại cho nhật ký, vd `KN-12 "Máy chạy hỏng" của Nguyễn Văn A`. */
    suspend fun respond(id: String, response: String, status: String, label: String = "") {
        service.respond(id, response, status)
        activityLogRepository.log(
            ActivityLogAction.COMPLAINT,
            "phản hồi khiếu nại ${label.ifBlank { id }}, chuyển sang \"${ComplaintStatus.label(status)}\""
        )
    }

    private fun List<Complaint>.newestFirst(): List<Complaint> {
        val format = SimpleDateFormat(TIME_PATTERN, Locale.ROOT)
        return sortedByDescending { runCatching { format.parse(it.createdAt)?.time }.getOrNull() ?: 0L }
    }

    private companion object {
        const val TIME_PATTERN = "HH:mm dd/MM/yyyy"
    }
}
