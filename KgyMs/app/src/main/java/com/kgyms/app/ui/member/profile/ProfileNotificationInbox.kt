package com.kgyms.app.ui.member.profile

import androidx.compose.foundation.layout.*
import com.kgyms.app.data.model.NotificationType
import com.kgyms.app.R
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.Icon
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.BorderStroke
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.firebase.FirebaseApp
import com.kgyms.app.data.local.ProfileDevicePreferences
import com.kgyms.app.data.model.HomeNotification
import com.kgyms.app.data.repository.LanguageRepository
import com.kgyms.app.data.util.AppDates
import com.kgyms.app.viewmodel.home.MemberNotificationViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Hộp thư thông báo trong Hồ sơ: chưa đọc được tô nền và có chấm, giống danh sách của mạng xã hội. */
@Composable
internal fun ProfileNotificationInbox(uid: String?) {
    val hasFirebase = remember {
        try { FirebaseApp.getInstance(); true } catch (_: IllegalStateException) { false }
    }
    val model = if (uid != null && hasFirebase)
        viewModel<MemberNotificationViewModel>(key = "member-notifications:$uid") else null
    val all = model?.state?.collectAsState()?.value?.notifications.orEmpty()
    val context = LocalContext.current.applicationContext
    val filter = remember(context, uid) {
        uid?.let { ProfileDevicePreferences(context.getSharedPreferences(LanguageRepository.PREFS_NAME, 0), it).notificationInbox() }
    }
    val notifications = all.filter { filter?.shows(it) != false }

    // Nhớ những tin chưa đọc lúc mở để vẫn tô đậm sau khi đã đánh dấu đọc trên server.
    var fresh by rememberSaveable { mutableStateOf(listOf<String>()) }
    LaunchedEffect(notifications) {
        val unread = notifications.filter { !it.isRead }.map { it.id }
        if (unread.isNotEmpty()) {
            fresh = (fresh + unread).distinct()
            model?.markVisibleRead(notifications)
        }
    }
    var unreadOnly by rememberSaveable { mutableStateOf(false) }
    val shown = if (unreadOnly) notifications.filter { it.id in fresh || !it.isRead } else notifications
    val newCount = notifications.count { it.id in fresh || !it.isRead }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ProfileChoice(profileText("Tất cả", "All"), !unreadOnly, { unreadOnly = false }, Modifier.testTag("inbox_all"))
        val unreadLabel = profileText("Chưa đọc", "Unread")
        ProfileChoice(if (newCount > 0) "$unreadLabel ($newCount)" else unreadLabel, unreadOnly, { unreadOnly = true },
            Modifier.testTag("inbox_new"))
    }
    if (shown.isEmpty()) {
        EmptyInbox(unreadOnly)
    } else {
        val now = remember(shown) { System.currentTimeMillis() }
        // time có dạng "HH:mm dd/MM/yyyy": so phần ngày với hôm nay.
        val today = SimpleDateFormat("dd/MM/yyyy", Locale.ROOT).format(Date(now))
        val (todays, earlier) = shown.partition { it.time.substringAfter(' ') == today }
        listOf(profileText("Hôm nay", "Today") to todays, profileText("Trước đó", "Earlier") to earlier)
            .filter { it.second.isNotEmpty() }
            .forEach { (title, rows) ->
                ProfileSectionTitle(title)
                rows.forEach { notice ->
                    key(notice.id) { NotificationRow(notice, unread = !notice.isRead || notice.id in fresh, now = now) }
                }
            }
    }
}

@Composable
private fun EmptyInbox(unreadOnly: Boolean) {
    val p = LocalProfilePalette.current
    Column(Modifier.fillMaxWidth().padding(vertical = 48.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(88.dp).background(p.tint, CircleShape), contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.home_icon_notification), null, Modifier.size(40.dp), tint = p.accent)
        }
        Text(
            if (unreadOnly) profileText("Không có thông báo mới.", "No new notifications.")
            else profileText("Bạn chưa có thông báo nào.", "You have no notifications yet."),
            Modifier.testTag("inbox_empty"), fontWeight = FontWeight.SemiBold,
        )
        Text(profileText("Tin thanh toán, nhắc hạn gói và tin phòng tập sẽ hiện ở đây.",
            "Payments, expiry reminders and gym news show up here."),
            color = p.muted, fontSize = 13.sp, textAlign = TextAlign.Center)
    }
}

/** Biểu tượng theo loại tin, cùng cách phân nhóm với push: tin phòng tập / nhắc nhở / giao dịch. */
@Composable
private fun NotificationIcon(notice: HomeNotification) {
    val p = LocalProfilePalette.current
    val isReminder = notice.type == NotificationType.REMINDER
    val isGymNews = notice.type == NotificationType.PROMOTION ||
        notice.type == NotificationType.GENERAL && notice.broadcastId.isNotBlank()
    Box(Modifier.size(44.dp).background(if (isGymNews) Color.White else p.accent.copy(alpha = 0.16f), CircleShape),
        contentAlignment = Alignment.Center) {
        when {
            isGymNews -> Image(painterResource(R.drawable.notification_large_icon), null, Modifier.size(42.dp))
            isReminder -> Icon(painterResource(R.drawable.home_icon_notification), null, Modifier.size(22.dp), tint = p.accent)
            else -> Text("₫", color = p.accent, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun NotificationRow(notice: HomeNotification, unread: Boolean, now: Long) {
    val p = LocalProfilePalette.current
    var expanded by rememberSaveable(notice.id) { mutableStateOf(false) }
    Surface(onClick = { expanded = !expanded }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp),
        color = if (unread) p.tint else p.card, contentColor = p.text,
        border = BorderStroke(1.dp, if (unread) p.accent.copy(alpha = 0.5f) else p.border)) {
        Row(Modifier.padding(14.dp).animateContentSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            NotificationIcon(notice)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(notice.title, Modifier.weight(1f), fontWeight = if (unread) FontWeight.Bold else FontWeight.Medium)
                    if (unread) Surface(Modifier.size(10.dp), shape = CircleShape, color = p.accent) {}
                }
                Text(notice.message, color = p.muted, fontSize = 14.sp, maxLines = if (expanded) Int.MAX_VALUE else 2,
                    overflow = TextOverflow.Ellipsis)
                Text(relativeTime(notice.time, now), color = if (unread) p.accent else p.muted, fontSize = 12.sp)
            }
        }
    }
}

/** "HH:mm dd/MM/yyyy" → "5 phút trước"; quá 7 ngày hoặc không đọc được thì giữ nguyên. */
@Composable
private fun relativeTime(time: String, now: Long): String {
    val at = AppDates.parseTimestamp(time) ?: return time
    val minutes = (now - at) / 60_000
    return when {
        minutes < 0 -> time
        minutes < 1 -> profileText("Vừa xong", "Just now")
        minutes < 60 -> profileText("$minutes phút trước", "$minutes min ago")
        minutes < 24 * 60 -> profileText("${minutes / 60} giờ trước", "${minutes / 60} h ago")
        minutes < 7 * 24 * 60 -> profileText("${minutes / (24 * 60)} ngày trước", "${minutes / (24 * 60)} d ago")
        else -> time
    }
}
