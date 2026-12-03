package com.kgyms.app.ui.admin.screens

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kgyms.app.ui.admin.components.AdminColors
import com.kgyms.app.ui.admin.components.AdminIcons
import com.kgyms.app.ui.admin.components.AdminListRow
import com.kgyms.app.ui.admin.components.AdminMessage
import com.kgyms.app.ui.admin.components.AdminOutlinedButton
import com.kgyms.app.ui.admin.components.AdminSection
import com.kgyms.app.ui.admin.components.AdminSheet
import com.kgyms.app.ui.admin.components.AdminSheetActions
import com.kgyms.app.ui.admin.components.AdminTextField
import com.kgyms.app.ui.member.benefit.InBodyList
import com.kgyms.app.viewmodel.admin.AdminTone
import com.kgyms.app.viewmodel.admin.FreezePlanUi
import com.kgyms.app.viewmodel.benefit.FreezeViewModel
import com.kgyms.app.viewmodel.benefit.InBodyViewModel

/** Bảo lưu và InBody trong chi tiết hội viên. */
@Composable
internal fun MemberBenefitSection(memberId: String, freezePlans: List<FreezePlanUi>) {
    if (freezePlans.isNotEmpty()) {
        val freeze: FreezeViewModel = viewModel(key = "freeze:$memberId") { FreezeViewModel() }
        val state by freeze.state.collectAsState()
        AdminSection("Bảo lưu")
        state.error?.let { AdminMessage(it, AdminTone.Critical) }
        freezePlans.forEach { plan ->
            AdminListRow(
                title = plan.packageName,
                subtitle = plan.note,
                tone = if (plan.frozen) AdminTone.Info else AdminTone.Positive,
                icon = AdminIcons.Card,
                actions = {
                    AdminOutlinedButton(if (plan.frozen) "Mở bảo lưu" else "Bảo lưu",
                        onClick = { freeze.set(plan.membershipId, !plan.frozen) }, loading = state.isBusy,
                        tag = "member_freeze_${plan.membershipId}")
                }
            )
            Spacer(modifier = Modifier.height(8.dp))
        }
    }

    val inbody: InBodyViewModel = viewModel(key = "admin-inbody:$memberId") { InBodyViewModel(memberId) }
    val state by inbody.state.collectAsState()
    var adding by remember { mutableStateOf(false) }
    var shown by remember { mutableStateOf(false) }
    AdminSection("InBody")
    if (!shown) {
        AdminOutlinedButton("Xem kết quả InBody", onClick = { shown = true; inbody.refresh() }, tag = "member_inbody_show")
        return
    }
    state.error?.let { AdminMessage(it, AdminTone.Critical) }
    InBodyList(state.data)
    Spacer(modifier = Modifier.height(8.dp))
    AdminOutlinedButton("Nhập kết quả mới", onClick = { adding = true }, loading = state.isBusy, tag = "member_inbody_add")

    if (adding) {
        var weight by remember { mutableStateOf("") }
        var fat by remember { mutableStateOf("") }
        var muscle by remember { mutableStateOf("") }
        var note by remember { mutableStateOf("") }
        AdminSheet({ adding = false }) {
            Text("Kết quả InBody", color = AdminColors.TextPrimary, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            AdminTextField(weight, { weight = it.take(6) }, "Cân nặng (kg) *", keyboardType = KeyboardType.Decimal)
            AdminTextField(fat, { fat = it.take(5) }, "Tỷ lệ mỡ (%)", keyboardType = KeyboardType.Decimal)
            AdminTextField(muscle, { muscle = it.take(5) }, "Khối cơ (kg)", keyboardType = KeyboardType.Decimal)
            AdminTextField(note, { note = it.take(300) }, "Ghi chú", singleLine = false)
            AdminSheetActions("Đóng", { adding = false }, "Lưu", { inbody.add(weight, fat, muscle, note); adding = false },
                enabled = weight.isNotBlank())
        }
    }
}
