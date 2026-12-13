package com.kgyms.app.ui.admin.screens

import androidx.compose.foundation.lazy.items
import com.kgyms.app.ui.admin.components.AdminLazyPage
import androidx.compose.foundation.layout.width
import com.kgyms.app.ui.admin.components.AdminIcons
import com.kgyms.app.ui.admin.components.AdminIconCircle
import com.kgyms.app.ui.admin.components.AdminOutlinedButton
import com.kgyms.app.ui.admin.components.AdminSheetActions
import com.kgyms.app.ui.admin.components.AdminConfirmSheet
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kgyms.app.ui.admin.components.AdminBadge
import com.kgyms.app.ui.admin.components.AdminCard
import com.kgyms.app.ui.admin.components.AdminChipGroup
import com.kgyms.app.ui.admin.components.AdminColors
import com.kgyms.app.ui.admin.components.AdminLoading
import com.kgyms.app.ui.admin.components.AdminMessage
import com.kgyms.app.ui.admin.components.AdminMessageEffect
import com.kgyms.app.ui.admin.components.AdminPage
import com.kgyms.app.ui.admin.components.AdminTextField
import com.kgyms.app.viewmodel.admin.AdminTone
import com.kgyms.app.viewmodel.admin.PtBookingAdminViewModel
import com.kgyms.app.viewmodel.admin.PtBookingRowUi

/** Admin theo dõi lịch PT; can thiệp khi PT không trả lời hoặc quên ghi nhận. */
@Composable
fun PtBookingAdminScreen(viewModel: PtBookingAdminViewModel = viewModel()) {
    val state by viewModel.state.collectAsState()
    var rejecting by remember { mutableStateOf<PtBookingRowUi?>(null) }
    var reason by remember { mutableStateOf("") }
    var reverting by remember { mutableStateOf<PtBookingRowUi?>(null) }
    // Ghi nhận buổi (Hoàn thành / Vắng) trừ buổi của hội viên nên hỏi lại trước.
    var recording by remember { mutableStateOf<Pair<PtBookingRowUi, String>?>(null) }
    AdminMessageEffect(state.message, viewModel::onMessageShown)

    AdminLazyPage(header = {
        AdminChipGroup(state.filters, { it == state.filter }, viewModel::onFilterSelected, tagPrefix = "booking_filter")
        Spacer(modifier = Modifier.height(10.dp))
        when {
            state.isLoading -> AdminLoading()
            state.errorMessage != null -> AdminMessage(state.errorMessage.orEmpty(), AdminTone.Critical)
            state.rows.isEmpty() -> AdminMessage("Không có lịch hẹn nào", hint = "Lịch cần admin xử lý (PT chưa trả lời, chưa ghi nhận buổi) sẽ hiện ở đây.",
                icon = AdminIcons.Calendar)
        }
    }) {
        if (state.isLoading || state.errorMessage != null) return@AdminLazyPage
        items(state.rows, key = { it.id }, contentType = { "booking" }) { row ->
            AdminCard(modifier = Modifier.testTag("booking_${row.id}")) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AdminIconCircle(AdminIcons.Calendar, row.tone)
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(row.title, color = AdminColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f))
                    AdminBadge(row.statusLabel, row.tone)
                }
                Text(row.detail, color = AdminColors.TextSecondary, fontSize = 12.sp)
                if (row.note.isNotBlank()) Text(row.note, color = AdminColors.TextSecondary, fontSize = 12.sp)
                val idle = state.busyId.isBlank()
                val confirmText = if (state.busyId == row.id) "Đang xử lý…" else "Xác nhận"
                val reject = { reason = ""; rejecting = row }
                if (row.canConfirm && row.canReject) {
                    AdminSheetActions("Từ chối", reject, confirmText, { viewModel.decide(row, "confirm") },
                        enabled = idle, dismissTone = AdminTone.Critical)
                }
                if (row.canRecord) {
                    AdminSheetActions("Vắng", { recording = row to "absent" }, "Hoàn thành",
                        { recording = row to "complete" }, enabled = idle, dismissTone = AdminTone.Critical)
                }
                if (row.canRevert) {
                    Spacer(modifier = Modifier.height(8.dp))
                    AdminOutlinedButton("Trả lại buổi", onClick = { reverting = row }, tone = AdminTone.Warning, enabled = idle)
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }

    recording?.let { (row, decision) ->
        val absent = decision == "absent"
        AdminConfirmSheet(
            title = if (absent) "Ghi nhận hội viên vắng?" else "Ghi nhận buổi đã tập?",
            message = row.title + "\n" + if (absent) "Hội viên vắng không báo trước vẫn bị trừ 1 buổi."
                else "Buổi này sẽ được trừ khỏi gói của hội viên.",
            confirmText = if (absent) "Ghi vắng" else "Hoàn thành",
            onConfirm = { viewModel.decide(row, decision); recording = null },
            onDismiss = { recording = null },
            tone = if (absent) AdminTone.Critical else AdminTone.Positive,
            dismissText = "Đóng"
        ) {}
    }

    reverting?.let { row ->
        AdminConfirmSheet(
            title = "Trả lại buổi tập?",
            message = row.title,
            confirmText = "Trả lại",
            onConfirm = { viewModel.decide(row, "revert"); reverting = null },
            onDismiss = { reverting = null },
            tone = AdminTone.Warning,
            dismissText = "Đóng"
        ) {}
    }

    rejecting?.let { row ->
        AdminConfirmSheet(
            title = "Từ chối lịch hẹn?",
            message = row.title,
            confirmText = "Từ chối",
            onConfirm = { viewModel.decide(row, "reject", reason); rejecting = null },
            onDismiss = { rejecting = null },
            tone = AdminTone.Critical,
            dismissText = "Đóng"
        ) {
            AdminTextField(reason, { reason = it.take(300) }, "Lý do (hội viên sẽ thấy)", singleLine = false)
        }
    }
}
