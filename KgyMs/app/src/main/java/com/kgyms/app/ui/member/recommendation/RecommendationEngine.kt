package com.kgyms.app.ui.member.recommendation

import com.kgyms.app.data.model.*
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.roundToInt

internal const val WORKOUT_CHANNEL = "workout"
internal fun mealChannel(slot: MealSlot) = "meal:${slot.name}"

internal data class RecommendationTime(val day: Long, val weekday: Int, val defaultMeal: MealSlot) {
    companion object {
        fun at(now: Long, zone: TimeZone): RecommendationTime {
            val local = Calendar.getInstance(zone).apply { timeInMillis = now }
            val slot = when (local.get(Calendar.HOUR_OF_DAY)) {
                in 5..10 -> MealSlot.BREAKFAST
                in 11..14 -> MealSlot.LUNCH
                in 15..17 -> MealSlot.SNACK
                else -> MealSlot.DINNER
            }
            val utcDay = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                clear()
                set(local.get(Calendar.YEAR), local.get(Calendar.MONTH), local.get(Calendar.DAY_OF_MONTH))
            }
            return RecommendationTime(utcDay.timeInMillis / 86_400_000L, (local.get(Calendar.DAY_OF_WEEK) + 5) % 7, slot)
        }
    }
}

internal enum class WorkoutMoment { Today, Next, Rest, Completed, Explore }
internal enum class RecommendationReason { Today, NextSession, Beginner, Technique, PlannedMeal, SimilarMeal, ProteinOption, LightOption, MealSlot }

internal data class Recommendation<T>(
    val id: String,
    val item: T,
    val reason: RecommendationReason,
    val score: Int,
    val group: String = "",
)

internal data class WorkoutCandidates(
    val moment: WorkoutMoment,
    val context: String,
    val options: List<Recommendation<ExerciseUiModel>>,
)
internal data class MealCandidates(
    val slot: MealSlot,
    val context: String,
    val planned: NutritionMeal?,
    val options: List<Recommendation<NutritionMeal>>,
)

internal object RecommendationEngine {
    fun workout(
        owner: String?,
        now: Long,
        activePlan: PersonalPlan?,
        history: WorkoutHistoryArchive?,
        catalog: List<ExerciseUiModel>,
    ): WorkoutCandidates {
        val plan = activePlan?.takeIf { owner != null && it.uid == owner }
        val date = plan?.let { PlanDates.date(now, it.config.zoneId) }
        val today = plan?.sessions?.firstOrNull { it.date == date }
        val next = plan?.sessions?.filter { date != null && it.date > date }?.minByOrNull { it.date }
        val attempts = history?.attempts.orEmpty().filter { it.uid == owner && it.finishedAt <= now && it.completion != WorkoutCompletion.None }
        val done = today != null && attempts.any { it.logicalSessionId == today.id && it.completion == WorkoutCompletion.Complete }
        val moment = when {
            plan == null -> WorkoutMoment.Explore
            done -> WorkoutMoment.Completed
            today != null -> WorkoutMoment.Today
            date != null && date < plan.config.startDate -> WorkoutMoment.Next
            else -> WorkoutMoment.Rest
        }
        val session = if (moment == WorkoutMoment.Today) today else next
        val fromNext = session != null && moment != WorkoutMoment.Today
        val marked = if (moment == WorkoutMoment.Today) today?.let { history?.activeDraft(it.id)?.performed }.orEmpty() else emptySet()
        val since = now - 14 * 86_400_000L
        val recent = attempts.filter { it.finishedAt >= since }
            .flatMap { attempt -> attempt.exercises.filter { it.performed }.map { it.id } }
            .groupingBy { it }.eachCount()
        val level = if (session != null) plan?.config?.level ?: WorkoutLevel.Beginner else WorkoutLevel.Beginner
        val ids = session?.exerciseIds?.toSet()
        val options = catalog.asSequence()
            .filter { it.level <= level && (ids == null || it.id in ids) && it.id !in marked }
            .filter { it.instructions.isNotEmpty() || !it.video.sourceUrl.isNullOrBlank() }
            .distinctBy { it.id }
            .map { exercise ->
                val reason = when {
                    moment == WorkoutMoment.Today -> RecommendationReason.Today
                    fromNext -> RecommendationReason.NextSession
                    moment == WorkoutMoment.Explore -> RecommendationReason.Beginner
                    else -> RecommendationReason.Technique
                }
                val familiarity = if (attempts.isEmpty()) 0 else 12 - 3 * (recent[exercise.id] ?: 0).coerceAtMost(4)
                val matchesLevel = if (exercise.level == level) 12 else 4
                Recommendation(exercise.id, exercise, reason, matchesLevel + familiarity, exercise.muscleGroup.en)
            }.toList()
        val context = listOf(plan?.id, moment, session?.id, level, marked.sorted(), options.map { it.id }.sorted()).joinToString("|")
        return WorkoutCandidates(moment, context, options)
    }

