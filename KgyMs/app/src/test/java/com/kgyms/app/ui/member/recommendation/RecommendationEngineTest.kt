package com.kgyms.app.ui.member.recommendation

import com.kgyms.app.data.model.*
import com.kgyms.app.data.reference.WorkoutReferenceCatalog
import org.junit.Assert.*
import org.junit.Test
import java.util.TimeZone

class RecommendationEngineTest {
    private val zone = TimeZone.getTimeZone("Asia/Ho_Chi_Minh")
    private val monday = "2026-11-09"
    private val now = PlanDates.millis(monday, zone.id) + 12 * 3_600_000L
    private val time = RecommendationTime.at(now, zone)
    private val exercises = WorkoutReferenceCatalog.snapshot().exercises
    private val catalog = NutritionMealCatalog.meals

    private fun session(id: String, date: String, vararg ids: String) =
        PersonalPlanSession(id, date, "upper-body", ids.toList())

    private fun plan(uid: String, level: WorkoutLevel, vararg sessions: PersonalPlanSession) =
        PersonalPlan("$uid-v1", uid, PersonalPlanConfig(level, sessions.size, monday, zone.id), sessions.toList(), false)

    private fun setup(goal: NutritionGoal, diet: NutritionDiet = NutritionDiet.REGULAR) =
        NutritionSetup(goal, NutritionActivity.MODERATE, diet)

    private fun meal(slot: MealSlot, menu: NutritionPlanData? = null) =
        RecommendationEngine.nutrition(time.weekday, slot, menu, catalog)

    @Test fun memberATrainingDayUsesOnlyEligibleUnmarkedExercises() {
        val today = session("A-today", monday, "press", "row", "squat", "tempo-squat")
        val a = plan("A", WorkoutLevel.Beginner, today)
        val run = WorkoutRunContext("runA", today.id, a.id, today.templateId, "", "", today.exerciseIds)
        val archive = WorkoutHistoryArchive(drafts = mapOf(run.key to WorkoutDraft(run, "active", now - 50_000, setOf("press"))))
        val workout = RecommendationEngine.workout("A", now, a, archive, exercises)
        assertEquals(WorkoutMoment.Today, workout.moment)
        assertEquals(setOf("row", "squat"), workout.options.map { it.id }.toSet())
        assertTrue(workout.options.all { it.reason == RecommendationReason.Today })
    }

    @Test fun memberBRestDayPreviewsNextSessionAndKeepsVegetarianLunch() {
        val next = session("B-next", "2026-11-10", "bridge", "squat", "tempo-squat")
        val b = plan("B", WorkoutLevel.Beginner, next)
        val vegetarianMenu = NutritionPlanData(setup(NutritionGoal.MAINTAIN, NutritionDiet.VEGETARIAN),
            mapOf(NutritionMealTarget(time.weekday, MealSlot.LUNCH).key to "lu_tofu"))
        val workout = RecommendationEngine.workout("B", now, b, null, exercises)
        val lunch = meal(MealSlot.LUNCH, vegetarianMenu)
        assertEquals(WorkoutMoment.Rest, workout.moment)
        assertEquals(setOf("bridge", "squat"), workout.options.map { it.id }.toSet())
        assertTrue(workout.options.all { it.reason == RecommendationReason.NextSession })
        assertEquals("lu_tofu", lunch.planned?.id)
        assertTrue(lunch.options.isNotEmpty())
        assertTrue(lunch.options.all { it.item.vegetarian && it.id != lunch.planned?.id })
    }

