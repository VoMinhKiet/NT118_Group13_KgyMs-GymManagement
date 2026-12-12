package com.kgyms.app.data.model

import org.junit.Assert.*
import org.junit.Test

class NutritionIntakeTest {
    private val chicken = NutritionFoodCatalog.find("fdc:171477")!!

    @Test fun searchAndPortionsUseTheSharedCatalog() {
        assertEquals(chicken, NutritionFoodCatalog.search("uc ga nuong", FoodGroup.MEAT_FISH).single())
        assertEquals(247.5, chicken.forQuantity(150.0)[FoodNutrient.ENERGY]!!, .001)
        val recipe = NutritionFoodCatalog.find("meal:bf_oats")!!
        assertEquals(FoodPortion.SERVINGS, recipe.portion)
        assertEquals(recipe.reference[FoodNutrient.ENERGY]!! / 2,
            recipe.forQuantity(.5)[FoodNutrient.ENERGY]!!, .001)
        assertEquals(31, NutritionFoodCatalog.search("", FoodGroup.DISHES).size)
        assertEquals(47, NutritionFoodCatalog.foods.count { it.ingredient != null })
        assertEquals(450.91, NutritionFoodCatalog.find("meal:bf_pho_ga")!!.forQuantity(1.0)[FoodNutrient.ENERGY]!!, .0001)
    }

    @Test fun updatedFoodSourceKeepsItsLibraryIdAndDoesNotRewriteOldSnapshots() {
        val banana = NutritionFoodCatalog.find("fdc:173944")!!
        assertEquals(1105314, banana.ingredient!!.fdcId)
        assertEquals(UsdaDataset.Foundation, banana.ingredient.dataset)
        assertEquals("2026-10", banana.ingredient.dataset.release)
        assertEquals(IngredientState.Raw, banana.ingredient.state)
        assertEquals(97.0, banana.forQuantity(100.0)[FoodNutrient.ENERGY]!!, 0.0)

        val old = banana.copy(reference = NutritionValues(89.0, 1.09, 22.8, .33).asFoodNutrition())
        val recorded = NutritionIntakeEntry.fromFood("old", "uid", "2026-12-01", MealSlot.SNACK, old, 100.0)
        assertEquals(banana.id, recorded.foodId)
        assertEquals(89.0, recorded.nutrition[FoodNutrient.ENERGY]!!, 0.0)
        assertNull(recorded.nutrition[FoodNutrient.VITAMIN_C])
    }

    @Test fun expandedLibraryKeepsLegacyIdsAndExposesNewFoodsInTheRightGroups() {
        val oldIds = setOf(173904, 173944, 171284, 171287, 173424, 172688, 170457, 172475, 169249, 171477, 168878,
            169967, 169251, 175177, 168914, 175194, 168484, 170440, 171413, 171688, 170567, 170554)
        assertTrue(oldIds.all { NutritionFoodCatalog.find("fdc:$it") != null })
        val examples = listOf(
            Triple("ca hoi", FoodGroup.MEAT_FISH, "fdc:175168"),
            Triple("hy lap", FoodGroup.EGGS_DAIRY, "fdc:330137"),
            Triple("cai thia", FoodGroup.VEGETABLES, "fdc:2685572"),
            Triple("xoai", FoodGroup.FRUIT, "fdc:2710834"),
            Triple("gao lut", FoodGroup.GRAINS, "fdc:169704"),
            Triple("dau phong", FoodGroup.BEANS_NUTS, "fdc:173806"),
            Triple("nuoc tuong", FoodGroup.PANTRY, "fdc:174277"),
        )
        examples.forEach { (keyword, group, id) ->
            assertEquals(id, NutritionFoodCatalog.search(keyword, group).single().id)
        }
        assertEquals("fdc:171478", NutritionFoodCatalog.search("uc ga luoc", FoodGroup.MEAT_FISH).single().id)
        assertTrue(NutritionFoodCatalog.search("gao lut", FoodGroup.FRUIT).isEmpty())
    }

    @Test fun newFoodNutrientsScaleWithPortionAndRemainInTheRecordedSnapshot() {
        val salmon = NutritionFoodCatalog.find("fdc:175168")!!
        assertEquals(IngredientState.Cooked, salmon.ingredient!!.state)
        val serving = salmon.forQuantity(150.0)
        assertEquals(309.0, serving[FoodNutrient.ENERGY]!!, .0001)
        assertEquals(91.5, serving[FoodNutrient.SODIUM]!!, .0001)
        assertEquals(4.2, serving[FoodNutrient.VITAMIN_B12]!!, .0001)
        assertEquals("mg", FoodNutrient.SODIUM.unit)
        assertEquals("µg", FoodNutrient.VITAMIN_B12.unit)
        val recorded = NutritionIntakeEntry.fromFood("fish", "uid", "2026-12-01", MealSlot.LUNCH, salmon, 150.0)
        assertEquals(serving, recorded.nutrition)

        val shrimp = NutritionFoodCatalog.find("fdc:175180")!!
        assertNull(shrimp.forQuantity(150.0)[FoodNutrient.SUGAR])
        assertEquals(0.0, serving[FoodNutrient.SUGAR]!!, 0.0)
        val tuna = NutritionFoodCatalog.find("fdc:334194")!!
        assertEquals(UsdaDataset.Foundation, tuna.ingredient!!.dataset)
        assertEquals(219.0, tuna.reference[FoodNutrient.SODIUM]!!, 0.0)
    }

