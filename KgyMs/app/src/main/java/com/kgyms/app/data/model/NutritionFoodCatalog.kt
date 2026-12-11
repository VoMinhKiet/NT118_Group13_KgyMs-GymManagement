package com.kgyms.app.data.model

import java.text.Normalizer
import java.util.Locale

internal enum class FoodGroup(val vi: String, val en: String) {
    MEAT_FISH("Thịt và cá", "Meat & fish"),
    EGGS_DAIRY("Trứng và sữa", "Eggs & dairy"),
    VEGETABLES("Rau củ", "Vegetables"),
    FRUIT("Trái cây", "Fruit"),
    GRAINS("Ngũ cốc", "Grains"),
    BEANS_NUTS("Đậu và hạt", "Beans & nuts"),
    PANTRY("Gia vị và dầu", "Pantry"),
    DISHES("Món ăn", "Dishes"),
}

internal enum class FoodPortion { GRAMS, SERVINGS }

internal enum class FoodNutrient(val unit: String) {
    ENERGY("kcal"), PROTEIN("g"), CARB("g"), FAT("g"), FIBER("g"), SUGAR("g"), SODIUM("mg"),
    SATURATED_FAT("g"), CHOLESTEROL("mg"), CALCIUM("mg"), POTASSIUM("mg"), IRON("mg"), MAGNESIUM("mg"),
    VITAMIN_A("µg"), VITAMIN_C("mg"), VITAMIN_D("µg"), THIAMIN("mg"), RIBOFLAVIN("mg"),
    NIACIN("mg"), VITAMIN_B6("mg"), FOLATE("µg"), VITAMIN_B12("µg"),
}

internal data class FoodNutrition(val amounts: Map<FoodNutrient, Double> = emptyMap()) {
    init { require(amounts.values.all { it.isFinite() && it >= 0 }) }

    operator fun get(nutrient: FoodNutrient): Double? = amounts[nutrient]
    fun scaled(factor: Double): FoodNutrition {
        require(factor.isFinite() && factor >= 0)
        return FoodNutrition(amounts.mapValues { (_, amount) -> amount * factor })
    }

    /** Shares of the combined grams of protein, carbohydrate, and fat. */
    fun macroMassShares(): Map<FoodNutrient, Float> {
        val protein = this[FoodNutrient.PROTEIN] ?: return emptyMap()
        val carb = this[FoodNutrient.CARB] ?: return emptyMap()
        val fat = this[FoodNutrient.FAT] ?: return emptyMap()
        return shares(mapOf(FoodNutrient.PROTEIN to protein, FoodNutrient.CARB to carb, FoodNutrient.FAT to fat))
    }

    fun macroEnergyShares(): Map<FoodNutrient, Float> {
        val protein = this[FoodNutrient.PROTEIN] ?: return emptyMap()
        val carb = this[FoodNutrient.CARB] ?: return emptyMap()
        val fat = this[FoodNutrient.FAT] ?: return emptyMap()
        return shares(mapOf(FoodNutrient.PROTEIN to protein * 4, FoodNutrient.CARB to carb * 4, FoodNutrient.FAT to fat * 9))
    }

    private fun shares(values: Map<FoodNutrient, Double>): Map<FoodNutrient, Float> {
        val denominator = values.values.sum()
        return if (denominator > 0) values.mapValues { (_, value) -> (value / denominator).toFloat() } else emptyMap()
    }
}

internal fun NutritionValues.asFoodNutrition() = FoodNutrition(mapOf(
    FoodNutrient.ENERGY to kcal,
    FoodNutrient.PROTEIN to protein,
    FoodNutrient.CARB to carb,
    FoodNutrient.FAT to fat,
))

internal data class NutritionFood(
    val id: String,
    val vi: String,
    val en: String,
    val group: FoodGroup,
    val portion: FoodPortion,
    val reference: FoodNutrition,
    val ingredient: NutritionIngredient? = null,
    val meal: NutritionMeal? = null,
) {
    val referenceQuantity: Double get() = if (portion == FoodPortion.GRAMS) 100.0 else 1.0
    fun forQuantity(quantity: Double): FoodNutrition = reference.scaled(quantity / referenceQuantity)
}

internal object NutritionFoodCatalog {
    private fun groupFor(id: Int) = when (id) {
        171477, 175177 -> FoodGroup.MEAT_FISH
        171284, 171287, 173424 -> FoodGroup.EGGS_DAIRY
        170457, 169249, 169967, 169251, 168484, 170440 -> FoodGroup.VEGETABLES
        173944, 171688 -> FoodGroup.FRUIT
        173904, 172688, 168878, 168914 -> FoodGroup.GRAINS
        172475, 175194, 170567, 170554 -> FoodGroup.BEANS_NUTS
        else -> FoodGroup.PANTRY
    }

    val foods: List<NutritionFood> by lazy {
        UsdaNutritionFoods.libraryFoods.map {
            val libraryId = checkNotNull(it.libraryId)
            NutritionFood("fdc:$libraryId", it.vi, it.en, groupFor(libraryId), FoodPortion.GRAMS,
                it.foodNutritionPer100g, ingredient = it)
        } + NutritionMealCatalog.meals.map {
            NutritionFood("meal:${it.id}", it.vi, it.en, FoodGroup.DISHES, FoodPortion.SERVINGS,
                it.recipe?.foodNutritionPerServing ?: FoodNutrition(), meal = it)
        }
    }

    private val byId by lazy { foods.associateBy { it.id } }
    private val marks = Regex("\\p{M}+")
    private val spaces = Regex("\\s+")
    private val termsById by lazy { foods.associate { it.id to normalized("${it.vi} ${it.en}") } }

    fun find(id: String): NutritionFood? = byId[id]

    fun search(query: String, group: FoodGroup?): List<NutritionFood> {
        val terms = normalized(query).trim().split(spaces).filter(String::isNotBlank)
        return foods.filter { food ->
            (group == null || food.group == group) && terms.all { termsById.getValue(food.id).contains(it) }
        }
    }

    private fun normalized(value: String) = Normalizer.normalize(value.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        .replace(marks, "").replace('đ', 'd')
}
