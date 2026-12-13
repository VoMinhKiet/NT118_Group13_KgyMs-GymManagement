package com.kgyms.app.data.repository

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseException
import com.google.firebase.database.Exclude
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.PropertyName
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

data class ChatMessageDto(
    val id: String = "",
    val text: String = "",
    // Empty by default so older Firebase rows can fall back to the Boolean sender fields.
    val sender: String? = null,
    // Firebase strips the "is" prefix from Kotlin's isUser() getter in older records.
    @get:PropertyName("user")
    @field:PropertyName("user")
    val isUser: Boolean? = null,
    val senderIsUser: Boolean? = null,
    val timestamp: Long = 0L,
    val groundingSources: List<ChatGroundingSource> = emptyList(),
    val searchEntryPointHtml: String? = null,
    @get:PropertyName("isUser")
    @field:PropertyName("isUser")
    val legacyIsUser: Boolean? = null
) {
    @get:Exclude
    val isMessageFromUser: Boolean
        get() = when {
            sender.orEmpty().trim().lowercase() in setOf("bot", "model", "assistant", "ai") -> false
            sender.orEmpty().trim().lowercase() == "user" -> true
            isUser != null -> isUser
            senderIsUser != null -> senderIsUser
            legacyIsUser != null -> legacyIsUser
            else -> true
        }
}

data class ChatGroundingSource(
    val title: String = "",
    val uri: String = ""
)

class BobChatRepository(
    private val database: FirebaseDatabase = FirebaseDatabase.getInstance(),
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
) {
    val currentUid: String?
        get() = auth.currentUser?.uid

    private fun historyRef(uid: String) = database.getReference("bob_chat_history").child(uid)

    suspend fun saveMessage(
        uid: String,
        message: ChatMessageDto
    ): Boolean {
        if (currentUid != uid) return false
        return try {
            historyRef(uid).child(message.id).setValue(message).await()
            true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            Log.e("BobChatRepo", "saveMessage failed: ${e.message}", e)
            false
        }
    }

    fun observeHistory(
        uid: String,
        onUpdate: (List<ChatMessageDto>) -> Unit,
        onUnavailable: () -> Unit
    ): ValueEventListener? {
        if (currentUid != uid) return null
        return try {
            val listener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    if (currentUid != uid) return
                    val list = mutableListOf<ChatMessageDto>()
                    for (child in snapshot.children) {
                        val key = child.key ?: continue
                        val message = try {
                            child.getValue(ChatMessageDto::class.java)
                        } catch (error: DatabaseException) {
                            Log.w("BobChatRepo", "Skipping malformed chat history row", error)
                            null
                        }
                        if (message != null && message.text.isNotBlank()) {
                            list.add(message.copy(id = key))
                        }
                    }
                    onUpdate(list.sortedBy { it.timestamp })
                }

                override fun onCancelled(error: DatabaseError) {
                    Log.e("BobChatRepo", "observeHistory cancelled: ${error.message}")
                    if (currentUid == uid) onUnavailable()
                }
            }
            historyRef(uid).addValueEventListener(listener)
            listener
        } catch (e: Exception) {
            Log.e("BobChatRepo", "observeHistory failed: ${e.message}", e)
            null
        }
    }

    suspend fun clearHistory(uid: String): Boolean {
        if (currentUid != uid) return false
        return try {
            if (!awaitConnection() || currentUid != uid) return false
            historyRef(uid).removeValue().await()
            true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            Log.e("BobChatRepo", "clearHistory failed: ${e.message}", e)
            false
        }
    }

    private suspend fun awaitConnection(): Boolean {
        val reference = database.getReference(".info/connected")
        val connection = CompletableDeferred<Boolean>()
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (snapshot.getValue(Boolean::class.java) == true) connection.complete(true)
            }

            override fun onCancelled(error: DatabaseError) {
                connection.complete(false)
            }
        }
        reference.addValueEventListener(listener)
        return try {
            withTimeoutOrNull(2_000L) { connection.await() } == true
        } finally {
            reference.removeEventListener(listener)
        }
    }

    fun removeListener(uid: String, listener: ValueEventListener?) {
        if (listener != null) {
            try {
                historyRef(uid).removeEventListener(listener)
            } catch (_: Exception) {
            }
        }
    }
}
