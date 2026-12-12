package com.kgyms.app.ui.member.home

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.kgyms.app.R
import com.kgyms.app.data.model.MealSlot
import com.kgyms.app.data.model.NutritionMeal
import com.kgyms.app.data.model.NutritionValues
import com.kgyms.app.ui.member.MemberPhoto
import com.kgyms.app.ui.member.memberElevatedSurface
import com.kgyms.app.ui.member.nutrition.mealPhoto
import com.kgyms.app.ui.member.MemberContentPhoto
import com.kgyms.app.ui.member.profile.LocalProfilePalette
import com.kgyms.app.ui.member.profile.profileText as tr
import com.kgyms.app.ui.member.recommendation.HomeRecommendationBinding
import com.kgyms.app.ui.member.recommendation.WorkoutMoment
import com.kgyms.app.ui.member.workout.ExerciseThumbnail
import com.kgyms.app.ui.member.workout.exerciseVideoCatalog
import com.kgyms.app.ui.member.workout.localized
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import com.kgyms.app.ui.member.MemberTextButton as TextButton
import com.kgyms.app.ui.member.MemberIconButton as IconButton

@Composable
internal fun HomeWorkoutRecommendations(binding: HomeRecommendationBinding, onAction: (MemberHomeAction) -> Unit) {
    val p = LocalProfilePalette.current
    val result = binding.result
    val videos = exerciseVideoCatalog()
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    Column(Modifier.testTag("home_workout_recommendations"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                tr("Khám phá hôm nay", "Explore today"),
                Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = p.text
            )
            TextButton(
                onClick = { onAction(MemberHomeAction.WorkoutLibrary) },
                modifier = Modifier.testTag("home_workouts_all"),
                contentPadding = PaddingValues(horizontal = 6.dp)
            ) {
                Text(tr("Thư viện", "Library"), color = p.accent)
            }
            if (result?.canRefreshWorkout == true) {
                RecommendationShuffle(tr("Đổi gợi ý tập luyện", "Refresh exercise suggestions"), "home_refresh_workout") {
                    binding.refreshWorkout()
                    scope.launch { listState.scrollToItem(0) }
                }
            }
        }
        if (result?.moment == WorkoutMoment.Completed) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    tr("Đã tập hôm nay", "Workout complete"),
                    Modifier.weight(1f),
                    color = p.muted,
                    style = MaterialTheme.typography.bodySmall
                )
                TextButton(
                    onClick = { onAction(MemberHomeAction.Progress) },
                    modifier = Modifier.testTag("home_recommendation_progress")
                ) {
                    Text(tr("Xem tiến độ", "View progress"))
                }
            }
        }
        if (result?.workouts?.isNotEmpty() == true) {
            LazyRow(
                state = listState,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.testTag("home_recommendation_exercises")
            ) {
                items(result.workouts, key = { it.id }) { recommendation ->
                    val exercise = recommendation.item
                    Surface(
                        onClick = { onAction(MemberHomeAction.OpenExerciseGuide(exercise.id)) },
                        modifier = Modifier.width(156.dp).testTag("home_recommendation_exercise_${exercise.id}"),
                        shape = RoundedCornerShape(16.dp),
                        color = p.card,
                        contentColor = p.text
                    ) {
                        Column {
                            Box {
                                ExerciseThumbnail(exercise, Modifier.fillMaxWidth().aspectRatio(4f / 3f))
                                if (videos.guide(exercise.id).url != null) Box(
                                    Modifier.align(Alignment.BottomEnd)
                                        .padding(8.dp)
                                        .size(30.dp)
                                        .background(p.card, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        painterResource(R.drawable.home_icon_play),
                                        tr("Mở hướng dẫn", "Open exercise guide"),
                                        Modifier.size(16.dp),
                                        tint = p.accent
                                    )
                                }
                            }
                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(exercise.title.localized(), style = MaterialTheme.typography.titleSmall)
                                Text(exercise.muscleGroup.localized(), style = MaterialTheme.typography.bodySmall, color = p.muted)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun HomeMealRecommendations(binding: HomeRecommendationBinding, onAction: (MemberHomeAction) -> Unit) {
    val p = LocalProfilePalette.current
    val result = binding.result?.takeIf { it.slot == binding.slot }
    val planned = result?.plannedMeal
    val alternative = result?.meal?.item

    Column(Modifier.testTag("home_meal_recommendations"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                tr("Hôm nay ăn gì?", "What to eat today?"),
                Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = p.text
            )
            TextButton(
                onClick = { onAction(MemberHomeAction.Nutrition) },
                modifier = Modifier.testTag("home_meals_all"),
                contentPadding = PaddingValues(horizontal = 6.dp)
            ) {
                Text(tr("Thực đơn", "Meal plan"), color = p.accent)
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MealSlot.entries.forEach { slot ->
                FilterChip(
                    selected = slot == binding.slot,
                    onClick = { binding.onSlot(slot) },
                    label = { Text(slot.homeLabel()) },
                    modifier = Modifier.testTag("home_recommendation_slot_${slot.name}")
                )
            }
        }

        if (planned != null) {
            FeaturedHomeMeal(planned, inPlan = true) { onAction(MemberHomeAction.OpenMealRecipe(planned.id)) }
        }
        if (alternative != null) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 32.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    tr("Thử món khác", "Try another dish"),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall,
                    color = p.text
                )
                if (result?.canRefreshMeal == true) {
                    RecommendationShuffle(tr("Đổi gợi ý món ăn", "Refresh meal suggestions"), "home_refresh_meal", binding.refreshMeal)
                }
            }
            val openRecipe = { onAction(MemberHomeAction.OpenMealRecipe(alternative.id)) }
            if (planned == null) FeaturedHomeMeal(alternative, inPlan = false, onOpen = openRecipe)
            else CompactHomeMeal(alternative, onOpen = openRecipe)
        }
        if (result != null && planned == null && alternative == null) {
            Text(tr("Chưa có món phù hợp cho bữa này.", "No eligible meals for this slot."),
                style = MaterialTheme.typography.bodySmall, color = p.muted)
        }
    }
}

@Composable
private fun MealSlot.homeLabel(): String = when (this) {
    MealSlot.BREAKFAST -> tr("Sáng", en)
    MealSlot.LUNCH -> tr("Trưa", en)
    MealSlot.DINNER -> tr("Tối", en)
    MealSlot.SNACK -> tr("Bữa phụ", en)
}

@Composable
private fun RecommendationShuffle(label: String, tag: String, onClick: () -> Unit) {
    val p = LocalProfilePalette.current
    IconButton(onClick = onClick, modifier = Modifier.testTag(tag)) {
        Box(Modifier.size(32.dp).background(p.tint, CircleShape), contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.home_icon_shuffle), label, Modifier.size(17.dp), tint = p.accent)
        }
    }
}

