package com.kgyms.app.ui.member.profile

import androidx.compose.foundation.layout.*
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

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ProfileChoice(profileText("Tất cả", "All"), !unreadOnly, { unreadOnly = false }, Modifier.testTag("inbox_all"))
        ProfileChoice(profileText("Mới", "New"), unreadOnly, { unreadOnly = true }, Modifier.testTag("inbox_new"))
    }
    if (shown.isEmpty()) {
        Text(
            if (unreadOnly) profileText("Không có thông báo mới.", "No new notifications.")
            else profileText("Bạn chưa có thông báo nào.", "You have no notifications yet."),
            Modifier.padding(vertical = 24.dp).testTag("inbox_empty"),
            color = LocalProfilePalette.current.muted,
        )
    } else {
        val now = remember(shown) { System.currentTimeMillis() }
        ProfileGroup {
            shown.forEachIndexed { index, notice ->
                if (index > 0) ProfileDivider()
                NotificationRow(notice, unread = !notice.isRead || notice.id in fresh, now = now)
            }
        }
    }
}

@Composable
private fun NotificationRow(notice: HomeNotification, unread: Boolean, now: Long) {
    val p = LocalProfilePalette.current
    var expanded by rememberSaveable(notice.id) { mutableStateOf(false) }
    Surface(onClick = { expanded = !expanded }, modifier = Modifier.fillMaxWidth(),
        color = if (unread) p.tint else p.card, contentColor = p.text) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(notice.title, fontWeight = if (unread) FontWeight.Bold else FontWeight.Medium)
                Text(notice.message, color = p.muted, fontSize = 14.sp, maxLines = if (expanded) Int.MAX_VALUE else 2,
                    overflow = TextOverflow.Ellipsis)
                Text(relativeTime(notice.time, now), color = if (unread) p.accent else p.muted, fontSize = 12.sp)
            }
            if (unread) Surface(Modifier.size(10.dp), shape = CircleShape, color = p.accent) {}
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
