package com.kgyms.app.data.firebase

import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import com.kgyms.app.data.model.CustomExercise
import com.kgyms.app.data.model.ExerciseCategories
import com.kgyms.app.data.model.ExerciseLevels
import com.kgyms.app.data.model.ExerciseLibrary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/**
 * customExercises/{id} = bài admin thêm; hiddenExercises/{id} = true khi ẩn một bài có sẵn.
 * Người đã đăng nhập đọc, chỉ admin ghi.
 */
class ExerciseLibraryService(
    private val database: FirebaseDatabase = FirebaseDatabase.getInstance(
        "https://kgyms-72c74-default-rtdb.asia-southeast1.firebasedatabase.app/"
    )
) {
    private val root get() = database.reference
    private val custom get() = database.getReference("customExercises")
    private val hidden get() = database.getReference("hiddenExercises")

    fun observe(): Flow<ExerciseLibrary> = combine(
        custom.observe { snapshot ->
            snapshot.children.mapNotNull { child ->
                val id = child.key ?: return@mapNotNull null
                if (id.startsWith("_")) null else child.toExercise(id)
            }.sortedBy { it.createdAt }
        },
        hidden.observe { snapshot ->
            snapshot.children.filter { it.value == true }.mapNotNull { it.key }.toSet()
        }
    ) { list, hiddenIds -> ExerciseLibrary(list, hiddenIds) }

    /** Thêm (id rỗng) hoặc sửa bài; trả về id. */
    suspend fun save(exercise: CustomExercise): String {
        val id = exercise.id.ifBlank { custom.push().key ?: error("Không tạo được mã bài tập.") }
        val now = System.currentTimeMillis()
        custom.child(id).setValue(
            mapOf(
                "name" to exercise.name,
                "muscle" to exercise.muscle,
                "level" to exercise.level,
                "category" to exercise.category,
                "equipment" to exercise.equipment,
                "sets" to exercise.sets,
                "reps" to exercise.reps,
                "restSeconds" to exercise.restSeconds,
                "instructions" to exercise.instructions.joinToString("\n"),
                "safety" to exercise.safety,
                "createdAt" to if (exercise.createdAt > 0) exercise.createdAt else now,
                "updatedAt" to now,
            )
        ).await()
        return id
    }

    /** Xoá bài cùng link video đi kèm trong một lần ghi. */
    suspend fun delete(id: String) {
        root.updateChildren(mapOf("customExercises/$id" to null, "exerciseVideos/$id" to null)).await()
    }

    suspend fun setHidden(id: String, isHidden: Boolean) {
        hidden.child(id).setValue(if (isHidden) true else null).await()
    }

    private fun DataSnapshot.toExercise(id: String) = CustomExercise(
        id = id,
        name = text("name"),
        muscle = text("muscle"),
        level = text("level").takeIf { it in ExerciseLevels.all } ?: ExerciseLevels.BEGINNER,
        category = text("category").takeIf { it in ExerciseCategories.all } ?: ExerciseCategories.STRENGTH,
        equipment = text("equipment"),
        sets = (child("sets").value as? Number)?.toInt() ?: 3,
        reps = text("reps"),
        restSeconds = (child("restSeconds").value as? Number)?.toInt() ?: 60,
        instructions = text("instructions").lines().map { it.trim() }.filter { it.isNotEmpty() },
        safety = text("safety"),
        createdAt = (child("createdAt").value as? Number)?.toLong() ?: 0L,
        updatedAt = (child("updatedAt").value as? Number)?.toLong() ?: 0L,
    )

    private fun DataSnapshot.text(name: String) = child(name).value?.toString().orEmpty()

    private fun <T> DatabaseReference.observe(map: (DataSnapshot) -> T): Flow<T> = callbackFlow<DataSnapshot> {
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                trySend(snapshot)
            }

            override fun onCancelled(error: DatabaseError) {
                close(error.toException())
            }
        }
        addValueEventListener(listener)
        awaitClose { removeEventListener(listener) }
    }
        // Chuyển snapshot thành model ở luồng nền; chỉ giữ bản mới nhất.
        .conflate().map(map).flowOn(Dispatchers.Default)
}
