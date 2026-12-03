package com.kgyms.app.ui.admin.screens

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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

/** Admin xác nhận hoặc từ chối lịch hẹn PT của hội viên. */
@Composable
fun PtBookingAdminScreen(viewModel: PtBookingAdminViewModel = viewModel()) {
    val state by viewModel.state.collectAsState()
    var rejecting by remember { mutableStateOf<PtBookingRowUi?>(null) }
    var reason by remember { mutableStateOf("") }
    AdminMessageEffect(state.message, viewModel::onMessageShown)

    AdminPage {
        AdminChipGroup(state.filters, { it == state.filter }, viewModel::onFilterSelected, tagPrefix = "booking_filter")
        Spacer(modifier = Modifier.height(10.dp))
        when {
            state.isLoading -> AdminLoading()
            state.errorMessage != null -> AdminMessage(state.errorMessage.orEmpty(), AdminTone.Critical)
            state.rows.isEmpty() -> AdminMessage("Không có lịch hẹn nào.")
            else -> state.rows.forEach { row ->
                AdminCard(modifier = Modifier.testTag("booking_${row.id}")) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(row.title, color = AdminColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f))
                        AdminBadge(row.statusLabel, row.tone)
                    }
                    Text(row.detail, color = AdminColors.TextSecondary, fontSize = 12.sp)
                    if (row.note.isNotBlank()) Text(row.note, color = AdminColors.TextSecondary, fontSize = 12.sp)
                    Row {
                        if (row.canConfirm) {
                            TextButton(onClick = { viewModel.decide(row, true) }, enabled = state.busyId.isBlank()) {
                                Text(if (state.busyId == row.id) "Đang xử lý…" else "Xác nhận", color = AdminColors.Primary,
                                    fontWeight = FontWeight.SemiBold)
                            }
                        }
                        if (row.canReject) {
                            TextButton(onClick = { reason = ""; rejecting = row }, enabled = state.busyId.isBlank()) {
                                Text("Từ chối", color = AdminColors.TextSecondary)
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }

    rejecting?.let { row ->
        AlertDialog(
            onDismissRequest = { rejecting = null },
            title = { Text("Từ chối lịch hẹn?") },
            text = { AdminTextField(reason, { reason = it.take(300) }, "Lý do (hội viên sẽ thấy)", singleLine = false) },
            confirmButton = {
                TextButton(onClick = { viewModel.decide(row, false, reason); rejecting = null }) { Text("Từ chối") }
            },
            dismissButton = { TextButton(onClick = { rejecting = null }) { Text("Đóng") } }
        )
    }
}
