package com.kgyms.app.ui.member.benefit

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import com.kgyms.app.ui.member.MemberButton
import com.kgyms.app.ui.member.chat.PeerTopBar
import com.kgyms.app.ui.member.chat.SoftCard
import com.kgyms.app.ui.member.profile.LocalProfilePalette
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kgyms.app.data.model.InBodyData
import com.kgyms.app.ui.member.profile.profileText as tr
import com.kgyms.app.viewmodel.benefit.CoachingViewModel
import com.kgyms.app.viewmodel.benefit.InBodyViewModel
import com.kgyms.app.ui.member.MemberTextButton as TextButton

@Composable
private fun FullScreen(
    title: String, subtitle: String, avatarName: String, busy: Boolean, error: String?, onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val p = LocalProfilePalette.current
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize(), color = p.background, contentColor = p.text) {
            Column(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
                PeerTopBar(title, subtitle, avatarName, onDismiss)
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = p.accent, trackColor = p.tint)
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    error?.let { Text(it, color = p.danger) }
                    content()
                }
            }
        }
    }
}

@Composable
private fun Heading(title: String, detail: String = "", action: @Composable () -> Unit = {}) {
    val p = LocalProfilePalette.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            if (detail.isNotBlank()) Text(detail, color = p.muted, fontSize = 12.sp)
        }
        action()
    }
}

@Composable
private fun Field(value: String, onChange: (String) -> Unit, label: String, minLines: Int = 1, number: Boolean = false) {
    OutlinedTextField(value, onChange, Modifier.fillMaxWidth(), label = { Text(label) }, minLines = minLines,
        shape = RoundedCornerShape(14.dp),
        keyboardOptions = KeyboardOptions(keyboardType = if (number) KeyboardType.Decimal else KeyboardType.Text))
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier = Modifier) {
    val p = LocalProfilePalette.current
    Surface(modifier, shape = RoundedCornerShape(14.dp), color = p.tint, contentColor = p.text) {
        Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = p.accent)
            Text(label, fontSize = 12.sp, color = p.muted, textAlign = TextAlign.Center)
        }
    }
}

private fun kg(value: Double): String = if (value % 1.0 == 0.0) value.toInt().toString() else "%.1f".format(value)

