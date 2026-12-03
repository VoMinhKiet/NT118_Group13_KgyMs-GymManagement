package com.kgyms.app.ui.admin.screens

import com.kgyms.app.ui.admin.components.AdminIcons
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kgyms.app.ui.admin.components.AdminInsight
import com.kgyms.app.ui.admin.components.AdminListRow
import com.kgyms.app.ui.admin.components.AdminLoading
import com.kgyms.app.ui.admin.components.AdminMessage
import com.kgyms.app.ui.admin.components.AdminOutlinedButton
import com.kgyms.app.ui.admin.components.AdminPage
import com.kgyms.app.ui.admin.components.AdminPrimaryButton
import com.kgyms.app.ui.admin.components.AdminSearchBox
import com.kgyms.app.ui.components.ExerciseVideoDialog
import com.kgyms.app.viewmodel.admin.AdminTone
import com.kgyms.app.viewmodel.admin.ExerciseVideoAdminViewModel

@Composable
fun ExerciseVideoScreen(
    viewModel: ExerciseVideoAdminViewModel = viewModel()
) {
    val state by viewModel.state.collectAsState()
    var selectedId by rememberSaveable { mutableStateOf("") }
    var pickingId by rememberSaveable { mutableStateOf("") }
    var playingUrl by rememberSaveable { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val exercise = state.exercises.firstOrNull { it.id == pickingId }
        if (uri != null && exercise != null) viewModel.upload(exercise, uri)
    }

    AdminPage {
        AdminInsight("Chọn một bài tập để tải lên video MP4 (tối đa 100 MB, nên dài khoảng 30 giây).", tone = AdminTone.Info)
        Spacer(modifier = Modifier.height(10.dp))
        AdminSearchBox(state.query, viewModel::onQueryChange, "Tên bài tập, nhóm cơ", "admin_exercise_search")
        Spacer(modifier = Modifier.height(10.dp))
        state.message?.let {
            AdminMessage(it, if (state.isError) AdminTone.Critical else AdminTone.Positive)
            Spacer(modifier = Modifier.height(10.dp))
        }

        if (state.isLoading) AdminLoading()
        else if (state.visible.isEmpty()) AdminMessage("Không tìm thấy bài tập phù hợp.")
        else state.visible.forEach { exercise ->
            val url = state.videos[exercise.id]
            val busy = state.busyId == exercise.id
            AdminListRow(
                title = exercise.name,
                subtitle = if (busy) "Đang xử lý… ${state.progress}%" else exercise.muscleGroup,
                trailingText = if (url != null) "Có video" else "Chưa có",
                tone = if (url != null) AdminTone.Positive else AdminTone.Neutral,
                showChevron = false,
                icon = AdminIcons.Play,
                onClick = { selectedId = if (selectedId == exercise.id) "" else exercise.id }
            )
            if (selectedId == exercise.id) {
                Spacer(modifier = Modifier.height(6.dp))
                AdminPrimaryButton(
                    text = if (url == null) "Tải video lên" else "Thay video",
                    loading = busy,
                    enabled = state.busyId == null,
                    tag = "admin_exercise_upload",
                    onClick = {
                        pickingId = exercise.id
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                    }
                )
                if (url != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    AdminOutlinedButton(text = "Xem thử", onClick = { playingUrl = url })
                    Spacer(modifier = Modifier.height(6.dp))
                    AdminOutlinedButton(
                        text = "Gỡ video",
                        tone = AdminTone.Critical,
                        enabled = state.busyId == null,
                        onClick = { viewModel.remove(exercise) }
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }

    playingUrl?.let { url ->
        ExerciseVideoDialog(url, "Đóng", "Không phát được video. Kiểm tra mạng rồi thử lại.") { playingUrl = null }
    }
}
