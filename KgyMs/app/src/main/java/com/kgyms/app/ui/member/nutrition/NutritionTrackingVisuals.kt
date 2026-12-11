package com.kgyms.app.ui.member.nutrition

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kgyms.app.R
import com.kgyms.app.data.model.*
import com.kgyms.app.ui.member.MemberContentPhoto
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
    FoodNutrient.SATURATED_FAT -> tr("Chất béo bão hòa", "Saturated fat")
    FoodNutrient.CHOLESTEROL -> "Cholesterol"
    FoodNutrient.CALCIUM -> tr("Canxi", "Calcium")
    FoodNutrient.POTASSIUM -> tr("Kali", "Potassium")
    FoodNutrient.IRON -> tr("Sắt", "Iron")
    FoodNutrient.MAGNESIUM -> tr("Magie", "Magnesium")
    FoodNutrient.VITAMIN_A -> "Vitamin A (RAE)"
    FoodNutrient.VITAMIN_C -> "Vitamin C"
    FoodNutrient.VITAMIN_D -> "Vitamin D"
    FoodNutrient.THIAMIN -> "Vitamin B1"
    FoodNutrient.RIBOFLAVIN -> "Vitamin B2"
    FoodNutrient.NIACIN -> "Vitamin B3"
    FoodNutrient.VITAMIN_B6 -> "Vitamin B6"
    FoodNutrient.FOLATE -> "Folate (DFE)"
    FoodNutrient.VITAMIN_B12 -> "Vitamin B12"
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
    thickness: Dp = 13.dp,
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
    val tiles: @Composable (Modifier) -> Unit = { tileModifier ->
        macroNutrients.forEachIndexed { index, nutrient ->
            val value = values[nutrient]
            val display = number(value)
            MacroTile(
                modifier = tileModifier,
                nutrient = nutrient,
                icon = when (nutrient) {
                    FoodNutrient.PROTEIN -> "💪"
                    FoodNutrient.CARB -> "🌾"
                    else -> "💧"
                },
                amount = if (value == null) display else "${if (nutrient in incomplete) "≥" else ""}$display g",
                share = shares[nutrient],
                accent = colors[index],
            )
        }
    }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        if (maxWidth < 252.dp || LocalDensity.current.fontScale >= 1.45f) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { tiles(Modifier.fillMaxWidth()) }
        } else {
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                tiles(Modifier.weight(1f).fillMaxHeight())
            }
        }
    }
}

@Composable
private fun MacroTile(modifier: Modifier, nutrient: FoodNutrient, icon: String, amount: String, share: Float?, accent: Color) {
    val p = LocalProfilePalette.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(17.dp),
        color = accent.copy(alpha = .09f).compositeOver(p.card),
        border = BorderStroke(1.dp, accent.copy(alpha = .42f).compositeOver(p.card)),
        shadowElevation = 1.dp,
    ) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(icon, Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.titleLarge)
            Text(nutrientLabel(nutrient), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            Text(amount, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
            NutrientBar(share, accent, thickness = 8.dp)
        }
    }
}

@Composable
internal fun NutrientBar(fraction: Float?, color: Color, modifier: Modifier = Modifier, thickness: Dp = 6.dp) {
    if (fraction == null) return
    val fill by animateFloatAsState(fraction.coerceIn(0f, 1f), tween(280), label = "nutrientBar")
    Box(modifier.fillMaxWidth().height(thickness).background(LocalProfilePalette.current.border, RoundedCornerShape(9.dp))) {
        if (fill > 0f) Box(Modifier.fillMaxWidth(fill).fillMaxHeight().background(color, RoundedCornerShape(9.dp)))
    }
}

@Composable
internal fun FoodPhoto(food: NutritionFood?, modifier: Modifier) {
    val palette = LocalProfilePalette.current
    val resource = food?.meal?.id?.let(::mealPhoto) ?: ingredientPhoto(food?.ingredient?.libraryId)
    Box(modifier.background(palette.tint), contentAlignment = Alignment.Center) {
        if (resource != null) MemberContentPhoto(food?.id, resource, 640, Modifier.matchParentSize())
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
    171478 -> R.drawable.food_fdc_171478
    168250 -> R.drawable.food_fdc_168250
    172170 -> R.drawable.food_fdc_172170
    168409 -> R.drawable.food_fdc_168409
    171265 -> R.drawable.food_fdc_171265
    174277 -> R.drawable.food_fdc_174277
    174258 -> R.drawable.food_fdc_174258
    172675 -> R.drawable.food_fdc_172675
    175168 -> R.drawable.food_fdc_175168
    175180 -> R.drawable.food_fdc_175180
    334194 -> R.drawable.food_fdc_334194
    330137 -> R.drawable.food_fdc_330137
    169704 -> R.drawable.food_fdc_169704
    169999 -> R.drawable.food_fdc_169999
    168449 -> R.drawable.food_fdc_168449
    2258586 -> R.drawable.food_fdc_2258586
    2685572 -> R.drawable.food_fdc_2685572
    1999633 -> R.drawable.food_fdc_1999633
    2710834 -> R.drawable.food_fdc_2710834
    169926 -> R.drawable.food_fdc_169926
    167765 -> R.drawable.food_fdc_167765
    2346398 -> R.drawable.food_fdc_2346398
    168411 -> R.drawable.food_fdc_168411
    173806 -> R.drawable.food_fdc_173806
    2515374 -> R.drawable.food_fdc_2515374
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
