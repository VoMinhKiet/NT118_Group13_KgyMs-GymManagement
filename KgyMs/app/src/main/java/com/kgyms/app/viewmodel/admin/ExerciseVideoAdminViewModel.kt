package com.kgyms.app.viewmodel.admin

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

data class ExerciseVideoAdminState(
    val exercises: List<ExerciseSummary> = emptyList(),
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
    private val _state = MutableStateFlow(ExerciseVideoAdminState(exercises = repository.exercises()))
    val state: StateFlow<ExerciseVideoAdminState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            repository.observeVideos()
                .catch { fail("Không tải được danh sách video. Kiểm tra mạng và quyền truy cập.") }
                .collect { videos -> _state.update { it.copy(videos = videos, isLoading = false) } }
        }
    }

    fun onQueryChange(query: String) = _state.update { it.copy(query = query) }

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
