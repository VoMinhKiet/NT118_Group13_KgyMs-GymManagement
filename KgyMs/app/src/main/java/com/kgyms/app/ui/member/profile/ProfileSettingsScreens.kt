package com.kgyms.app.ui.member.profile

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import com.kgyms.app.data.local.ProfileDevicePreferences
import com.kgyms.app.data.local.PushPreferences
import com.kgyms.app.push.NotificationPermissionState
import com.kgyms.app.push.rememberNotificationPermissionState
import com.kgyms.app.data.repository.LanguageRepository
import kotlinx.coroutines.launch
import com.kgyms.app.ui.member.MemberTextButton as TextButton

@Composable
internal fun SettingsScreen(dark: Boolean, language: String, onBack: () -> Unit, onNavigate: (ProfileDestination) -> Unit, onDeleteAccount: () -> Unit) {
    ProfilePage(profileText("Cài đặt", "Settings"), onBack) {
        ProfileSectionTitle(profileText("Hiển thị & thông báo", "Display & notifications"))
        ProfileGroup {
            ProfileSettingRow(
                profileText("Giao diện & ngôn ngữ", "Theme & Language"),
                detail = (if (dark) profileText("Tối", "Dark") else profileText("Sáng", "Light")) + " • " + if (language == "vi") "Tiếng Việt" else "English",
                leadingIcon = Icons.Filled.Settings,
            ) { onNavigate(ProfileDestination.Appearance) }
            ProfileDivider()
            ProfileSettingRow(profileText("Thông báo", "Notifications"), leadingIcon = Icons.Filled.Notifications) { onNavigate(ProfileDestination.Notifications) }
        }
        ProfileSectionTitle(profileText("Bảo mật", "Security"))
        ProfileGroup {
            ProfileSettingRow(profileText("Mật khẩu", "Password"), leadingIcon = Icons.Filled.Lock) { onNavigate(ProfileDestination.Password) }
            ProfileDivider()
            ProfileSettingRow(profileText("Quyền riêng tư", "Privacy"), leadingIcon = Icons.Filled.Info) { onNavigate(ProfileDestination.Privacy) }
        }
        ProfileSectionTitle(profileText("Tài khoản", "Account"))
        ProfileGroup {
            ProfileSettingRow(profileText("Thẻ hội viên", "Membership cards"), leadingIcon = Icons.Filled.AccountCircle) { onNavigate(ProfileDestination.MembershipCards) }
            ProfileDivider()
            ProfileSettingRow(profileText("Xóa tài khoản", "Delete account"), leadingIcon = Icons.Filled.Delete) { onDeleteAccount() }
        }
    }
}

@Composable
internal fun NotificationSettingsScreen(onBack: () -> Unit, uid: String?, inbox: @Composable () -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    ProfilePage(profileText("Thông báo", "Notifications"), onBack) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ProfileChoice(profileText("Đã nhận", "Inbox"), tab == 0, { tab = 0 }, Modifier.weight(1f).testTag("notification_tab_inbox"))
            ProfileChoice(profileText("Tùy chỉnh", "Preferences"), tab == 1, { tab = 1 }, Modifier.weight(1f).testTag("notification_tab_settings"))
        }
        if (tab == 0) inbox() else NotificationSwitches(uid)
    }
}

