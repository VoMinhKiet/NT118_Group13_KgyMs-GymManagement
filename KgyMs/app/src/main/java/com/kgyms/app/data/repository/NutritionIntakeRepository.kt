package com.kgyms.app.data.repository

import com.kgyms.app.data.model.NutritionIntake
import com.kgyms.app.data.model.NutritionIntakeEntry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal interface NutritionIntakeStore {
    suspend fun read(uid: String): NutritionIntake
    suspend fun write(uid: String, data: NutritionIntake)
}

internal data class NutritionIntakeState(val data: NutritionIntake? = null, val failed: Boolean = false)

internal class NutritionIntakeRepository(private val uid: String, private val store: NutritionIntakeStore) {
    private val lock = Mutex()
    private val mutable = MutableStateFlow(NutritionIntakeState())
    val state = mutable.asStateFlow()

    suspend fun load() = lock.withLock {
        if (mutable.value.data != null) return@withLock
        try {
            val data = store.read(uid)
            check(data.entries.all { it.uid == uid })
            mutable.value = NutritionIntakeState(data)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            mutable.value = NutritionIntakeState(failed = true)
        }
    }

    suspend fun add(entry: NutritionIntakeEntry): Boolean = change { data ->
        require(entry.uid == uid)
        val existing = data.entries.find { it.id == entry.id }
        if (existing == null) data.copy(entries = data.entries + entry) else data.takeIf { existing == entry }
    }

    suspend fun changeQuantity(id: String, quantity: Double): Boolean = change { data ->
        if (data.entries.none { it.id == id }) null
        else data.copy(entries = data.entries.map { if (it.id == id) it.copy(quantity = quantity) else it })
    }

    suspend fun remove(id: String): Boolean = change { data ->
        data.copy(entries = data.entries.filterNot { it.id == id })
    }

    suspend fun setGoal(kcal: Int?): Boolean = change { it.copy(energyGoal = kcal) }

    private suspend fun change(transform: (NutritionIntake) -> NutritionIntake?): Boolean = lock.withLock {
        val old = mutable.value.data ?: return@withLock false
        try {
            val next = transform(old) ?: return@withLock false
            withContext(NonCancellable) {
                if (next != old) store.write(uid, next)
                mutable.value = NutritionIntakeState(next)
                true
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            mutable.value = NutritionIntakeState(old, failed = true)
            false
        }
    }
}
