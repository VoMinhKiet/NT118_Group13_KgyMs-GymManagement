package com.kgyms.app.data.repository

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.Exclude
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

data class ChatMessageDto(
    val id: String = "",
    val text: String = "",
    // Empty by default so older Firebase rows without `sender` can use `isUser`.
    val sender: String? = null,
    val isUser: Boolean? = null,
    val senderIsUser: Boolean? = null,
    val timestamp: Long = 0L
) {
    @get:Exclude
    val isMessageFromUser: Boolean
        get() = when {
            sender.orEmpty().trim().lowercase() in setOf("bot", "model", "assistant", "ai") -> false
            sender.orEmpty().trim().lowercase() == "user" -> true
            isUser != null -> isUser
            senderIsUser != null -> senderIsUser
            else -> true
        }
}

class ChatRepository(
    private val database: FirebaseDatabase = try {
        FirebaseDatabase.getInstance("https://kgyms-72c74-default-rtdb.asia-southeast1.firebasedatabase.app/")
    } catch (e: Exception) {
        FirebaseDatabase.getInstance()
    },
    private val auth: FirebaseAuth = try { FirebaseAuth.getInstance() } catch (e: Exception) { throw e }
) {
    val currentUid: String?
        get() = try {
            auth.currentUser?.uid
        } catch (e: Exception) {
            null
        }

    private fun historyRef(uid: String) = database.getReference("bob_chat_history").child(uid)

    suspend fun saveMessage(uid: String, text: String, isUser: Boolean): ChatMessageDto? {
        return try {
            val ref = historyRef(uid).push()
            val messageId = ref.key ?: System.currentTimeMillis().toString()
            val message = ChatMessageDto(
                id = messageId,
                text = text,
                sender = if (isUser) "user" else "bot",
                isUser = isUser,
                senderIsUser = isUser,
                timestamp = System.currentTimeMillis()
            )
            ref.setValue(message).await()
            message
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            Log.e("ChatRepo", "Safe catch saveMessage error: ${e.message}", e)
            null
        }
    }

    suspend fun getHistory(uid: String): List<ChatMessageDto> {
        return try {
            val snapshot = historyRef(uid).get().await()
            val list = mutableListOf<ChatMessageDto>()
            for (child in snapshot.children) {
                val msg = child.getValue(ChatMessageDto::class.java)
                if (msg != null) list.add(msg.withFallbackId(child.key))
            }
            list.sortedBy { it.timestamp }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            Log.e("ChatRepo", "Safe catch getHistory error: ${e.message}", e)
            emptyList()
        }
    }

    suspend fun clearHistory(uid: String): Boolean {
        try {
            historyRef(uid).removeValue().await()
            return true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            Log.e("ChatRepo", "Safe catch clearHistory error: ${e.message}", e)
            return false
        }
    }

    fun observeHistory(uid: String, onUpdate: (List<ChatMessageDto>) -> Unit): ValueEventListener? {
        return try {
            val listener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    val list = mutableListOf<ChatMessageDto>()
                    for (child in snapshot.children) {
                        val msg = child.getValue(ChatMessageDto::class.java)
                        if (msg != null) list.add(msg.withFallbackId(child.key))
                    }
                    onUpdate(list.sortedBy { it.timestamp })
                }

                override fun onCancelled(error: DatabaseError) {
                    Log.e("ChatRepo", "observeHistory cancelled: ${error.message}")
                }
            }
            historyRef(uid).addValueEventListener(listener)
            listener
        } catch (e: Exception) {
            Log.e("ChatRepo", "Safe catch observeHistory error: ${e.message}", e)
            null
        }
    }

    fun removeListener(uid: String, listener: ValueEventListener?) {
        if (listener != null) {
            try {
                historyRef(uid).removeEventListener(listener)
            } catch (_: Exception) {}
        }
    }
}

private fun ChatMessageDto.withFallbackId(firebaseKey: String?): ChatMessageDto =
    if (id.isBlank()) copy(id = firebaseKey.orEmpty()) else this
