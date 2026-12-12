package com.kgyms.app.ui.admin.screens

import com.kgyms.app.ui.admin.components.rememberPressScale
import androidx.compose.foundation.LocalIndication
import com.kgyms.app.ui.admin.components.rememberAdminMuscle
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.Color
import com.kgyms.app.ui.admin.components.AdminType
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import com.kgyms.app.ui.admin.components.AdminIcons
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import com.kgyms.app.ui.admin.components.AdminCardShape
import com.kgyms.app.ui.admin.components.AdminBadge
import com.kgyms.app.ui.admin.components.AdminSheetActions
import com.kgyms.app.ui.admin.components.AdminSheet
import com.kgyms.app.ui.admin.components.AdminConfirmSheet
import com.kgyms.app.ui.admin.components.AdminInsight
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kgyms.app.ui.admin.components.AdminChipGroup
import com.kgyms.app.ui.admin.components.AdminColors
import com.kgyms.app.ui.admin.components.AdminLabel
import com.kgyms.app.ui.admin.components.AdminLoading
import com.kgyms.app.ui.admin.components.AdminMessage
import com.kgyms.app.ui.admin.components.AdminMessageEffect
import com.kgyms.app.ui.admin.components.AdminPage
import com.kgyms.app.ui.admin.components.AdminPrimaryButton
import com.kgyms.app.ui.admin.components.AdminTextField
import com.kgyms.app.ui.admin.components.color
import com.kgyms.app.viewmodel.admin.AdminTone
import com.kgyms.app.viewmodel.admin.PackageDetailUi
import com.kgyms.app.viewmodel.admin.PackageFormUi
import com.kgyms.app.viewmodel.admin.PackageRowUi
import com.kgyms.app.viewmodel.admin.PackageUiState
import com.kgyms.app.viewmodel.admin.PackageViewModel

