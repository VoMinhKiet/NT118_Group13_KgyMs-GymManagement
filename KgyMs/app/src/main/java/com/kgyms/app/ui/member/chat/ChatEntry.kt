package com.kgyms.app.ui.member.chat

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Email
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kgyms.app.data.model.Conversation
import com.kgyms.app.ui.member.MemberButton
import com.kgyms.app.ui.member.benefit.CoachingDialog
import com.kgyms.app.ui.member.profile.LocalProfilePalette
import com.kgyms.app.ui.member.profile.profileText as tr
import com.kgyms.app.viewmodel.chat.ChatInboxViewModel

@Composable
fun chatInbox(uid: String): List<Conversation> {
    val model: ChatInboxViewModel = viewModel(key = "chat-inbox:$uid") { ChatInboxViewModel(uid) }
    return model.state.collectAsState().value
}

private val ButtonShape = RoundedCornerShape(14.dp)

/**
 * Thẻ một người đang trò chuyện: tên, tin mới nhất, nút Nhắn tin và (nếu [coaching]) nút Giáo án.
 * Dùng cho cả hội viên (thẻ PT) và PT (thẻ học viên).
 */
@Composable
fun PeerCard(
    uid: String,
    conversationId: String,
    peerName: String,
    caption: String,
    conversation: Conversation?,
    coaching: Boolean = true,
    extra: @Composable ColumnScope.() -> Unit = {},
) {
    val p = LocalProfilePalette.current
    var chatting by remember { mutableStateOf(false) }
    var planning by remember { mutableStateOf(false) }
    val unread = conversation?.isUnread(uid) == true
    val last = conversation?.lastMessage.orEmpty()

    SoftCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PeerAvatar(peerName)
            Column(Modifier.weight(1f)) {
                Text(peerName.ifBlank { tr("Huấn luyện viên của bạn", "Your trainer") }, fontWeight = FontWeight.Bold,
                    fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(last.ifBlank { caption }, color = if (unread) p.text else p.muted,
                    fontWeight = if (unread) FontWeight.SemiBold else FontWeight.Normal,
                    fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (unread) Badge { Text(tr("Mới", "New"), Modifier.padding(horizontal = 4.dp)) }
        }
        extra()
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MemberButton(onClick = { chatting = true }, shape = ButtonShape,
                modifier = Modifier.weight(1f).fillMaxHeight().heightIn(min = 48.dp).testTag("chat_$conversationId")) {
                Icon(Icons.Filled.Email, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(tr("Nhắn tin", "Message"), fontWeight = FontWeight.SemiBold)
            }
            if (coaching) {
                FilledTonalButton(onClick = { planning = true }, shape = ButtonShape,
                    colors = ButtonDefaults.filledTonalButtonColors(containerColor = p.tint, contentColor = p.accent),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.weight(1f).fillMaxHeight().heightIn(min = 48.dp).testTag("coaching_$conversationId")) {
                    Icon(Icons.Filled.DateRange, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(tr("Giáo án", "Plan"), fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                }
            }
        }
    }
    if (chatting) ChatDialog(uid, conversationId, peerName) { chatting = false }
    if (planning) CoachingDialog(conversationId, peerName) { planning = false }
}

/**
 * Thẻ PT của hội viên: PT đang được phân công ([trainers]: uid → tên),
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
        val caption = if (trainerUid in trainers) tr("Huấn luyện viên của bạn", "Your trainer")
        else tr("Huấn luyện viên trước đây", "Former trainer")
        PeerCard(uid, id, name, caption, mine.firstOrNull { it.id == id })
    }
}
