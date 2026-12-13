package com.kgyms.app.ui.admin.screens

import com.kgyms.app.ui.admin.components.AdminLiveDot
import com.kgyms.app.ui.admin.components.AdminAvatarViewer
import com.kgyms.app.ui.admin.components.rememberAdminAvatar
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import com.kgyms.app.ui.admin.components.AdminCardShape
import com.kgyms.app.ui.admin.components.AdminRowShape
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.items
import com.kgyms.app.ui.admin.components.AdminLazyPage
import com.kgyms.app.ui.admin.components.AdminSheetActions
import com.kgyms.app.ui.admin.components.AdminSheet
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.HorizontalDivider
import com.kgyms.app.ui.admin.components.AdminIcons
import com.kgyms.app.ui.admin.components.AdminProfileHeader
import com.kgyms.app.ui.admin.components.AdminConfirmSheet
import com.kgyms.app.viewmodel.admin.AdminInsights
import com.kgyms.app.ui.admin.components.AdminInsight
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import com.kgyms.app.ui.admin.components.AdminLabel
import com.kgyms.app.ui.admin.components.AdminListRow
import com.kgyms.app.ui.admin.components.AdminLoading
import com.kgyms.app.ui.admin.components.AdminMessage
import com.kgyms.app.ui.admin.components.AdminMessageEffect
import com.kgyms.app.ui.admin.components.AdminOutlinedButton
import com.kgyms.app.ui.admin.components.AdminPage
import com.kgyms.app.ui.admin.components.AdminPrimaryButton
import com.kgyms.app.ui.admin.components.AdminSearchBox
import com.kgyms.app.ui.admin.components.AdminSection
import com.kgyms.app.ui.admin.components.AdminStatCard
import com.kgyms.app.ui.admin.components.color
import com.kgyms.app.viewmodel.admin.AdminTone
import com.kgyms.app.viewmodel.admin.DetailFieldUi
import com.kgyms.app.viewmodel.admin.MemberViewModel

/* ============================ DANH SÁCH ============================ */

