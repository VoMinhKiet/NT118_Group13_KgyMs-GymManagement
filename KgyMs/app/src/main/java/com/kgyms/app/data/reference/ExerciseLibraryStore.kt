package com.kgyms.app.data.reference

import com.kgyms.app.data.model.ExerciseLibrary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Bản mới nhất của thư viện bài tập trên Firebase (bài admin thêm, bài có sẵn bị ẩn).
 * [WorkoutReferenceCatalog] gộp vào danh sách bài có sẵn, nên mọi màn đọc catalog đều thấy bài mới.
 * Chỉ ExerciseLibraryRepository cập nhật.
 */
internal object ExerciseLibraryStore {
    private val _library = MutableStateFlow(ExerciseLibrary())
    val library: StateFlow<ExerciseLibrary> = _library.asStateFlow()

    fun update(library: ExerciseLibrary) {
        _library.value = library
    }
}
