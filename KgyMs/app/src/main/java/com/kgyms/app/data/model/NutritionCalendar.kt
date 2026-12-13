package com.kgyms.app.data.model

internal data class DatedMealTarget(val date: String, val slot: MealSlot)
internal data class ScheduledMeal(val mealId: String, val setup: NutritionSetup)

internal data class NutritionCalendar(
    val migrationMonday: String,
    val legacyImported: Boolean = false,
    val excludedFromImport: Set<DatedMealTarget> = emptySet(),
    val meals: Map<DatedMealTarget, ScheduledMeal> = emptyMap(),
    val lastSetup: NutritionSetup? = null,
    val sync: CalendarMealJournal? = null,
) {
    fun on(date: String): Map<MealSlot, ScheduledMeal> =
        MealSlot.entries.mapNotNull { slot -> meals[DatedMealTarget(date, slot)]?.let { slot to it } }.toMap()

    fun importLegacy(plan: NutritionPlanData): NutritionCalendar {
        if (legacyImported) return this
        val setup = plan.setup ?: return this
        val imported = buildMap {
            for (day in 0..6) for (slot in MealSlot.entries) {
                val id = plan.meals[NutritionMealTarget(day, slot).key] ?: continue
                val target = DatedMealTarget(PlanDates.add(migrationMonday, day, "UTC"), slot)
                if (target !in excludedFromImport && NutritionMealCatalog.byId(id)?.slot == slot) {
                    put(target, ScheduledMeal(id, setup))
                }
            }
        }
        return copy(legacyImported = true, excludedFromImport = emptySet(), meals = imported + meals,
            lastSetup = lastSetup ?: setup)
    }

    fun edit(target: DatedMealTarget, meal: ScheduledMeal?): NutritionCalendar {
        PlanDates.pickerMillis(target.date)
        require(meal == null || NutritionMealCatalog.byId(meal.mealId)?.slot == target.slot)
        val next = if (meal == null) meals - target else meals + (target to meal)
        return copy(meals = next, excludedFromImport = protectFromImport(listOf(target)))
    }

    fun delete(from: String, to: String): NutritionCalendar {
        PlanDates.pickerMillis(from)
        PlanDates.pickerMillis(to)
        require(from <= to)
        val exclusions = if (legacyImported) emptyList() else
            nutritionDateRange(migrationMonday, PlanDates.add(migrationMonday, 6, "UTC"))
                .filter { it in from..to }.flatMap { date -> MealSlot.entries.map { DatedMealTarget(date, it) } }.toList()
        return copy(meals = meals.filterKeys { it.date !in from..to }, excludedFromImport = protectFromImport(exclusions))
    }

    fun apply(draft: NutritionCalendarDraft, policy: NutritionOverlapPolicy): NutritionCalendar {
        val updates = if (policy == NutritionOverlapPolicy.KeepExisting) draft.meals.filterKeys { it !in meals } else draft.meals
        return copy(meals = meals + updates, lastSetup = draft.setup, excludedFromImport = protectFromImport(updates.keys))
    }

    private fun protectFromImport(targets: Iterable<DatedMealTarget>): Set<DatedMealTarget> {
        if (legacyImported) return emptySet()
        val last = PlanDates.add(migrationMonday, 6, "UTC")
        return excludedFromImport + targets.filter { it.date in migrationMonday..last }
    }
}

internal enum class NutritionOverlapPolicy { KeepExisting, ReplaceOverlaps }

internal data class NutritionCalendarDraft(
    val from: String,
    val to: String,
    val setup: NutritionSetup,
    val meals: Map<DatedMealTarget, ScheduledMeal>,
) {
    fun change(target: DatedMealTarget, mealId: String): NutritionCalendarDraft {
        require(target in meals && NutritionMealCatalog.available(target.slot, setup).any { it.id == mealId })
        return copy(meals = meals + (target to ScheduledMeal(mealId, setup)))
    }

    companion object {
        fun generate(from: String, to: String, slots: Set<MealSlot>, setup: NutritionSetup): NutritionCalendarDraft {
            require(slots.isNotEmpty())
            val suggestions = NutritionMealCatalog.suggest(setup)
            val meals = buildMap {
                nutritionDateRange(from, to).forEach { date ->
                    val weekday = PlanDates.weekday(date, "UTC")
                    for (slot in MealSlot.entries.filter { it in slots }) {
                        suggestions[NutritionMealTarget(weekday, slot).key]?.let {
                            put(DatedMealTarget(date, slot), ScheduledMeal(it, setup))
                        }
                    }
                }
            }
            return NutritionCalendarDraft(from, to, setup, meals)
        }
    }
}

internal fun nutritionWeekStart(date: String): String = PlanDates.add(date, -PlanDates.weekday(date, "UTC"), "UTC")

internal fun nutritionDateRange(from: String, to: String): Sequence<String> {
    val start = PlanDates.pickerMillis(from)
    val end = PlanDates.pickerMillis(to)
    require(start <= end)
    return generateSequence(start) { day -> (day + 86_400_000L).takeIf { it <= end } }.map(PlanDates::pickerDate)
}
