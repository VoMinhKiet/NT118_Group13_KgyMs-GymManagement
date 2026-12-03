package com.kgyms.app.ui.member.benefit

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

@Composable
private fun FullScreen(title: String, busy: Boolean, error: String?, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
                Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onDismiss) { Text(tr("Đóng", "Close")) }
                    Text(title, fontWeight = FontWeight.Bold)
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    content()
                }
            }
        }
    }
}

@Composable
private fun Block(title: String, body: String) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(body)
        }
    }
}

/** Giáo án và tiến độ giữa một hội viên và PT. PT đang phụ trách thì sửa được. */
@Composable
fun CoachingButton(conversationId: String, peerName: String, label: String, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { open = true }, modifier = modifier.heightIn(min = 48.dp).testTag("coaching_$conversationId")) { Text(label) }
    if (!open) return

    val model: CoachingViewModel = viewModel(key = "coaching:$conversationId") { CoachingViewModel(conversationId) }
    val state by model.state.collectAsState()
    val data = state.data
    LaunchedEffect(Unit) { model.refresh() }
    var plan by remember(data.plan) { mutableStateOf(data.plan) }
    var note by remember(data.progress.size) { mutableStateOf("") }
    var weight by remember(data.progress.size) { mutableStateOf("") }

    FullScreen(tr("Giáo án & tiến độ", "Plan & progress") + if (peerName.isBlank()) "" else " • $peerName",
        state.isBusy, state.error, { open = false }) {
        Text(tr("Giáo án (gồm lịch tập, gợi ý thực đơn)", "Plan (training and nutrition)"), style = MaterialTheme.typography.titleMedium)
        if (data.planUpdatedAt.isNotBlank()) Text(tr("Cập nhật ", "Updated ") + data.planUpdatedAt)
        if (data.canWrite) {
            OutlinedTextField(plan, { plan = it.take(5000) }, Modifier.fillMaxWidth(), minLines = 5)
            Button(onClick = { model.savePlan(plan) }, enabled = !state.isBusy && plan.isNotBlank() && plan != data.plan) {
                Text(tr("Lưu giáo án", "Save plan"))
            }
        } else Text(data.plan.ifBlank { tr("PT chưa soạn giáo án.", "No plan yet.") })

        HorizontalDivider()
        Text(tr("Tiến độ hằng tuần", "Weekly progress"), style = MaterialTheme.typography.titleMedium)
        if (data.canWrite) {
            OutlinedTextField(weight, { weight = it.take(6) }, Modifier.fillMaxWidth(),
                label = { Text(tr("Cân nặng kg (không bắt buộc)", "Weight kg (optional)")) })
            OutlinedTextField(note, { note = it.take(1000) }, Modifier.fillMaxWidth(),
                label = { Text(tr("Nhận xét tuần này", "This week's notes")) })
            Button(onClick = { model.addProgress(note, weight) }, enabled = !state.isBusy && note.isNotBlank()) {
                Text(tr("Ghi tiến độ", "Add entry"))
            }
        }
        if (data.progress.isEmpty()) Text(tr("Chưa có ghi nhận.", "No entries yet."))
        data.progress.forEach {
            Block(it.date + if (it.weightKg > 0) " • ${it.weightKg} kg" else "", it.note)
        }
    }
}

/** Danh sách kết quả InBody, dùng cho cả hội viên và admin. */
@Composable
fun InBodyList(data: InBodyData) {
    if (data.records.isEmpty()) Text(tr("Chưa có kết quả đo.", "No measurements yet."))
    data.records.forEach {
        Block(it.date, tr("Cân nặng ${it.weightKg} kg • Mỡ ${it.bodyFatPct}% • Cơ ${it.muscleKg} kg",
            "Weight ${it.weightKg} kg • Fat ${it.bodyFatPct}% • Muscle ${it.muscleKg} kg") +
            if (it.note.isBlank()) "" else "\n${it.note}")
    }
}

/** Hội viên xem kết quả InBody của mình. */
@Composable
fun MyInBodyDialog(uid: String, onDismiss: () -> Unit) {
    val model: InBodyViewModel = viewModel(key = "inbody:$uid") { InBodyViewModel(null) }
    val state by model.state.collectAsState()
    LaunchedEffect(Unit) { model.refresh() }
    FullScreen(tr("Kết quả InBody", "InBody results"), state.isBusy, state.error, onDismiss) {
        Text(when {
            state.data.perMonth < 0 -> tr("Gói của bạn được đo không giới hạn tại quầy.", "Unlimited measurements at the desk.")
            state.data.perMonth > 0 -> tr("Gói của bạn được đo ${state.data.perMonth} lần mỗi tháng tại quầy.",
                "${state.data.perMonth} measurement(s) per month at the desk.")
            else -> tr("Gói hiện tại không kèm đo InBody.", "Your current package has no InBody measurement.")
        })
        InBodyList(state.data)
    }
}
