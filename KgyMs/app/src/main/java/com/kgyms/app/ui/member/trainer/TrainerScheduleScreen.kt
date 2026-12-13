package com.kgyms.app.ui.member.trainer

import com.kgyms.app.ui.member.chat.PeerCard
import com.kgyms.app.ui.member.chat.chatInbox
import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kgyms.app.data.model.PtBooking
import com.kgyms.app.data.model.PtBookingStatus
import com.kgyms.app.data.model.TrainerBooking
import com.kgyms.app.data.util.BookingSlots
import com.kgyms.app.ui.member.profile.LocalProfilePalette
import com.kgyms.app.ui.member.profile.ProfileCard
import com.kgyms.app.ui.member.profile.ProfilePage
import com.kgyms.app.ui.member.profile.ProfileSectionTitle
import com.kgyms.app.ui.member.profile.profileText as tr
import com.kgyms.app.viewmodel.trainer.TrainerScheduleViewModel
import com.kgyms.app.ui.member.MemberTextButton as TextButton

private enum class Ask { Reject, Propose, Complete, Absent }

/** Hồ sơ → Quản lý lịch tập: chỉ hiện với tài khoản là PT. */
@Composable
internal fun TrainerScheduleScreen(uid: String, model: TrainerScheduleViewModel, onBack: () -> Unit) {
    val state by model.state.collectAsState()
    val chats = chatInbox(uid).filter { it.trainerUid == uid }
    val p = LocalProfilePalette.current
    val context = LocalContext.current
    var asking by remember { mutableStateOf<Pair<Ask, TrainerBooking>?>(null) }

    LaunchedEffect(Unit) { model.refresh() }
    LaunchedEffect(state.error) {
        state.error?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
            model.onErrorShown()
        }
    }

    ProfilePage(tr("Quản lý lịch tập", "Training schedule"), onBack) {
        TextButton(onClick = model::refresh, enabled = !state.isLoading) {
            Text(if (state.isLoading) tr("Đang tải…", "Loading…") else tr("Làm mới", "Refresh"), color = p.accent)
        }
        val idle = !state.isSubmitting

        ProfileSectionTitle(tr("Yêu cầu chờ bạn trả lời (${state.requests.size})", "Requests (${state.requests.size})"))
        if (state.requests.isEmpty()) Text(tr("Chưa có yêu cầu mới.", "No new requests."), color = p.muted)
        state.requests.forEach { item ->
            BookingCard(item) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { model.confirm(item.booking) }, enabled = idle,
                        colors = ButtonDefaults.buttonColors(containerColor = p.accent),
                        modifier = Modifier.testTag("trainer_confirm")) { Text(tr("Nhận lịch", "Accept")) }
                    TextButton(onClick = { asking = Ask.Propose to item }, enabled = idle) { Text(tr("Đổi giờ", "Suggest time")) }
                    TextButton(onClick = { asking = Ask.Reject to item }, enabled = idle) { Text(tr("Từ chối", "Decline"), color = p.danger) }
                }
            }
        }

        if (state.toRecord.isNotEmpty()) {
            ProfileSectionTitle(tr("Chờ ghi nhận", "To record"))
            state.toRecord.forEach { item ->
                BookingCard(item) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { asking = Ask.Complete to item }, enabled = idle,
                            colors = ButtonDefaults.buttonColors(containerColor = p.accent)) { Text(tr("Hoàn thành", "Completed")) }
                        TextButton(onClick = { asking = Ask.Absent to item }, enabled = idle) { Text(tr("Vắng", "No-show"), color = p.danger) }
                    }
                }
            }
        }

        ProfileSectionTitle(tr("Lịch sắp tới", "Upcoming"))
        if (state.upcoming.isEmpty()) Text(tr("Chưa có lịch nào.", "Nothing scheduled."), color = p.muted)
        state.upcoming.forEach { item ->
            BookingCard(item) {
                if (item.booking.status == PtBookingStatus.PROPOSED) {
                    Text(tr("Chờ học viên đồng ý: ", "Waiting for member: ") + BookingSlots.label(item.booking.proposedAt), color = p.accent)
                }
                TextButton(onClick = { asking = Ask.Reject to item }, enabled = idle) { Text(tr("Huỷ lịch này", "Cancel"), color = p.danger) }
            }
        }

        ProfileSectionTitle(tr("Học viên của bạn (${state.overview.students.size})", "Your members (${state.overview.students.size})"))
        if (state.overview.students.isEmpty()) Text(tr("Chưa được phân công học viên.", "No members assigned."), color = p.muted)
        state.overview.students.forEach {
            val id = "${it.uid}_$uid"
            PeerCard(uid, id, it.name, it.packageName, chats.firstOrNull { c -> c.id == id }) {
                Text(buildString {
                    if (it.sessions > 0) append(tr("Đã tập ${it.sessionsUsed}/${it.sessions} buổi • ", "${it.sessionsUsed}/${it.sessions} sessions • "))
                    append(tr("Hết hạn ${it.endDate}", "Ends ${it.endDate}"))
                }, color = p.accent, fontWeight = FontWeight.SemiBold)
                if (it.sessions > 0) {
                    LinearProgressIndicator(progress = { (it.sessionsUsed.toFloat() / it.sessions).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(), color = p.accent, trackColor = p.tint)
                }
            }
        }

        // Học viên đã hết gói hoặc đổi PT: chỉ xem lại tin nhắn.
        val former = chats.filter { c -> state.overview.students.none { it.uid == c.memberUid } }
        if (former.isNotEmpty() && !state.isLoading) {
            ProfileSectionTitle(tr("Tin nhắn cũ", "Past chats"))
            former.forEach { PeerCard(uid, it.id, it.memberName.ifBlank { tr("Học viên", "Member") }, tr("Học viên trước đây", "Former member"), it, coaching = false) }
        }
    }

    asking?.let { (ask, item) ->
        AskDialog(ask, item, state.busySlots, state.now, model) { asking = null }
    }
}

