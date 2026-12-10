package com.kgyms.app.ui.member.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.kgyms.app.ui.member.MemberButton
import com.kgyms.app.ui.member.memberAccentBrush
import com.kgyms.app.ui.member.memberElevatedSurface

private data class PrivacyTopic(
    val key: String,
    val title: String,
    val summary: String,
    /** Cặp (tiêu đề đoạn, nội dung). */
    val sections: List<Pair<String, String>>,
)

@Composable
internal fun PrivacyScreen(onBack: () -> Unit) {
    var opened by rememberSaveable { mutableStateOf("") }
    val topics = privacyTopics()
    ProfilePage(profileText("Quyền riêng tư", "Privacy"), onBack) {
        ProfileGroup {
            topics.forEachIndexed { index, topic ->
                if (index > 0) ProfileDivider()
                ProfileSettingRow(topic.title, topic.summary) { opened = topic.key }
            }
        }
    }
    topics.firstOrNull { it.key == opened }?.let { PrivacyDialog(it) { opened = "" } }
}

@Composable
private fun PrivacyDialog(topic: PrivacyTopic, onClose: () -> Unit) {
    val p = LocalProfilePalette.current
    Dialog(onDismissRequest = onClose) {
        Surface(shape = RoundedCornerShape(24.dp), color = memberElevatedSurface(p.card), contentColor = p.text,
            modifier = Modifier.fillMaxWidth().testTag("privacy_dialog")) {
            Column {
                Column(
                    Modifier.fillMaxWidth().background(memberAccentBrush()).padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(topic.title, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    Text(topic.summary, color = Color.White, fontSize = 13.sp)
                }
                // weight(fill = false): nội dung dài thì cuộn, nút đóng luôn nằm trong hộp thoại.
                Column(
                    Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    topic.sections.forEach { (heading, body) ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(heading, color = p.accent, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                            Text(body, fontSize = 14.sp, lineHeight = 21.sp)
                        }
                    }
                }
                MemberButton(onClick = onClose,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp).testTag("privacy_dialog_close")) {
                    Text(profileText("Đã hiểu", "Got it"), fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun privacyTopics(): List<PrivacyTopic> = listOf(
    PrivacyTopic(
        "policy",
        profileText("Chính sách quyền riêng tư", "Privacy Policy"),
        profileText("KgyMs thu thập gì và dùng để làm gì", "What KgyMs collects and why"),
        listOf(
            profileText("Lưu ý", "Please note") to profileText(
                "KgyMs là đồ án môn học và chưa có văn bản pháp lý chính thức. Nội dung dưới đây mô tả cách ứng dụng đang hoạt động.",
                "KgyMs is a course project and has no official legal policy yet. The text below describes how the app currently works."),
            profileText("Thông tin được thu thập", "What we collect") to profileText(
                "Họ tên, email, số điện thoại, ngày sinh, giới tính, cân nặng và chiều cao bạn cung cấp. Trong quá trình sử dụng còn có gói tập, hóa đơn, lần điểm danh, lịch tập và kế hoạch dinh dưỡng.",
                "The name, email, phone number, date of birth, gender, weight and height you provide. Using the app also creates memberships, invoices, check-ins, workout schedules and nutrition plans."),
            profileText("Mục đích sử dụng", "How it is used") to profileText(
                "Quản lý hội viên, xác nhận thanh toán, điểm danh tại phòng tập, theo dõi việc tập luyện, nhắc gói sắp hết hạn và gửi thông báo của phòng tập.",
                "To manage your membership, confirm payments, check you in at the gym, track your training, remind you before a plan expires and send gym news."),
            profileText("Ai có thể xem", "Who can see it") to profileText(
                "Bạn xem được thông tin của mình. Quản trị phòng tập xem được hồ sơ, gói tập, hóa đơn, điểm danh và kết quả buổi tập để vận hành. PT được phân công xem được phần liên quan đến việc hướng dẫn bạn. Hội viên khác không xem được thông tin của bạn.",
                "You can see your own information. Gym administrators can see your profile, memberships, invoices, check-ins and workout results to run the gym. An assigned trainer sees what relates to coaching you. Other members cannot see your information."),
            profileText("Dịch vụ bên ngoài", "Outside services") to profileText(
                "Ứng dụng dùng dịch vụ đám mây để đăng nhập, lưu dữ liệu và gửi thông báo, cùng đối tác thanh toán để xác nhận chuyển khoản.",
                "The app relies on cloud services for sign-in, data storage and notifications, and on a payment partner to confirm bank transfers."),
        ),
    ),
    PrivacyTopic(
        "data",
        profileText("Dữ liệu & quyền truy cập", "Data & Permissions"),
        profileText("Dữ liệu nằm ở đâu, ứng dụng xin quyền gì", "Where data lives and what the app asks for"),
        listOf(
            profileText("Lưu theo tài khoản", "Saved with your account") to profileText(
                "Thông tin cá nhân được lưu theo tài khoản của bạn, cùng với gói tập, thanh toán, điểm danh, lịch tập và dinh dưỡng. Đăng nhập trên máy khác vẫn xem lại được.",
                "Personal details are saved with your account, along with memberships, payments, check-ins, workouts and nutrition. You can see them again after signing in on another phone."),
            profileText("Lưu trên điện thoại này", "Saved on this phone") to profileText(
                "Ảnh đại diện, mục tiêu tập luyện, tùy chọn thông báo, giao diện và ngôn ngữ.",
                "Your profile photo, fitness goals, notification options, theme and language."),
            profileText("Tin nhắn với PT", "Chat with your trainer") to profileText(
                "Chỉ bạn và huấn luyện viên được phân công xem được trong ứng dụng. Ảnh và video gửi kèm lưu trên dịch vụ bên ngoài, ai có đường dẫn đều mở được.",
                "Only you and your assigned trainer can see it in the app. Shared photos and videos are stored on an outside service and anyone with the link can open them."),
            profileText("Camera", "Camera") to profileText("Dùng để quét mã QR khi điểm danh.", "Used to scan the QR code when you check in."),
            profileText("Thông báo", "Notifications") to profileText(
                "Dùng để báo thanh toán, nhắc hạn gói và tin phòng tập. Bạn có thể tắt từng loại trong mục Thông báo.",
                "Used for payment updates, expiry reminders and gym news. You can turn each type off under Notifications."),
            profileText("Internet và cuộc gọi", "Internet and calls") to profileText(
                "Internet dùng để đồng bộ dữ liệu. Khi bạn bấm hotline, ứng dụng chỉ mở trình quay số, không tự gọi.",
                "Internet is used to sync data. Tapping the hotline only opens your dialer; the app never places a call by itself."),
            profileText("Thay đổi quyền", "Changing permissions") to profileText(
                "Vào Cài đặt của điện thoại, chọn KgyMs để bật hoặc tắt quyền. Tắt camera thì không quét được mã điểm danh.",
                "Open your phone's Settings and choose KgyMs. Without the camera you cannot scan check-in codes."),
        ),
    ),
    PrivacyTopic(
        "account",
        profileText("Quyền riêng tư tài khoản", "Account Privacy"),
        profileText("Đăng nhập, bảo mật và xóa tài khoản", "Sign-in, security and deletion"),
        listOf(
            profileText("Đăng nhập", "Signing in") to profileText(
                "Bạn đăng nhập bằng email hoặc Google. Phòng tập không xem được mật khẩu của bạn.",
                "You sign in with email or Google. The gym cannot see your password."),
            profileText("Email và mật khẩu", "Email and password") to profileText(
                "Email mới chỉ có hiệu lực sau khi bạn xác nhận. Đổi mật khẩu trong Cài đặt; tài khoản Google thì đổi tại Google.",
                "A new email takes effect after you verify it. Change your password in Settings; Google accounts change it with Google."),
            profileText("Đăng xuất", "Signing out") to profileText(
                "Sau khi đăng xuất, điện thoại này thôi nhận thông báo của tài khoản đó.",
                "After you sign out, this phone stops receiving that account's notifications."),
            profileText("Xóa tài khoản", "Deleting your account") to profileText(
                "Vào Cài đặt, chọn Xóa tài khoản. Hồ sơ, thông báo, lịch tập, dinh dưỡng và điểm danh bị xóa, không khôi phục được. Phòng tập vẫn giữ hóa đơn, lịch sử gói đã mua và nhật ký hoạt động để đối chiếu sổ sách.",
                "Go to Settings and choose Delete account. Your profile, notifications, workouts, nutrition and check-ins are removed for good. The gym keeps invoices, purchased plan history and activity logs for its records."),
            profileText("Giữ tài khoản an toàn", "Staying safe") to profileText(
                "Dùng mật khẩu mạnh, không dùng chung tài khoản và đăng xuất khi dùng máy của người khác.",
                "Use a strong password, do not share your account and sign out on other people's phones."),
        ),
    ),
)
