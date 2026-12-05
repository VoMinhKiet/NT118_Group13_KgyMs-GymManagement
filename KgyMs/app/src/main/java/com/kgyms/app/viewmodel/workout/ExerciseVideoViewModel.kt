package com.kgyms.app.viewmodel.workout

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kgyms.app.data.model.ExerciseLibrary
import com.kgyms.app.data.repository.ExerciseLibraryRepository
import com.kgyms.app.data.repository.ExerciseVideoRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn

/** Phía hội viên: đọc link video theo id bài tập và thư viện bài admin thêm/ẩn. */
class ExerciseVideoViewModel(
    repository: ExerciseVideoRepository = ExerciseVideoRepository(),
    libraryRepository: ExerciseLibraryRepository = ExerciseLibraryRepository(),
) : ViewModel() {
    val videos: StateFlow<Map<String, String>> = repository.observeVideos()
        // Lỗi đọc (mất quyền khi đăng xuất...) thì màn bài tập vẫn dùng hướng dẫn bằng chữ.
        .catch { emit(emptyMap()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    /** Mỗi lần đổi, catalog bài tập (WorkoutReferenceCatalog) đã có bản mới để đọc lại. */
    val library: StateFlow<ExerciseLibrary> = libraryRepository.observeLibrary()
        // Lỗi đọc thì chỉ dùng bài có sẵn.
        .catch { emit(ExerciseLibrary()) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, ExerciseLibrary())
}
