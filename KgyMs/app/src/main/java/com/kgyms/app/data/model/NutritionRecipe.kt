package com.kgyms.app.data.model

internal data class NutritionValues(val kcal: Double, val protein: Double, val carb: Double, val fat: Double) {
    operator fun plus(other: NutritionValues) = NutritionValues(kcal + other.kcal, protein + other.protein, carb + other.carb, fat + other.fat)
    operator fun times(factor: Double) = NutritionValues(kcal * factor, protein * factor, carb * factor, fat * factor)
    companion object { val ZERO = NutritionValues(0.0, 0.0, 0.0, 0.0) }
}

internal enum class UsdaDataset(val release: String) { Foundation("2026-10"), SrLegacy("2018-04") }

internal enum class IngredientState { Raw, Cooked, Dry, Prepared }

/** Values per 100 g edible portion, matching the preparation state in the USDA description. */
internal data class NutritionIngredient(
    val vi: String, val en: String, val grams: Double,
    val fdcId: Int, val usdaDescription: String, val per100g: NutritionValues,
    val dataset: UsdaDataset,
    val state: IngredientState,
    val energyNutrientId: Int,
    val additionalPer100g: FoodNutrition = FoodNutrition(),
    val libraryId: Int? = null,
    val libraryGroup: FoodGroup? = null,
) {
    init {
        require(grams > 0 && grams.isFinite() && fdcId > 0)
        require((libraryId == null) == (libraryGroup == null))
        require(libraryId == null || libraryId > 0 && libraryGroup != FoodGroup.DISHES)
    }
    val sourceUrl: String get() = "https://fdc.nal.usda.gov/food-details/$fdcId/nutrients"
    val nutrients: NutritionValues get() = per100g * (grams / 100.0)
    val foodNutritionPer100g: FoodNutrition get() = FoodNutrition(additionalPer100g.amounts + per100g.asFoodNutrition().amounts)
    val foodNutrition: FoodNutrition get() = foodNutritionPer100g.scaled(grams / 100.0)
}

internal data class NutritionRecipe(
    val servings: Int,
    val ingredients: List<NutritionIngredient>,
    val stepsVi: List<String>, val stepsEn: List<String>,
) {
    init { require(servings > 0 && ingredients.isNotEmpty()) }
    val perServing: NutritionValues get() = ingredients.fold(NutritionValues.ZERO) { sum, ingredient -> sum + ingredient.nutrients } * (1.0 / servings)

    /** A serving total is only known if every measured ingredient has that nutrient. */
    val foodNutritionPerServing: FoodNutrition by lazy {
        val amounts = ingredients.map(NutritionIngredient::foodNutrition)
        val common = amounts.map { it.amounts.keys }.reduce { a, b -> a intersect b }
        FoodNutrition(common.associateWith { nutrient -> amounts.sumOf { it.amounts.getValue(nutrient) } / servings })
    }
}

internal data class NutritionDaySummary(val selectedMeals: Int, val missingMeals: Int, val knownTotal: NutritionValues?) {
    val complete: Boolean get() = selectedMeals > 0 && missingMeals == 0
}

/** Empty slots are not consumed meals. Unknown IDs/data must never silently become zero. */
internal fun NutritionPlanData.dayNutrition(day: Int): NutritionDaySummary {
    require(day in 0..6)
    val ids = MealSlot.entries.mapNotNull { meals["$day:${it.name}"] }
    return summarizePlannedMeals(ids)
}

internal fun summarizePlannedMeals(ids: List<String>): NutritionDaySummary {
    val known = ids.mapNotNull { NutritionMealCatalog.byId(it)?.nutritionPerServing }
    return NutritionDaySummary(ids.size, ids.size - known.size,
        known.takeIf { it.isNotEmpty() }?.fold(NutritionValues.ZERO) { total, value -> total + value })
}
