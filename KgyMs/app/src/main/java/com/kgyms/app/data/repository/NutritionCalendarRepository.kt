package com.kgyms.app.data.repository

import com.kgyms.app.data.model.*
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal interface NutritionCalendarStore {
    suspend fun read(): NutritionCalendar?
    suspend fun write(expected: NutritionCalendar?, value: NutritionCalendar)
}

internal interface NutritionCalendarRemote {
    val connected: StateFlow<Boolean>
    fun start()
    fun stop()
    fun observeWeek(monday: String): Flow<List<CalendarMealRecord>>
    suspend fun readWeek(monday: String): List<CalendarMealRecord>
    suspend fun fetch(target: DatedMealTarget): Pair<CalendarMealRecord?, String>
    suspend fun write(etag: String, record: CalendarMealRecord): Boolean
}

internal data class NutritionCalendarState(
    val data: NutritionCalendar? = null,
    val failed: Boolean = false,
    val sync: IntakeSyncStatus = IntakeSyncStatus.Local,
)
internal enum class NutritionCalendarSave { Saved, NeedsOverlapChoice, Failed }

/** Persists the dated plan and its outbox together, separate from the weekly Firebase path. */
internal class NutritionCalendarRepository(
    val uid: String,
    private val store: NutritionCalendarStore,
    private val remote: NutritionCalendarRemote? = null,
) {
    private val lock = Mutex()
    private val syncLock = Mutex()
    private val wake = Channel<Unit>(Channel.CONFLATED)
    private val visibleWeek = MutableStateFlow<String?>(null)
    private val retry = MutableStateFlow(0L)
    private val mutable = MutableStateFlow(NutritionCalendarState())
    val state = mutable.asStateFlow()

    suspend fun load(today: String, legacy: NutritionPlanData?) = lock.withLock {
        try {
            val old = mutable.value.data ?: store.read()
            // A new synced install has no evidence that a weekday template belongs to this week.
            // Keep the original weekly record and restore only dated records on that install.
            val existing = old ?: NutritionCalendar(nutritionWeekStart(today), legacyImported = remote != null)
            val ledger = existing.sync ?: CalendarMealJournal().enqueue(existing.meals)
            val imported = legacy?.let(existing::importLegacy) ?: existing
            // Legacy can arrive late. An already observed slot, including a deletion, takes precedence.
            val additions = (imported.meals - existing.meals.keys).filterKeys {
                it !in ledger.confirmed && it !in ledger.conflicts && ledger.pending.none { write -> write.target == it }
            }
            publish(imported.withJournal(ledger.enqueue(additions)), old)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            mutable.update { it.copy(failed = true) }
        }
    }

    suspend fun edit(target: DatedMealTarget, meal: ScheduledMeal?): Boolean = update { it.edit(target, meal) }
    suspend fun delete(from: String, to: String): Boolean {
        val server = remote
        if (server?.connected?.value == true) {
            try {
                require(from <= to)
                val end = nutritionWeekStart(to)
                var week = nutritionWeekStart(from)
                val rows = mutableListOf<CalendarMealRecord>()
                while (week <= end) {
                    rows += server.readWeek(week)
                    week = PlanDates.add(week, 7, "UTC")
                }
                return lock.withLock {
                    val old = mutable.value.data ?: return@withLock false
                    val merged = old.withJournal(checkNotNull(old.sync).accept(rows))
                    tryWrite(merged, old) { it.delete(from, to) }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                showSync(syncError(failure))
                return false
            }
        }
        return update { it.delete(from, to) }
    }

    suspend fun save(draft: NutritionCalendarDraft, policy: NutritionOverlapPolicy? = null): NutritionCalendarSave = lock.withLock {
        val current = mutable.value.data ?: return@withLock NutritionCalendarSave.Failed
        if (policy == null && draft.meals.keys.any { it in current.meals }) return@withLock NutritionCalendarSave.NeedsOverlapChoice
        if (tryWrite(current) { it.apply(draft, policy ?: NutritionOverlapPolicy.KeepExisting) }) NutritionCalendarSave.Saved
        else NutritionCalendarSave.Failed
    }

    suspend fun resolve(target: DatedMealTarget, keepLocal: Boolean): Boolean = lock.withLock {
        val old = mutable.value.data ?: return@withLock false
        val journal = checkNotNull(old.sync)
        val conflict = journal.conflicts[target] ?: return@withLock false
        val resolved = if (keepLocal) journal.enqueue(mapOf(target to conflict.meal))
            else journal.copy(conflicts = journal.conflicts - target)
        try {
            publish(old.withJournal(resolved), old)
            true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            false
        }
    }

    private suspend fun update(change: (NutritionCalendar) -> NutritionCalendar): Boolean = lock.withLock {
        val current = mutable.value.data ?: return@withLock false
        tryWrite(current, change = change)
    }

    private suspend fun tryWrite(base: NutritionCalendar, old: NutritionCalendar = base,
        change: (NutritionCalendar) -> NutritionCalendar,
    ): Boolean = try {
        val next = change(base)
        val changes = (base.meals.keys + next.meals.keys).filter { base.meals[it] != next.meals[it] }
            .associateWith { next.meals[it] }
        publish(next.withJournal(checkNotNull(base.sync).enqueue(changes)), old)
        true
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        false
    }

    fun selectWeek(date: String?) {
        if (remote != null) visibleWeek.value = date?.let(::nutritionWeekStart)
    }

    fun clearWeek(date: String) {
        if (remote != null) visibleWeek.compareAndSet(nutritionWeekStart(date), null)
    }

    fun retrySync() {
        retry.update { it + 1 }
        wake.trySend(Unit)
    }

    @OptIn(FlowPreview::class)
    suspend fun run(today: () -> String) {
        val server = remote ?: return
        state.first { it.data != null }
        val currentWeek = flow {
            while (currentCoroutineContext().isActive) {
                emit(nutritionWeekStart(today()))
                delay(60_000)
            }
        }.distinctUntilChanged()
        try {
            coroutineScope {
                server.start()
                launch {
                    server.connected.collect { online ->
                        if (online) wake.trySend(Unit) else showSync(IntakeSyncStatus.Offline)
                    }
                }
                launch {
                    val window = combine(currentWeek, visibleWeek) { current, visible -> visible ?: current }
                        .distinctUntilChanged().debounce(150)
                    combine(server.connected, window, retry) { online, monday, _ -> monday.takeIf { online } }
                        .collectLatest { monday ->
                            if (monday != null) server.observeWeek(monday).retryWhen { failure, _ ->
                                if (failure is CancellationException) throw failure
                                showSync(syncError(failure))
                                delay(15_000)
                                server.connected.value
                            }.collect { mergeObserved(it) }
                        }
                }
                for (signal in wake) {
                    val result = syncPending()
                    if (result in setOf(IntakeSyncStatus.Offline, IntakeSyncStatus.Error) && server.connected.value) {
                        delay(5_000)
                        wake.trySend(Unit)
                    }
                }
            }
        } finally {
            server.stop()
        }
    }

    internal suspend fun mergeObserved(rows: List<CalendarMealRecord>) = lock.withLock {
        val old = mutable.value.data ?: return@withLock
        try {
            val ledger = checkNotNull(old.sync)
            val merged = ledger.accept(rows)
            if (merged != ledger) publish(old.withJournal(merged), old)
            if (merged.pending.isEmpty()) showSync(IntakeSyncStatus.Synced)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            showSync(syncError(failure))
        }
    }

    internal suspend fun syncPending(): IntakeSyncStatus = syncLock.withLock {
        val server = remote ?: return@withLock IntakeSyncStatus.Local
        var handled = false
        try {
            if (!server.connected.value) throw NutritionOffline()
            while (true) {
                val next = lock.withLock { mutable.value.data?.sync?.pending?.firstOrNull() } ?: break
                handled = true
                syncOne(server, next)
            }
            IntakeSyncStatus.Synced
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            syncError(failure)
        }.also { if (handled || it != IntakeSyncStatus.Synced) showSync(it) }
    }

    private suspend fun syncOne(server: NutritionCalendarRemote, write: CalendarMealWrite) {
        repeat(4) {
            val (head, etag) = server.fetch(write.target)
            val revision = head?.revision ?: 0
            val known = lock.withLock { mutable.value.data?.sync?.confirmed?.get(write.target)?.revision ?: 0 }
            if (revision < known) {
                if (head == null) throw NutritionUnreadable()
                return@repeat
            }
            val next = write.record()
            when {
                head?.writeId == write.writeId -> {
                    if (head != next) throw NutritionUnreadable()
                    finish(write, head, false)
                    return
                }
                head != null && revision != write.expected -> {
                    val matched = head.meal == write.meal && (revision == next.revision || write.expected == 0)
                    finish(write, head, !matched)
                    return
                }
                revision != write.expected -> throw NutritionUnreadable()
                server.write(etag, next) -> {
                    finish(write, next, false)
                    return
                }
            }
        }
        throw NutritionOffline()
    }

    private suspend fun finish(write: CalendarMealWrite, record: CalendarMealRecord, conflicting: Boolean) = lock.withLock {
        val old = checkNotNull(mutable.value.data)
        val ledger = checkNotNull(old.sync).finish(write, record, conflicting)
        publish(old.withJournal(ledger), old)
    }

    private suspend fun publish(next: NutritionCalendar, old: NutritionCalendar?) = withContext(NonCancellable) {
        if (next != old) {
            try {
                store.write(old, next)
            } catch (changed: NutritionCalendarStoreChanged) {
                mutable.update { it.copy(data = changed.current) }
                wake.trySend(Unit)
                throw changed
            }
        }
        val state = mutable.value
        val pending = next.sync?.pending.orEmpty()
        mutable.value = NutritionCalendarState(next, sync = when {
            remote == null -> IntakeSyncStatus.Local
            pending.isNotEmpty() -> if (remote.connected.value) IntakeSyncStatus.Pending else IntakeSyncStatus.Offline
            else -> state.sync
        })
        if (pending.firstOrNull() != old?.sync?.pending?.firstOrNull()) wake.trySend(Unit)
    }

    private fun showSync(status: IntakeSyncStatus) = mutable.update { it.copy(sync = status) }
    private fun NutritionCalendar.withJournal(journal: CalendarMealJournal) = copy(meals = journal.visible(), sync = journal)
}

internal class NutritionCalendarStoreChanged(val current: NutritionCalendar?) : IllegalStateException()