    @Test fun finishedTodayUsesNextSessionAndIgnoresOtherOwnersAndFutureAttempts() {
        val today = session("today", monday, "press")
        val next = session("next", "2026-11-10", "bridge")
        val a = plan("A", WorkoutLevel.Beginner, today, next)
        fun attempt(uid: String, id: String, finish: Long) =
            WorkoutAttempt(id, uid, today.id, a.id, today.templateId, "", "", finish - 1000, finish, listOf(AttemptExercise("press", true)))
        val irrelevant = WorkoutHistoryArchive(listOf(attempt("B", "foreign", now), attempt("A", "future", now + 1000)))
        assertEquals(WorkoutMoment.Today, RecommendationEngine.workout("A", now, a, irrelevant, exercises).moment)
        val partial = attempt("A", "partial", now - 2000).copy(exercises =
            listOf(AttemptExercise("press", true), AttemptExercise("squat", false)))
        val partialHistory = irrelevant.copy(attempts = irrelevant.attempts + partial)
        assertEquals(WorkoutMoment.Today, RecommendationEngine.workout("A", now, a, partialHistory, exercises).moment)
        val finished = irrelevant.copy(attempts = irrelevant.attempts + attempt("A", "done", now - 1000))
        val result = RecommendationEngine.workout("A", now, a, finished, exercises)
        assertEquals(WorkoutMoment.Completed, result.moment)
        assertEquals(listOf("bridge"), result.options.map { it.id })
    }

    @Test fun missingPlanOrNoNextSessionUsesBeginnerTechniqueAndSupportsEmptyCatalog() {
        val foreign = plan("B", WorkoutLevel.Advanced, session("b", monday, "tempo-squat"))
        val withoutPlan = RecommendationEngine.workout("A", now, foreign, null, exercises)
        assertEquals(WorkoutMoment.Explore, withoutPlan.moment)
        assertTrue(withoutPlan.options.isNotEmpty())
        assertTrue(withoutPlan.options.all { it.item.level == WorkoutLevel.Beginner && it.reason == RecommendationReason.Beginner })
        val rest = RecommendationEngine.workout("A", now, plan("A", WorkoutLevel.Advanced), null, exercises)
        assertEquals(WorkoutMoment.Rest, rest.moment)
        assertTrue(rest.options.all { it.item.level == WorkoutLevel.Beginner && it.reason == RecommendationReason.Technique })
        assertTrue(RecommendationEngine.workout("A", now, null, null, emptyList()).options.isEmpty())
    }

    @Test fun nutritionUsesRealSavedMealThenScoresAlternativesWithoutMutatingThePlan() {
        val target = NutritionMealTarget(time.weekday, MealSlot.LUNCH).key
        val saved = NutritionPlanData(setup(NutritionGoal.MUSCLE_GAIN), mapOf(target to "lu_chicken"))
        val result = RecommendationEngine.nutrition(time.weekday, MealSlot.LUNCH, saved, catalog)
        assertEquals("lu_chicken", result.planned?.id)
        assertTrue(result.options.all { it.item.slot == MealSlot.LUNCH && it.id != "lu_chicken" })
        assertTrue(result.options.any { it.score > 3 })
        val store = SerializableTestStore()
        val state = HomeRecommendationState("A", store)
        state.update(time.day, workoutWithoutPlan(), result)
        val initial = requireNotNull(state.view.value?.meal).id
        assertTrue(state.view.value!!.canRefreshMeal)
        state.refreshMeal()
        assertNotEquals(initial, state.view.value?.meal?.id)
        assertEquals("lu_chicken", state.view.value?.plannedMeal?.id)
        assertEquals(mapOf(target to "lu_chicken"), saved.meals)
    }

    @Test fun nutritionWithoutSetupFiltersEachSlotAndDoesNotInventATarget() {
        MealSlot.entries.forEach { slot ->
            val output = meal(slot)
            assertNull(output.planned)
            assertTrue(output.options.isNotEmpty())
            assertTrue(output.options.all { it.item.slot == slot && it.reason == RecommendationReason.MealSlot && it.score in 0..3 })
        }
    }

