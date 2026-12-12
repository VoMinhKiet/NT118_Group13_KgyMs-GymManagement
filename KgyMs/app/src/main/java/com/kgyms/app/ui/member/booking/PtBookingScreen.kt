package com.kgyms.app.ui.member.booking

import com.kgyms.app.ui.member.chat.MemberChatButtons
import com.kgyms.app.viewmodel.booking.ptAwaitingTrainer
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kgyms.app.data.model.PtBooking
import com.kgyms.app.data.model.PtBookingStatus
import com.kgyms.app.data.util.AppDates
import com.kgyms.app.data.util.BookingSlots
import com.kgyms.app.ui.member.LocalMemberAccount
import com.kgyms.app.ui.member.profile.LocalMembershipModel
import com.kgyms.app.ui.member.profile.LocalProfilePalette
import com.kgyms.app.ui.member.profile.ProfileCard
import com.kgyms.app.ui.member.profile.ProfilePage
import com.kgyms.app.ui.member.profile.ProfilePrimaryButton
import com.kgyms.app.ui.member.profile.ProfileSectionTitle
import com.kgyms.app.ui.member.profile.membershipState
import com.kgyms.app.ui.member.profile.profileText as tr
import com.kgyms.app.viewmodel.booking.PtBookingMessage
import com.kgyms.app.viewmodel.booking.PtBookingViewModel
import com.kgyms.app.viewmodel.booking.PtOption
import com.kgyms.app.viewmodel.booking.ptOptions
import kotlinx.coroutines.delay
import com.kgyms.app.ui.member.MemberTextButton as TextButton

/** "PT của tôi": HLV được phân công, nhắn tin/giáo án, lịch sắp tới và đặt lịch mới. */
@Composable
internal fun PtBookingScreen(onBack: () -> Unit, onViewPackages: () -> Unit) {
    val uid = LocalMemberAccount.current?.uid
    ProfilePage(tr("PT của tôi", "My trainer"), onBack) {
        if (uid == null) {
            Text(tr("Bạn cần đăng nhập để đặt lịch.", "Please sign in to book."), Modifier.testTag("booking_signed_out"))
        } else {
            BookingContent(uid, onViewPackages)
        }
    }
}

