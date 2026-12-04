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
    // Empty by default so older Firebase rows can fall back to the Boolean sender fields.
    val sender: String? = null,
    val isUser: Boolean? = null,
    val senderIsUser: Boolean? = null,
    val timestamp: Long = 0L,
    val groundingSources: List<ChatGroundingSource> = emptyList(),
    val searchEntryPointHtml: String? = null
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

data class ChatGroundingSource(
    val title: String = "",
    val uri: String = ""
)

class BobChatRepository(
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

    suspend fun saveMessage(
        uid: String,
        text: String,
        isUser: Boolean,
        groundingSources: List<ChatGroundingSource> = emptyList(),
        searchEntryPointHtml: String? = null
    ): ChatMessageDto? {
        return try {
            val ref = historyRef(uid).push()
            val messageId = ref.key ?: System.currentTimeMillis().toString()
            val message = ChatMessageDto(
                id = messageId,
                text = text,
                sender = if (isUser) "user" else "bot",
                isUser = isUser,
                senderIsUser = isUser,
                timestamp = System.currentTimeMillis(),
                groundingSources = groundingSources,
                searchEntryPointHtml = searchEntryPointHtml
            )
            ref.setValue(message).await()
            message
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            Log.e("BobChatRepo", "saveMessage failed: ${e.message}", e)
            null
        }
    }

    fun observeHistory(uid: String, onUpdate: (List<ChatMessageDto>) -> Unit): ValueEventListener? {
        return try {
            val listener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    val list = mutableListOf<ChatMessageDto>()
                    for (child in snapshot.children) {
                        val message = child.getValue(ChatMessageDto::class.java)
                        if (message != null) list.add(message.withFallbackId(child.key))
                    }
                    onUpdate(list.sortedBy { it.timestamp })
                }

                override fun onCancelled(error: DatabaseError) {
                    Log.e("BobChatRepo", "observeHistory cancelled: ${error.message}")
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
        return try {
            historyRef(uid).removeValue().await()
            true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            Log.e("BobChatRepo", "clearHistory failed: ${e.message}", e)
            false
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

private fun ChatMessageDto.withFallbackId(firebaseKey: String?): ChatMessageDto =
    if (id.isBlank()) copy(id = firebaseKey.orEmpty()) else this