/** Giáo án và tiến độ giữa một hội viên và PT. PT đang phụ trách thì sửa được. */
@Composable
fun CoachingDialog(conversationId: String, peerName: String, onDismiss: () -> Unit) {
    val model: CoachingViewModel = viewModel(key = "coaching:$conversationId") { CoachingViewModel(conversationId) }
    val state by model.state.collectAsState()
    val data = state.data
    val p = LocalProfilePalette.current
    LaunchedEffect(Unit) { model.refresh() }
    var editing by remember(data.plan) { mutableStateOf(false) }
    var plan by remember(data.plan) { mutableStateOf(data.plan) }
    var adding by remember(data.progress.size) { mutableStateOf(false) }
    var note by remember(data.progress.size) { mutableStateOf("") }
    var weight by remember(data.progress.size) { mutableStateOf("") }

    FullScreen(tr("Giáo án & tiến độ", "Plan & progress"), peerName, peerName, state.isBusy, state.error, onDismiss) {
        // Tóm tắt từ các lần ghi có cân nặng (danh sách xếp mới nhất trước).
        val weights = data.progress.map { it.weightKg }.filter { it > 0 }
        if (data.progress.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Stat(tr("Lần ghi nhận", "Entries"), data.progress.size.toString(), Modifier.weight(1f).fillMaxHeight())
                if (weights.isNotEmpty()) {
                    val change = weights.first() - weights.last()
                    Stat(tr("Cân nặng hiện tại", "Current weight"), "${kg(weights.first())} kg", Modifier.weight(1f).fillMaxHeight())
                    Stat(tr("Thay đổi", "Change"), (if (change > 0) "+" else "") + "${kg(change)} kg", Modifier.weight(1f).fillMaxHeight())
                }
            }
        }

        SoftCard {
            Heading(tr("Giáo án", "Plan"),
                if (data.planUpdatedAt.isBlank()) tr("Lịch tập và gợi ý thực đơn", "Training and nutrition")
                else tr("Cập nhật ", "Updated ") + data.planUpdatedAt) {
                if (data.canWrite && !editing) TextButton(onClick = { editing = true }) {
                    Text(if (data.plan.isBlank()) tr("Soạn", "Write") else tr("Sửa", "Edit"), color = p.accent)
                }
            }
            if (editing) {
                Field(plan, { plan = it.take(5000) }, tr("Nội dung giáo án", "Plan content"), minLines = 6)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MemberButton(onClick = { model.savePlan(plan) }, shape = RoundedCornerShape(14.dp),
                        enabled = !state.isBusy && plan.isNotBlank() && plan != data.plan) { Text(tr("Lưu giáo án", "Save plan")) }
                    TextButton(onClick = { editing = false; plan = data.plan }) { Text(tr("Huỷ", "Cancel"), color = p.muted) }
                }
            } else if (data.plan.isBlank()) {
                Text(tr("Chưa có giáo án.", "No plan yet."), color = p.muted)
            } else Text(data.plan, lineHeight = 22.sp)
        }

        Heading(tr("Tiến độ hằng tuần", "Weekly progress")) {
            if (data.canWrite && !adding) TextButton(onClick = { adding = true }) {
                Text(tr("+ Ghi mới", "+ Add"), color = p.accent)
            }
        }
        if (adding) {
            SoftCard {
                Field(weight, { weight = it.take(6) }, tr("Cân nặng kg (không bắt buộc)", "Weight kg (optional)"), number = true)
                Field(note, { note = it.take(1000) }, tr("Nhận xét tuần này", "This week's notes"), minLines = 3)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MemberButton(onClick = { model.addProgress(note, weight) }, shape = RoundedCornerShape(14.dp),
                        enabled = !state.isBusy && note.isNotBlank()) { Text(tr("Lưu ghi nhận", "Save entry")) }
                    TextButton(onClick = { adding = false }) { Text(tr("Huỷ", "Cancel"), color = p.muted) }
                }
            }
        }
        if (data.progress.isEmpty() && !adding) {
            SoftCard { Text(tr("Chưa có ghi nhận nào.", "No entries yet."), color = p.muted) }
        }
        data.progress.forEach {
            SoftCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(it.date.substringAfter(' '), Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                    if (it.weightKg > 0) {
                        Surface(shape = RoundedCornerShape(50), color = p.tint, contentColor = p.accent) {
                            Text("${kg(it.weightKg)} kg", Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Text(it.note, lineHeight = 22.sp)
            }
        }
    }
}

/** Danh sách kết quả InBody, dùng cho cả hội viên và admin (lấy màu theo MaterialTheme đang dùng). */
@Composable
fun InBodyList(data: InBodyData) {
    val colors = MaterialTheme.colorScheme
    if (data.records.isEmpty()) Text(tr("Chưa có kết quả đo.", "No measurements yet."), color = colors.onSurfaceVariant)
    data.records.forEach {
        Card(Modifier.fillMaxWidth().padding(bottom = 8.dp), shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = colors.surfaceVariant, contentColor = colors.onSurfaceVariant)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(it.date, fontWeight = FontWeight.SemiBold)
                Row(Modifier.fillMaxWidth()) {
                    listOf(
                        tr("Cân nặng", "Weight") to "${kg(it.weightKg)} kg",
                        tr("Mỡ", "Fat") to "${kg(it.bodyFatPct)}%",
                        tr("Cơ", "Muscle") to "${kg(it.muscleKg)} kg"
                    ).forEach { (label, value) ->
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(value, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                            Text(label, fontSize = 12.sp)
                        }
                    }
                }
                if (it.note.isNotBlank()) Text(it.note)
            }
        }
    }
}

/** Hội viên xem kết quả InBody của mình. */
@Composable
fun MyInBodyDialog(uid: String, onDismiss: () -> Unit) {
    val model: InBodyViewModel = viewModel(key = "inbody:$uid") { InBodyViewModel(null) }
    val state by model.state.collectAsState()
    LaunchedEffect(Unit) { model.refresh() }
    val allowance = when {
        state.data.perMonth < 0 -> tr("Đo không giới hạn tại quầy", "Unlimited measurements at the desk")
        state.data.perMonth > 0 -> tr("Đo ${state.data.perMonth} lần mỗi tháng tại quầy",
            "${state.data.perMonth} measurement(s) per month at the desk")
        else -> tr("Gói hiện tại không kèm đo InBody", "Your package has no InBody measurement")
    }
    FullScreen(tr("Kết quả InBody", "InBody results"), allowance, "In Body", state.isBusy, state.error, onDismiss) {
        InBodyList(state.data)
    }
}