    @Test fun nutritionSimilarityUsesBothEnergyAndMacrosWhenKnown() {
        val reference = NutritionValues(500.0, 35.0, 52.0, 17.0)
        val changedEnergy = reference.copy(kcal = 1000.0)
        val changedMacros = reference.copy(protein = 8.0, carb = 90.0, fat = 40.0)
        val score = RecommendationEngine::nutritionSimilarity
        assertEquals(24, score(reference, reference))
        assertTrue(score(changedEnergy, reference) < 24)
        assertTrue(score(changedMacros, reference) < 24)
        assertTrue(score(changedMacros.copy(kcal = 1000.0), reference) < score(changedEnergy, reference))
    }

    @Test fun workoutRankingPrefersDifferentMusclesWhenScoresAreClose() {
        val press = exercises.first { it.id == "press" }
        val row = exercises.first { it.id == "row" }
        val options = listOf(
            Recommendation("a", press, RecommendationReason.Technique, 30, "Chest"),
            Recommendation("b", press, RecommendationReason.Technique, 29, "Chest"),
            Recommendation("c", row, RecommendationReason.Technique, 25, "Back"),
        )
        assertEquals(listOf("a", "c"), RecommendationEngine.select(options, emptyList(), "A", time.day, 2).map { it.id })
    }

    @Test fun sameContextKeepsSelectionAfterRefreshAndStateRecreation() {
        val store = SerializableTestStore()
        val workouts = workoutWithoutPlan()
        val meals = meal(MealSlot.BREAKFAST)
        val initial = HomeRecommendationState("A", store)
        initial.update(time.day, workouts, meals)
        val first = initial.view.value!!
        initial.refreshWorkout()
        initial.refreshMeal()
        val refreshed = initial.view.value!!
        assertTrue(refreshed.workouts.first().id !in first.workouts.map { it.id })
        assertNotEquals(first.meal?.id, refreshed.meal?.id)
        initial.update(time.day, workouts, meals)
        assertEquals(refreshed, initial.view.value)
        val reopened = HomeRecommendationState("A", store)
        reopened.update(time.day, workouts, meals)
        assertEquals(refreshed, reopened.view.value)
    }

    @Test fun nextDayAvoidsRecentPicksWhenThereAreSimilarOptionsAndRotatesSmallPools() {
        val all = meal(MealSlot.BREAKFAST)
        val small = all.copy(options = all.options.take(2).map { it.copy(score = 20) })
        val single = small.copy(options = small.options.take(1), context = "one")
        val store = SerializableTestStore()
        val state = HomeRecommendationState("A", store)
        val workout = workoutWithoutPlan()
        state.update(time.day, workout, small)
        val first = state.view.value!!.meal!!.id
        state.update(time.day + 1, workout, small)
        assertNotEquals(first, state.view.value!!.meal!!.id)
        state.refreshMeal()
        assertEquals(first, state.view.value!!.meal!!.id)
        state.update(time.day + 1, workout, single)
        val selected = state.view.value!!.meal
        assertFalse(state.view.value!!.canRefreshMeal)
        state.refreshMeal()
        assertEquals(selected, state.view.value!!.meal)
    }

    @Test fun changingPlanAndMenuInvalidatesAnIneligibleSelectionAndNamespacesStaySeparate() {
        val prefs = mutableMapOf<String, SerializableTestStore>()
        fun store(uid: String) = prefs.getOrPut(recommendationOwnerKey(uid), ::SerializableTestStore)
        val alpha = HomeRecommendationState(recommendationOwnerKey("A"), store("A"))
        val beta = HomeRecommendationState(recommendationOwnerKey("B"), store("B"))
        val former = workoutWithoutPlan()
        val saved = NutritionPlanData(setup(NutritionGoal.MAINTAIN),
            mapOf(NutritionMealTarget(time.weekday, MealSlot.LUNCH).key to "lu_chicken"))
        alpha.update(time.day, former, meal(MealSlot.LUNCH, saved))
        val beforeB = store("B").read()
        assertTrue(beforeB.exposures.isEmpty())
        beta.update(time.day, former, meal(MealSlot.BREAKFAST))
        val betaJournal = store("B").encoded
        val newPlan = plan("A", WorkoutLevel.Intermediate, session("ex-only", monday, "plank"))
        val changed = RecommendationEngine.workout("A", now, newPlan, null, exercises)
        alpha.update(time.day, changed, meal(MealSlot.LUNCH, saved.copy(meals = mapOf("0:LUNCH" to "lu_tofu"))))
        assertEquals(listOf("plank"), alpha.view.value?.workouts?.map { it.id })
        assertEquals("lu_tofu", alpha.view.value?.plannedMeal?.id)
        assertEquals(betaJournal, store("B").encoded)
        assertNotEquals(recommendationOwnerKey(null), recommendationOwnerKey("guest"))
    }

