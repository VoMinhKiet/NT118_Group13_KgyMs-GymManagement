package com.kgyms.app.data.repository

import com.kgyms.app.data.model.*
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class NutritionIntakeRepositoryTest {
    private class MemoryStore : NutritionIntakeStore {
        val records = mutableMapOf<String, IntakeJournal>()
        var failWrite = false
        override suspend fun read(uid: String) = records[uid] ?: IntakeJournal()
        override suspend fun write(uid: String, data: IntakeJournal) {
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
        assertTrue(store.records.getValue("one").visible().entries.isEmpty())
    }

    @Test fun plannedMealIsLoggedOnceForItsDateAndSlotAndCanBeLoggedAgainAfterRemoval() = runBlocking {
        val store = MemoryStore()
        val repo = NutritionIntakeRepository("one", store)
        val source = PlannedMealIntake("2026-12-11", MealSlot.LUNCH, "lu_chicken")
        repo.load()
        val manual = NutritionIntakeEntry.fromFood("manual", "one", source.date, source.slot,
            requireNotNull(NutritionFoodCatalog.find(source.foodId)), .5)
        assertTrue(repo.add(manual))
        assertFalse(source.matches(manual))
        val firstTap = async { repo.logPlannedMeal(source) }
        val secondTap = async { repo.logPlannedMeal(source) }
        assertTrue(firstTap.await() && secondTap.await())
        val original = repo.state.value.data!!.on(source.date).single(source::matches)
        assertEquals(1.0, original.quantity, 0.0)
        assertEquals(manual.reference, original.nutrition)
        assertEquals(source.slot, original.slot)
        assertFalse(source.copy(date = "2026-12-12").matches(original))
        assertFalse(source.copy(slot = MealSlot.DINNER).matches(original))
        assertTrue(repo.changeQuantity(original.id, 1.5, source.date))

        val restored = NutritionIntakeRepository("one", store)
        restored.load()
        assertTrue(restored.logPlannedMeal(source))
        assertEquals(original.copy(quantity = 1.5), restored.state.value.data!!.entries.single(source::matches))
        assertTrue(restored.remove(original.id, source.date))
        assertFalse(restored.state.value.data!!.entries.any(source::matches))
        assertTrue(restored.logPlannedMeal(source))
        val relogged = restored.state.value.data!!.entries.single(source::matches)
        assertNotEquals(original.id, relogged.id)
        assertEquals(1.0, relogged.quantity, 0.0)
        assertTrue(restored.state.value.data!!.entries.contains(manual))
    }

    @Test fun changingPlannedMealAndDateDoesNotRewriteIntakeSnapshots() = runBlocking {
        val repo = NutritionIntakeRepository("one", MemoryStore())
        repo.load()
        val first = PlannedMealIntake("2026-12-11", MealSlot.LUNCH, "lu_chicken")
        assertTrue(repo.logPlannedMeal(first))
        val original = repo.state.value.data!!.entries.single()
        val newMeal = first.copy(mealId = "lu_tofu")
        assertFalse(newMeal.matches(original))
        assertTrue(repo.logPlannedMeal(newMeal))
        assertTrue(repo.logPlannedMeal(first.copy(date = "2026-12-12")))
        assertEquals(original, repo.state.value.data!!.entries.single(first::matches))
        assertEquals(2, repo.state.value.data!!.on(first.date).size)
        assertEquals(1, repo.state.value.data!!.on("2026-12-12").size)
    }

    @Test fun plannedMealKeysDeduplicateAcrossDevicesAndRelogWithoutResurrectingATombstone() = runBlocking {
        val server = Server()
        val a = NutritionIntakeRepository("one", MemoryStore(), server)
        val b = NutritionIntakeRepository("one", MemoryStore(), server)
        val source = PlannedMealIntake("2026-12-11", MealSlot.BREAKFAST, "bf_oats")
        a.load()
        b.load()
        assertTrue(a.logPlannedMeal(source))
        assertTrue(b.logPlannedMeal(source))
        assertEquals(IntakeSyncStatus.Synced, a.syncPending())
        assertEquals(IntakeSyncStatus.Synced, b.syncPending())
        assertEquals(1, server.writes)
        val key = server.items.keys.single()
        assertTrue(a.remove(key.id, source.date))
        assertEquals(IntakeSyncStatus.Synced, a.syncPending())
        b.mergeObserved(server.items.values.toList())
        assertFalse(b.state.value.data!!.entries.any(source::matches))
        assertTrue(b.logPlannedMeal(source))
        assertEquals(IntakeSyncStatus.Synced, b.syncPending())
        assertNull(server.items.getValue(key).value.entry)
        assertEquals(1, server.items.values.count { it.value.entry?.let(source::matches) == true })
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
        assertEquals("b", store.records.getValue("b").visible().entries.single().uid)
        store.failWrite = false
        assertTrue(a.changeQuantity("entry", 99.0))
        assertFalse(a.state.value.failed)
    }

    private class Server(vararg initial: IntakeRecord) : NutritionIntakeRemote {
        override val connected = MutableStateFlow(true)
        val items = initial.associateBy { it.key }.toMutableMap()
        var writes = 0
        var loseAck = false
        var failure: Exception? = null
        var race: IntakeRecord? = null
        val observing = MutableStateFlow(0)
        override fun observe(date: String?) = flow<List<IntakeRecord>> {
            observing.value += 1
            try { kotlinx.coroutines.awaitCancellation() } finally { observing.value -= 1 }
        }
        override fun start() {}
        override fun stop() { connected.value = false }
        override suspend fun fetch(key: IntakeKey): IntakeRemoteHead {
            failure?.let { throw it }
            val row = items[key]
            return IntakeRemoteHead(row, (row?.revision ?: 0).toString())
        }
        override suspend fun write(etag: String, record: IntakeRecord): Boolean {
            race?.let { items[it.key] = it; race = null }
            if ((items[record.key]?.revision ?: 0).toString() != etag) return false
            writes++
            items[record.key] = record
            if (loseAck) {
                loseAck = false
                throw NutritionOffline()
            }
            return true
        }
    }

    @Test fun pendingWorkSurvivesRestartOfflineAndRetryAfterServerCommitted() = runBlocking {
        val store = MemoryStore()
        val server = Server().apply { connected.value = false }
        val old = NutritionIntakeRepository("one", store, server)
        old.load()
        assertTrue(old.add(entry("one")))
        assertTrue(old.setGoal(2100))
        assertEquals(IntakeSyncStatus.Offline, old.syncPending())
        assertEquals(0, server.writes)

        server.connected.value = true
        server.loseAck = true
        val restored = NutritionIntakeRepository("one", store, server)
        restored.load()
        assertEquals(2100, restored.state.value.data!!.energyGoal)
        assertEquals(IntakeSyncStatus.Offline, restored.syncPending())
        assertEquals(2, store.records.getValue("one").pending.size)
        assertEquals(IntakeSyncStatus.Synced, restored.syncPending())
        assertEquals(2, server.writes)
        assertTrue(store.records.getValue("one").pending.isEmpty())
    }

    @Test fun legacyMigrationMergesMissingRowsAndPreservesExistingRemoteGoalAndRecord() = runBlocking {
        val old = entry("one")
        val missing = old.copy(id = "new-day", date = "2026-12-12")
        val store = MemoryStore()
        store.records["one"] = IntakeJournal.migrate(NutritionIntake(listOf(old, missing), 2200))
        val live = old.copy(quantity = 180.0)
        val key = IntakeKey.of(old)
        val server = Server(IntakeRecord(key, 2, "other-item", IntakeValue(live)),
            IntakeRecord(IntakeKey.Goal, 3, "other-goal", IntakeValue(kcal = 2500)))
        val repo = NutritionIntakeRepository("one", store, server)
        repo.load()
        assertEquals(IntakeSyncStatus.Synced, repo.syncPending())
        assertEquals(1, server.writes)
        assertEquals(setOf(live, missing), repo.state.value.data!!.entries.toSet())
        assertEquals(2500, repo.state.value.data!!.energyGoal)
        assertEquals(2, repo.state.value.conflicts)
        assertEquals(old, store.records.getValue("one").conflicts.first().value.entry)
    }

    @Test fun competingOfflineEditKeepsServerVersionAndStaleEditCannotResurrectDelete() = runBlocking {
        val entry = entry("one")
        val key = IntakeKey.of(entry)
        val server = Server(IntakeRecord(key, 1, "add", IntakeValue(entry)))
        val storeA = MemoryStore()
        val storeB = MemoryStore()
        val a = NutritionIntakeRepository("one", storeA, server)
        val b = NutritionIntakeRepository("one", storeB, server)
        listOf(a, b).forEach { it.load(); it.mergeObserved(server.items.values.toList()) }
        assertTrue(a.changeQuantity(entry.id, 250.0))
        assertTrue(b.changeQuantity(entry.id, 75.0))
        assertEquals(IntakeSyncStatus.Synced, a.syncPending())
        assertEquals(IntakeSyncStatus.Synced, b.syncPending())
        assertEquals(250.0, server.items.getValue(key).value.entry!!.quantity, 0.0)
        assertEquals(75.0, storeB.records.getValue("one").conflicts.single().value.entry!!.quantity, 0.0)

        assertTrue(b.changeQuantity(entry.id, 30.0))
        assertTrue(a.remove(entry.id))
        a.syncPending()
        b.syncPending()
        assertNull(server.items.getValue(key).value.entry)
        assertTrue(b.state.value.data!!.entries.isEmpty())
        b.mergeObserved(listOf(IntakeRecord(key, 2, "stale", IntakeValue(entry))))
        assertTrue(b.state.value.data!!.entries.isEmpty())
        assertFalse(b.add(entry))
    }

    @Test fun explicitDeleteRebasesAfterRemoteEditAndClearingGoalPublishesAnExplicitRecord() = runBlocking {
        val row = entry("one")
        val key = IntakeKey.of(row)
        val server = Server(IntakeRecord(key, 1, "init", IntakeValue(row)),
            IntakeRecord(IntakeKey.Goal, 1, "goal", IntakeValue(kcal = 2400)))
        val repo = NutritionIntakeRepository("one", MemoryStore(), server)
        repo.load()
        repo.mergeObserved(server.items.values.toList())
        assertTrue(repo.remove(row.id))
        assertTrue(repo.setGoal(null))
        server.items[key] = IntakeRecord(key, 2, "edit", IntakeValue(row.copy(quantity = 230.0)))
        repo.syncPending()
        assertEquals(3, server.items.getValue(key).revision)
        assertNull(server.items.getValue(key).value.entry)
        assertNull(server.items.getValue(IntakeKey.Goal).value.kcal)
        assertEquals(2, server.items.getValue(IntakeKey.Goal).revision)
    }

    @Test fun deniedAndMalformedCloudDoNotLosePendingOrLeakAcrossUid() = runBlocking {
        val store = MemoryStore()
        val server = Server()
        val repo = NutritionIntakeRepository("one", store, server)
        repo.load()
        assertTrue(repo.add(entry("one")))
        server.failure = NutritionDenied()
        assertEquals(IntakeSyncStatus.Denied, repo.syncPending())
        server.failure = NutritionUnreadable()
        assertEquals(IntakeSyncStatus.Invalid, repo.syncPending())
        repo.mergeObserved(listOf(IntakeRecord(IntakeKey.of(entry("two")), 1, "other", IntakeValue(entry("two")))))
        assertEquals("one", repo.state.value.data!!.entries.single().uid)
        assertEquals(1, store.records.getValue("one").pending.size)
        val second = NutritionIntakeRepository("two", store)
        second.load()
        assertTrue(second.state.value.data!!.entries.isEmpty())
        assertEquals(0, server.writes)
    }

    @Test fun stoppingMemberSessionCancelsOwnedObservers() = runBlocking {
        val server = Server()
        val repo = NutritionIntakeRepository("one", MemoryStore(), server)
        val member = launch { repo.run() }
        val day = launch { repo.watch("2026-12-11") }
        withTimeout(2_000) { server.observing.first { it == 2 } }
        day.cancelAndJoin()
        withTimeout(2_000) { server.observing.first { it == 1 } }
        member.cancelAndJoin()
        assertEquals(0, server.observing.value)
        assertFalse(server.connected.value)
    }

    @Test fun reconnectAutomaticallyDrainsPendingWithoutAnotherUiAction() = runBlocking {
        val server = Server().apply { connected.value = false }
        val store = MemoryStore()
        val repo = NutritionIntakeRepository("one", store, server)
        repo.load()
        assertTrue(repo.add(entry("one")))
        val session = launch { repo.run() }
        try {
            withTimeout(2_000) { repo.state.first { it.sync == IntakeSyncStatus.Offline } }
            assertEquals(0, server.writes)
            server.connected.value = true
            withTimeout(2_000) { repo.state.first { it.sync == IntakeSyncStatus.Synced } }
            assertEquals(1, server.writes)
            assertTrue(store.records.getValue("one").pending.isEmpty())
        } finally {
            session.cancelAndJoin()
        }
    }

    @Test fun changingServerBetweenReadAndWriteRetriesEtagAndPreservesWinningEdit() = runBlocking {
        val row = entry("one")
        val key = IntakeKey.of(row)
        val server = Server(IntakeRecord(key, 1, "existing", IntakeValue(row)))
        val repo = NutritionIntakeRepository("one", MemoryStore(), server)
        repo.load()
        repo.mergeObserved(server.items.values.toList())
        assertTrue(repo.changeQuantity(row.id, 200.0))
        val other = row.copy(quantity = 120.0)
        server.race = IntakeRecord(key, 2, "other", IntakeValue(other))
        assertEquals(IntakeSyncStatus.Synced, repo.syncPending())
        assertEquals(0, server.writes)
        assertEquals(listOf(other), repo.state.value.data!!.entries)
        assertEquals(1, repo.state.value.conflicts)
    }

    @Test fun wireCodecPreservesSnapshotAndRejectsUnknownOrMismatchedShape() {
        val row = entry("one")
        val key = IntakeKey.of(row)
        val fields = IntakeSyncCodec.encode(key, 1, "write", IntakeValue(row))
        assertEquals(row, IntakeSyncCodec.decode("one", key, fields).value.entry)
        assertThrows(NutritionUnreadable::class.java) { IntakeSyncCodec.decode("one", key, fields + ("revision" to 1.5)) }
        assertThrows(NutritionUnreadable::class.java) { IntakeSyncCodec.decode("one", key, fields + ("amounts" to mapOf("UNKNOWN" to 20))) }
        assertThrows(NutritionUnreadable::class.java) { IntakeSyncCodec.decode("one", key, fields + ("deleted" to true)) }
    }
}
