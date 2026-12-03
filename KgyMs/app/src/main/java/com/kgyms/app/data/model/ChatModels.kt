package com.kgyms.app.data.model

object ChatMessageType {
    const val TEXT = "text"
    const val IMAGE = "image"
    const val VIDEO = "video"
}

/** conversations/{memberUid_trainerUid}. Chỉ server ghi. */
data class Conversation(
    val memberUid: String,
    val trainerUid: String,
    val memberName: String = "",
    val trainerName: String = "",
    val lastMessage: String = "",
    val lastAt: Long = 0,
    val lastSenderUid: String = "",
    val readAt: Map<String, Long> = emptyMap()
) {
    val id: String get() = "${memberUid}_$trainerUid"

    fun peerName(uid: String): String = if (uid == memberUid) trainerName else memberName

    fun isUnread(uid: String): Boolean = lastSenderUid.isNotBlank() && lastSenderUid != uid && lastAt > (readAt[uid] ?: 0)
}

data class ChatMessage(
    val id: String,
    val senderUid: String,
    val type: String,
    val text: String,
    val url: String,
    val sentAt: String
)
