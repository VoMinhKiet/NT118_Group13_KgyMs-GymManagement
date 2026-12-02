package com.kgyms.app.ui.member.profile

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kgyms.app.data.model.Complaint
import com.kgyms.app.data.model.ComplaintCategory
import com.kgyms.app.data.model.ComplaintStatus
import com.kgyms.app.viewmodel.profile.ComplaintNotice
import com.kgyms.app.viewmodel.profile.MemberComplaintViewModel

@Composable
internal fun MemberComplaintScreen(
    onBack: () -> Unit,
    onFaq: () -> Unit,
    onContact: () -> Unit,
    viewModel: MemberComplaintViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsState()
    val palette = LocalProfilePalette.current
    val english = profileText("vi", "en") == "en"

    ProfilePage(profileText("Khiếu nại & góp ý", "Complaints & Feedback"), onBack) {
        SupportTabs(SupportTab.Complaint, onFaq = onFaq, onContact = onContact, onComplaint = {})
        if (!state.signedIn) {
            Text(profileText("Bạn cần đăng nhập để gửi khiếu nại.", "Sign in to send a complaint."), color = palette.muted)
            return@ProfilePage
        }

        ProfileSectionTitle(profileText("Gửi khiếu nại mới", "New complaint"))
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ComplaintCategory.all.forEach { category ->
                ProfileChoice(
                    ComplaintCategory.label(category, english), state.category == category,
                    { viewModel.onCategory(category) }, Modifier.testTag("complaint_category_$category"),
                )
            }
        }
        ProfileField(profileText("Tiêu đề", "Subject"), state.title, viewModel::onTitle, "complaint_title")
        ProfileField(profileText("Nội dung", "Details"), state.description, viewModel::onDescription, "complaint_description", minLines = 4)
        state.notice?.let { notice ->
            Text(
                when (notice) {
                    ComplaintNotice.Sent -> profileText("Đã gửi. Phản hồi sẽ hiện ở danh sách bên dưới.", "Sent. Replies will appear in the list below.")
                    ComplaintNotice.Queued -> profileText("Chưa có mạng, khiếu nại sẽ tự gửi khi kết nối lại.", "You are offline. It will be sent once you reconnect.")
                    ComplaintNotice.Failed -> profileText("Không gửi được. Vui lòng thử lại.", "Could not send. Please try again.")
                    ComplaintNotice.Incomplete -> profileText("Vui lòng nhập tiêu đề và nội dung.", "Enter a subject and details.")
                },
                color = if (notice == ComplaintNotice.Failed || notice == ComplaintNotice.Incomplete) palette.danger else palette.accent,
            )
        }
        ProfilePrimaryButton(
            if (state.isSending) profileText("Đang gửi…", "Sending…") else profileText("Gửi khiếu nại", "Send complaint"),
            tag = "complaint_send", enabled = !state.isSending, onClick = viewModel::send,
        )

        ProfileSectionTitle(profileText("Đã gửi", "Your complaints"))
        when {
            state.isLoading -> Text(profileText("Đang tải…", "Loading…"), color = palette.muted)
            state.loadFailed -> Text(profileText("Không tải được danh sách khiếu nại.", "Could not load your complaints."), color = palette.danger)
            state.history.isEmpty() -> Text(profileText("Bạn chưa gửi khiếu nại nào.", "You have not sent any complaints."), color = palette.muted)
            else -> state.history.forEach { ComplaintHistoryCard(it, english) }
        }
    }
}

@Composable
private fun ComplaintHistoryCard(complaint: Complaint, english: Boolean) {
    val palette = LocalProfilePalette.current
    ProfileCard {
        Text(complaint.title, fontWeight = FontWeight.SemiBold)
        Text(
            "${complaint.code} • ${ComplaintCategory.label(complaint.category, english)} • ${complaint.createdAt}",
            color = palette.muted, fontSize = 12.sp,
        )
        Text(ComplaintStatus.label(complaint.status, english), color = palette.accent, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
        Text(complaint.description, fontSize = 14.sp)
        if (complaint.response.isNotBlank()) {
            ProfileDivider()
            Text(profileText("Phản hồi từ phòng tập", "Reply from the gym"), color = palette.muted, fontSize = 12.sp)
            Text(complaint.response, fontSize = 14.sp)
        }
    }
}
