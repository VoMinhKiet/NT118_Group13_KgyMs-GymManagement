package com.kgyms.app.data.model

internal data class NutritionIntakeEntry(
    val id: String,
    val uid: String,
    val date: String,
    val slot: MealSlot,
    val foodId: String,
    val vi: String,
    val en: String,
    val portion: FoodPortion,
    val quantity: Double,
    val referenceQuantity: Double,
    val reference: FoodNutrition,
) {
    init {
        require(id.isNotBlank() && uid.isNotBlank() && foodId.isNotBlank())
        require(date.matches(Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}")))
        require(quantity.isFinite() && quantity > 0 && referenceQuantity.isFinite() && referenceQuantity > 0)
    }

    val nutrition: FoodNutrition get() = reference.scaled(quantity / referenceQuantity)

    companion object {
        fun fromFood(id: String, uid: String, date: String, slot: MealSlot, food: NutritionFood, quantity: Double) =
            NutritionIntakeEntry(id, uid, date, slot, food.id, food.vi, food.en, food.portion,
                quantity, food.referenceQuantity, food.reference)
    }
}

internal data class NutritionIntake(val entries: List<NutritionIntakeEntry> = emptyList(), val energyGoal: Int? = null) {
    init { require(energyGoal == null || energyGoal > 0) }
    fun on(date: String): List<NutritionIntakeEntry> = entries.filter { it.date == date }
}

/** Source identity carried by the existing entry key, so it round-trips through schema v1. */
internal data class PlannedMealIntake(val date: String, val slot: MealSlot, val mealId: String) {
    val foodId get() = "meal:$mealId"
    private val prefix get() = "plan_${slot.name}_${mealId}_"

    fun matches(entry: NutritionIntakeEntry): Boolean =
        entry.date == date && entry.slot == slot && entry.foodId == foodId && generation(entry.id) != null

    fun nextId(keys: Sequence<IntakeKey>): String {
        val last = keys.filter { it.date == date }.mapNotNull { generation(it.id) }.maxOrNull() ?: -1L
        // Keep tombstones immutable. An explicit re-log after deletion gets the next key.
        return "$prefix${last + 1}"
    }

    private fun generation(id: String): Long? =
        id.takeIf { it.startsWith(prefix) }?.removePrefix(prefix)?.toLongOrNull()?.takeIf {
            it >= 0 && "$prefix$it" == id
        }
}

internal data class IntakeTotals(val known: FoodNutrition, val missing: Set<FoodNutrient>) {
    fun complete(nutrient: FoodNutrient): Double? = known[nutrient]?.takeUnless { nutrient in missing }
}

internal fun intakeTotals(entries: List<NutritionIntakeEntry>): IntakeTotals {
    val snapshots = entries.map { it.nutrition }
    val known = mutableMapOf<FoodNutrient, Double>()
    val missing = mutableSetOf<FoodNutrient>()
    for (nutrient in FoodNutrient.entries) {
        val values = snapshots.mapNotNull { it[nutrient] }
        if (values.isNotEmpty()) known[nutrient] = values.sum()
        if (values.size != snapshots.size) missing += nutrient
    }
    return IntakeTotals(FoodNutrition(known), missing)
}

internal data class IntakeGoalProgress(val ratio: Float, val remainingKcal: Double)

internal fun intakeGoalProgress(kcal: Double?, goal: Int?): IntakeGoalProgress? =
    if (kcal == null || goal == null || goal <= 0) null
    else IntakeGoalProgress((kcal / goal).toFloat().coerceIn(0f, 1f), goal - kcal)