@Composable
fun PackageScreen(
    viewModel: PackageViewModel = viewModel()
) {
    val state by viewModel.state.collectAsState()
    AdminMessageEffect(state.message, viewModel::onMessageShown)

    AdminPage(fabText = "Thêm gói tập", onFab = viewModel::openAdd, fabTag = "package_add_button") {
        Text(state.headline, color = AdminColors.TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        Spacer(modifier = Modifier.height(8.dp))
        AdminInsight("Bấm để xem chi tiết, nhấn giữ để sửa, ngừng bán hoặc xóa.", tone = AdminTone.Info)
        Spacer(modifier = Modifier.height(12.dp))

        when {
            state.isLoading -> AdminLoading()
            state.errorMessage != null -> AdminMessage(state.errorMessage.orEmpty(), AdminTone.Critical)
            state.rows.isEmpty() -> AdminMessage("Chưa có gói tập nào", hint = "Tạo gói đầu tiên để hội viên có thể đăng ký và thanh toán.",
                icon = AdminIcons.Card, actionText = "Thêm gói tập", onAction = viewModel::openAdd)
            else -> state.rows.forEach { row ->
                PackageRow(
                    row = row,
                    onClick = { viewModel.openDetail(row.id) },
                    onEdit = { viewModel.openEdit(row.id) },
                    onToggleActive = { viewModel.toggleActive(row.id) },
                    onDelete = { viewModel.requestDelete(row.id) }
                )
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    state.form?.let { form -> PackageFormSheet(state, form, viewModel) }
    state.detail?.let { detail -> PackageDetailSheet(detail, onEdit = { viewModel.openEdit(detail.id) }, onDismiss = viewModel::closeDetail) }
    state.confirmDelete?.let { row ->
        AdminConfirmSheet(
            title = "Xóa gói tập?",
            message = "Gói \"${row.name}\" sẽ bị xóa vĩnh viễn.",
            confirmText = "Xóa",
            onConfirm = viewModel::confirmDelete,
            onDismiss = viewModel::cancelDelete,
            tone = AdminTone.Critical,
            confirmTag = "package_delete_confirm"
        )
    }
}

/** Bấm: xem chi tiết. Nút ⋮ hoặc nhấn giữ: menu Sửa / Ngừng bán (Mở bán lại) / Xóa. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PackageRow(
    row: PackageRowUi,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onToggleActive: () -> Unit,
    onDelete: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current

    val (press, flex) = rememberPressScale()
    Box {
        Column(
            Modifier
                .fillMaxWidth()
                .then(flex)
                .clip(AdminCardShape)
                .background(AdminColors.Surface)
                .border(1.dp, AdminColors.Border, AdminCardShape)
                .combinedClickable(press, LocalIndication.current, onClick = onClick, onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    menuOpen = true
                })
                .testTag("package_row_${row.id}")
        ) {
            AdminPackageBand(row.name, row.isPt)
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(row.priceLabel, style = AdminType.score(28.sp, AdminColors.TextPrimary),
                        modifier = Modifier.weight(1f))
                    AdminBadge(row.statusLabel, row.tone)
                    Spacer(Modifier.width(4.dp))
                    Box {
                        val (moreSource, moreMuscle) = rememberAdminMuscle(CircleShape)
                        IconButton(
                            onClick = { menuOpen = true },
                            interactionSource = moreSource,
                            modifier = moreMuscle.size(36.dp).testTag("package_more_${row.id}")
                        ) {
                            Icon(AdminIcons.More, contentDescription = "Thao tác với gói ${row.name}",
                                tint = AdminColors.TextSecondary, modifier = Modifier.size(22.dp))
                        }
                        PackageMenu(row, menuOpen, { menuOpen = false }, onEdit, onToggleActive, onDelete)
                    }
                }
                Text(row.facts, color = AdminColors.TextSecondary, fontSize = 13.sp)
                Text(row.usageLabel, color = AdminColors.TextSecondary, fontSize = 12.sp)
                AdminSheetActions("Chi tiết", onClick, "Sửa", onEdit)
            }
        }
    }
}

/** Menu Sửa / Ngừng bán (Mở bán lại) / Xóa: mở từ nút ⋮ hoặc nhấn giữ thẻ. */
@Composable
private fun PackageMenu(
    row: PackageRowUi,
    expanded: Boolean,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onToggleActive: () -> Unit,
    onDelete: () -> Unit
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss, containerColor = AdminColors.Surface) {
        DropdownMenuItem(
            text = { Text("Sửa", color = AdminColors.TextPrimary) },
            onClick = { onDismiss(); onEdit() },
            modifier = Modifier.testTag("package_edit_${row.id}")
        )
        DropdownMenuItem(
            text = { Text(if (row.isActive) "Ngừng bán" else "Mở bán lại", color = AdminColors.TextPrimary) },
            onClick = { onDismiss(); onToggleActive() },
            modifier = Modifier.testTag("package_toggle_${row.id}")
        )
        DropdownMenuItem(
            text = {
                Column {
                    Text("Xóa", color = if (row.inUse) AdminColors.TextSecondary else AdminTone.Critical.color)
                    if (row.inUse) Text("Đang có hội viên dùng", color = AdminColors.TextSecondary, fontSize = 11.sp)
                }
            },
            onClick = { onDismiss(); onDelete() },
            modifier = Modifier.testTag("package_delete_${row.id}")
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PackageFormSheet(state: PackageUiState, form: PackageFormUi, viewModel: PackageViewModel) {
    val change: (PackageFormUi) -> Unit = viewModel::onFormChange

    ModalBottomSheet(
        onDismissRequest = viewModel::closeForm,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = AdminColors.Background
    ) {
        SheetColumn(title = form.title) {
            AdminTextField(form.name, { change(form.copy(name = it)) }, "Tên gói *", tag = "package_form_name")

            AdminLabel("Loại gói")
            AdminChipGroup(state.typeOptions, { it == form.type }, { change(form.copy(type = it)) }, tagPrefix = "package_form_type")

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AdminTextField(
                    form.price, { change(form.copy(price = it)) }, "Giá (VNĐ) *",
                    modifier = Modifier.weight(1f), keyboardType = KeyboardType.Number, tag = "package_form_price"
                )
                AdminTextField(
                    form.durationDays, { change(form.copy(durationDays = it)) }, "Thời hạn (ngày) *",
                    modifier = Modifier.weight(1f), keyboardType = KeyboardType.Number, tag = "package_form_days"
                )
            }

            if (form.isPt) {
                AdminTextField(
                    form.sessions, { change(form.copy(sessions = it)) }, "Số buổi PT *",
                    keyboardType = KeyboardType.Number, tag = "package_form_sessions"
                )
                AdminLabel("PT phụ trách")
                AdminChipGroup(state.trainerOptions, { it == form.trainerUid }, { change(form.copy(trainerUid = it)) })
                if (state.trainerOptions.size <= 1) {
                    Text(
                        "Chưa có tài khoản PT (isStaff). Có thể phân công sau.",
                        color = AdminColors.TextSecondary,
                        fontSize = 11.sp
                    )
                }
            }

            if (!form.isPt) {
                AdminTextField(
                    form.sessions, { change(form.copy(sessions = it)) }, "Số buổi PT tặng kèm (để trống = không)",
                    keyboardType = KeyboardType.Number, tag = "package_form_bonus_sessions"
                )
            }
            AdminTextField(form.freezeDays, { change(form.copy(freezeDays = it)) }, "Số ngày được bảo lưu (để trống = không)",
                keyboardType = KeyboardType.Number, tag = "package_form_freeze")
            AdminTextField(form.inbodyPerMonth, { change(form.copy(inbodyPerMonth = it)) },
                "InBody mỗi tháng (-1 = không giới hạn)", keyboardType = KeyboardType.Text, tag = "package_form_inbody")
            AdminTextField(form.description, { change(form.copy(description = it)) }, "Mô tả", singleLine = false)
            AdminTextField(form.benefits, { change(form.copy(benefits = it)) }, "Quyền lợi (mỗi dòng 1 ý)", singleLine = false, tag = "package_form_benefits")

            AdminLabel("Trạng thái")
            AdminChipGroup(state.activeOptions, { it == form.isActive.toString() }, { change(form.copy(isActive = it == "true")) })

            form.error?.let { Text(it, color = AdminTone.Critical.color, fontSize = 12.sp) }
            AdminPrimaryButton(
                text = if (form.editingId == null) "Thêm gói" else "Lưu thay đổi",
                onClick = viewModel::submitForm,
                loading = form.isSaving,
                tag = "package_form_submit"
            )
        }
    }
}

@Composable
private fun PackageDetailSheet(detail: PackageDetailUi, onEdit: () -> Unit, onDismiss: () -> Unit) {
    AdminSheet(onDismiss) {
        AdminPackageBand(detail.name, detail.isPt, Modifier.clip(AdminCardShape))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(detail.priceLabel, style = AdminType.score(32.sp, AdminColors.TextPrimary),
                modifier = Modifier.weight(1f))
            AdminBadge(detail.statusLabel, detail.tone)
        }
        Text(detail.facts, color = AdminColors.TextSecondary, fontSize = 13.sp)
        if (detail.description.isNotBlank()) Text(detail.description, color = AdminColors.TextPrimary, fontSize = 14.sp)
        if (detail.benefits.isNotEmpty()) {
            AdminLabel("Quyền lợi")
            detail.benefits.forEach { Benefit(it, detail.isPt) }
        }
        AdminSheetActions("Đóng", onDismiss, "Sửa", onEdit, confirmTag = "package_detail_edit")
    }
}

@Composable
private fun Benefit(text: String, isPt: Boolean) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("✓", color = packageColor(isPt), fontWeight = FontWeight.Bold)
        Text(text, color = AdminColors.TextPrimary, fontSize = 14.sp, modifier = Modifier.weight(1f))
    }
}

/* ============================ MÀU LOẠI GÓI ============================ */

/** Hội viên: xanh than; Có PT: xanh ngọc. Giao diện sáng dùng sắc đậm hơn để đủ tương phản trên nền trắng. */
private fun packageColor(isPt: Boolean): Color = when {
    AdminColors.isDarkTheme && isPt -> Color(0xFF4FA3A5)
    AdminColors.isDarkTheme -> Color(0xFF6F8FB8)
    isPt -> Color(0xFF2B7A7C)
    else -> Color(0xFF3F5F8A)
}

/** Dải màu đầu thẻ gói (bố cục giống Member): nhãn loại gói + tên gói, nền chuyển màu xanh than / xanh ngọc. */
@Composable
private fun AdminPackageBand(name: String, isPt: Boolean, modifier: Modifier = Modifier) {
    val colors = when {
        AdminColors.isDarkTheme && isPt -> listOf(Color(0xFF3F9294), Color(0xFF285F61))
        AdminColors.isDarkTheme -> listOf(Color(0xFF5E7FAA), Color(0xFF3B5578))
        isPt -> listOf(Color(0xFF2B7A7C), Color(0xFF4FA3A5))
        else -> listOf(Color(0xFF3F5F8A), Color(0xFF6F8FB8))
    }
    Column(
        modifier.fillMaxWidth().background(Brush.horizontalGradient(colors)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = if (isPt) "CÓ PT" else "HỘI VIÊN",
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(Color.White.copy(alpha = 0.2f))
                .padding(horizontal = 12.dp, vertical = 4.dp)
        )
        Text(name, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
