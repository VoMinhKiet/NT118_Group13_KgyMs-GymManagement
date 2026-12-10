package com.kgyms.app.data.repository

import com.kgyms.app.data.model.*
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class NutritionIntakeRepositoryTest {
    private class MemoryStore : NutritionIntakeStore {
        val records = mutableMapOf<String, NutritionIntake>()
        var failWrite = false
        override suspend fun read(uid: String) = records[uid] ?: NutritionIntake()
        override suspend fun write(uid: String, data: NutritionIntake) {
            if (failWrite) throw IOException("Fixture write failure")
            records[uid] = data
        }
    }

    private fun entry(uid: String) = NutritionIntakeEntry.fromFood("entry", uid, "2026-12-11", MealSlot.LUNCH,
        NutritionFoodCatalog.find("fdc:171477")!!, 100.0)

    @Test fun duplicateSubmissionEditsAndDeletesAcrossRestarts() = runBlocking {
        val store = MemoryStore()
        val repo = NutritionIntakeRepository("one", store)
        assertFalse(repo.add(entry("one")))
        repo.load()
        val first = async { repo.add(entry("one")) }
        val second = async { repo.add(entry("one")) }
        assertTrue(first.await() && second.await())
        assertEquals(1, repo.state.value.data!!.entries.size)
        assertTrue(repo.changeQuantity("entry", 200.0))
        assertTrue(repo.setGoal(2200))
        val restored = NutritionIntakeRepository("one", store)
        restored.load()
        assertEquals(200.0, restored.state.value.data!!.entries.single().quantity, 0.0)
        assertEquals(2200, restored.state.value.data!!.energyGoal)
        assertTrue(restored.remove("entry"))
        assertTrue(store.records.getValue("one").entries.isEmpty())
    }

    @Test fun separatesUsersAndPreservesLastDurableStateOnWriteFailure() = runBlocking {
        val store = MemoryStore()
        val a = NutritionIntakeRepository("a", store)
        val b = NutritionIntakeRepository("b", store)
        a.load()
        b.load()
        assertTrue(a.add(entry("a")))
        assertFalse(b.add(entry("a")))
        assertTrue(b.state.value.data!!.entries.isEmpty())
        assertTrue(b.add(entry("b")))
        store.failWrite = true
        assertFalse(a.changeQuantity("entry", 99.0))
        assertEquals(100.0, a.state.value.data!!.entries.single().quantity, 0.0)
        assertEquals("b", store.records.getValue("b").entries.single().uid)
        store.failWrite = false
        assertTrue(a.changeQuantity("entry", 99.0))
        assertFalse(a.state.value.failed)
    }
}
