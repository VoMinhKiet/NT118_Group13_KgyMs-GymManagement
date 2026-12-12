package com.kgyms.app.data.repository

import com.kgyms.app.data.model.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class NutritionCalendarRepositoryTest {
    private val monday = "2026-12-07"
    private val regular = NutritionSetup(NutritionGoal.MUSCLE_GAIN, NutritionActivity.MODERATE, NutritionDiet.REGULAR)
    private val vegetarian = NutritionSetup(NutritionGoal.FAT_LOSS, NutritionActivity.HIGH, NutritionDiet.VEGETARIAN)

    @Test fun draftCoversOnlySelectedDatesAndSlotsAndCanBeChangedBeforeSaving() = runBlocking {
        val repository = NutritionCalendarRepository("member", Store())
        repository.load(monday, null)
        val first = NutritionCalendarDraft.generate(monday, monday, setOf(MealSlot.LUNCH), regular)
        val lunch = DatedMealTarget(monday, MealSlot.LUNCH)
        assertEquals(setOf(lunch), first.meals.keys)
        val edited = first.change(lunch, "lu_tofu")
        assertTrue(repository.state.value.data!!.meals.isEmpty())
        assertEquals(NutritionCalendarSave.Saved, repository.save(edited))
        assertEquals("lu_tofu", repository.state.value.data!!.on(monday).getValue(MealSlot.LUNCH).mealId)
        assertTrue(repository.state.value.data!!.on("2026-12-14").isEmpty())

        val later = NutritionCalendarDraft.generate("2026-12-31", "2027-01-02", setOf(MealSlot.LUNCH, MealSlot.DINNER), vegetarian)
        assertEquals(6, later.meals.size)
        assertEquals(setOf("2026-12-31", "2027-01-01", "2027-01-02"), later.meals.keys.map { it.date }.toSet())
        assertTrue(later.meals.values.all { NutritionMealCatalog.byId(it.mealId)!!.vegetarian })
        assertEquals(NutritionCalendarSave.Saved, repository.save(later))
        val updated = repository.state.value.data!!
        assertEquals(regular, updated.meals.getValue(lunch).setup)
        assertEquals(vegetarian, updated.on("2027-01-02").getValue(MealSlot.LUNCH).setup)
        assertTrue(updated.on("2027-01-03").isEmpty())
    }

    @Test fun overlappingDraftRequiresAChoiceAndPreservesOtherDaysAndMeals() = runBlocking {
        val repository = NutritionCalendarRepository("member", Store())
        repository.load(monday, null)
        val breakfast = DatedMealTarget(monday, MealSlot.BREAKFAST)
        val lunch = DatedMealTarget(monday, MealSlot.LUNCH)
        val past = DatedMealTarget("2026-12-06", MealSlot.LUNCH)
        assertTrue(repository.edit(breakfast, ScheduledMeal("bf_oats", regular)))
        assertTrue(repository.edit(lunch, ScheduledMeal("lu_chicken", regular)))
        assertTrue(repository.edit(past, ScheduledMeal("lu_chicken", regular)))
        val before = repository.state.value.data
        val draft = NutritionCalendarDraft.generate(monday, "2026-12-08", setOf(MealSlot.LUNCH), vegetarian)
        assertEquals(NutritionCalendarSave.NeedsOverlapChoice, repository.save(draft))
        assertEquals(before, repository.state.value.data)
        assertEquals(NutritionCalendarSave.Saved, repository.save(draft, NutritionOverlapPolicy.KeepExisting))
        assertEquals("lu_chicken", repository.state.value.data!!.meals.getValue(lunch).mealId)
        assertEquals(vegetarian, repository.state.value.data!!.on("2026-12-08").getValue(MealSlot.LUNCH).setup)
        assertEquals(NutritionCalendarSave.Saved, repository.save(draft, NutritionOverlapPolicy.ReplaceOverlaps))
        val after = repository.state.value.data!!
        assertEquals(draft.meals.getValue(lunch), after.meals[lunch])
        assertEquals(before!!.meals[breakfast], after.meals[breakfast])
        assertEquals(before.meals[past], after.meals[past])
    }

    @Test fun lateLegacyImportIsAnchoredOnceAndHonorsDatedEditsAndDeletionsAcrossReopen() = runBlocking {
        val store = Store()
        val first = NutritionCalendarRepository("member", store)
        first.load("2026-12-09", null)
        val manual = DatedMealTarget(monday, MealSlot.LUNCH)
        assertTrue(first.edit(manual, ScheduledMeal("lu_tofu", vegetarian)))
        assertTrue(first.delete("2026-12-08", "2026-12-08"))

        val reopened = NutritionCalendarRepository("member", store)
        val legacy = NutritionPlanData(regular, mapOf("0:LUNCH" to "lu_chicken",
            "1:BREAKFAST" to "bf_oats", "2:DINNER" to "di_chicken"))
        reopened.load("2026-12-23", legacy)
        assertEquals(monday, reopened.state.value.data!!.migrationMonday)
        assertEquals("lu_tofu", reopened.state.value.data!!.meals.getValue(manual).mealId)
        assertEquals("di_chicken", reopened.state.value.data!!.on("2026-12-09").getValue(MealSlot.DINNER).mealId)
        assertTrue(reopened.state.value.data!!.on("2026-12-08").isEmpty())
        assertTrue(reopened.state.value.data!!.on("2026-12-23").isEmpty())
        assertTrue(reopened.delete("2026-12-08", "2026-12-09"))
        reopened.load("2026-12-23", legacy.copy(meals = legacy.meals + ("5:BREAKFAST" to "bf_oats")))
        assertEquals(setOf(manual), reopened.state.value.data!!.meals.keys)
        assertEquals(3, legacy.meals.size)
    }

    @Test fun datedWritesAndDeletionDoNotTouchIntakeOrDiscardStateOnWriteFailure() = runBlocking {
        val store = Store()
        val repository = NutritionCalendarRepository("member", store)
        val date = DatedMealTarget(monday, MealSlot.LUNCH)
        val logged = NutritionIntakeEntry.fromFood("meal", "member", monday, date.slot,
            requireNotNull(NutritionFoodCatalog.find("meal:lu_chicken")), 1.0)
        val diary = NutritionIntake(listOf(logged))
        repository.load(monday, NutritionPlanData(regular, mapOf("0:LUNCH" to "lu_chicken")))
        store.fail = true
        assertFalse(repository.edit(date, ScheduledMeal("lu_tofu", vegetarian)))
        assertEquals("lu_chicken", repository.state.value.data!!.meals.getValue(date).mealId)
        store.fail = false
        assertTrue(repository.edit(date, ScheduledMeal("lu_tofu", vegetarian)))
        assertTrue(repository.delete(monday, monday))
        assertTrue(repository.state.value.data!!.on(monday).isEmpty())
        assertEquals(listOf(logged), diary.on(monday))
    }

    private class Store : NutritionCalendarStore {
        var fail = false
        private var saved: NutritionCalendar? = null
        override suspend fun read() = saved
        override suspend fun write(value: NutritionCalendar) {
            check(!fail)
            saved = value
        }
    }
}