@Composable
private fun BookingContent(uid: String, onViewPackages: () -> Unit) {
    val model: PtBookingViewModel = viewModel(key = "pt-booking:$uid") { PtBookingViewModel(uid) }
    val state by model.state.collectAsState()
    val memberships = membershipState(LocalMembershipModel.current)
    val options = memberships.ptOptions(AppDates::parseDay)
    var chosenId by rememberSaveable { mutableStateOf("") }
    val option = options.firstOrNull { it.membershipId == chosenId } ?: options.firstOrNull()
    val p = LocalProfilePalette.current
    val context = LocalContext.current

    LaunchedEffect(option?.trainerUid) { option?.let { model.onTrainer(it.trainerUid) } }
    LaunchedEffect(Unit) {
        while (true) {
            model.refreshClock()
            delay(60_000)
        }
    }
    val toast = state.error ?: when (state.message) {
        PtBookingMessage.Sent -> tr("Đã gửi yêu cầu cho PT. Chờ PT xác nhận.", "Request sent to your trainer.")
        PtBookingMessage.Accepted -> tr("Đã chốt giờ mới.", "New time confirmed.")
        PtBookingMessage.Cancelled -> tr("Đã huỷ lịch hẹn.", "Booking cancelled.")
        null -> null
    }
    LaunchedEffect(toast) {
        if (toast != null) {
            Toast.makeText(context, toast, Toast.LENGTH_LONG).show()
            model.onErrorShown()
            model.onMessageShown()
        }
    }

    var cancelling by remember { mutableStateOf<PtBooking?>(null) }
    val upcoming: @Composable () -> Unit = {
        if (state.upcoming.isNotEmpty()) {
            ProfileSectionTitle(tr("Lịch sắp tới", "Upcoming"))
            state.upcoming.forEach {
                BookingRow(it, onCancel = { cancelling = it }, onRespond = { accept -> model.respond(it.id, accept) })
            }
        }
    }

    val waiting = memberships.ptAwaitingTrainer()
    if (waiting.isNotEmpty()) {
        ProfileCard {
            Text(tr("Đang chờ phòng tập phân công PT", "Waiting for a trainer to be assigned"),
                Modifier.testTag("booking_awaiting_trainer"), style = MaterialTheme.typography.titleMedium)
            Text(waiting.joinToString(", "), color = p.accent, fontWeight = FontWeight.SemiBold)
            Text(tr("Gói của bạn đã được kích hoạt. Bạn đặt lịch được ngay khi có huấn luyện viên.",
                "Your package is active. You can book as soon as a trainer is assigned."), color = p.muted)
        }
    }

    if (option == null) upcoming()
    if (option == null && waiting.isEmpty()) {
        if (memberships.membershipsLoading || memberships.packagesLoading) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = p.accent) }
        } else {
            ProfileCard {
                Text(tr("Bạn chưa có gói PT đang hoạt động", "You have no active PT package"),
                    style = MaterialTheme.typography.titleMedium)
                Text(tr("Đặt lịch dành cho hội viên có gói PT đã được phân công huấn luyện viên.",
                    "Booking is for members with a PT package and an assigned trainer."), color = p.muted)
                ProfilePrimaryButton(tr("Xem gói PT", "View PT packages"), tag = "booking_view_packages", onClick = onViewPackages)
            }
        }
    } else if (option != null) {
        if (options.size > 1) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                options.forEach {
                    Pill(it.packageName, it.membershipId == option.membershipId) { chosenId = it.membershipId; model.selectSlot(0) }
                }
            }
        }
        val bookable = state.bookableFor(option)
        TrainerCard(option, bookable)
        MemberChatButtons(uid, mapOf(option.trainerUid to option.trainerName))
        upcoming()
        SlotPicker(option, bookable, model)
    }

    if (state.history.isNotEmpty()) {
        ProfileSectionTitle(tr("Lịch trước đó", "History"))
        state.history.forEach { BookingRow(it, onCancel = null) }
    }

    cancelling?.let { booking ->
        AlertDialog(
            onDismissRequest = { cancelling = null },
            title = { Text(tr("Huỷ lịch hẹn?", "Cancel booking?")) },
            text = {
                Column {
                    Text(BookingSlots.label(booking.scheduledAt))
                    if (booking.isLateCancel(state.now)) {
                        Text(tr("Còn dưới 3 giờ tới hẹn: huỷ lúc này vẫn bị trừ 1 buổi.",
                            "Less than 3 hours left: cancelling now still uses one session."), color = p.danger)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { model.cancel(booking.id); cancelling = null }) {
                    Text(tr("Huỷ lịch", "Cancel booking"), color = p.danger)
                }
            },
            dismissButton = { TextButton(onClick = { cancelling = null }) { Text(tr("Giữ lại", "Keep")) } }
        )
    }
}

