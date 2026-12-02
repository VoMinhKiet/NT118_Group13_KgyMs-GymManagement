package com.kgyms.app.viewmodel.workout

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kgyms.app.data.repository.ExerciseVideoRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn

/** Phía hội viên: chỉ đọc link video theo id bài tập. */
class ExerciseVideoViewModel(
    repository: ExerciseVideoRepository = ExerciseVideoRepository(),
) : ViewModel() {
    val videos: StateFlow<Map<String, String>> = repository.observeVideos()
        // Lỗi đọc (mất quyền khi đăng xuất...) thì màn bài tập vẫn dùng hướng dẫn bằng chữ.
        .catch { emit(emptyMap()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())
}