@Composable
private fun FeaturedHomeMeal(meal: NutritionMeal, inPlan: Boolean, onOpen: () -> Unit) {
    val p = LocalProfilePalette.current
    Surface(
        onClick = onOpen,
        modifier = Modifier.fillMaxWidth().testTag("home_recommendation_meal_${meal.id}"),
        color = p.card,
        contentColor = p.text,
        shape = RoundedCornerShape(16.dp),
        shadowElevation = 1.dp
    ) {
        Column {
            Box {
                HomeMealPhoto(meal, Modifier.fillMaxWidth().height(176.dp))
                if (inPlan) {
                    Row(
                        Modifier.align(Alignment.TopStart)
                            .padding(10.dp)
                            .background(p.card, CircleShape)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .testTag("home_recommendation_planned"),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(14.dp), tint = p.accent)
                        Text(tr("Trong thực đơn", "In meal plan"), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        tr(meal.vi, meal.en),
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    RecipeArrow()
                }
                meal.nutritionPerServing?.let { HomeMealStats(it) }
            }
        }
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun CompactHomeMeal(meal: NutritionMeal, onOpen: () -> Unit) {
    val p = LocalProfilePalette.current
    Surface(
        onClick = onOpen,
        modifier = Modifier.fillMaxWidth().testTag("home_recommendation_meal_${meal.id}"),
        color = p.card,
        contentColor = p.text,
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            Modifier.padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            HomeMealPhoto(meal, Modifier.size(60.dp).clip(RoundedCornerShape(10.dp)))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(tr(meal.vi, meal.en), style = MaterialTheme.typography.titleSmall)
                meal.nutritionPerServing?.let { values ->
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("${values.kcal.roundToInt()} kcal", style = MaterialTheme.typography.bodySmall, color = p.muted)
                        Text(
                            "${values.protein.grams()} ${tr("g đạm", "g protein")}",
                            style = MaterialTheme.typography.bodySmall,
                            color = p.muted
                        )
                    }
                }
            }
            RecipeArrow()
        }
    }
}

@Composable
private fun RecipeArrow() {
    Icon(
        painterResource(R.drawable.home_icon_arrow),
        tr("Mở công thức", "Open recipe"),
        Modifier.size(20.dp),
        tint = LocalProfilePalette.current.accent
    )
}

@Composable
private fun HomeMealPhoto(meal: NutritionMeal, modifier: Modifier) {
    val photo = mealPhoto(meal.id)
    if (photo != null) MemberContentPhoto("meal:${meal.id}", photo, modifier = modifier)
    else Box(modifier.background(LocalProfilePalette.current.tint), contentAlignment = Alignment.Center) { Text(meal.symbol) }
}

@Composable
private fun HomeMealStats(values: NutritionValues) {
    val p = LocalProfilePalette.current
    val tileColor = memberElevatedSurface(p.background)
    val stats = listOf(
        Triple(tr("Calo", "Energy"), values.kcal.roundToInt().toString(), "kcal"),
        Triple("Protein", values.protein.grams(), "g"),
        Triple("Carb", values.carb.grams(), "g"),
        Triple("Fat", values.fat.grams(), "g")
    )
    val tileWidth = 58.dp * LocalDensity.current.fontScale

    BoxWithConstraints(Modifier.fillMaxWidth().testTag("home_recommendation_meal_stats")) {
        val columns = if (maxWidth >= tileWidth * 4 + 18.dp) 4 else 2
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            stats.chunked(columns).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEach { (label, value, unit) ->
                        Column(
                            Modifier.weight(1f).background(tileColor, RoundedCornerShape(10.dp)).padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            val unitStyle = MaterialTheme.typography.labelSmall.toSpanStyle().copy(color = p.muted)
                            Text(
                                buildAnnotatedString {
                                    append(value)
                                    withStyle(unitStyle) { append(" $unit") }
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = p.text
                            )
                            Text(label, style = MaterialTheme.typography.labelSmall, color = p.muted)
                        }
                    }
                }
            }
        }
    }
}

private fun Double.grams(): String =
    if (this > 0.0 && this < 1.0) "<1" else roundToInt().toString()
