package com.kgyms.app.ui.admin.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kgyms.app.data.model.ExerciseCategories
import com.kgyms.app.data.model.ExerciseLevels
import com.kgyms.app.ui.admin.components.AdminChipGroup
import com.kgyms.app.ui.admin.components.AdminColors
import com.kgyms.app.ui.admin.components.AdminConfirmSheet
import com.kgyms.app.ui.admin.components.AdminIcons
import com.kgyms.app.ui.admin.components.AdminInsight
import com.kgyms.app.ui.admin.components.AdminLabel
import com.kgyms.app.ui.admin.components.AdminListRow
import com.kgyms.app.ui.admin.components.AdminLoading
import com.kgyms.app.ui.admin.components.AdminMessage
import com.kgyms.app.ui.admin.components.AdminOutlinedButton
import com.kgyms.app.ui.admin.components.AdminPage
import com.kgyms.app.ui.admin.components.AdminPrimaryButton
import com.kgyms.app.ui.admin.components.AdminSearchBox
import com.kgyms.app.ui.admin.components.AdminTextField
import com.kgyms.app.ui.admin.components.color
import androidx.compose.ui.platform.testTag
import com.kgyms.app.ui.components.ExerciseVideoDialog
import com.kgyms.app.viewmodel.admin.AdminTone
import com.kgyms.app.viewmodel.admin.ExerciseFormUi
import com.kgyms.app.viewmodel.admin.ExerciseVideoAdminState
import com.kgyms.app.viewmodel.admin.ExerciseVideoAdminViewModel
import com.kgyms.app.viewmodel.admin.OptionUi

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

    AdminPage(fabText = "Thêm bài tập", onFab = viewModel::openAdd, fabTag = "admin_exercise_add") {
        AdminInsight(
            "Bấm một bài để tải video MP4 (tối đa 100 MB, nên dài khoảng 30 giây). " +
                "Bài tự thêm sửa/xoá được; bài có sẵn có thể ẩn khỏi thư viện hội viên.",
            tone = AdminTone.Info
        )
        Spacer(modifier = Modifier.height(10.dp))
        AdminSearchBox(state.query, viewModel::onQueryChange, "Tên bài tập, nhóm cơ", "admin_exercise_search")
        Spacer(modifier = Modifier.height(10.dp))
        state.message?.let {
            AdminMessage(it, if (state.isError) AdminTone.Critical else AdminTone.Positive)
            Spacer(modifier = Modifier.height(10.dp))
        }

        if (state.isLoading) AdminLoading()
        else if (state.visible.isEmpty()) AdminMessage(
            "Không tìm thấy bài tập phù hợp", hint = "Thử từ khoá khác, hoặc thêm bài mới.", icon = AdminIcons.Play,
            actionText = "Thêm bài tập", onAction = viewModel::openAdd
        )
        else state.visible.forEach { exercise ->
            val url = state.videos[exercise.id]
            val busy = state.busyId == exercise.id
            val idle = state.busyId == null
            val tags = listOfNotNull(
                exercise.muscleGroup,
                "Bài tự thêm".takeIf { exercise.isCustom },
                "Đang ẩn với hội viên".takeIf { exercise.isHidden }
            ).joinToString(" • ")
            AdminListRow(
                title = exercise.name,
                highlight = state.query,
                subtitle = if (busy) "Đang xử lý… ${state.progress}%" else tags,
                trailingText = if (url != null) "Có video" else "Chưa có",
                tone = when {
                    exercise.isHidden -> AdminTone.Neutral
                    url != null -> AdminTone.Positive
                    else -> AdminTone.Neutral
                },
                titleColor = if (exercise.isHidden) AdminColors.TextSecondary else AdminColors.TextPrimary,
                showChevron = false,
                icon = AdminIcons.Play,
                onClick = { selectedId = if (selectedId == exercise.id) "" else exercise.id }
            )
            if (selectedId == exercise.id) {
                Spacer(modifier = Modifier.height(6.dp))
                AdminPrimaryButton(
                    text = if (url == null) "Tải video lên" else "Thay video",
                    loading = busy,
                    enabled = idle,
                    tag = "admin_exercise_upload",
                    onClick = {
                        pickingId = exercise.id
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                    }
                )
                if (url != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AdminOutlinedButton(text = "Xem thử", onClick = { playingUrl = url }, modifier = Modifier.weight(1f))
                        AdminOutlinedButton(
                            text = "Gỡ video",
                            tone = AdminTone.Critical,
                            enabled = idle,
                            onClick = { viewModel.remove(exercise) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                if (exercise.isCustom) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AdminOutlinedButton(
                            text = "Sửa bài tập",
                            enabled = idle,
                            onClick = { viewModel.openEdit(exercise) },
                            modifier = Modifier.weight(1f),
                            tag = "admin_exercise_edit"
                        )
                        AdminOutlinedButton(
                            text = "Xoá bài tập",
                            tone = AdminTone.Critical,
                            enabled = idle,
                            onClick = { viewModel.askDelete(exercise) },
                            modifier = Modifier.weight(1f),
                            tag = "admin_exercise_delete"
                        )
                    }
                } else {
                    AdminOutlinedButton(
                        text = if (exercise.isHidden) "Hiện lại trong thư viện" else "Ẩn khỏi thư viện hội viên",
                        tone = if (exercise.isHidden) AdminTone.Positive else AdminTone.Warning,
                        enabled = idle,
                        onClick = { viewModel.toggleHidden(exercise) },
                        tag = "admin_exercise_hide"
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }

    state.form?.let { form -> ExerciseFormSheet(state, form, viewModel) }

    state.deleting?.let { target ->
        AdminConfirmSheet(
            title = "Xoá bài tập?",
            message = "\"${target.name}\" và video đi kèm sẽ bị xoá khỏi thư viện. " +
                "Lịch sử tập cũ vẫn giữ, nhưng bài này sẽ không còn trong kế hoạch tập của hội viên.",
            confirmText = "Xoá",
            onConfirm = viewModel::confirmDelete,
            onDismiss = viewModel::cancelDelete,
            tone = AdminTone.Critical,
            confirmTag = "admin_exercise_delete_confirm"
        )
    }

    playingUrl?.let { url ->
        ExerciseVideoDialog(url, "Đóng", "Không phát được video. Kiểm tra mạng rồi thử lại.") { playingUrl = null }
    }
}

private val levelOptions = listOf(
    OptionUi(ExerciseLevels.BEGINNER, "Cơ bản"),
    OptionUi(ExerciseLevels.INTERMEDIATE, "Trung cấp"),
    OptionUi(ExerciseLevels.ADVANCED, "Nâng cao"),
)

private val categoryOptions = listOf(
    OptionUi(ExerciseCategories.STRENGTH, "Sức mạnh"),
    OptionUi(ExerciseCategories.MOBILITY, "Linh hoạt"),
    OptionUi(ExerciseCategories.CORE, "Cơ trung tâm"),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExerciseFormSheet(state: ExerciseVideoAdminState, form: ExerciseFormUi, viewModel: ExerciseVideoAdminViewModel) {
    val change: (ExerciseFormUi) -> Unit = viewModel::onFormChange
    ModalBottomSheet(
        onDismissRequest = viewModel::closeForm,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = AdminColors.Background
    ) {
        SheetColumn(title = if (form.isEdit) "Sửa bài tập" else "Thêm bài tập") {
            AdminTextField(form.name, { change(form.copy(name = it.take(80))) }, "Tên bài tập *", tag = "exercise_form_name")

            AdminTextField(form.muscle, { change(form.copy(muscle = it.take(40))) }, "Nhóm cơ *", tag = "exercise_form_muscle")
            if (state.muscleOptions.isNotEmpty()) {
                AdminChipGroup(
                    state.muscleOptions.map { OptionUi(it, it) },
                    { it.equals(form.muscle.trim(), ignoreCase = true) },
                    { change(form.copy(muscle = it)) },
                    tagPrefix = "exercise_form_muscle"
                )
            }

            AdminLabel("Cấp độ *")
            AdminChipGroup(levelOptions, { it == form.level }, { change(form.copy(level = it)) }, tagPrefix = "exercise_form_level")

            AdminLabel("Loại bài")
            AdminChipGroup(categoryOptions, { it == form.category }, { change(form.copy(category = it)) }, tagPrefix = "exercise_form_category")

            AdminTextField(form.equipment, { change(form.copy(equipment = it.take(60))) }, "Dụng cụ (vd Tạ đơn, Máy cáp)", tag = "exercise_form_equipment")

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AdminTextField(form.sets, { change(form.copy(sets = it.filter(Char::isDigit).take(2))) }, "Số hiệp",
                    modifier = Modifier.weight(1f), keyboardType = KeyboardType.Number, tag = "exercise_form_sets")
                AdminTextField(form.reps, { change(form.copy(reps = it.take(20))) }, "Số lần",
                    modifier = Modifier.weight(1f), tag = "exercise_form_reps")
                AdminTextField(form.restSeconds, { change(form.copy(restSeconds = it.filter(Char::isDigit).take(3))) }, "Nghỉ (giây)",
                    modifier = Modifier.weight(1f), keyboardType = KeyboardType.Number, tag = "exercise_form_rest")
            }

            AdminTextField(form.instructions, { change(form.copy(instructions = it.take(1500))) },
                "Các bước hướng dẫn (mỗi dòng một bước)", singleLine = false, tag = "exercise_form_steps")
            AdminTextField(form.safety, { change(form.copy(safety = it.take(300))) },
                "Lưu ý an toàn", singleLine = false, tag = "exercise_form_safety")

            Text(
                "Bài mới hiện ngay trong thư viện Bài tập của hội viên. Lưu xong có thể tải video cho bài này.",
                color = AdminColors.TextSecondary, fontSize = 12.sp
            )
            form.error?.let { Text(it, color = AdminTone.Critical.color, fontSize = 13.sp, modifier = Modifier.testTag("exercise_form_error")) }

            AdminPrimaryButton(
                text = if (form.isEdit) "Lưu thay đổi" else "Thêm bài tập",
                loading = form.saving,
                onClick = viewModel::saveForm,
                tag = "exercise_form_save"
            )
        }
    }
}
