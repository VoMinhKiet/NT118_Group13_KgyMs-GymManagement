package com.kgyms.app.data.model

import java.util.UUID

internal data class IntakeKey(val date: String = "", val id: String = "") {
    val isGoal get() = date.isEmpty()
    init {
        if (isGoal) require(id.isEmpty()) else {
            require(id.matches(ID))
            PlanDates.pickerMillis(date)
        }
    }
    companion object {
        val Goal = IntakeKey()
        val ID = Regex("[A-Za-z0-9_-]{1,80}")
        fun of(entry: NutritionIntakeEntry) = IntakeKey(entry.date, entry.id)
    }
}

/** Nullable entry is a tombstone. Nullable kcal is an explicitly cleared goal. */
internal data class IntakeValue(val entry: NutritionIntakeEntry? = null, val kcal: Int? = null)

internal data class IntakeRecord(val key: IntakeKey, val revision: Int, val writeId: String, val value: IntakeValue)

internal data class IntakeMutation(
    val key: IntakeKey,
    val expected: Int,
    val writeId: String,
    val value: IntakeValue,
    val migration: Boolean = false,
) {
    val isDeletion get() = !key.isGoal && value.entry == null
}

internal data class IntakeJournal(
    val records: Map<IntakeKey, IntakeRecord> = emptyMap(),
    val pending: List<IntakeMutation> = emptyList(),
    val conflicts: List<IntakeMutation> = emptyList(),
    val localRevision: Long = 0,
) {
    fun visible(): NutritionIntake {
        val values = records.mapValuesTo(linkedMapOf()) { it.value.value }
        pending.forEach { op ->
            if (op.key.isGoal || records[op.key]?.value != IntakeValue()) values[op.key] = op.value
        }
        return NutritionIntake(values.values.mapNotNull { it.entry }, values[IntakeKey.Goal]?.kcal)
    }

    fun enqueue(key: IntakeKey, value: IntakeValue, writeId: String, migration: Boolean = false): IntakeJournal {
        val expected = pending.lastOrNull { it.key == key }?.let { it.expected + 1 } ?: records[key]?.revision ?: 0
        val op = IntakeMutation(key, expected, writeId, value, migration)
        IntakeSyncCodec.encode(key, expected + 1, writeId, value)
        return copy(pending = pending + op)
    }

    fun accept(incoming: List<IntakeRecord>): IntakeJournal {
        val next = records.toMutableMap()
        incoming.forEach { record ->
            val current = next[record.key]
            if (current == null || record.revision > current.revision) next[record.key] = record
            else if (record.revision == current.revision && record != current) throw NutritionUnreadable()
        }
        return copy(records = next)
    }

    companion object {
        fun migrate(data: NutritionIntake): IntakeJournal {
            val pending = data.entries.map { entry ->
                IntakeMutation(IntakeKey.of(entry), 0, UUID.randomUUID().toString(), IntakeValue(entry), migration = true)
            } + listOfNotNull(data.energyGoal?.let {
                IntakeMutation(IntakeKey.Goal, 0, UUID.randomUUID().toString(), IntakeValue(kcal = it), migration = true)
            })
            require(pending.map { it.key }.distinct().size == pending.size)
            pending.forEach { IntakeSyncCodec.encode(it.key, 1, it.writeId, it.value) }
            return IntakeJournal(pending = pending)
        }
    }
}

internal enum class IntakeSyncStatus { Local, Pending, Synced, Offline, Denied, Invalid, Error }
internal class IntakeJournalChanged : IllegalStateException("Nutrition local journal changed")

/** Shared by the atomic journal and Firebase wire transport. Empty amounts are omitted on RTDB. */
internal object IntakeSyncCodec {
    private val envelope = setOf("schemaVersion", "revision", "writeId")
    private val entryFields = setOf("foodId", "vi", "en", "slot", "portion", "quantity", "referenceQuantity")

    fun encode(key: IntakeKey, revision: Int, writeId: String, value: IntakeValue): Map<String, Any> {
        require(revision > 0 && IntakeKey.ID.matches(writeId))
        return buildMap {
            put("schemaVersion", 1)
            put("revision", revision)
            put("writeId", writeId)
            val entry = value.entry
            if (key.isGoal) {
                require(entry == null)
                put("cleared", value.kcal == null)
                value.kcal?.let { require(it in 1..20_000); put("kcal", it) }
            } else {
                require(value.kcal == null)
                put("deleted", entry == null)
                if (entry != null) {
                    require(IntakeKey.of(entry) == key)
                    require(entry.foodId.matches(Regex("[A-Za-z0-9_:-]{1,120}")))
                    require(entry.vi.length in 1..200 && entry.en.length in 1..200)
                    require(entry.quantity <= 100_000 && entry.referenceQuantity <= 100_000)
                    require(entry.reference.amounts.values.all { it <= 10_000_000 })
                    put("foodId", entry.foodId)
                    put("vi", entry.vi)
                    put("en", entry.en)
                    put("slot", entry.slot.name)
                    put("portion", entry.portion.name)
                    put("quantity", entry.quantity)
                    put("referenceQuantity", entry.referenceQuantity)
                    if (entry.reference.amounts.isNotEmpty()) put("amounts", entry.reference.amounts.mapKeys { it.key.name })
                }
            }
        }
    }

    fun decode(uid: String, key: IntakeKey, fields: Map<String, Any?>): IntakeRecord = try {
        require(integer(fields["schemaVersion"]) == 1)
        val revision = integer(fields["revision"])
        val writeId = fields["writeId"] as String
        val value = if (key.isGoal) {
            val cleared = fields["cleared"] as Boolean
            require(fields.keys == envelope + "cleared" + if (cleared) emptySet() else setOf("kcal"))
            IntakeValue(kcal = if (cleared) null else integer(fields["kcal"]))
        } else if (fields["deleted"] as Boolean) {
            require(fields.keys == envelope + "deleted")
            IntakeValue()
        } else {
            val required = envelope + "deleted" + entryFields
            require(fields.keys == required || fields.keys == required + "amounts")
            val amounts = if ("amounts" !in fields) emptyMap() else (fields["amounts"] as Map<*, *>).entries.associate {
                FoodNutrient.valueOf(it.key as String) to (it.value as Number).toDouble()
            }
            IntakeValue(NutritionIntakeEntry(key.id, uid, key.date, MealSlot.valueOf(fields["slot"] as String),
                fields["foodId"] as String, fields["vi"] as String, fields["en"] as String,
                FoodPortion.valueOf(fields["portion"] as String), (fields["quantity"] as Number).toDouble(),
                (fields["referenceQuantity"] as Number).toDouble(), FoodNutrition(amounts)))
        }
        encode(key, revision, writeId, value)
        IntakeRecord(key, revision, writeId, value)
    } catch (_: Exception) {
        throw NutritionUnreadable()
    }

    private fun integer(number: Any?): Int {
        val decimal = (number as Number).toDouble()
        require(decimal in 1.0..Int.MAX_VALUE.toDouble() && decimal % 1.0 == 0.0)
        return decimal.toInt()
    }
}
