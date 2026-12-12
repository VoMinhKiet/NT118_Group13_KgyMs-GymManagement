package com.kgyms.app.data.repository

import com.kgyms.app.data.model.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal interface NutritionCalendarStore {
    suspend fun read(): NutritionCalendar?
    suspend fun write(value: NutritionCalendar)
}

internal data class NutritionCalendarState(val data: NutritionCalendar? = null, val failed: Boolean = false)
internal enum class NutritionCalendarSave { Saved, NeedsOverlapChoice, Failed }

/** Dated plans are local and never passed to the legacy weekly Firebase synchronizer. */
internal class NutritionCalendarRepository(val uid: String, private val store: NutritionCalendarStore) {
    private val lock = Mutex()
    private val mutable = MutableStateFlow(NutritionCalendarState())
    val state = mutable.asStateFlow()

    suspend fun load(today: String, legacy: NutritionPlanData?) = lock.withLock {
        try {
            val old = mutable.value.data ?: store.read()
            val existing = old ?: NutritionCalendar(nutritionWeekStart(today))
            val next = legacy?.let(existing::importLegacy) ?: existing
            publish(next, old)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            mutable.value = mutable.value.copy(failed = true)
        }
    }

    suspend fun edit(target: DatedMealTarget, meal: ScheduledMeal?): Boolean =
        update { it.edit(target, meal) }

    suspend fun delete(from: String, to: String): Boolean =
        update { it.delete(from, to) }

    suspend fun save(draft: NutritionCalendarDraft, policy: NutritionOverlapPolicy? = null): NutritionCalendarSave = lock.withLock {
        val current = mutable.value.data ?: return@withLock NutritionCalendarSave.Failed
        if (policy == null && draft.meals.keys.any { it in current.meals }) return@withLock NutritionCalendarSave.NeedsOverlapChoice
        if (tryWrite(current) { it.apply(draft, policy ?: NutritionOverlapPolicy.KeepExisting) }) NutritionCalendarSave.Saved
        else NutritionCalendarSave.Failed
    }

    private suspend fun update(change: (NutritionCalendar) -> NutritionCalendar): Boolean = lock.withLock {
        val current = mutable.value.data ?: return@withLock false
        tryWrite(current, change)
    }

    private suspend fun tryWrite(old: NutritionCalendar, change: (NutritionCalendar) -> NutritionCalendar): Boolean = try {
        publish(change(old), old)
        true
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        false
    }

    private suspend fun publish(next: NutritionCalendar, old: NutritionCalendar?) = withContext(NonCancellable) {
        if (next != old) store.write(next)
        mutable.value = NutritionCalendarState(next)
    }
}
