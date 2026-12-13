package com.kgyms.app.data.model

import java.util.UUID

internal data class CalendarMealRecord(
    val target: DatedMealTarget, val revision: Int, val writeId: String, val meal: ScheduledMeal?,
)

/** A null meal is a dated tombstone. Only a write based on its revision may add that slot again. */
internal data class CalendarMealWrite(
    val target: DatedMealTarget, val expected: Int, val writeId: String, val meal: ScheduledMeal?,
) {
    fun record() = CalendarMealRecord(target, Math.addExact(expected, 1), writeId, meal)
}

internal data class CalendarMealJournal(
    val confirmed: Map<DatedMealTarget, CalendarMealRecord> = emptyMap(),
    val pending: List<CalendarMealWrite> = emptyList(),
    val conflicts: Map<DatedMealTarget, CalendarMealWrite> = emptyMap(),
) {
    fun visible(): Map<DatedMealTarget, ScheduledMeal> = buildMap {
        confirmed.values.forEach { row -> row.meal?.let { put(row.target, it) } }
        pending.forEach { write -> if (write.meal == null) remove(write.target) else put(write.target, write.meal) }
    }

    fun enqueue(changes: Map<DatedMealTarget, ScheduledMeal?>): CalendarMealJournal {
        if (changes.isEmpty()) return this
        val revisions = confirmed.mapValuesTo(mutableMapOf()) { it.value.revision }
        pending.forEach { revisions[it.target] = it.record().revision }
        val additions = changes.map { (target, meal) ->
            CalendarMealWrite(target, revisions[target] ?: 0, UUID.randomUUID().toString(), meal)
        }
        return copy(pending = pending + additions, conflicts = conflicts - changes.keys)
    }

    fun accept(rows: List<CalendarMealRecord>): CalendarMealJournal {
        val merged = confirmed.toMutableMap()
        rows.forEach { row ->
            val previous = merged[row.target]
            if (previous == null || row.revision > previous.revision) merged[row.target] = row
            else if (row.revision == previous.revision && row != previous) throw NutritionUnreadable()
        }
        return copy(confirmed = merged)
    }

    fun finish(write: CalendarMealWrite, canonical: CalendarMealRecord, conflicting: Boolean): CalendarMealJournal {
        check(write == pending.first())
        val accepted = accept(listOf(canonical))
        return if (conflicting) accepted.copy(
            conflicts = conflicts + (write.target to pending.last { it.target == write.target }),
            pending = pending.filterNot { it.target == write.target },
        ) else accepted.copy(pending = pending.drop(1))
    }
}

internal object CalendarMealCodec {
    fun encode(row: CalendarMealRecord): Map<String, Any> {
        PlanDates.pickerMillis(row.target.date)
        require(row.revision > 0 && IntakeKey.ID.matches(row.writeId))
        return buildMap {
            put("schemaVersion", 1)
            put("revision", row.revision)
            put("writeId", row.writeId)
            put("deleted", row.meal == null)
            row.meal?.let { meal ->
                require(NutritionMealCatalog.byId(meal.mealId)?.slot == row.target.slot)
                put("mealId", meal.mealId)
                put("goal", meal.setup.goal.name)
                put("activity", meal.setup.activity.name)
                put("diet", meal.setup.diet.name)
            }
        }
    }

    fun decode(target: DatedMealTarget, fields: Map<String, Any?>): CalendarMealRecord = try {
        require((fields["schemaVersion"] as Number).toDouble() == 1.0)
        val revision = (fields["revision"] as Number).toDouble()
        require(revision in 1.0..Int.MAX_VALUE.toDouble() && revision % 1 == 0.0)
        val meal = if (fields["deleted"] as Boolean) null else ScheduledMeal(fields["mealId"] as String, NutritionSetup(
            NutritionGoal.valueOf(fields["goal"] as String),
            NutritionActivity.valueOf(fields["activity"] as String),
            NutritionDiet.valueOf(fields["diet"] as String),
        ))
        CalendarMealRecord(target, revision.toInt(), fields["writeId"] as String, meal).also {
            require(encode(it).keys == fields.keys)
        }
    } catch (_: Exception) {
        throw NutritionUnreadable()
    }
}
