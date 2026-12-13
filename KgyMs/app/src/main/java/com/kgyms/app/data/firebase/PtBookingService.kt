package com.kgyms.app.data.firebase

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import com.kgyms.app.data.model.PtBooking
import com.kgyms.app.data.model.PtBookingStatus
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/** Đọc ptBookings và ptSlots. App không ghi: mọi thay đổi đi qua server. */
class PtBookingService(
    private val database: FirebaseDatabase = FirebaseDatabase.getInstance(
        "https://kgyms-72c74-default-rtdb.asia-southeast1.firebasedatabase.app/"
    )
) {
    fun observeMine(uid: String): Flow<List<PtBooking>> =
        database.getReference("ptBookings").child(uid).observe { node -> node.children.mapNotNull { it.toBooking(uid) } }

    /** Chỉ admin đọc được. */
    fun observeAll(): Flow<List<PtBooking>> = database.getReference("ptBookings").observe { root ->
        root.children.flatMap { user -> user.children.mapNotNull { it.toBooking(user.key.orEmpty()) } }
    }

    /** Các mốc giờ (millis) của PT đã có người giữ. */
    fun observeBusySlots(trainerUid: String): Flow<Set<Long>> =
        database.getReference("ptSlots").child(trainerUid).observe { node ->
            node.children.mapNotNull { it.key?.toLongOrNull() }.toSet()
        }

    /** users/{uid}/isStaff: tài khoản này là PT đang làm việc. */
    fun observeIsTrainer(uid: String): Flow<Boolean> =
        database.getReference("users").child(uid).child("isStaff").observe { it.value == true }

    private fun <T> DatabaseReference.observe(map: (DataSnapshot) -> T): Flow<T> = callbackFlow<DataSnapshot> {
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                trySend(snapshot)
            }

            override fun onCancelled(error: DatabaseError) {
                close(error.toException())
            }
        }
        addValueEventListener(listener)
        awaitClose { removeEventListener(listener) }
    }
        // Chuyển snapshot thành model ở luồng nền để không chặn giao diện; chỉ giữ bản mới nhất.
        .conflate().map(map).flowOn(Dispatchers.Default)

    private fun DataSnapshot.text(name: String) = child(name).value?.toString().orEmpty()

    private fun DataSnapshot.toBooking(uid: String): PtBooking? {
        val id = key ?: return null
        val at = (child("scheduledAt").value as? Number)?.toLong() ?: return null
        return PtBooking(
            id = id,
            uid = uid,
            membershipId = text("membershipId"),
            trainerUid = text("trainerUid"),
            scheduledAt = at,
            note = text("note"),
            status = text("status").ifBlank { PtBookingStatus.PENDING },
            reason = text("reason"),
            proposedAt = (child("proposedAt").value as? Number)?.toLong() ?: 0,
            charged = child("charged").value == true,
            createdAtMillis = (child("createdAtMillis").value as? Number)?.toLong() ?: 0
        )
    }
}
