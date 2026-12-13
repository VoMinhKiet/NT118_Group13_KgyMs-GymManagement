package com.kgyms.app.data.repository

import com.kgyms.app.data.model.*
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.yield
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test

class NutritionCalendarRepositoryTest {
    private val monday = "2026-12-07"
    private val regular = NutritionSetup(NutritionGoal.MUSCLE_GAIN, NutritionActivity.MODERATE, NutritionDiet.REGULAR)
    private val vegetarian = NutritionSetup(NutritionGoal.FAT_LOSS, NutritionActivity.HIGH, NutritionDiet.VEGETARIAN)

    @Test fun draftCoversOnlySelectedDatesAndSlotsAndCanBeChangedBeforeSaving() = runBlocking {
        val repository = NutritionCalendarRepository("member", Store())
        repository.load(monday, null)
        val first = NutritionCalendarDraft.generate(monday, monday, setOf(MealSlot.LUNCH), regular)
        val lunch = DatedMealTarget(monday, MealSlot.LUNCH)
        assertEquals(setOf(lunch), first.meals.keys)
        val edited = first.change(lunch, "lu_tofu")
        assertTrue(repository.state.value.data!!.meals.isEmpty())
        assertEquals(NutritionCalendarSave.Saved, repository.save(edited))
        assertEquals("lu_tofu", repository.state.value.data!!.on(monday).getValue(MealSlot.LUNCH).mealId)
        assertTrue(repository.state.value.data!!.on("2026-12-14").isEmpty())

        val later = NutritionCalendarDraft.generate("2026-12-31", "2027-01-02", setOf(MealSlot.LUNCH, MealSlot.DINNER), vegetarian)
        assertEquals(6, later.meals.size)
        assertEquals(setOf("2026-12-31", "2027-01-01", "2027-01-02"), later.meals.keys.map { it.date }.toSet())
        assertTrue(later.meals.values.all { NutritionMealCatalog.byId(it.mealId)!!.vegetarian })
        assertEquals(NutritionCalendarSave.Saved, repository.save(later))
        val updated = repository.state.value.data!!
        assertEquals(regular, updated.meals.getValue(lunch).setup)
        assertEquals(vegetarian, updated.on("2027-01-02").getValue(MealSlot.LUNCH).setup)
        assertTrue(updated.on("2027-01-03").isEmpty())
    }

    @Test fun overlappingDraftRequiresAChoiceAndPreservesOtherDaysAndMeals() = runBlocking {
        val repository = NutritionCalendarRepository("member", Store())
        repository.load(monday, null)
        val breakfast = DatedMealTarget(monday, MealSlot.BREAKFAST)
        val lunch = DatedMealTarget(monday, MealSlot.LUNCH)
        val past = DatedMealTarget("2026-12-06", MealSlot.LUNCH)
        assertTrue(repository.edit(breakfast, ScheduledMeal("bf_oats", regular)))
        assertTrue(repository.edit(lunch, ScheduledMeal("lu_chicken", regular)))
        assertTrue(repository.edit(past, ScheduledMeal("lu_chicken", regular)))
        val before = repository.state.value.data
        val draft = NutritionCalendarDraft.generate(monday, "2026-12-08", setOf(MealSlot.LUNCH), vegetarian)
        assertEquals(NutritionCalendarSave.NeedsOverlapChoice, repository.save(draft))
        assertEquals(before, repository.state.value.data)
        assertEquals(NutritionCalendarSave.Saved, repository.save(draft, NutritionOverlapPolicy.KeepExisting))
        assertEquals("lu_chicken", repository.state.value.data!!.meals.getValue(lunch).mealId)
        assertEquals(vegetarian, repository.state.value.data!!.on("2026-12-08").getValue(MealSlot.LUNCH).setup)
        assertEquals(NutritionCalendarSave.Saved, repository.save(draft, NutritionOverlapPolicy.ReplaceOverlaps))
        val after = repository.state.value.data!!
        assertEquals(draft.meals.getValue(lunch), after.meals[lunch])
        assertEquals(before!!.meals[breakfast], after.meals[breakfast])
        assertEquals(before.meals[past], after.meals[past])
    }

