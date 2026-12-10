package com.kgyms.app.ui.member.nutrition

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kgyms.app.ui.member.profile.LocalProfileLanguage
import com.kgyms.app.data.model.*
import com.kgyms.app.ui.member.fitnessGridColumns
import com.kgyms.app.ui.member.profile.LocalProfilePalette
import com.kgyms.app.ui.member.profile.profileText as tr
import com.kgyms.app.ui.member.workout.WorkoutHeader
import kotlin.math.roundToInt

@Composable
internal fun NutritionFoodLibrary(onBack: () -> Unit, onFood: (String) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var group by rememberSaveable { mutableStateOf<FoodGroup?>(null) }
    val results = remember(query, group) { NutritionFoodCatalog.search(query, group) }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 680.dp).fillMaxSize().statusBarsPadding().padding(horizontal = 18.dp)
            .testTag("nutrition_food_library"), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            WorkoutHeader(tr("Thư viện thực phẩm", "Food library"), onBack, "nutrition_library_back")
            OutlinedTextField(
                value = query, onValueChange = { query = it }, singleLine = true,
                label = { Text(tr("Tìm thực phẩm hoặc món ăn", "Search foods and dishes")) },
                modifier = Modifier.fillMaxWidth().testTag("nutrition_food_search"), shape = RoundedCornerShape(15.dp),
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                item { FilterChip(group == null, { group = null }, { Text(tr("Tất cả", "All")) }) }
                items(FoodGroup.entries, key = { it.name }) { entry ->
                    FilterChip(group == entry, { group = entry }, { Text(tr(entry.vi, entry.en)) },
                        modifier = Modifier.testTag("nutrition_group_${entry.name}"))
                }
            }
            if (results.isEmpty()) {
                Text(tr("Không tìm thấy thực phẩm.", "No foods found."), Modifier.padding(vertical = 20.dp),
                    color = LocalProfilePalette.current.muted)
            } else {
                LazyVerticalGrid(GridCells.Fixed(fitnessGridColumns()), Modifier.fillMaxWidth().weight(1f).testTag("nutrition_food_results"),
                    contentPadding = PaddingValues(top = 2.dp, bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(results, key = { it.id }) { food ->
                        ExplorerFoodTile(food, Modifier.fillMaxWidth()) { onFood(food.id) }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ExplorerFoodTile(food: NutritionFood, modifier: Modifier, onClick: () -> Unit) {
    val palette = LocalProfilePalette.current
    Surface(onClick = onClick, modifier = modifier.testTag("nutrition_food_${food.id}"),
        color = palette.card, shape = RoundedCornerShape(16.dp)) {
        Column {
            FoodPhoto(food, Modifier.fillMaxWidth().aspectRatio(1.55f))
            Column(Modifier.padding(horizontal = 10.dp, vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(tr(food.vi, food.en), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                val energy = food.reference[FoodNutrient.ENERGY]
                val unit = if (food.portion == FoodPortion.GRAMS) "100 g" else tr("khẩu phần", "serving")
                Text(if (energy == null) tr("Chưa có số liệu", "Nutrition unavailable") else "${number(energy, 0)} kcal / $unit",
                    color = palette.muted, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

internal fun portionLimit(portion: FoodPortion) = if (portion == FoodPortion.GRAMS) 2000.0 else 20.0

internal fun portionAmount(input: String, portion: FoodPortion): Double? =
    input.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it > 0 && it <= portionLimit(portion) }

@Composable
internal fun NutritionFoodDetails(
    food: NutritionFood,
    canLog: Boolean,
    onBack: () -> Unit,
    onAdd: (Double) -> Unit,
) {
    val palette = LocalProfilePalette.current
    val english = LocalProfileLanguage.current == "en"
    var input by rememberSaveable(food.id) { mutableStateOf(food.referenceQuantity.toInt().toString()) }
    var selectedMacro by rememberSaveable(food.id) { mutableStateOf<FoodNutrient?>(null) }
    val quantity = portionAmount(input, food.portion)
    val adjusted = remember(food, quantity) { quantity?.let(food::forQuantity) ?: FoodNutrition() }
    val colors = macroColors()
    val shares = remember(adjusted) { adjusted.macroEnergyShares() }
    val slices = macroNutrients.mapIndexedNotNull { i, nutrient -> shares[nutrient]?.let { it to colors[i] } }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 680.dp).fillMaxSize().statusBarsPadding().padding(horizontal = 18.dp)
            .testTag("nutrition_food_detail_${food.id}")) {
            WorkoutHeader(tr("Chi tiết thực phẩm", "Food details"), onBack, "nutrition_food_detail_back")
            Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(13.dp)) {
                FoodPhoto(food, Modifier.fillMaxWidth().aspectRatio(1.8f).clip(RoundedCornerShape(20.dp)))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(tr(food.vi, food.en), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(tr(food.group.vi, food.group.en), color = palette.muted, style = MaterialTheme.typography.bodyMedium)
                }
                Surface(color = palette.card, shape = RoundedCornerShape(18.dp)) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(tr("Khẩu phần", "Portion"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        PortionControls(food.portion, input) { input = it }
                    }
                }

                val energy = adjusted[FoodNutrient.ENERGY]
                if (food.reference.amounts.isEmpty()) {
                    Text(tr("Món này chưa có số liệu định lượng. Bạn vẫn có thể ghi món vào nhật ký.",
                        "This dish has no quantified nutrition. You can still log it."), color = palette.muted)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Text(tr("Dinh dưỡng theo khẩu phần", "Nutrition for selected portion"),
                            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            IntakeRing(slices, tr("Tỷ lệ năng lượng từ macro", "Energy share from macros"), Modifier.size(108.dp)) {
                                val selected = selectedMacro
                                val selectedShare = shares[selected]
                                Text(if (selectedShare == null) number(energy, 0) else "${number(selectedShare.toDouble() * 100, 0)}%",
                                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                Text(if (selectedShare != null && selected != null) nutrientLabel(selected) else "kcal",
                                    style = MaterialTheme.typography.labelSmall)
                            }
                            Column(Modifier.weight(1f)) {
                                Text(tr("Tỷ lệ năng lượng từ macro", "Energy share from macros"), color = palette.muted,
                                    style = MaterialTheme.typography.labelMedium)
                                macroNutrients.forEach { key ->
                                    val share = shares[key]
                                    val amount = adjusted[key]
                                    FilterChip(selected = selectedMacro == key, onClick = { selectedMacro = if (selectedMacro == key) null else key },
                                        enabled = share != null,
                                        label = { Text("${nutrientLabel(key)} · ${number(amount)} g") },
                                        modifier = Modifier.testTag("nutrition_macro_${key.name}"))
                                }
                            }
                        }
                    }
                }
                NutritionComparison(food, adjusted)
                val meal = food.meal
                if (meal != null) {
                    Text(tr("Công thức tham khảo", "Reference recipe"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    val recipe = meal.recipe
                    if (recipe != null) {
                        recipe.ingredients.forEach { ingredient ->
                            Text("${number(ingredient.grams / recipe.servings)} g · ${tr(ingredient.vi, ingredient.en)}")
                        }
                    } else {
                        Text(tr(meal.ingredientsVi, meal.ingredientsEn))
                    }
                    val steps = recipe?.let { if (english) it.stepsEn else it.stepsVi }
                        ?: meal.preparation?.let { if (english) it.stepsEn else it.stepsVi }
                    steps.orEmpty().forEachIndexed { index, step -> Text("${index + 1}. $step", style = MaterialTheme.typography.bodyMedium) }
                    if (recipe != null) Text(tr("Ước tính theo công thức mẫu.", "Estimate based on the reference recipe."),
                        color = palette.muted, style = MaterialTheme.typography.labelSmall)
                }
                food.ingredient?.let {
                    Text("USDA FoodData Central · ${it.fdcId}", color = palette.muted, style = MaterialTheme.typography.labelMedium)
                    Text(it.usdaDescription, color = palette.muted, style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.height(5.dp))
            }
            if (canLog) {
                Button(onClick = { quantity?.let(onAdd) }, enabled = quantity != null, shape = RoundedCornerShape(15.dp),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).heightIn(min = 50.dp).testTag("nutrition_food_add")) {
                    Text(tr("Thêm vào bữa ăn", "Add to meal"))
                }
            }
        }
    }
}

@Composable
internal fun PortionControls(portion: FoodPortion, input: String, onInput: (String) -> Unit) {
    val grams = portion == FoodPortion.GRAMS
    val value = portionAmount(input, portion)
    val sliderMax = if (grams) 500f else 4f
    val sliderMin = if (grams) 1f else .25f
    OutlinedTextField(value = input, onValueChange = { onInput(it.take(9)) },
        modifier = Modifier.fillMaxWidth().testTag("nutrition_portion_input"),
        singleLine = true, isError = input.isNotBlank() && value == null,
        label = { Text(portionLabel(portion)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
    Slider(value = (value?.toFloat() ?: sliderMin).coerceIn(sliderMin, sliderMax), onValueChange = {
        val newValue = if (grams) it.roundToInt().toString() else ((it * 4).roundToInt() / 4.0).toString()
        onInput(newValue)
    }, valueRange = sliderMin..sliderMax, modifier = Modifier.testTag("nutrition_portion_slider"))
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        val options = if (grams) listOf(100.0, 150.0, 200.0) else listOf(.5, 1.0, 2.0)
        options.forEach { amount ->
            val display = number(amount)
            FilterChip(value == amount, { onInput(if (grams) amount.toInt().toString() else amount.toString()) },
                { Text(if (grams) "$display g" else display) })
        }
    }
}

@Composable
private fun NutritionComparison(food: NutritionFood, adjusted: FoodNutrition) {
    val palette = LocalProfilePalette.current
    Surface(color = palette.card, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row {
                Text(tr("Chỉ số", "Nutrient"), Modifier.weight(1.1f), fontWeight = FontWeight.Bold)
                Text(if (food.portion == FoodPortion.GRAMS) "100 g" else tr("1 phần", "1 serving"),
                    Modifier.weight(.8f), style = MaterialTheme.typography.labelMedium)
                Text(tr("Đã chọn", "Selected"), Modifier.weight(.8f), style = MaterialTheme.typography.labelMedium)
            }
            FoodNutrient.entries.forEach { key ->
                val base = food.reference[key]
                val current = adjusted[key]
                HorizontalDivider(color = palette.border)
                Row {
                    Text(nutrientLabel(key), Modifier.weight(1.1f), style = MaterialTheme.typography.bodySmall)
                    Text(if (base == null) "—" else "${number(base)} ${key.unit}", Modifier.weight(.8f), style = MaterialTheme.typography.bodySmall)
                    Text(if (current == null) "—" else "${number(current)} ${key.unit}", Modifier.weight(.8f), style = MaterialTheme.typography.bodySmall)
                }
            }
            Text(tr("—  Chưa có dữ liệu", "—  Data unavailable"), color = palette.muted, style = MaterialTheme.typography.labelSmall)
        }
    }
}