@Composable
private fun BookingCard(item: TrainerBooking, actions: @Composable () -> Unit) {
    val p = LocalProfilePalette.current
    ProfileCard {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(item.memberName, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                Text(BookingSlots.label(item.booking.scheduledAt), color = p.accent, fontWeight = FontWeight.SemiBold)
            }
            if (item.booking.note.isNotBlank()) Text(item.booking.note, color = p.muted)
            actions()
        }
    }
}

@Composable
private fun AskDialog(
    ask: Ask,
    item: TrainerBooking,
    busy: Set<Long>,
    now: Long,
    model: TrainerScheduleViewModel,
    onDismiss: () -> Unit
) {
    val p = LocalProfilePalette.current
    val booking: PtBooking = item.booking
    var reason by remember { mutableStateOf("") }
    val days = BookingSlots.days(now)
    var day by remember { mutableLongStateOf(days.first()) }
    var slot by remember { mutableLongStateOf(0L) }
    val needsReason = ask == Ask.Reject || ask == Ask.Propose
    val ready = when (ask) {
        Ask.Reject -> reason.isNotBlank()
        Ask.Propose -> reason.isNotBlank() && slot != 0L
        else -> true
    }
    val title = when (ask) {
        Ask.Reject -> tr("Từ chối lịch hẹn?", "Decline booking?")
        Ask.Propose -> tr("Đề xuất giờ khác", "Suggest another time")
        Ask.Complete -> tr("Ghi hoàn thành buổi tập?", "Mark as completed?")
        Ask.Absent -> tr("Ghi học viên vắng?", "Mark as no-show?")
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${item.memberName} • ${BookingSlots.label(booking.scheduledAt)}")
                if (!needsReason) Text(tr("Học viên bị trừ 1 buổi. Chỉ admin sửa lại được.",
                    "One session will be deducted. Only an admin can undo this."), color = p.muted)
                if (ask == Ask.Propose) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        days.forEach {
                            FilterChip(it == day, { day = it; slot = 0 },
                                { Text("${BookingSlots.dayOfMonth(it)}/${BookingSlots.month(it)}") })
                        }
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        BookingSlots.slots(day, now).forEach {
                            FilterChip(it == slot, { slot = it }, { Text(BookingSlots.time(it)) }, enabled = it !in busy)
                        }
                    }
                }
                if (needsReason) {
                    OutlinedTextField(reason, { reason = it.take(300) }, Modifier.fillMaxWidth().testTag("trainer_reason"),
                        label = { Text(tr("Lý do (học viên sẽ thấy)", "Reason (the member sees this)")) })
                }
            }
        },
        confirmButton = {
            TextButton(enabled = ready, onClick = {
                when (ask) {
                    Ask.Reject -> model.reject(booking, reason)
                    Ask.Propose -> model.propose(booking, slot, reason)
                    Ask.Complete -> model.complete(booking)
                    Ask.Absent -> model.absent(booking)
                }
                onDismiss()
            }) { Text(tr("Xác nhận", "Confirm")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Đóng", "Close")) } }
    )
}