    @Test fun lateLegacyImportIsAnchoredOnceAndHonorsDatedEditsAndDeletionsAcrossReopen() = runBlocking {
        val store = Store()
        val first = NutritionCalendarRepository("member", store)
        first.load("2026-12-09", null)
        val manual = DatedMealTarget(monday, MealSlot.LUNCH)
        assertTrue(first.edit(manual, ScheduledMeal("lu_tofu", vegetarian)))
        assertTrue(first.delete("2026-12-08", "2026-12-08"))

        val reopened = NutritionCalendarRepository("member", store)
        val legacy = NutritionPlanData(regular, mapOf("0:LUNCH" to "lu_chicken",
            "1:BREAKFAST" to "bf_oats", "2:DINNER" to "di_chicken"))
        reopened.load("2026-12-23", legacy)
        assertEquals(monday, reopened.state.value.data!!.migrationMonday)
        assertEquals("lu_tofu", reopened.state.value.data!!.meals.getValue(manual).mealId)
        assertEquals("di_chicken", reopened.state.value.data!!.on("2026-12-09").getValue(MealSlot.DINNER).mealId)
        assertTrue(reopened.state.value.data!!.on("2026-12-08").isEmpty())
        assertTrue(reopened.state.value.data!!.on("2026-12-23").isEmpty())
        assertTrue(reopened.delete("2026-12-08", "2026-12-09"))
        reopened.load("2026-12-23", legacy.copy(meals = legacy.meals + ("5:BREAKFAST" to "bf_oats")))
        assertEquals(setOf(manual), reopened.state.value.data!!.meals.keys)
        assertEquals(3, legacy.meals.size)
    }

    @Test fun datedWritesAndDeletionDoNotTouchIntakeOrDiscardStateOnWriteFailure() = runBlocking {
        val store = Store()
        val repository = NutritionCalendarRepository("member", store)
        val date = DatedMealTarget(monday, MealSlot.LUNCH)
        val logged = NutritionIntakeEntry.fromFood("meal", "member", monday, date.slot,
            requireNotNull(NutritionFoodCatalog.find("meal:lu_chicken")), 1.0)
        val diary = NutritionIntake(listOf(logged))
        repository.load(monday, NutritionPlanData(regular, mapOf("0:LUNCH" to "lu_chicken")))
        store.fail = true
        assertFalse(repository.edit(date, ScheduledMeal("lu_tofu", vegetarian)))
        assertEquals("lu_chicken", repository.state.value.data!!.meals.getValue(date).mealId)
        store.fail = false
        assertTrue(repository.edit(date, ScheduledMeal("lu_tofu", vegetarian)))
        assertTrue(repository.delete(monday, monday))
        assertTrue(repository.state.value.data!!.on(monday).isEmpty())
        assertEquals(listOf(logged), diary.on(monday))
    }

    private class Store : NutritionCalendarStore {
        var fail = false
        private var saved: NutritionCalendar? = null
        override suspend fun read() = saved
        override suspend fun write(expected: NutritionCalendar?, value: NutritionCalendar) {
            check(!fail)
            if (saved != expected) throw NutritionCalendarStoreChanged(saved)
            saved = value
        }
    }

    @Test fun migrationSeedsOnlyMissingSlotsAndRetainsBothVersionsUntilExplicitChoice() = runBlocking {
        val target = DatedMealTarget(monday, MealSlot.LUNCH)
        val other = DatedMealTarget(monday, MealSlot.SNACK)
        val store = Store()
        store.write(null, NutritionCalendar(monday, legacyImported = true, meals = mapOf(
            target to ScheduledMeal("lu_tofu", vegetarian), other to ScheduledMeal("sn_nuts", regular),
        )))
        val cloud = CalendarMealRecord(target, 4, "existing", ScheduledMeal("lu_chicken", regular))
        val server = Server(cloud)
        val repo = NutritionCalendarRepository("member", store, server)
        repo.load(monday, null)
        assertEquals(IntakeSyncStatus.Synced, repo.syncPending())
        assertEquals(cloud, server.rows[target])
        assertEquals(ScheduledMeal("sn_nuts", regular), server.rows[other]?.meal)
        assertEquals("lu_tofu", repo.state.value.data!!.sync!!.conflicts[target]?.meal?.mealId)
        assertEquals(cloud.meal, repo.state.value.data!!.meals[target])
        assertTrue(repo.resolve(target, keepLocal = true))
        assertEquals(IntakeSyncStatus.Synced, repo.syncPending())
        assertEquals(5, server.rows[target]?.revision)
        assertEquals("lu_tofu", server.rows[target]?.meal?.mealId)
    }

