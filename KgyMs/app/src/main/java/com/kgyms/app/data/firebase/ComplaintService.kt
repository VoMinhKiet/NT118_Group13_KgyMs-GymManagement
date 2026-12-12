package com.kgyms.app.data.firebase

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.Query
import com.google.firebase.database.ValueEventListener
import com.kgyms.app.data.model.Complaint
import com.kgyms.app.data.model.ComplaintCategory
import com.kgyms.app.data.model.ComplaintStatus
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

/**
 * Đọc/ghi complaints/{complaintId}. Rules: hội viên tạo và đọc khiếu nại của mình
 * (truy vấn theo uid); admin đọc, phản hồi và đổi trạng thái mọi khiếu nại.
 */
class ComplaintService(
    database: FirebaseDatabase = FirebaseDatabase.getInstance(
        "https://kgyms-72c74-default-rtdb.asia-southeast1.firebasedatabase.app/"
    )
) {
    private val complaints = database.getReference("complaints")
    private val users = database.getReference("users")

    fun observeAll(): Flow<List<Complaint>> = observe(complaints) { it.toComplaints() }

    fun observeByUser(uid: String): Flow<List<Complaint>> =
        observe(complaints.orderByChild("uid").equalTo(uid)) { it.toComplaints() }

    /** uid → họ tên (chỉ admin đọc được). */
    fun observeUserNames(): Flow<Map<String, String>> = observe(users) { snapshot ->
        snapshot.children.mapNotNull { user ->
            val uid = user.key ?: return@mapNotNull null
            uid to user.text("fullName").ifBlank { user.text("email") }
        }.toMap()
    }

    suspend fun create(complaint: Complaint) {
        complaints.push().setValue(
            mapOf(
                "uid" to complaint.uid,
                "title" to complaint.title,
                "description" to complaint.description,
                "category" to complaint.category,
                "priority" to complaint.priority,
                "status" to ComplaintStatus.OPEN,
                "createdAt" to complaint.createdAt
            )
        ).await()
    }

    suspend fun respond(id: String, response: String, status: String) {
        complaints.child(id).updateChildren(mapOf<String, Any>("response" to response, "status" to status)).await()
    }

    private fun <T> observe(query: Query, map: (DataSnapshot) -> T): Flow<T> = callbackFlow<DataSnapshot> {
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                trySend(snapshot)
            }

            override fun onCancelled(error: DatabaseError) {
                close(error.toException())
            }
        }
        query.addValueEventListener(listener)
        awaitClose { query.removeEventListener(listener) }
    }
        // Chuyển snapshot thành model ở luồng nền để không chặn giao diện; chỉ giữ bản mới nhất.
        .conflate().map(map).flowOn(Dispatchers.Default)

    private fun DataSnapshot.toComplaints(): List<Complaint> = children.mapNotNull { child ->
        val key = child.key ?: return@mapNotNull null
        // Bỏ qua bản ghi giữ chỗ như "_sample".
        if (key.startsWith("_")) null else Complaint(
            id = key,
            uid = child.text("uid"),
            title = child.text("title"),
            description = child.text("description"),
            category = child.text("category").ifBlank { ComplaintCategory.SERVICE },
            priority = child.text("priority").ifBlank { "medium" },
            status = child.text("status").ifBlank { ComplaintStatus.OPEN },
            response = child.text("response"),
            createdAt = child.text("createdAt")
        )
    }

    private fun DataSnapshot.text(name: String) = child(name).value?.toString().orEmpty()
}
