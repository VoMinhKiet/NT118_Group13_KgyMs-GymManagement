package com.kgyms.app.data.repository

import com.kgyms.app.data.firebase.ExerciseLibraryService
import com.kgyms.app.data.model.ActivityLogAction
import com.kgyms.app.data.model.CustomExercise
import com.kgyms.app.data.model.ExerciseLibrary
import com.kgyms.app.data.reference.ExerciseLibraryStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.withTimeout

/** Thư viện bài tập: bài admin thêm/sửa/xoá và ẩn/hiện bài có sẵn. */
class ExerciseLibraryRepository(
    private val service: ExerciseLibraryService = ExerciseLibraryService(),
    activityLogProvider: () -> ActivityLogRepository = { ActivityLogRepository() },
) {
    private val activityLogRepository by lazy(activityLogProvider)

    /** Lắng nghe Firebase và cập nhật bản dùng chung cho catalog bài tập. */
    fun observeLibrary(): Flow<ExerciseLibrary> = service.observe().onEach { ExerciseLibraryStore.update(it) }

    suspend fun save(exercise: CustomExercise): String {
        val id = withTimeout(WRITE_TIMEOUT_MS) { service.save(exercise) }
        activityLogRepository.log(
            ActivityLogAction.WORKOUT,
            if (exercise.id.isBlank()) "thêm bài tập \"${exercise.name}\"" else "sửa bài tập \"${exercise.name}\""
        )
        return id
    }

    suspend fun delete(exercise: CustomExercise) {
        withTimeout(WRITE_TIMEOUT_MS) { service.delete(exercise.id) }
        activityLogRepository.log(ActivityLogAction.WORKOUT, "xoá bài tập \"${exercise.name}\"")
    }

    suspend fun setHidden(id: String, name: String, hidden: Boolean) {
        withTimeout(WRITE_TIMEOUT_MS) { service.setHidden(id, hidden) }
        activityLogRepository.log(
            ActivityLogAction.WORKOUT,
            if (hidden) "ẩn bài tập \"$name\" khỏi thư viện" else "hiện lại bài tập \"$name\""
        )
    }

    private companion object {
        /** Mất mạng thì lệnh ghi Firebase không tự trả về. */
        const val WRITE_TIMEOUT_MS = 15_000L
    }
}