    @Test fun scalesMilligramsAndPreservesAnExplicitZero() {
        val result = FoodNutrition(mapOf(FoodNutrient.SODIUM to 80.0, FoodNutrient.SUGAR to 0.0)).scaled(1.5)
        assertEquals(120.0, result[FoodNutrient.SODIUM]!!, 0.0)
        assertEquals("mg", FoodNutrient.SODIUM.unit)
        assertEquals("g", FoodNutrient.SUGAR.unit)
        assertEquals(0.0, result[FoodNutrient.SUGAR]!!, 0.0)
        assertNull(result[FoodNutrient.FIBER])
    }

    @Test fun dayAndMealTotalsAreBasedOnRecordedSnapshots() {
        val entry = NutritionIntakeEntry.fromFood("a", "uid", "2026-12-01", MealSlot.LUNCH, chicken, 100.0)
        val snack = entry.copy(id = "b", slot = MealSlot.SNACK, quantity = 50.0)
        val otherDay = entry.copy(id = "c", date = "2026-12-02")
        val day = NutritionIntake(listOf(entry, snack, otherDay)).on("2026-12-01")
        assertEquals(247.5, intakeTotals(day).complete(FoodNutrient.ENERGY)!!, .001)
        assertEquals(165.0, intakeTotals(day.filter { it.slot == MealSlot.LUNCH }).complete(FoodNutrient.ENERGY)!!, .001)
        assertNull(intakeTotals(emptyList()).complete(FoodNutrient.ENERGY))
        val revised = chicken.copy(reference = FoodNutrition(mapOf(FoodNutrient.ENERGY to 110.0)))
        assertEquals(110.0, revised.forQuantity(100.0)[FoodNutrient.ENERGY]!!, 0.0)
        assertEquals(165.0, entry.nutrition[FoodNutrient.ENERGY]!!, 0.0)
    }

    @Test fun partialTotalsAndGoalsAreNotPresentedAsComplete() {
        val entry = NutritionIntakeEntry.fromFood("a", "uid", "2026-12-01", MealSlot.LUNCH, chicken, 100.0)
        val total = intakeTotals(listOf(entry, entry.copy(id = "b", reference = FoodNutrition())))
        assertNull(total.complete(FoodNutrient.ENERGY))
        assertEquals(165.0, total.known[FoodNutrient.ENERGY]!!, 0.0)
        assertNull(intakeGoalProgress(1800.0, null))
        assertNull(intakeGoalProgress(null, 1700))
        assertEquals(IntakeGoalProgress(1f, -100.0), intakeGoalProgress(1800.0, 1700))
        assertEquals(.5f, intakeGoalProgress(850.0, 1700)!!.ratio)
    }

    @Test fun macroMassBarsPreserveZeroAndNeverInventMissingData() {
        val values = FoodNutrition(mapOf(FoodNutrient.PROTEIN to 30.0, FoodNutrient.CARB to 0.0, FoodNutrient.FAT to 10.0))
        assertEquals(.75f, values.macroMassShares().getValue(FoodNutrient.PROTEIN), .0001f)
        assertEquals(0f, values.macroMassShares().getValue(FoodNutrient.CARB))
        assertEquals(values.macroMassShares(), values.scaled(1.5).macroMassShares())
        assertTrue(FoodNutrition(values.amounts - FoodNutrient.CARB).macroMassShares().isEmpty())
        assertTrue(values.scaled(0.0).macroMassShares().isEmpty())
    }

    @Test fun macroSharesAndLocalCalendarBoundaries() {
        val values = FoodNutrition(mapOf(FoodNutrient.PROTEIN to 10.0, FoodNutrient.CARB to 10.0, FoodNutrient.FAT to 10.0))
        assertEquals(90f / 170f, values.macroEnergyShares().getValue(FoodNutrient.FAT), .0001f)
        assertEquals(1f, values.macroEnergyShares().values.sum(), .0001f)
        assertTrue(FoodNutrition(values.amounts - FoodNutrient.FAT).macroEnergyShares().isEmpty())
        val midnight = PlanDates.millis("2026-12-11", "UTC")
        assertEquals("2026-12-10", PlanDates.date(midnight, "America/Los_Angeles"))
        assertEquals("2026-12-11", PlanDates.date(midnight, "Asia/Ho_Chi_Minh"))
    }
}
