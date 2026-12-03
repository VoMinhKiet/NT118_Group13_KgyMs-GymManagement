package com.kgyms.app.ui.member.chat

import com.kgyms.app.ui.member.benefit.CoachingButton
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kgyms.app.data.model.Conversation
import com.kgyms.app.ui.member.profile.profileText as tr
import com.kgyms.app.viewmodel.chat.ChatInboxViewModel

@Composable
fun chatInbox(uid: String): List<Conversation> {
    val model: ChatInboxViewModel = viewModel(key = "chat-inbox:$uid") { ChatInboxViewModel(uid) }
    return model.state.collectAsState().value
}

/** Nút mở chat với một người, có chấm khi còn tin chưa đọc. */
@Composable
fun ChatButton(uid: String, conversationId: String, peerName: String, label: String, unread: Boolean, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { open = true }, modifier = modifier.heightIn(min = 48.dp).testTag("chat_$conversationId")) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(label)
            if (unread) Badge { Text(tr("Mới", "New")) }
        }
    }
    if (open) ChatDialog(uid, conversationId, peerName) { open = false }
}

/**
 * Các nút "Nhắn PT" của hội viên: PT đang được phân công ([trainers]: uid → tên),
 * cùng các cuộc trò chuyện cũ để xem lại.
 */
@Composable
fun MemberChatButtons(uid: String, trainers: Map<String, String>) {
    val mine = chatInbox(uid).filter { it.memberUid == uid }
    val peers = LinkedHashMap<String, String>()
    peers.putAll(trainers)
    mine.forEach { if (peers[it.trainerUid].isNullOrBlank()) peers[it.trainerUid] = it.trainerName }
    peers.forEach { (trainerUid, name) ->
        val id = "${uid}_$trainerUid"
        val label = if (name.isBlank()) tr("Nhắn PT", "Message trainer") else tr("Nhắn PT $name", "Message $name")
        ChatButton(uid, id, name, label, mine.any { it.id == id && it.isUnread(uid) }, Modifier.fillMaxWidth())
        CoachingButton(id, name, tr("Giáo án & tiến độ", "Plan & progress"), Modifier.fillMaxWidth())
    }
}