    @Test fun mealSlotsAndDayRolloverUseTheProvidedLocalClock() {
        val zero = PlanDates.millis(monday, zone.id)
        fun at(hour: Int, minute: Int = 0) = RecommendationTime.at(zero + (hour * 60L + minute) * 60_000L, zone)
        assertEquals(MealSlot.DINNER, at(4,59).defaultMeal)
        assertEquals(MealSlot.BREAKFAST, at(5).defaultMeal)
        assertEquals(MealSlot.LUNCH, at(11).defaultMeal)
        assertEquals(MealSlot.SNACK, at(15).defaultMeal)
        assertEquals(MealSlot.DINNER, at(18).defaultMeal)
        assertEquals(at(23,59).day + 1, at(24).day)
        assertEquals(0, at(23,59).weekday)
        assertEquals(1, at(24).weekday)
        assertNotEquals(at(0).day, RecommendationTime.at(zero, TimeZone.getTimeZone("UTC")).day)
    }

    @Test fun weeklyPresentationPreservesActualCountAndClampsOnlyTheBar() {
        assertEquals(.5f, WeeklyAchievement(1, 2).progress, .0001f)
        assertEquals(0, WeeklyAchievement(1, 1).exceeded)
        assertEquals(1f, WeeklyAchievement(1, 1).progress, .0001f)
        val over = WeeklyAchievement(3, 1)
        assertEquals(3, over.completed)
        assertEquals(2, over.exceeded)
        assertEquals(1f, over.progress, .0001f)
        assertEquals(0f, WeeklyAchievement(3, 0).progress, .0001f)
        assertNull(WeeklyAchievement(null, 2).completed)
        assertEquals(0f, WeeklyAchievement(null, 2).progress, .0001f)
    }

    @Test fun threeOverOneCountsUniqueWorkoutsInLocalWeekDespiteRetakes() {
        fun attempt(id: String, session: String, finish: Long) =
            WorkoutAttempt(id, "A", session, "plan", "upper-body", "", "", finish - 1000, finish, listOf(AttemptExercise("press", true)))
        val midnight = PlanDates.millis(monday, zone.id)
        val archive = WorkoutHistoryArchive(attempts = listOf(
            attempt("first", "A", midnight + 7_000),
            attempt("retake", "A", midnight + 9_000),
            attempt("second", "B", midnight + 10_000),
            attempt("third", "C", midnight + 20_000),
            attempt("previous-week", "D", midnight - 1),
            attempt("future", "E", now + 1),
        ))
        val summary = workoutHistorySummary(archive, 1, now, zone)
        assertEquals(4, summary.attempts)
        assertEquals(3, summary.unique)
        assertEquals(2, WeeklyAchievement(summary.unique, 1).exceeded)
        assertEquals(1f, summary.progress, .0001f)
    }

    private fun workoutWithoutPlan() = RecommendationEngine.workout("A", now, null, null, exercises)
}

private class SerializableTestStore : RecommendationStore {
    var encoded: String = ""
        private set
    override fun read() = RecommendationJournalCodec.decode(encoded)
    override fun save(journal: RecommendationJournal) { encoded = RecommendationJournalCodec.encode(journal) }
}