@Composable
private fun TrainerCard(option: PtOption, bookable: Int?) {
    val p = LocalProfilePalette.current
    ProfileCard {
        Text(option.trainerName.ifBlank { tr("Huấn luyện viên của bạn", "Your trainer") },
            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(option.packageName, color = p.muted)
        if (option.remaining != null) {
            Text(tr("Còn ${option.remaining}/${option.totalSessions} buổi", "${option.remaining}/${option.totalSessions} sessions left"),
                color = p.accent, fontWeight = FontWeight.SemiBold)
            // Lịch đang chờ/đã xác nhận giữ chỗ một buổi (server cũng tính như vậy khi đặt).
            if (bookable != null && bookable < option.remaining) {
                Text(tr("Đang giữ chỗ ${option.remaining - bookable} buổi • còn đặt thêm được $bookable",
                    "${option.remaining - bookable} held by bookings • $bookable more to book"), color = p.muted)
            }
        }
    }
}

@Composable
private fun SlotPicker(option: PtOption, bookable: Int?, model: PtBookingViewModel) {
    val state by model.state.collectAsState()
    val p = LocalProfilePalette.current
    val days = BookingSlots.days(state.now).filter { it <= option.endDay }
    val day = state.selectedDay.takeIf { it in days } ?: days.firstOrNull() ?: return
    val takenDays = state.upcoming.map { booking -> days.lastOrNull { it <= booking.scheduledAt } }.toSet()

    ProfileSectionTitle(tr("Đặt lịch mới", "New booking"))
    Text(tr("Chọn ngày", "Pick a day"), color = p.muted)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        days.forEach {
            val week = BookingSlots.dayOfWeek(it)
            val name = if (week == 1) tr("CN", "Sun")
            else tr("T$week", listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat")[week - 2])
            Pill("$name\n${BookingSlots.dayOfMonth(it)}/${BookingSlots.month(it)}", it == day) { model.selectDay(it) }
        }
    }

    Text(tr("Chọn giờ", "Pick a time"), color = p.muted)
    val slots = BookingSlots.slots(day, state.now)
    when {
        day in takenDays -> Text(tr("Bạn đã có lịch trong ngày này.", "You already have a booking this day."), color = p.muted)
        slots.isEmpty() -> Text(tr("Hết giờ trong ngày, hãy chọn ngày khác.", "No times left today; pick another day."), color = p.muted)
        else -> {
            slots.chunked(4).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { slot ->
                        Pill(BookingSlots.time(slot), slot == state.selectedSlot, Modifier.weight(1f),
                            enabled = slot !in state.busySlots) { model.selectSlot(slot) }
                    }
                    repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            Text(tr("Giờ bị mờ đã có người đặt.", "Greyed times are already taken."), color = p.muted,
                style = MaterialTheme.typography.bodySmall)
        }
    }

    OutlinedTextField(state.note, model::onNote, Modifier.fillMaxWidth().testTag("booking_note"),
        label = { Text(tr("Ghi chú cho PT (không bắt buộc)", "Note for your trainer (optional)")) })

    val ready = state.selectedSlot in slots && day !in takenDays && state.selectedSlot !in state.busySlots &&
        bookable != 0 && !state.isSubmitting
    val label = when {
        state.isSubmitting -> tr("Đang gửi…", "Sending…")
        option.remaining == 0 -> tr("Đã hết buổi", "No sessions left")
        bookable == 0 -> tr("Các buổi còn lại đã được đặt hết", "All remaining sessions are booked")
        ready -> tr("Gửi yêu cầu • ", "Request • ") + BookingSlots.label(state.selectedSlot)
        else -> tr("Chọn giờ để gửi yêu cầu", "Pick a time first")
    }
    Button(
        onClick = { model.submit(option.membershipId) }, enabled = ready,
        colors = ButtonDefaults.buttonColors(containerColor = p.accent),
        shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("booking_submit")
    ) { Text(label) }
}

@Composable
private fun Pill(text: String, selected: Boolean, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val p = LocalProfilePalette.current
    Surface(
        onClick = onClick, enabled = enabled, modifier = modifier.heightIn(min = 48.dp), shape = RoundedCornerShape(14.dp),
        color = if (selected) p.tint else p.card,
        contentColor = when { selected -> p.accent; enabled -> p.text; else -> p.muted.copy(alpha = 0.4f) },
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) p.accent else p.border)
    ) {
        Box(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
            Text(text, textAlign = TextAlign.Center, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
        }
    }
}

@Composable
private fun BookingRow(booking: PtBooking, onCancel: (() -> Unit)?, onRespond: ((Boolean) -> Unit)? = null) {
    val p = LocalProfilePalette.current
    val status = when (booking.status) {
        PtBookingStatus.CONFIRMED -> tr("Đã xác nhận", "Confirmed")
        PtBookingStatus.REJECTED -> tr("Bị từ chối", "Rejected")
        PtBookingStatus.CANCELLED -> tr("Đã huỷ", "Cancelled")
        PtBookingStatus.PROPOSED -> tr("PT đề xuất giờ khác", "Trainer suggested a new time")
        PtBookingStatus.COMPLETED -> tr("Đã hoàn thành", "Completed")
        PtBookingStatus.ABSENT -> tr("Vắng mặt", "No-show")
        PtBookingStatus.EXPIRED -> tr("Hết hạn, PT chưa trả lời", "Expired without a reply")
        else -> if (onCancel == null) tr("Hết hạn, PT chưa trả lời", "Expired without a reply")
        else tr("Chờ PT xác nhận", "Waiting for your trainer")
    }
    ProfileCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(BookingSlots.label(booking.scheduledAt), fontWeight = FontWeight.SemiBold)
                Text(status, color = if (booking.status == PtBookingStatus.REJECTED) p.danger else p.accent)
                if (booking.reason.isNotBlank()) Text(booking.reason, color = p.muted)
                if (booking.note.isNotBlank()) Text(booking.note, color = p.muted)
                if (booking.charged) Text(tr("Đã trừ 1 buổi", "One session used"), color = p.muted)
                if (booking.status == PtBookingStatus.PROPOSED && onRespond != null) {
                    Text(tr("Giờ mới: ", "New time: ") + BookingSlots.label(booking.proposedAt), fontWeight = FontWeight.SemiBold)
                    Row {
                        TextButton(onClick = { onRespond(true) }) { Text(tr("Đồng ý", "Accept"), color = p.accent) }
                        TextButton(onClick = { onRespond(false) }) { Text(tr("Không đồng ý", "Decline"), color = p.danger) }
                    }
                }
            }
            if (onCancel != null) TextButton(onClick = onCancel) { Text(tr("Huỷ", "Cancel"), color = p.danger) }
        }
    }
}
