package com.kgyms.app.viewmodel.admin

import com.kgyms.app.data.model.CustomExercise
import com.kgyms.app.data.model.ExerciseCategories
import com.kgyms.app.data.model.ExerciseLevels
import com.kgyms.app.data.repository.ExerciseLibraryRepository
import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.kgyms.app.data.repository.ExerciseSummary
import com.kgyms.app.data.repository.ExerciseVideoRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Biểu mẫu thêm/sửa bài tập. Số lưu dạng chữ để ô nhập không nhảy. */
data class ExerciseFormUi(
    val id: String = "",
    val name: String = "",
    val muscle: String = "",
    val level: String = ExerciseLevels.BEGINNER,
    val category: String = ExerciseCategories.STRENGTH,
    val equipment: String = "",
    val sets: String = "3",
    val reps: String = "10–12",
    val restSeconds: String = "60",
    /** Mỗi dòng là một bước. */
    val instructions: String = "",
    val safety: String = "",
    val createdAt: Long = 0L,
    val saving: Boolean = false,
    val error: String? = null,
) {
    val isEdit: Boolean get() = id.isNotBlank()
}

data class ExerciseVideoAdminState(
    val exercises: List<ExerciseSummary> = emptyList(),
    /** Bài admin thêm theo id, để mở biểu mẫu sửa. */
    val custom: Map<String, CustomExercise> = emptyMap(),
    /** Nhóm cơ đang có, gợi ý khi nhập. */
    val muscleOptions: List<String> = emptyList(),
    val form: ExerciseFormUi? = null,
    /** Bài đang chờ xác nhận xoá. */
    val deleting: ExerciseSummary? = null,
    val videos: Map<String, String> = emptyMap(),
    val query: String = "",
    val isLoading: Boolean = true,
    /** Bài đang được tải lên hoặc gỡ; mỗi lúc chỉ một. */
    val busyId: String? = null,
    val progress: Int = 0,
    val message: String? = null,
    val isError: Boolean = false,
) {
    val visible: List<ExerciseSummary>
        get() = exercises.filter {
            it.name.contains(query.trim(), ignoreCase = true) ||
                it.muscleGroup.contains(query.trim(), ignoreCase = true)
        }
}

class ExerciseVideoAdminViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = ExerciseVideoRepository()
    private val libraryRepository = ExerciseLibraryRepository()
    private val _state = MutableStateFlow(ExerciseVideoAdminState(exercises = repository.exercises()).withMuscles())
    val state: StateFlow<ExerciseVideoAdminState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            libraryRepository.observeLibrary()
                .catch { fail("Không tải được thư viện bài tập. Kiểm tra mạng và quyền truy cập.") }
                .collect { library ->
                    _state.update {
                        it.copy(exercises = repository.exercises(), custom = library.custom.associateBy { c -> c.id }).withMuscles()
                    }
                }
        }
        viewModelScope.launch {
            repository.observeVideos()
                .catch { fail("Không tải được danh sách video. Kiểm tra mạng và quyền truy cập.") }
                .collect { videos -> _state.update { it.copy(videos = videos, isLoading = false) } }
        }
    }

    fun onQueryChange(query: String) = _state.update { it.copy(query = query) }

    private fun ExerciseVideoAdminState.withMuscles() =
        copy(muscleOptions = exercises.map { it.muscleGroup.trim() }.filter { it.isNotEmpty() }.distinct())

    /* ---------- Thêm / sửa / xoá / ẩn ---------- */

    fun openAdd() = _state.update { it.copy(form = ExerciseFormUi(), message = null) }

    fun openEdit(exercise: ExerciseSummary) {
        val c = _state.value.custom[exercise.id] ?: return
        _state.update {
            it.copy(message = null, form = ExerciseFormUi(
                id = c.id, name = c.name, muscle = c.muscle, level = c.level, category = c.category,
                equipment = c.equipment, sets = c.sets.toString(), reps = c.reps, restSeconds = c.restSeconds.toString(),
                instructions = c.instructions.joinToString("\n"), safety = c.safety, createdAt = c.createdAt
            ))
        }
    }

    fun onFormChange(form: ExerciseFormUi) = _state.update { it.copy(form = form.copy(error = null)) }

    fun closeForm() = _state.update { if (it.form?.saving == true) it else it.copy(form = null) }

    fun saveForm() {
        val form = _state.value.form ?: return
        if (form.saving) return
        val error = validate(form)
        if (error != null) {
            _state.update { it.copy(form = form.copy(error = error)) }
            return
        }
        val exercise = CustomExercise(
            id = form.id,
            name = form.name.trim(),
            muscle = form.muscle.trim(),
            level = form.level,
            category = form.category,
            equipment = form.equipment.trim(),
            sets = form.sets.toInt(),
            reps = form.reps.trim(),
            restSeconds = form.restSeconds.toInt(),
            instructions = form.instructions.lines().map { it.trim().removePrefix("-").trim() }.filter { it.isNotEmpty() },
            safety = form.safety.trim(),
            createdAt = form.createdAt,
        )
        _state.update { it.copy(form = form.copy(saving = true)) }
        viewModelScope.launch {
            val result = runCatching { libraryRepository.save(exercise) }
            _state.update {
                result.fold(
                    onSuccess = { _ -> it.copy(form = null, isError = false,
                        message = if (form.isEdit) "Đã cập nhật bài \"${exercise.name}\"." else "Đã thêm bài \"${exercise.name}\". Có thể tải video ngay.") },
                    onFailure = { e -> it.copy(form = form.copy(saving = false, error = writeError(e))) }
                )
            }
        }
    }

    private fun validate(f: ExerciseFormUi): String? = when {
        f.name.isBlank() -> "Nhập tên bài tập."
        f.name.trim().length > 80 -> "Tên bài tập tối đa 80 ký tự."
        f.muscle.isBlank() -> "Nhập hoặc chọn nhóm cơ."
        _state.value.exercises.any { it.id != f.id && it.name.equals(f.name.trim(), ignoreCase = true) } ->
            "Đã có bài tập trùng tên."
        f.sets.toIntOrNull()?.takeIf { it in 1..10 } == null -> "Số hiệp từ 1 đến 10."
        f.reps.isBlank() -> "Nhập số lần (vd 10–12 hoặc 30 s)."
        f.restSeconds.toIntOrNull()?.takeIf { it in 0..600 } == null -> "Thời gian nghỉ từ 0 đến 600 giây."
        else -> null
    }

    fun askDelete(exercise: ExerciseSummary) = _state.update { it.copy(deleting = exercise) }

    fun cancelDelete() = _state.update { it.copy(deleting = null) }

    fun confirmDelete() {
        val target = _state.value.deleting ?: return
        val custom = _state.value.custom[target.id] ?: return
        _state.update { it.copy(deleting = null) }
        work(target, "Đã xoá bài \"${target.name}\".") { libraryRepository.delete(custom) }
    }

    fun toggleHidden(exercise: ExerciseSummary) {
        val hide = !exercise.isHidden
        work(exercise, if (hide) "Đã ẩn \"${exercise.name}\" khỏi thư viện hội viên." else "Đã hiện lại \"${exercise.name}\".") {
            libraryRepository.setHidden(exercise.id, exercise.name, hide)
        }
    }

    private fun writeError(e: Throwable): String = when (e) {
        is TimeoutCancellationException -> "Máy chủ phản hồi quá lâu, vui lòng thử lại."
        else -> "Không lưu được. Kiểm tra mạng rồi thử lại."
    }

    fun upload(exercise: ExerciseSummary, uri: Uri) = work(exercise, "Đã tải video cho \"${exercise.name}\".") {
        val resolver = getApplication<Application>().contentResolver
        val (type, length) = withContext(Dispatchers.IO) {
            resolver.getType(uri) to (resolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L)
        }
        require(type == "video/mp4") { "Chỉ nhận video định dạng MP4." }
        require(length > 0) { "Không đọc được video đã chọn." }
        require(length <= MAX_BYTES) { "Video vượt quá 100 MB." }
        repository.upload(
            exercise, length,
            open = { resolver.openInputStream(uri) ?: error("Không đọc được video đã chọn.") },
            onProgress = { percent -> _state.update { it.copy(progress = percent) } },
        )
    }

    fun remove(exercise: ExerciseSummary) = work(exercise, "Đã gỡ video của \"${exercise.name}\".") {
        repository.remove(exercise)
    }

    private fun work(exercise: ExerciseSummary, success: String, block: suspend () -> Unit) {
        if (_state.value.busyId != null) return
        _state.update { it.copy(busyId = exercise.id, progress = 0, message = null) }
        viewModelScope.launch {
            try {
                block()
                _state.update { it.copy(busyId = null, message = success, isError = false) }
            } catch (exception: TimeoutCancellationException) {
                fail("Máy chủ phản hồi quá lâu, vui lòng thử lại.")
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: IllegalArgumentException) {
                fail(exception.message.orEmpty())
            } catch (exception: Exception) {
                fail("Không thực hiện được. Kiểm tra mạng rồi thử lại.")
            }
        }
    }

    private fun fail(message: String) =
        _state.update { it.copy(busyId = null, isLoading = false, message = message, isError = true) }

    private companion object {
        /** Giới hạn video của gói Cloudinary miễn phí. */
        const val MAX_BYTES = 100L * 1024 * 1024
    }
}