@Composable
private fun NotificationSwitches(uid: String?) {
    val context = LocalContext.current
    val storage = remember(context, uid) {
        uid?.let { ProfileDevicePreferences(context.getSharedPreferences(LanguageRepository.PREFS_NAME, 0), it) }
    }
    val permission = rememberNotificationPermissionState()
    if (!permission.enabled) {
        ProfileCard {
            Text(profileText("Thông báo đang bị tắt trên điện thoại", "Notifications are turned off on your phone"),
                color = LocalProfilePalette.current.danger)
            ProfilePrimaryButton(profileText("Bật thông báo", "Turn on notifications"), tag = "notification_permission", onClick = permission::request)
        }
    }
    ProfileSectionTitle(profileText("Nhận thông báo về", "Notify me about"))
    ProfileGroup {
        NotificationToggle(profileText("Thanh toán", "Payments"), "transactions", storage,
            profileText("Thanh toán thành công, hóa đơn", "Payment confirmations and invoices"))
        ProfileDivider()
        NotificationToggle(profileText("Tin phòng tập", "Gym news"), "general", storage,
            profileText("Thông báo chung và ưu đãi", "Announcements and offers"))
        ProfileDivider()
        NotificationToggle(profileText("Nhắc nhở", "Reminders"), "reminders", storage,
            profileText("Gói sắp hết hạn", "Plan about to expire"))
    }
    ProfileSectionTitle(profileText("Cách báo", "How to notify"))
    ProfileGroup {
        NotificationToggle(profileText("Âm thanh", "Sound"), "sound", storage)
        ProfileDivider()
        NotificationToggle(profileText("Rung", "Vibration"), "vibration", storage)
        ProfileDivider()
        NotificationToggle(profileText("Im lặng ban đêm", "Quiet at night"), "dnd", storage, "22:00 – 07:00")
        ProfileDivider()
        NotificationToggle(profileText("Hiện trên màn hình khóa", "Show on lock screen"), "lock", storage)
    }
    TextButton(onClick = { NotificationPermissionState.openSystemSettings(context) }, modifier = Modifier.testTag("notification_system_settings")) {
        Text(profileText("Mở cài đặt thông báo của điện thoại", "Open phone notification settings"))
    }
}

@Composable
private fun NotificationToggle(title: String, key: String, storage: ProfileDevicePreferences?, description: String? = null) {
    val default = PushPreferences.DEFAULTS.getValue(key)
    var selected by rememberSaveable(storage) { mutableStateOf(storage?.notification(key, default) ?: default) }
    var saving by remember(storage) { mutableStateOf(false) }
    var failed by remember(storage) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium)
            val status = when {
                saving -> profileText("Đang lưu…", "Saving…")
                failed -> profileText("Chưa lưu được. Hãy thử lại.", "Could not save. Please retry.")
                else -> description
            }
            if (status != null) Text(status, style = MaterialTheme.typography.bodySmall,
                color = if (failed) LocalProfilePalette.current.danger else LocalProfilePalette.current.muted)
        }
        Switch(checked = selected, enabled = !saving, onCheckedChange = { next ->
            if (storage == null) selected = next else {
                saving = true
                scope.launch {
                    try {
                        failed = !storage.saveNotification(key, next)
                        if (!failed) selected = next
                    } finally { saving = false }
                }
            }
        }, modifier = Modifier.testTag("notification_$key").semantics { contentDescription = title })
    }
}

@Composable
internal fun ThemeLanguageScreen(dark: Boolean, language: String, onBack: () -> Unit, onSave: (Boolean, String) -> Unit) {
    var draftDark by rememberSaveable(dark) { mutableStateOf(dark) }
    var draftLanguage by rememberSaveable(language) { mutableStateOf(language) }
    ProfilePage(profileText("Giao diện & ngôn ngữ", "Theme & Language"), onBack) {
        ProfileHeading(profileText("Cá nhân hóa", "Personalize"), profileText("Xem trước giao diện cho toàn bộ Member.", "Preview the appearance for all Member screens."))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ProfileChoice(profileText("Tối", "Dark"), draftDark, { draftDark = true }, Modifier.weight(1f).testTag("theme_dark"))
            ProfileChoice(profileText("Sáng", "Light"), !draftDark, { draftDark = false }, Modifier.weight(1f).testTag("theme_light"))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ProfileChoice(profileText("Tiếng Việt", "Vietnamese"), draftLanguage == "vi", { draftLanguage = "vi" }, Modifier.weight(1f).testTag("language_vi"))
            ProfileChoice(profileText("Tiếng Anh", "English"), draftLanguage == "en", { draftLanguage = "en" }, Modifier.weight(1f).testTag("language_en"))
        }
        MemberShellAppearance(draftDark, draftLanguage) {
            ProfileCard {
                ProfileHeading(profileText("Xem trước", "Preview"))
                Text(profileText("Hồ sơ của bạn", "Your profile"), style = MaterialTheme.typography.bodyMedium)
                Surface(
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(profileText("Màu nhấn", "Accent color"), modifier = Modifier.padding(16.dp))
                }
            }
        }
        ProfilePrimaryButton(profileText("Lưu thay đổi", "Save Changes")) { onSave(draftDark, draftLanguage) }
    }
}