    @Test fun freshSyncedDeviceDoesNotProjectTheLegacyWeekOntoItsInstallDate() = runBlocking {
        val legacy = NutritionPlanData(regular, mapOf("0:LUNCH" to "lu_chicken"))
        val cloudTarget = DatedMealTarget(monday, MealSlot.LUNCH)
        val cloud = CalendarMealRecord(cloudTarget, 1, "original", ScheduledMeal("lu_chicken", regular))
        val server = Server(cloud)
        val repo = NutritionCalendarRepository("member", Store(), server)
        repo.load("2026-12-21", legacy)
        repo.mergeObserved(listOf(cloud))
        assertEquals(IntakeSyncStatus.Synced, repo.syncPending())
        assertEquals(0, server.writes)
        assertEquals(setOf(cloudTarget), repo.state.value.data!!.meals.keys)
        assertEquals("lu_chicken", legacy.meals["0:LUNCH"])
    }

    @Test fun staleInstanceCannotOverwriteDurableCalendarOnTheSameDevice() = runBlocking {
        val store = Store()
        val first = NutritionCalendarRepository("member", store)
        val second = NutritionCalendarRepository("member", store)
        listOf(first, second).forEach { it.load(monday, null) }
        val lunch = DatedMealTarget(monday, MealSlot.LUNCH)
        val snack = DatedMealTarget(monday, MealSlot.SNACK)
        assertTrue(first.edit(lunch, ScheduledMeal("lu_chicken", regular)))
        assertFalse(second.edit(snack, ScheduledMeal("sn_nuts", regular)))
        assertTrue(second.edit(snack, ScheduledMeal("sn_nuts", regular)))
        assertEquals(setOf(lunch, snack), store.read()?.meals?.keys)
    }

    @Test fun offlineChangesAndLostAcknowledgementSurviveRestartWithoutDuplicateWrite() = runBlocking {
        val target = DatedMealTarget(monday, MealSlot.LUNCH)
        val store = Store()
        val server = Server().apply { connected.value = false }
        val first = NutritionCalendarRepository("member", store, server)
        first.load(monday, null)
        assertTrue(first.edit(target, ScheduledMeal("lu_tofu", vegetarian)))
        assertEquals(IntakeSyncStatus.Offline, first.syncPending())
        val pending = first.state.value.data!!.sync!!.pending.single()
        server.connected.value = true
        server.loseAck = true
        val reopened = NutritionCalendarRepository("member", store, server)
        reopened.load(monday, null)
        assertEquals(pending, reopened.state.value.data!!.sync!!.pending.single())
        assertEquals(IntakeSyncStatus.Offline, reopened.syncPending())
        assertEquals(IntakeSyncStatus.Synced, reopened.syncPending())
        assertEquals(1, server.writes)
        assertEquals(pending.writeId, server.rows[target]?.writeId)
    }

    @Test fun staleEditsCannotResurrectDeletedSlotsAndDeleteDoesNotRemoveNewerRemoteChanges() = runBlocking {
        val target = DatedMealTarget(monday, MealSlot.LUNCH)
        val base = CalendarMealRecord(target, 1, "base", ScheduledMeal("lu_chicken", regular))
        val server = Server(base)
        val a = NutritionCalendarRepository("member", Store(), server)
        val b = NutritionCalendarRepository("member", Store(), server)
        for (repo in listOf(a, b)) { repo.load(monday, null); repo.mergeObserved(listOf(base)) }
        assertTrue(a.delete(monday, monday))
        assertTrue(b.edit(target, ScheduledMeal("lu_tofu", vegetarian)))
        assertEquals(IntakeSyncStatus.Synced, a.syncPending())
        assertEquals(IntakeSyncStatus.Synced, b.syncPending())
        assertNull(server.rows[target]?.meal)
        assertFalse(b.state.value.data!!.meals.containsKey(target))
        assertEquals("lu_tofu", b.state.value.data!!.sync!!.conflicts[target]?.meal?.mealId)
        assertTrue(b.resolve(target, keepLocal = true))
        assertEquals(IntakeSyncStatus.Synced, b.syncPending())
        assertEquals(3, server.rows[target]?.revision)
        assertEquals("lu_tofu", server.rows[target]?.meal?.mealId)

        server.connected.value = false
        assertTrue(a.delete(monday, monday)) // A still has the tombstone; it must not invent a blanket delete.
        server.connected.value = true
        assertEquals(IntakeSyncStatus.Synced, a.syncPending())
        assertEquals(3, server.rows[target]?.revision)
    }

