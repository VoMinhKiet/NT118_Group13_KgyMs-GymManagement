package com.kgyms.app.ui.admin.screens

import com.kgyms.app.ui.admin.components.rememberPressScale
import androidx.compose.foundation.LocalIndication
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import com.kgyms.app.viewmodel.admin.DetailFieldUi
import com.kgyms.app.viewmodel.admin.AssetUnitUi
import com.kgyms.app.data.model.AssetStatus
import com.kgyms.app.ui.admin.components.AdminRowShape
import com.kgyms.app.ui.admin.components.AdminTextField
import com.kgyms.app.ui.admin.components.AdminChipGroup
import com.kgyms.app.ui.admin.components.AdminSheetActions
import com.kgyms.app.ui.admin.components.AdminSheet
import com.kgyms.app.ui.admin.components.AdminIcons
import com.kgyms.app.ui.admin.components.AdminListRow
import com.kgyms.app.ui.admin.components.AdminSection
import com.kgyms.app.ui.admin.components.AdminConfirmSheet
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kgyms.app.ui.admin.components.AdminCard
import com.kgyms.app.ui.admin.components.AdminColors
import com.kgyms.app.ui.admin.components.AdminLabel
import com.kgyms.app.ui.admin.components.AdminLoading
import com.kgyms.app.ui.admin.components.AdminMessage
import com.kgyms.app.ui.admin.components.AdminMessageEffect
import com.kgyms.app.ui.admin.components.AdminOutlinedButton
import com.kgyms.app.ui.admin.components.AdminPage
import com.kgyms.app.ui.admin.components.color
import com.kgyms.app.viewmodel.admin.AdminTone
import com.kgyms.app.viewmodel.admin.AssetViewModel

@Composable
fun AssetDetailScreen(
    assetId: String,
    onBack: () -> Unit,
    viewModel: AssetViewModel = viewModel()
) {
    val state by viewModel.state.collectAsState()
    val detail = viewModel.detail(assetId)
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

    AdminMessageEffect(state.message, viewModel::onMessageShown)

    AdminPage {
        when {
            state.isLoading -> AdminLoading()
            detail == null -> AdminMessage(state.errorMessage ?: "Không tìm thấy tài sản này (có thể đã bị xóa).")
            else -> {
                AdminCard {
                    Text(detail.name, color = AdminColors.TextPrimary, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                    Text(detail.location, color = AdminColors.TextSecondary, fontSize = 12.sp)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(detail.summary, color = detail.statusTone.color, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text(detail.lastCheck, color = AdminColors.TextSecondary, fontSize = 11.sp)
                }

                AdminSection("Từng máy")
                detail.units.chunked(4).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { unit ->
                            UnitTile(unit, Modifier.weight(1f)) { viewModel.openUnit(assetId, unit.number) }
                        }
                        repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }
                Text("✓ bình thường   ! bảo trì   ✕ hỏng. Bấm vào máy để cập nhật.",
                    color = AdminColors.TextSecondary, fontSize = 11.sp)

                if (detail.problems.isNotEmpty()) {
                    AdminSection("Cần xử lý (${detail.problems.size})")
                    detail.problems.forEach { unit ->
                        AdminListRow(
                            title = "Máy #${unit.number} • ${unit.statusLabel}",
                            subtitle = unit.note.ifBlank { "Chưa ghi chú" },
                            tone = unit.tone,
                            icon = AdminIcons.Alert,
                            onClick = { viewModel.openUnit(assetId, unit.number) }
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }

                AdminSection("Thông tin")
                DetailFields(detail.fields.map { DetailFieldUi(it.first, it.second) })

                if (detail.description.isNotBlank()) {
                    AdminCard {
                        AdminLabel("Mô tả")
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(detail.description, color = AdminColors.TextPrimary, fontSize = 14.sp)
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }

                AdminOutlinedButton(
                    text = "Xóa tài sản",
                    onClick = { confirmDelete = true },
                    tone = AdminTone.Critical,
                    loading = state.deletingId == assetId,
                    tag = "asset_delete_button"
                )
            }
        }
    }

    state.unitForm?.takeIf { it.assetId == assetId }?.let { form ->
        AdminSheet(viewModel::closeUnit) {
            Text("${form.assetName} • Máy #${form.number}", color = AdminColors.TextPrimary, fontSize = 19.sp,
                fontWeight = FontWeight.Bold)
            AdminChipGroup(state.statusOptions, { it == form.status }, { viewModel.onUnitChange(form.copy(status = it)) },
                tagPrefix = "unit_status")
            if (form.status != AssetStatus.WORKING) {
                AdminTextField(form.note, { viewModel.onUnitChange(form.copy(note = it)) }, "Máy đang bị gì? *",
                    singleLine = false, tag = "unit_note")
            }
            form.error?.let { Text(it, color = AdminTone.Critical.color, fontSize = 12.sp) }
            AdminSheetActions("Đóng", viewModel::closeUnit, if (form.isSaving) "Đang lưu…" else "Lưu",
                viewModel::submitUnit, enabled = !form.isSaving, confirmTag = "unit_save")
        }
    }

    if (confirmDelete && detail != null) {
        AdminConfirmSheet(
            title = "Xóa tài sản?",
            message = "Bạn chắc chắn muốn xóa \"${detail.name}\"? Thao tác này không thể hoàn tác.",
            confirmText = "Xóa",
            onConfirm = {
                confirmDelete = false
                viewModel.deleteAsset(assetId, onDeleted = onBack)
            },
            onDismiss = { confirmDelete = false },
            tone = AdminTone.Critical,
            confirmTag = "asset_delete_confirm"
        )
    }
}

/** Ô một máy trong lưới: số máy và ký hiệu trạng thái. */
@Composable
private fun UnitTile(unit: AssetUnitUi, modifier: Modifier, onClick: () -> Unit) {
    val (press, flex) = rememberPressScale()
    Column(
        modifier
            .then(flex)
            .clip(AdminRowShape)
            .background(unit.tone.color.copy(alpha = 0.16f))
            .border(1.dp, unit.tone.color, AdminRowShape)
            .clickable(press, LocalIndication.current, onClick = onClick)
            .testTag("asset_unit_${unit.number}")
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("#${unit.number}", color = AdminColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Text(unit.mark, color = unit.tone.color, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    }
}
