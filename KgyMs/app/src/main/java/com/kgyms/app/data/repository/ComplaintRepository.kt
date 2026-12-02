package com.kgyms.app.data.repository

import com.google.firebase.auth.FirebaseAuth
import com.kgyms.app.data.firebase.ComplaintService
import com.kgyms.app.data.model.Complaint
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

/** Khiếu nại kèm tên người gửi, dùng cho admin. */
data class ComplaintWithSender(val complaint: Complaint, val senderName: String)

class ComplaintRepository(
    private val service: ComplaintService = ComplaintService()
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
    }

    suspend fun respond(id: String, response: String, status: String) = service.respond(id, response, status)

    private fun List<Complaint>.newestFirst(): List<Complaint> {
        val format = SimpleDateFormat(TIME_PATTERN, Locale.ROOT)
        return sortedByDescending { runCatching { format.parse(it.createdAt)?.time }.getOrNull() ?: 0L }
    }

    private companion object {
        const val TIME_PATTERN = "HH:mm dd/MM/yyyy"
    }
}