    @Test fun onlineRangeRemovalReadsUnseenDatesAndLegacyImportDoesNotUndoATombstone() = runBlocking {
        val tombstone = CalendarMealRecord(DatedMealTarget(monday, MealSlot.LUNCH), 2, "removed", null)
        val other = CalendarMealRecord(DatedMealTarget("2026-12-17", MealSlot.DINNER), 1, "remote", ScheduledMeal("di_chicken", regular))
        val server = Server(tombstone, other)
        val repo = NutritionCalendarRepository("member", Store(), server)
        repo.load(monday, null)
        repo.mergeObserved(listOf(tombstone))
        repo.load(monday, NutritionPlanData(regular, mapOf("0:LUNCH" to "lu_tofu")))
        assertTrue(repo.state.value.data!!.on(monday).isEmpty())
        assertTrue(repo.delete("2026-12-16", "2026-12-19"))
        assertEquals(listOf("2026-12-14"), server.reads)
        assertEquals(IntakeSyncStatus.Synced, repo.syncPending())
        assertNull(server.rows[other.target]?.meal)
    }

    @Test fun reconnectAndWeekNavigationMaintainOnlyOneLiveReadAndCancelOnSignOut() = runBlocking {
        val server = Server()
        val owner = NutritionCalendarRepository("member-a", Store(), server)
        owner.load(monday, null)
        val active = launch { owner.run { monday } }
        withTimeout(3_000) { while (server.activeWeeks != setOf(monday)) yield() }
        owner.selectWeek("2026-12-18")
        withTimeout(3_000) { while (server.activeWeeks != setOf("2026-12-14")) yield() }
        server.connected.value = false
        withTimeout(3_000) { while (server.activeWeeks.isNotEmpty()) yield() }
        server.connected.value = true
        withTimeout(3_000) { while (server.activeWeeks != setOf("2026-12-14")) yield() }
        active.cancelAndJoin()
        assertTrue(server.activeWeeks.isEmpty())
        assertTrue(server.stopped)
        assertEquals(1, server.maximumListeners)
        val another = NutritionCalendarRepository("member-b", Store())
        another.load(monday, null)
        assertTrue(another.state.value.data!!.meals.isEmpty())
    }

    private class Server(vararg seed: CalendarMealRecord) : NutritionCalendarRemote {
        override val connected = MutableStateFlow(true)
        val rows = seed.associateBy { it.target }.toMutableMap()
        var writes = 0
        var loseAck = false
        var stopped = false
        var maximumListeners = 0
        val activeWeeks = mutableSetOf<String>()
        val reads = mutableListOf<String>()
        override fun start() {}
        override fun stop() { stopped = true }
        override fun observeWeek(monday: String) = flow<List<CalendarMealRecord>> {
            check(activeWeeks.add(monday))
            maximumListeners = maxOf(maximumListeners, activeWeeks.size)
            try { awaitCancellation() } finally { activeWeeks.remove(monday) }
        }
        override suspend fun readWeek(monday: String): List<CalendarMealRecord> {
            reads += monday
            return rows.values.filter { nutritionWeekStart(it.target.date) == monday }
        }
        override suspend fun fetch(target: DatedMealTarget) = rows[target] to (rows[target]?.revision ?: 0).toString()
        override suspend fun write(etag: String, record: CalendarMealRecord): Boolean {
            if ((rows[record.target]?.revision ?: 0).toString() != etag) return false
            rows[record.target] = record
            writes++
            if (loseAck) {
                loseAck = false
                throw NutritionOffline()
            }
            return true
        }
    }
}
