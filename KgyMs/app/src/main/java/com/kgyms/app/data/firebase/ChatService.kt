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
import com.kgyms.app.data.model.ChatMessage
import com.kgyms.app.data.model.ChatMessageType
import com.kgyms.app.data.model.Conversation
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/** Đọc realtime conversations và messages. Ghi đi qua server. */
class ChatService(private val database: FirebaseDatabase = FirebaseDatabase.getInstance()) {

    /** [field] là memberUid hoặc trainerUid; rules chỉ cho truy vấn đúng uid của mình. */
    fun observeConversations(field: String, uid: String): Flow<List<Conversation>> =
        database.getReference("conversations").orderByChild(field).equalTo(uid).observe { node ->
            node.children.mapNotNull { it.toConversation() }
        }

    /** 100 tin gần nhất. */
    fun observeMessages(conversationId: String): Flow<List<ChatMessage>> =
        database.getReference("messages").child(conversationId).limitToLast(100).observe { node ->
            node.children.mapNotNull { child ->
                ChatMessage(
                    id = child.key ?: return@mapNotNull null,
                    senderUid = child.text("senderUid"),
                    type = child.text("type").ifBlank { ChatMessageType.TEXT },
                    text = child.text("text"),
                    url = child.text("url"),
                    sentAt = child.text("sentAt")
                )
            }
        }

    private fun <T> Query.observe(map: (DataSnapshot) -> T): Flow<T> = callbackFlow<DataSnapshot> {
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

    private fun DataSnapshot.toConversation(): Conversation? {
        val member = text("memberUid")
        val trainer = text("trainerUid")
        if (member.isBlank() || trainer.isBlank()) return null
        return Conversation(
            memberUid = member,
            trainerUid = trainer,
            memberName = text("memberName"),
            trainerName = text("trainerName"),
            lastMessage = text("lastMessage"),
            lastAt = (child("lastAt").value as? Number)?.toLong() ?: 0,
            lastSenderUid = text("lastSenderUid"),
            readAt = child("readAt").children.associate { it.key.orEmpty() to ((it.value as? Number)?.toLong() ?: 0) }
        )
    }
}
