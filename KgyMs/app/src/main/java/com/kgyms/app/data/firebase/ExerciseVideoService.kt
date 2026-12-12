package com.kgyms.app.data.firebase

import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

/** exerciseVideos/{exerciseId} = { url, updatedAt }. Người đã đăng nhập đọc, chỉ admin ghi. */
class ExerciseVideoService {
    private val reference get() = FirebaseDatabase.getInstance(
        "https://kgyms-72c74-default-rtdb.asia-southeast1.firebasedatabase.app/"
    ).getReference("exerciseVideos")

    internal fun observeConnection(): Flow<Boolean> = callbackFlow {
        val target = reference.root.child(".info/connected")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                trySend(snapshot.getValue(Boolean::class.java) == true)
            }

            override fun onCancelled(error: DatabaseError) {
                close(error.toException())
            }
        }
        target.addValueEventListener(listener)
        awaitClose { target.removeEventListener(listener) }
    }

    /** Map exerciseId -> url, cập nhật theo thời gian thực. */
    fun observe(): Flow<Map<String, String>> = callbackFlow {
        val target = reference
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                trySend(snapshot.children.mapNotNull { child ->
                    val id = child.key ?: return@mapNotNull null
                    val url = child.child("url").value as? String ?: return@mapNotNull null
                    id to url
                }.toMap())
            }

            override fun onCancelled(error: DatabaseError) {
                close(error.toException())
            }
        }
        target.addValueEventListener(listener)
        awaitClose { target.removeEventListener(listener) }
    }

    suspend fun save(exerciseId: String, url: String) {
        reference.child(exerciseId)
            .setValue(mapOf("url" to url, "updatedAt" to System.currentTimeMillis()))
            .await()
    }

    suspend fun remove(exerciseId: String) {
        reference.child(exerciseId).removeValue().await()
    }
}
