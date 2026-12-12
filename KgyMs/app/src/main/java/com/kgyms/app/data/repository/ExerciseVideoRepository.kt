package com.kgyms.app.data.repository

import com.kgyms.app.data.cloudinary.CloudinaryService
import com.kgyms.app.data.firebase.ExerciseVideoService
import com.kgyms.app.data.model.ActivityLogAction
import com.kgyms.app.data.reference.WorkoutReferenceCatalog
import java.io.InputStream
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withTimeout

data class ExerciseSummary(
    val id: String,
    val name: String,
    val muscleGroup: String,
    /** Bài admin thêm (sửa/xoá được); false = bài có sẵn trong app (chỉ ẩn/hiện được). */
    val isCustom: Boolean = false,
    /** Bài có sẵn đang bị ẩn khỏi thư viện của hội viên. */
    val isHidden: Boolean = false,
)

/** Video bài tập: file nằm trên Cloudinary, Firebase chỉ giữ đường link theo id bài tập. */
class ExerciseVideoRepository(
    private val service: ExerciseVideoService = ExerciseVideoService(),
    private val cloudinary: CloudinaryService = CloudinaryService(),
    activityLogProvider: () -> ActivityLogRepository = { ActivityLogRepository() },
) {
    private val activityLogRepository by lazy(activityLogProvider)

    /** Danh sách bài tập hiện tại: bài có sẵn + bài admin thêm (đọc từ catalog đã gộp thư viện Firebase). */
    fun exercises(): List<ExerciseSummary> = WorkoutReferenceCatalog.snapshot().exercises
        .map { ExerciseSummary(it.id, it.title.vi, it.muscleGroup.vi, it.isCustom, it.hiddenFromLibrary) }

    fun observeVideos(): Flow<Map<String, String>> = service.observe()
    internal fun observeConnection(): Flow<Boolean> = service.observeConnection()

    suspend fun upload(
        exercise: ExerciseSummary,
        length: Long,
        open: () -> InputStream,
        onProgress: (Int) -> Unit,
    ) {
        val url = cloudinary.uploadVideo(length, open, onProgress)
        withTimeout(WRITE_TIMEOUT_MS) { service.save(exercise.id, url) }
        activityLogRepository.log(ActivityLogAction.WORKOUT, "tải video bài tập", exercise.name)
    }

    /** Chỉ gỡ link; file trên Cloudinary phải xoá trong Media Library. */
    suspend fun remove(exercise: ExerciseSummary) {
        withTimeout(WRITE_TIMEOUT_MS) { service.remove(exercise.id) }
        activityLogRepository.log(ActivityLogAction.WORKOUT, "gỡ video bài tập", exercise.name)
    }

    private companion object {
        /** Mất mạng thì lệnh ghi Firebase không tự trả về. */
        const val WRITE_TIMEOUT_MS = 15_000L
    }
}
