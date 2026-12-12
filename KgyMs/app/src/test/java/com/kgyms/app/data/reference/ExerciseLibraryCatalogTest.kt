package com.kgyms.app.data.reference

import com.kgyms.app.data.model.CustomExercise
import com.kgyms.app.data.model.ExerciseCategories
import com.kgyms.app.data.model.ExerciseLevels
import com.kgyms.app.data.model.ExerciseLibrary
import com.kgyms.app.data.model.WorkoutCategory
import com.kgyms.app.data.model.WorkoutLevel
import com.kgyms.app.utils.filterCatalogExercises
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExerciseLibraryCatalogTest {
    @After fun reset() = ExerciseLibraryStore.update(ExerciseLibrary())

    @Test fun customExercisesJoinCatalogAndHiddenOnesLeaveTheLibraryOnly() {
        ExerciseLibraryStore.update(ExerciseLibrary(
            custom = listOf(CustomExercise(id = "-Nabc", name = "Đẩy vai tạ đơn", muscle = "ngực", level = ExerciseLevels.ADVANCED,
                category = ExerciseCategories.CORE, instructions = listOf("Bước 1", "Bước 2"))),
            hidden = setOf("press"),
        ))
        val catalog = WorkoutReferenceCatalog.snapshot()
        val custom = catalog.exercises.single { it.id == "-Nabc" }
        assertTrue(custom.isCustom)
        assertEquals(WorkoutLevel.Advanced, custom.level)
        assertEquals(WorkoutCategory.Core, custom.category)
        // Nhóm cơ trùng bài có sẵn dùng lại bản song ngữ để bộ lọc gộp chung.
        assertEquals("Chest", custom.muscleGroup.en)
        assertEquals(2, custom.instructions.size)

        val press = catalog.exercises.single { it.id == "press" }
        assertTrue(press.hiddenFromLibrary)
        val library = filterCatalogExercises(catalog.exercises, "", "", "", "")
        assertFalse(library.any { it.id == "press" })
        assertTrue(library.any { it.id == "-Nabc" })
    }
}