@Composable
fun MemberScreen(
    onMemberClick: (String) -> Unit,
    viewModel: MemberViewModel = viewModel()
) {
    val state by viewModel.state.collectAsState()
    AdminMessageEffect(state.message, viewModel::onMessageShown)

    AdminLazyPage(header = {
        Row {
            AdminStatCard("Hội viên", state.totalCount, modifier = Modifier.weight(1f), tone = AdminTone.Info)
            Spacer(modifier = Modifier.width(8.dp))
            AdminStatCard("Có gói", state.activeCount, modifier = Modifier.weight(1f), tone = AdminTone.Positive)
            Spacer(modifier = Modifier.width(8.dp))
            AdminStatCard("Đang ở gym", state.inGymCount, modifier = Modifier.weight(1f), tone = AdminTone.Brand, live = true)
        }
        Spacer(modifier = Modifier.height(12.dp))
        val total = state.totalCount.toIntOrNull()
        val active = state.activeCount.toIntOrNull()
        if (total != null && active != null) {
            AdminInsight(AdminInsights.members(active, total))
            Spacer(modifier = Modifier.height(10.dp))
        }
        AdminSearchBox(state.query, viewModel::onQueryChange, "Tên, email, SĐT, mã hội viên", "admin_member_search")
        Spacer(modifier = Modifier.height(10.dp))
        AdminChipGroup(state.filters, { it == state.filter }, viewModel::onFilterSelected, tagPrefix = "admin_member_filter")
        Spacer(modifier = Modifier.height(12.dp))

        when {
            state.isLoading -> AdminLoading()
            state.errorMessage != null -> AdminMessage(state.errorMessage.orEmpty(), AdminTone.Critical)
            state.emptyMessage != null -> AdminMessage(state.emptyMessage.orEmpty(), hint = "Thử đổi bộ lọc hoặc từ khoá tìm kiếm.", icon = AdminIcons.Person)
        }
    }) {
        if (state.isLoading || state.errorMessage != null || state.emptyMessage != null) return@AdminLazyPage
        items(state.rows, key = { it.uid }, contentType = { "member" }) { row ->
            AdminListRow(
                title = row.name,
                avatarName = row.name,
                avatarImage = rememberMemberAvatar(row.avatarUrl, viewModel),
                subtitle = row.subtitle,
                tone = row.tone,
                trailingText = row.statusLabel,
                highlight = state.query,
                live = row.inGym,
                modifier = Modifier.testTag("member_row_${row.uid}"),
                onClick = { onMemberClick(row.uid) }
            )
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

/** Ảnh đại diện hội viên; null = hiện chữ cái đầu. */
@Composable
private fun rememberMemberAvatar(url: String, viewModel: MemberViewModel, maxSide: Int = 256): ImageBitmap? =
    rememberAdminAvatar(url, maxSide, viewModel::cachedAvatar, viewModel::loadAvatar)

/* ============================ CHI TIẾT ============================ */

@Composable
fun MemberDetailScreen(
    memberId: String,
    onCreateInvoice: (String) -> Unit,
    onSendNotification: (String) -> Unit,
    onReceiptClick: (String) -> Unit,
    viewModel: MemberViewModel = viewModel()
) {
    val state by viewModel.state.collectAsState()
    val detail = state.details[memberId]
    AdminMessageEffect(state.message, viewModel::onMessageShown)
    var viewingAvatar by remember { mutableStateOf(false) }

    AdminPage {
        when {
            state.isLoading -> AdminLoading()
            detail == null -> AdminMessage(state.errorMessage ?: "Không tìm thấy hội viên.")
            else -> {
                val avatar = rememberMemberAvatar(detail.avatarUrl, viewModel, maxSide = 720)
                if (viewingAvatar && avatar != null) AdminAvatarViewer(avatar, detail.name) { viewingAvatar = false }
                AdminProfileHeader(detail.name, detail.codeLine, detail.statusLabel, detail.statusTone,
                    avatar = avatar, onAvatarClick = { viewingAvatar = true }) {
                    if (detail.inGym) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AdminLiveDot(size = 8.dp, color = AdminTone.Positive.color)
                            Spacer(Modifier.width(8.dp))
                            Text("Đang ở gym", color = AdminTone.Positive.color, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    if (!detail.hasCode) {
                        AdminOutlinedButton(
                            "Cấp mã hội viên",
                            onClick = { viewModel.assignMemberCode(memberId) },
                            loading = state.assigningCodeFor == memberId,
                            tag = "member_assign_code"
                        )
                    }
                }

                AdminSection("Gói hiện tại")
                if (detail.currentPlan == null) {
                    AdminMessage("Hội viên chưa có gói đang hoạt động.")
                } else {
                    DetailFields(detail.currentPlan)
                }

                if (detail.ptPlans.isNotEmpty()) {
                    AdminSection("Huấn luyện viên")
                    detail.ptPlans.forEach { plan ->
                        AdminListRow(
                            title = plan.packageName,
                            subtitle = plan.trainerLabel,
                            tone = if (plan.needsTrainer) AdminTone.Warning else AdminTone.Positive,
                            icon = AdminIcons.Badge,
                            actions = {
                                AdminOutlinedButton(
                                    if (plan.needsTrainer) "Gán PT" else "Đổi PT",
                                    onClick = { viewModel.openTrainerPicker(memberId, plan.membershipId) },
                                    tag = "member_assign_trainer_${plan.membershipId}"
                                )
                            }
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }

                MemberBenefitSection(memberId, detail.freezePlans)

                AdminSection("Thông tin")
                DetailFields(detail.profile)

                AdminSection("Điểm danh")
                DetailFields(detail.checkIn)

                AdminSection("Lịch sử gói (${detail.plans.size})")
                if (detail.plans.isEmpty()) AdminMessage("Chưa đăng ký gói nào.")
                detail.plans.forEach { plan ->
                    AdminListRow(title = plan.title, subtitle = plan.subtitle, tone = plan.tone, trailingText = plan.statusLabel,
                        icon = AdminIcons.Card)
                    Spacer(modifier = Modifier.height(6.dp))
                }

                AdminSection("Hoá đơn (${detail.payments.size})")
                if (detail.payments.isEmpty()) AdminMessage("Chưa có hoá đơn nào.")
                detail.payments.forEach { payment ->
                    AdminListRow(
                        title = payment.title,
                        subtitle = payment.subtitle,
                        tone = payment.tone,
                        trailingText = payment.statusLabel,
                        icon = AdminIcons.Receipt,
                        onClick = { onReceiptClick(payment.id) }
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                }

                Spacer(modifier = Modifier.height(12.dp))
                AdminPrimaryButton(
                    "Tạo hóa đơn tại quầy",
                    onClick = { onCreateInvoice(memberId) },
                    enabled = !detail.isLocked,
                    tag = "member_create_invoice"
                )
                Spacer(modifier = Modifier.height(8.dp))
                AdminOutlinedButton("Gửi thông báo riêng", onClick = { onSendNotification(memberId) }, tag = "member_send_notification")
                Spacer(modifier = Modifier.height(8.dp))
                AdminOutlinedButton(
                    if (detail.isLocked) "Mở khoá tài khoản" else "Khoá tài khoản",
                    onClick = { viewModel.requestLockToggle(memberId) },
                    tone = if (detail.isLocked) AdminTone.Positive else AdminTone.Critical,
                    tag = "member_lock_toggle"
                )
            }
        }
    }

    state.trainerPicker?.let { picker ->
        AdminSheet(viewModel::closeTrainerPicker) {
            Text("Chọn huấn luyện viên", color = AdminColors.TextPrimary, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Text("${picker.memberName} • ${picker.packageName}", color = AdminColors.TextSecondary, fontSize = 13.sp)
            when {
                picker.isLoading -> AdminLoading()
                picker.trainers.isEmpty() -> AdminMessage("Chưa có tài khoản PT. Thêm ở mục Nhân sự & PT.")
                else -> picker.trainers.forEach { trainer ->
                    AdminListRow(
                        title = trainer.label,
                        avatarName = trainer.label,
                        tone = if (trainer.key == picker.selected) AdminTone.Positive else null,
                        trailingText = if (trainer.key == picker.selected) "Đang chọn" else null,
                        showChevron = false,
                        modifier = Modifier.testTag("trainer_option_${trainer.key}"),
                        onClick = { viewModel.onTrainerPicked(trainer.key) }
                    )
                }
            }
            picker.error?.let { Text(it, color = AdminTone.Critical.color, fontSize = 12.sp) }
            AdminSheetActions("Đóng", viewModel::closeTrainerPicker, if (picker.isSaving) "Đang lưu…" else "Lưu",
                viewModel::confirmTrainer, enabled = !picker.isSaving, confirmTag = "trainer_save")
        }
    }

    state.confirmLock?.let { confirm ->
        AdminConfirmSheet(
            title = if (confirm.lock) "Khoá tài khoản ${confirm.name}?" else "Mở khoá ${confirm.name}?",
            message = if (confirm.lock) "Hội viên sẽ không đăng nhập được cho tới khi được mở khoá. Gói và hoá đơn vẫn được giữ nguyên."
            else "Hội viên sẽ đăng nhập và sử dụng app bình thường.",
            confirmText = "Xác nhận",
            onConfirm = viewModel::confirmLockToggle,
            onDismiss = viewModel::cancelLockToggle,
            tone = if (confirm.lock) AdminTone.Critical else AdminTone.Positive,
            confirmTag = "member_lock_confirm"
        )
    }
}

/** Danh sách "nhãn — giá trị" dùng chung cho các màn chi tiết. */
@Composable
internal fun DetailFields(fields: List<DetailFieldUi>) {
    if (fields.isEmpty()) return
    AdminCard {
        fields.forEachIndexed { index, field ->
            if (index > 0) HorizontalDivider(color = AdminColors.Border)
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(field.label, color = AdminColors.TextSecondary, fontSize = 13.sp, modifier = Modifier.weight(1f))
                Text(field.value, color = field.tone?.color ?: AdminColors.TextPrimary, fontSize = 14.sp,
                    fontWeight = FontWeight.Medium, textAlign = TextAlign.End, modifier = Modifier.weight(1.4f))
            }
        }
    }
    Spacer(modifier = Modifier.height(8.dp))
}