    fun nutrition(
        weekday: Int,
        slot: MealSlot,
        menu: NutritionPlanData?,
        catalog: List<NutritionMeal>,
    ): MealCandidates {
        val setup = menu?.setup
        val available = catalog.filter { it.slot == slot && (setup?.diet != NutritionDiet.VEGETARIAN || it.vegetarian) }
        val plannedId = menu?.meals?.get(NutritionMealTarget(weekday, slot).key)
        val planned = available.firstOrNull { it.id == plannedId }
        val reference = planned?.nutritionPerServing
        val options = available.asSequence().filter { it.id != planned?.id }.distinctBy { it.id }.map { meal ->
            val nutrition = meal.nutritionPerServing
            val similarity = if (reference != null && nutrition != null) nutritionSimilarity(nutrition, reference) else null
            val matchesProtein = setup?.goal == NutritionGoal.MUSCLE_GAIN && meal.proteinFocused
            val matchesLight = setup?.goal == NutritionGoal.FAT_LOSS && meal.lightOption
            val reason = when {
                similarity != null && similarity >= 18 -> RecommendationReason.SimilarMeal
                matchesProtein -> RecommendationReason.ProteinOption
                matchesLight -> RecommendationReason.LightOption
                else -> RecommendationReason.MealSlot
            }
            val score = (similarity ?: 0) + (if (matchesProtein || matchesLight) 16 else 0) + (if (nutrition != null) 3 else 0)
            Recommendation(meal.id, meal, reason, score)
        }.toList()
        return MealCandidates(slot, listOf(slot, setup?.goal, setup?.diet, plannedId, options.map { it.id }.sorted()).joinToString("|"), planned, options)
    }

    /** A saved recipe is a comparison reference per serving. It is not a nutrition target. */
    internal fun nutritionSimilarity(candidate: NutritionValues, reference: NutritionValues): Int {
        fun distance(a: Double, b: Double) = abs(a - b) / maxOf(abs(a), abs(b), 1.0)
        val distance = .4 * distance(candidate.kcal, reference.kcal) +
            .2 * distance(candidate.protein, reference.protein) +
            .2 * distance(candidate.carb, reference.carb) +
            .2 * distance(candidate.fat, reference.fat)
        return (24 * (1 - distance)).roundToInt()
    }

    fun <T> select(
        options: List<Recommendation<T>>,
        history: List<RecommendationExposure>,
        seed: String,
        day: Long,
        limit: Int,
        avoid: Set<String> = emptySet(),
    ): List<Recommendation<T>> {
        val scores = options.associate { option ->
            val repeated = history.asSequence().filter { it.id == option.id && day - it.day in 0..5 }
                .maxOfOrNull { when (day - it.day) { 0L -> 42; 1L -> 36; 2L -> 23; else -> 12 } } ?: 0
            option.id to option.score - repeated
        }
        val available = options.toMutableList()
        val chosen = mutableListOf<Recommendation<T>>()
        while (chosen.size < limit && available.isNotEmpty()) {
            val pool = if (chosen.isEmpty()) available.filter { it.id !in avoid }.ifEmpty { available } else available
            val next = pool.maxWithOrNull(compareBy<Recommendation<T>> {
                scores.getValue(it.id) - 9 * chosen.count { picked -> it.group.isNotEmpty() && picked.group == it.group }
            }.thenBy { tieBreak(seed, day, it.id) }.thenBy { it.id }) ?: break
            chosen += next
            available.remove(next)
        }
        return chosen
    }

    private fun tieBreak(seed: String, day: Long, id: String): Int {
        val hash = "$seed/$day/$id".hashCode() * -1640531527
        return hash xor (hash ushr 16)
    }
}

internal data class WeeklyAchievement(val completed: Int?, val target: Int) {
    val exceeded get() = if (completed != null && target > 0) (completed - target).coerceAtLeast(0) else 0
    val progress get() = if (completed != null && target > 0) (completed.toFloat() / target).coerceIn(0f, 1f) else 0f
}
