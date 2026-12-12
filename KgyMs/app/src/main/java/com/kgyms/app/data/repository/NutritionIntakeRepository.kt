package com.kgyms.app.data.repository

import com.kgyms.app.data.model.*
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

internal interface NutritionIntakeStore {
    suspend fun read(uid: String): IntakeJournal
    suspend fun write(uid: String, data: IntakeJournal)
}

internal data class IntakeRemoteHead(val record: IntakeRecord?, val etag: String)

internal interface NutritionIntakeRemote {
    val connected: StateFlow<Boolean>
    fun start()
    fun stop()
    fun observe(date: String?): Flow<List<IntakeRecord>>
    suspend fun fetch(key: IntakeKey): IntakeRemoteHead
    suspend fun write(etag: String, record: IntakeRecord): Boolean
}

internal data class NutritionIntakeState(
    val data: NutritionIntake? = null,
    val failed: Boolean = false,
    val sync: IntakeSyncStatus = IntakeSyncStatus.Local,
    val conflicts: Int = 0,
)

internal class NutritionIntakeRepository(
    private val uid: String,
    private val store: NutritionIntakeStore,
    private val remote: NutritionIntakeRemote? = null,
) {
    private val lock = Mutex()
    private val syncLock = Mutex()
    private val runLock = Mutex()
    private val wake = Channel<Unit>(Channel.CONFLATED)
    private val readRetry = MutableStateFlow(0L)
    private val mutable = MutableStateFlow(NutritionIntakeState())
    val state = mutable.asStateFlow()
    private var journal: IntakeJournal? = null

    suspend fun load() = lock.withLock {
        if (journal != null) return@withLock
        try {
            val data = store.read(uid)
            check((data.records.values.map { it.value } + data.pending.map { it.value } +
                data.conflicts.map { it.value }).all { it.entry?.uid == uid || it.entry == null })
            journal = data
            publish(data)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            mutable.value = NutritionIntakeState(failed = true)
        }
    }

    suspend fun add(entry: NutritionIntakeEntry): Boolean = change { data, visible ->
        require(entry.uid == uid)
        val key = IntakeKey.of(entry)
        val existing = visible.entries.find { it.id == entry.id && it.date == entry.date }
        when {
            existing != null -> data.takeIf { existing == entry }
            data.records.containsKey(key) || data.pending.any { it.key == key } -> null
            else -> data.enqueue(key, IntakeValue(entry), newId())
        }
    }

    suspend fun logPlannedMeal(source: PlannedMealIntake): Boolean = change { data, visible ->
        if (visible.entries.any(source::matches)) return@change data
        val food = NutritionFoodCatalog.find(source.foodId)
            ?.takeIf { it.meal?.slot == source.slot && it.portion == FoodPortion.SERVINGS }
            ?: return@change null
        val id = source.nextId(data.records.keys.asSequence() + data.pending.asSequence().map { it.key })
        val entry = NutritionIntakeEntry.fromFood(id, uid, source.date, source.slot, food, 1.0)
        data.enqueue(IntakeKey.of(entry), IntakeValue(entry), newId())
    }

    suspend fun changeQuantity(id: String, quantity: Double, date: String? = null): Boolean = change { data, visible ->
        val entry = visible.entries.find { it.id == id && (date == null || it.date == date) } ?: return@change null
        if (entry.quantity == quantity) data
        else data.enqueue(IntakeKey.of(entry), IntakeValue(entry.copy(quantity = quantity)), newId())
    }

    suspend fun remove(id: String, date: String? = null): Boolean = change { data, visible ->
        val entry = visible.entries.find { it.id == id && (date == null || it.date == date) }
        if (entry == null) data else data.enqueue(IntakeKey.of(entry), IntakeValue(), newId())
    }

    suspend fun setGoal(kcal: Int?): Boolean = change { data, visible ->
        if (visible.energyGoal == kcal && !(kcal == null && data.records[IntakeKey.Goal] == null &&
                data.pending.none { it.key.isGoal })) data
        else data.enqueue(IntakeKey.Goal, IntakeValue(kcal = kcal), newId())
    }

    private suspend fun change(transform: (IntakeJournal, NutritionIntake) -> IntakeJournal?): Boolean = lock.withLock {
        val old = journal ?: return@withLock false
        try {
            val next = transform(old, old.visible()) ?: return@withLock false
            withContext(NonCancellable) {
                persist(next)
                wake.trySend(Unit)
                true
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            mutable.value = mutable.value.copy(failed = true)
            false
        }
    }

    suspend fun run() {
        val connection = remote ?: return
        load()
        if (!runLock.tryLock()) return
        try {
            coroutineScope {
                connection.start()
                launch { connection.connected.collect { if (it) wake.trySend(Unit) else updateSync(IntakeSyncStatus.Offline) } }
                launch { watch(null) }
                for (signal in wake) {
                    val result = syncPending()
                    if ((result == IntakeSyncStatus.Offline || result == IntakeSyncStatus.Error) && connection.connected.value) {
                        delay(5_000)
                        wake.trySend(Unit)
                    }
                }
            }
        } finally {
            connection.stop()
            runLock.unlock()
        }
    }

    fun close() { remote?.stop() }
    fun retry() {
        if (remote?.connected?.value == true) updateSync(IntakeSyncStatus.Pending)
        wake.trySend(Unit)
        readRetry.update { it + 1 }
    }

    /** One selected date from the Nutrition tab, or one scalar goal from the Member session. */
    suspend fun watch(date: String?) {
        val connection = remote ?: return
        load()
        combine(connection.connected, readRetry, ::Pair).collectLatest { (available, _) ->
            if (available) connection.observe(date)
                .retryWhen { failure, _ ->
                    if (failure is CancellationException) throw failure
                    updateSync(errorStatus(failure))
                    delay(15_000)
                    connection.connected.value
                }
                .collect { mergeObserved(it) }
        }
    }

    internal suspend fun mergeObserved(records: List<IntakeRecord>) = lock.withLock {
        val current = journal ?: return@withLock
        try {
            require(records.all { it.value.entry == null || it.value.entry.uid == uid })
            // A cached listener can be empty or older than the durable outbox. Only newer records advance it.
            val merged = current.accept(records)
            if (merged != current) persist(merged)
            if (merged.pending.isEmpty() && remote?.connected?.value == true &&
                mutable.value.sync in setOf(IntakeSyncStatus.Local, IntakeSyncStatus.Offline, IntakeSyncStatus.Pending)) {
                updateSync(IntakeSyncStatus.Synced)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            updateSync(errorStatus(failure))
        }
    }

    internal suspend fun syncPending(): IntakeSyncStatus = syncLock.withLock {
        val connection = remote ?: return@withLock IntakeSyncStatus.Local
        var result = IntakeSyncStatus.Synced
        var handled = false
        try {
            if (!connection.connected.value) throw NutritionOffline()
            while (true) {
                val next = lock.withLock { journal?.pending?.firstOrNull() } ?: break
                handled = true
                syncOne(connection, next)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            result = errorStatus(failure)
        }
        if (handled || result != IntakeSyncStatus.Synced) updateSync(result)
        result
    }

    private suspend fun syncOne(connection: NutritionIntakeRemote, op: IntakeMutation) {
        repeat(4) {
            val head = connection.fetch(op.key)
            val server = head.record
            val revision = server?.revision ?: 0
            val known = lock.withLock { journal?.records?.get(op.key) }
            if (revision < (known?.revision ?: 0)) {
                // The live listener may have observed a newer revision while the GET was in flight.
                // A missing record which was already acknowledged is never recreated.
                if (server == null) throw NutritionUnreadable()
                return@repeat
            }
            if (server?.writeId == op.writeId) {
                if (server.value != op.value) throw NutritionUnreadable()
                finish(op, server, conflict = false)
                return
            }
            if (server != null && (revision == op.expected + 1 && server.value == op.value ||
                    op.isDeletion && server.value.entry == null)) {
                finish(op, server, conflict = false)
                return
            }
            if (op.expected > 0 && server == null) throw NutritionUnreadable()
            if (!op.isDeletion && revision != op.expected) {
                finish(op, server, conflict = true)
                return
            }
            if (revision == Int.MAX_VALUE) throw NutritionUnreadable()
            val record = IntakeRecord(op.key, revision + 1, op.writeId, op.value)
            if (connection.write(head.etag, record)) {
                finish(op, record, conflict = false)
                return
            }
        }
        throw NutritionOffline()
    }

    private suspend fun finish(op: IntakeMutation, server: IntakeRecord?, conflict: Boolean) = lock.withLock {
        val current = checkNotNull(journal)
        check(current.pending.firstOrNull()?.writeId == op.writeId)
        var queue = current.pending.drop(1)
        var conflicts = current.conflicts
        if (conflict) {
            val related = queue.filter { it.key == op.key }
            val deletion = related.lastOrNull { it.isDeletion }
            conflicts = conflicts + op + related.filterNot { it == deletion }
            queue = queue.filterNot { it.key == op.key }
            if (deletion != null && server?.value?.entry != null) queue = listOf(deletion.copy(expected = server.revision)) + queue
        }
        val acknowledged = current.accept(listOfNotNull(server))
        persist(acknowledged.copy(pending = queue, conflicts = conflicts))
    }

    private suspend fun persist(next: IntakeJournal) = withContext(NonCancellable) {
        val old = checkNotNull(journal)
        val durable = if (next == old) old else next.copy(localRevision = old.localRevision + 1)
        if (durable != old) {
            try {
                store.write(uid, durable)
            } catch (changed: IntakeJournalChanged) {
                val latest = store.read(uid)
                journal = latest
                publish(latest)
                throw changed
            }
        }
        journal = durable
        publish(durable)
    }

    private fun publish(next: IntakeJournal) {
        val sync = when {
            remote == null -> IntakeSyncStatus.Local
            next.pending.isNotEmpty() -> if (remote.connected.value) IntakeSyncStatus.Pending else IntakeSyncStatus.Offline
            else -> mutable.value.sync
        }
        mutable.value = NutritionIntakeState(next.visible(), sync = sync, conflicts = next.conflicts.size)
    }

    private fun updateSync(status: IntakeSyncStatus) = mutable.update { it.copy(sync = status) }

    private fun errorStatus(failure: Throwable) = when (failure) {
        is NutritionOffline, is NutritionOwnerChanged, is PersonalPlanOffline -> IntakeSyncStatus.Offline
        is NutritionDenied -> IntakeSyncStatus.Denied
        is NutritionUnreadable -> IntakeSyncStatus.Invalid
        else -> IntakeSyncStatus.Error
    }

    private fun newId() = UUID.randomUUID().toString()
}
