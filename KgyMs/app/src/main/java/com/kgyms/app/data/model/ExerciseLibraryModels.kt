package com.kgyms.app.data.model

/** Bài tập do admin thêm: customExercises/{id}. Chỉ có tiếng Việt; tiếng Anh tạm dùng cùng chữ. */
data class CustomExercise(
    val id: String = "",
    val name: String,
    val muscle: String,
    /** beginner | intermediate | advanced */
    val level: String = ExerciseLevels.BEGINNER,
    /** strength | mobility | core */
    val category: String = ExerciseCategories.STRENGTH,
    val equipment: String = "",
    val sets: Int = 3,
    val reps: String = "10–12",
    val restSeconds: Int = 60,
    /** Mỗi phần tử là một bước hướng dẫn. */
    val instructions: List<String> = emptyList(),
    val safety: String = "",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
)

/** Thư viện bài tập lấy từ Firebase: bài admin thêm và id các bài có sẵn đang bị ẩn. */
data class ExerciseLibrary(
    val custom: List<CustomExercise> = emptyList(),
    val hidden: Set<String> = emptySet(),
)

object ExerciseLevels {
    const val BEGINNER = "beginner"
    const val INTERMEDIATE = "intermediate"
    const val ADVANCED = "advanced"
    val all = listOf(BEGINNER, INTERMEDIATE, ADVANCED)
}

object ExerciseCategories {
    const val STRENGTH = "strength"
    const val MOBILITY = "mobility"
    const val CORE = "core"
    val all = listOf(STRENGTH, MOBILITY, CORE)
}
