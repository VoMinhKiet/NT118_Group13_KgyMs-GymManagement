package com.kgyms.app.ui.member.recommendation

import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import com.kgyms.app.data.model.MealSlot
import com.kgyms.app.data.model.NutritionMealCatalog
import com.kgyms.app.data.model.PlanDates
import com.kgyms.app.data.reference.WorkoutReferenceCatalog
import com.kgyms.app.ui.member.nutrition.LocalNutritionRepository
import com.kgyms.app.ui.member.plan.LocalPersonalPlans
import com.kgyms.app.ui.member.progress.LocalWorkoutHistory
import java.util.TimeZone

internal data class HomeRecommendationBinding(
    val slot: MealSlot,
    val result: HomeRecommendations?,
    val onSlot: (MealSlot) -> Unit,
    val refreshWorkout: () -> Unit,
    val refreshMeal: () -> Unit,
)

@Composable
internal fun rememberHomeRecommendations(uid: String?, clock: Long): HomeRecommendationBinding {
    val context = LocalContext.current.applicationContext
    val ownerKey = remember(uid) { recommendationOwnerKey(uid) }
    val state = remember(context, ownerKey) { HomeRecommendationState(ownerKey, RecommendationPreferences(context, ownerKey)) }
    val zone = TimeZone.getDefault()
    val time = remember(clock, zone.id) { RecommendationTime.at(clock, zone) }
    var choice by rememberSaveable(ownerKey) { mutableStateOf<String?>(null) }
    val slot = choice?.let(MealSlot::valueOf) ?: time.defaultMeal
    val plan = LocalPersonalPlans.current?.takeIf { it.uid == uid }?.active
    val archive = LocalWorkoutHistory.current?.takeIf { it.uid == uid }?.archive
    val repository = LocalNutritionRepository.current?.takeIf { it.uid == uid }
    val menu = repository?.view?.collectAsState()?.value?.plan
    val catalog = remember { WorkoutReferenceCatalog.snapshot().exercises }
    val planDay = remember(plan?.config?.zoneId, clock) { plan?.config?.zoneId?.let { PlanDates.date(clock, it) } }
    val workouts = remember(uid, time.day, planDay, plan, archive, catalog) {
        RecommendationEngine.workout(uid, System.currentTimeMillis(), plan, archive, catalog)
    }
    val meals = remember(time.weekday, slot, menu) {
        RecommendationEngine.nutrition(time.weekday, slot, menu, NutritionMealCatalog.meals)
    }
    LaunchedEffect(state, time.day, workouts, meals) { state.update(time.day, workouts, meals) }
    val result by state.view.collectAsState()
    return HomeRecommendationBinding(slot, result, { choice = it.name }, state::refreshWorkout, state::refreshMeal)
}
