package com.kgyms.app.ui.admin.screens

import androidx.compose.foundation.lazy.items
import com.kgyms.app.ui.admin.components.AdminLazyPage
import com.kgyms.app.ui.admin.components.AdminIcons
import androidx.compose.ui.platform.testTag
import com.kgyms.app.ui.admin.components.color
import com.kgyms.app.data.model.ComplaintStatus
import com.kgyms.app.ui.admin.components.AdminChipGroup
import com.kgyms.app.ui.admin.components.AdminLoading
import com.kgyms.app.ui.admin.components.AdminInsight
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kgyms.app.ui.admin.components.AdminBadge
import com.kgyms.app.ui.admin.components.AdminCard
import com.kgyms.app.ui.admin.components.AdminColors
import com.kgyms.app.ui.admin.components.AdminLabel
import com.kgyms.app.ui.admin.components.AdminListRow
import com.kgyms.app.ui.admin.components.AdminMessage
import com.kgyms.app.ui.admin.components.AdminMessageEffect
import com.kgyms.app.ui.admin.components.AdminOutlinedButton
import com.kgyms.app.ui.admin.components.AdminPage
import com.kgyms.app.ui.admin.components.AdminPrimaryButton
import com.kgyms.app.ui.admin.components.AdminSection
import com.kgyms.app.ui.admin.components.AdminStatCard
import com.kgyms.app.ui.admin.components.AdminStatRow
import com.kgyms.app.ui.admin.components.AdminTextField
import com.kgyms.app.viewmodel.admin.AdminTone
import com.kgyms.app.viewmodel.admin.ComplaintViewModel

@Composable
fun ComplaintScreen(
    onComplaintClick: (String) -> Unit,
    viewModel: ComplaintViewModel = viewModel()
) {
    val state by viewModel.state.collectAsState()

    AdminLazyPage(header = {
        AdminStatRow { cell ->
            AdminStatCard("Mới", state.newCount, modifier = cell, tone = AdminTone.Critical)
            AdminStatCard("Đang xử lý", state.inProgressCount, modifier = cell, tone = AdminTone.Warning)
        }
        Spacer(modifier = Modifier.height(8.dp))
        AdminInsight("Bấm vào một khiếu nại để đọc nội dung và ghi cách xử lý.", tone = AdminTone.Info)
        Spacer(modifier = Modifier.height(12.dp))

        when {
            state.isLoading -> AdminLoading()
            state.errorMessage != null -> AdminMessage(state.errorMessage.orEmpty(), AdminTone.Critical)
            state.rows.isEmpty() -> AdminMessage("Chưa có khiếu nại nào", hint = "Khiếu nại hội viên gửi từ ứng dụng sẽ hiện ở đây để bạn phản hồi.",
                icon = AdminIcons.Chat)
        }
    }) {
        items(state.rows, key = { it.id }, contentType = { "complaint" }) { row ->
            AdminListRow(
                title = row.title,
                subtitle = row.subtitle,
                tone = row.tone,
                trailingText = row.statusLabel,
                icon = AdminIcons.Chat,
                onClick = { onComplaintClick(row.id) }
            )
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
fun ComplaintDetailScreen(
    complaintId: String,
    onMissing: () -> Unit,
    viewModel: ComplaintViewModel = viewModel()
) {
    val state by viewModel.state.collectAsState()
    val detail = state.details[complaintId]
    AdminMessageEffect(state.message, viewModel::onMessageShown)

    AdminPage {
        if (detail == null && state.isLoading) {
            AdminLoading()
            return@AdminPage
        }
        if (detail == null) {
            AdminMessage("Không có khiếu nại được chọn.")
            AdminOutlinedButton("Quay lại danh sách", onClick = onMissing)
            return@AdminPage
        }

        AdminCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    detail.code,
                    color = AdminColors.TextSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                AdminBadge(detail.statusLabel, detail.tone)
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(detail.title, color = AdminColors.TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(2.dp))
            Text(detail.reporter, color = AdminColors.TextSecondary, fontSize = 12.sp)
            Spacer(modifier = Modifier.height(10.dp))
            AdminLabel("Loại: ${detail.categoryLabel}")
            Spacer(modifier = Modifier.height(6.dp))
            Text(detail.description, color = AdminColors.TextPrimary, fontSize = 14.sp)
        }

        if (!detail.canRespond) {
            AdminSection("Phản hồi đã gửi")
            AdminCard(modifier = Modifier.testTag("complaint_resolved")) {
                Text("✓ Khiếu nại đã được giải quyết", color = AdminTone.Positive.color, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Spacer(modifier = Modifier.height(8.dp))
                Text(detail.response.ifBlank { "Không có nội dung phản hồi." }, color = AdminColors.TextPrimary, fontSize = 14.sp)
            }
            Spacer(modifier = Modifier.height(12.dp))
            AdminOutlinedButton("Quay lại danh sách", onClick = onMissing)
        } else {
            AdminSection("Phản hồi")
            AdminTextField(
                value = state.drafts[complaintId] ?: detail.response,
                onValueChange = { viewModel.onDraftChange(complaintId, it) },
                label = "Nhập nội dung xử lý",
                singleLine = false,
                tag = "admin_complaint_response"
            )
            Spacer(modifier = Modifier.height(12.dp))
            AdminLabel("Đánh dấu là")
            Spacer(modifier = Modifier.height(6.dp))
            val selected = state.chosenStatus[complaintId]
                ?: if (detail.status == ComplaintStatus.RESOLVED) ComplaintStatus.RESOLVED else ComplaintStatus.IN_PROGRESS
            AdminChipGroup(state.statusOptions, { it == selected }, { viewModel.onStatusSelected(complaintId, it) }, tagPrefix = "complaint_status")
            Spacer(modifier = Modifier.height(12.dp))
            AdminPrimaryButton("Gửi phản hồi", onClick = { viewModel.submitResponse(complaintId) }, loading = state.isSaving)
        }
    }
}
