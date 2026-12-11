package com.kgyms.app.ui.member.nutrition

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kgyms.app.R
import com.kgyms.app.data.model.*
import com.kgyms.app.ui.member.MemberPhoto
import com.kgyms.app.ui.member.profile.LocalProfileLanguage
import com.kgyms.app.ui.member.profile.LocalProfilePalette
import com.kgyms.app.ui.member.profile.profileText as tr
import java.text.NumberFormat
import java.util.Locale

internal val macroNutrients = listOf(FoodNutrient.PROTEIN, FoodNutrient.CARB, FoodNutrient.FAT)

@Composable
internal fun number(value: Double?, decimals: Int = 1): String {
    if (value == null) return "—"
    val locale = if (LocalProfileLanguage.current == "vi") Locale.forLanguageTag("vi-VN") else Locale.ENGLISH
    return NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = decimals }.format(value)
}

@Composable
internal fun nutrientLabel(nutrient: FoodNutrient): String = when (nutrient) {
    FoodNutrient.ENERGY -> tr("Năng lượng", "Energy")
    FoodNutrient.PROTEIN -> tr("Đạm", "Protein")
    FoodNutrient.CARB -> "Carb"
    FoodNutrient.FAT -> tr("Chất béo", "Fat")
    FoodNutrient.FIBER -> tr("Chất xơ", "Fiber")
    FoodNutrient.SUGAR -> tr("Đường", "Sugar")
    FoodNutrient.SODIUM -> tr("Natri", "Sodium")
}

@Composable
internal fun portionLabel(portion: FoodPortion) = if (portion == FoodPortion.GRAMS) "g" else tr("khẩu phần", "servings")

@Composable
internal fun macroColors(): List<Color> {
    return listOf(Color(0xFF42B97A), Color(0xFFFFA82E), Color(0xFF9A79DB))
}

@Composable
internal fun IntakeRing(
    slices: List<Pair<Float, Color>>, description: String, modifier: Modifier = Modifier,
    track: Color = LocalProfilePalette.current.border,
    gradient: Brush? = null,
    thickness: androidx.compose.ui.unit.Dp = 13.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val sweeps = slices.mapIndexed { index, (share, _) ->
        animateFloatAsState(share.coerceIn(0f, 1f), tween(320), label = "nutritionSlice$index")
    }
    Box(modifier.semantics { contentDescription = description }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val stroke = thickness.toPx()
            val diameter = size.minDimension - stroke
            val origin = Offset((size.width - diameter) / 2, (size.height - diameter) / 2)
            val ringSize = Size(diameter, diameter)
            drawArc(track, 0f, 360f, false, origin, ringSize, style = Stroke(stroke))
            var start = -90f
            slices.forEachIndexed { index, (_, color) ->
                val sweep = 360f * sweeps[index].value
                val style = Stroke(stroke, cap = if (slices.size == 1) StrokeCap.Round else StrokeCap.Butt)
                if (sweep > 0f) {
                    if (gradient != null) drawArc(gradient, start, sweep, false, origin, ringSize, style = style)
                    else drawArc(color, start, sweep, false, origin, ringSize, style = style)
                }
                start += sweep
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, content = content)
    }
}

@Composable
internal fun NutritionMacroTiles(values: FoodNutrition, modifier: Modifier = Modifier, incomplete: Set<FoodNutrient> = emptySet()) {
    val colors = macroColors()
    val shares = if (macroNutrients.any { it in incomplete }) emptyMap() else values.macroMassShares()
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        macroNutrients.forEachIndexed { index, nutrient ->
            val value = values[nutrient]
            Surface(Modifier.weight(1f), color = LocalProfilePalette.current.card, shape = RoundedCornerShape(16.dp)) {
                Column(Modifier.padding(11.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(listOf("💪", "🌾", "💧")[index], style = MaterialTheme.typography.titleMedium)
                        Text(nutrientLabel(nutrient), style = MaterialTheme.typography.labelMedium)
                    }
                    val display = number(value)
                    Text(
                        if (value == null) display else "${if (nutrient in incomplete) "≥" else ""}$display g",
                        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold,
                    )
                    NutrientBar(shares[nutrient], colors[index])
                }
            }
        }
    }
}

@Composable
internal fun NutrientBar(fraction: Float?, color: Color, modifier: Modifier = Modifier) {
    if (fraction == null) return
    val fill by animateFloatAsState(fraction.coerceIn(0f, 1f), tween(280), label = "nutrientBar")
    Box(modifier.fillMaxWidth().height(6.dp).background(LocalProfilePalette.current.border, RoundedCornerShape(9.dp))) {
        if (fill > 0f) Box(Modifier.fillMaxWidth(fill).fillMaxHeight().background(color, RoundedCornerShape(9.dp)))
    }
}

@Composable
internal fun FoodPhoto(food: NutritionFood?, modifier: Modifier) {
    val palette = LocalProfilePalette.current
    val resource = food?.meal?.id?.let(::mealPhoto) ?: ingredientPhoto(food?.ingredient?.fdcId)
    Box(modifier.background(palette.tint), contentAlignment = Alignment.Center) {
        if (resource != null) MemberPhoto(resource, if (food?.meal != null) 800 else 640, Modifier.matchParentSize(), ContentScale.Crop)
        else Text(when (food?.group) {
            FoodGroup.MEAT_FISH -> "🐟"
            FoodGroup.EGGS_DAIRY -> "🥚"
            FoodGroup.VEGETABLES -> "🥬"
            FoodGroup.FRUIT -> "🍎"
            FoodGroup.GRAINS -> "🌾"
            FoodGroup.BEANS_NUTS -> "🫘"
            FoodGroup.PANTRY -> "🫙"
            else -> "🍽️"
        }, style = MaterialTheme.typography.titleLarge)
    }
}

internal fun ingredientPhoto(id: Int?): Int? = when (id) {
    168484 -> R.drawable.food_sweet_potato
    168878 -> R.drawable.food_rice
    168914 -> R.drawable.food_noodles
    169249 -> R.drawable.food_lettuce
    169251 -> R.drawable.food_mushroom
    169967 -> R.drawable.food_broccoli
    170440 -> R.drawable.food_potato
    170457 -> R.drawable.food_tomato
    170554 -> R.drawable.food_chia
    170567 -> R.drawable.food_almonds
    171284 -> R.drawable.food_yogurt
    171287 -> R.drawable.food_raw_egg
    171413 -> R.drawable.food_oil
    171477 -> R.drawable.food_chicken
    171688 -> R.drawable.food_apple
    172475 -> R.drawable.food_tofu
    172688 -> R.drawable.food_bread
    173424 -> R.drawable.food_egg
    173904 -> R.drawable.food_oats
    173944 -> R.drawable.food_banana
    175177 -> R.drawable.food_tilapia
    175194 -> R.drawable.food_beans
    else -> null
}
