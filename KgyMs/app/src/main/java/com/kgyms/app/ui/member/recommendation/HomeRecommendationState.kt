package com.kgyms.app.ui.member.recommendation

import com.kgyms.app.data.model.ExerciseUiModel
import com.kgyms.app.data.model.NutritionMeal
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal data class RecommendationExposure(val day: Long, val id: String)
internal data class RecommendationSelection(val day: Long, val context: String, val ids: List<String>)
internal data class RecommendationJournal(
    val selections: Map<String, RecommendationSelection> = emptyMap(),
    val exposures: Map<String, List<RecommendationExposure>> = emptyMap(),
)
internal interface RecommendationStore {
    fun read(): RecommendationJournal
    fun save(journal: RecommendationJournal)
}

internal data class HomeRecommendations(
    val moment: WorkoutMoment,
    val workouts: List<Recommendation<ExerciseUiModel>>,
    val canRefreshWorkout: Boolean,
    val slot: com.kgyms.app.data.model.MealSlot,
    val plannedMeal: NutritionMeal?,
    val meal: Recommendation<NutritionMeal>?,
    val canRefreshMeal: Boolean,
)

internal class HomeRecommendationState(private val seed: String, private val store: RecommendationStore) {
    private data class Inputs(val day: Long, val workout: WorkoutCandidates, val meal: MealCandidates)

    private var journal = store.read()
    private var inputs: Inputs? = null
    private val mutable = MutableStateFlow<HomeRecommendations?>(null)
    val view = mutable.asStateFlow()

    fun update(day: Long, workout: WorkoutCandidates, meal: MealCandidates) {
        val next = Inputs(day, workout, meal)
        if (inputs == next) return
        inputs = next
        publish(next)
    }

    fun refreshWorkout() {
        if (mutable.value?.canRefreshWorkout == true) inputs?.let { publish(it, WORKOUT_CHANNEL) }
    }

    fun refreshMeal() {
        if (mutable.value?.canRefreshMeal == true) inputs?.let { publish(it, mealChannel(it.meal.slot)) }
    }

    private fun publish(input: Inputs, refresh: String? = null) {
        val before = journal
        val workouts = resolve(input.day, WORKOUT_CHANNEL, input.workout.context, input.workout.options, 3, refresh)
        val meals = resolve(input.day, mealChannel(input.meal.slot), input.meal.context, input.meal.options, 1, refresh)
        if (before != journal) store.save(journal)
        mutable.value = HomeRecommendations(
            input.workout.moment, workouts, input.workout.options.size > workouts.size,
            input.meal.slot, input.meal.planned, meals.singleOrNull(), input.meal.options.size > meals.size,
        )
    }

    private fun <T> resolve(
        day: Long, channel: String, context: String, options: List<Recommendation<T>>, limit: Int, refresh: String?,
    ): List<Recommendation<T>> {
        val previous = journal.selections[channel]?.takeIf { it.day == day && it.context == context }
        val byId = options.associateBy { it.id }
        val restored = previous?.ids?.mapNotNull(byId::get).orEmpty()
        if (refresh != channel && previous != null && restored.size == minOf(limit, options.size)) return restored
        val seen = journal.exposures[channel].orEmpty().filter { day - it.day in 0..5 }
        val avoided = if (refresh == channel) previous?.ids.orEmpty().toSet() else emptySet()
        val selected = RecommendationEngine.select(options, seen, "$seed/$channel", day, limit, avoided)
        val ids = selected.map { it.id }
        val selection = RecommendationSelection(day, context, ids)
        val exposures = (seen + ids.map { RecommendationExposure(day, it) }).distinct().takeLast(156)
        journal = journal.copy(
            selections = journal.selections + (channel to selection),
            exposures = journal.exposures + (channel to exposures),
        )
        return selected
    }
}
