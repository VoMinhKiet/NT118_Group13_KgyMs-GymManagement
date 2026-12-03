package com.kgyms.app.data.repository

import com.kgyms.app.data.cloudinary.CloudinaryService
import com.kgyms.app.data.firebase.ChatService
import com.kgyms.app.data.model.ChatMessage
import com.kgyms.app.data.model.ChatMessageType
import com.kgyms.app.data.model.Conversation
import com.kgyms.app.data.server.KgyMsServerService
import java.io.InputStream
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart

/** Chat hội viên ↔ PT: đọc từ Firebase, gửi qua server, ảnh/video lên Cloudinary. */
class ChatRepository(
    private val service: ChatService = ChatService(),
    private val server: KgyMsServerService = KgyMsServerService(),
    private val cloudinary: CloudinaryService = CloudinaryService()
) {
    /** Mọi cuộc trò chuyện mà [uid] tham gia, ở vai hội viên hoặc PT; tin mới nhất trước. */
    fun observeInbox(uid: String): Flow<List<Conversation>> = combine(
        conversations("memberUid", uid), conversations("trainerUid", uid)
    ) { asMember, asTrainer -> (asMember + asTrainer).sortedByDescending { it.lastAt } }

    private fun conversations(field: String, uid: String) = service.observeConversations(field, uid)
        .onStart { emit(emptyList()) }
        .catch { emit(emptyList()) }

    fun observeMessages(conversationId: String): Flow<List<ChatMessage>> = service.observeMessages(conversationId)

    /** Trả true nếu còn gửi được tin. */
    suspend fun open(conversationId: String): Boolean = server.openChat(conversationId)

    suspend fun markRead(conversationId: String) = server.markChatRead(conversationId)

    suspend fun sendText(conversationId: String, text: String) =
        server.sendChatMessage(conversationId, ChatMessageType.TEXT, text.trim(), "")

    suspend fun sendImage(conversationId: String, jpeg: ByteArray) =
        server.sendChatMessage(conversationId, ChatMessageType.IMAGE, "", cloudinary.uploadChatImage(jpeg))

    suspend fun sendVideo(conversationId: String, length: Long, open: () -> InputStream, onProgress: (Int) -> Unit) =
        server.sendChatMessage(conversationId, ChatMessageType.VIDEO, "", cloudinary.uploadVideo(length, open, onProgress))

    suspend fun download(url: String): ByteArray = cloudinary.download(url)
}
