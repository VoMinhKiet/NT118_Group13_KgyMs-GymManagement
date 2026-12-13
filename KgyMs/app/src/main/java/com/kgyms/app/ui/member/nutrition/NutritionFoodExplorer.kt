package com.kgyms.app.ui.member.nutrition

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kgyms.app.ui.member.profile.LocalProfileLanguage
import com.kgyms.app.data.model.*
import com.kgyms.app.ui.member.profile.LocalProfilePalette
import com.kgyms.app.ui.member.profile.profileText as tr
import com.kgyms.app.ui.member.workout.WorkoutHeader
import kotlin.math.roundToInt
import com.kgyms.app.ui.member.MemberTextButton as TextButton
import com.kgyms.app.ui.member.MemberIconButton as IconButton

@Composable
internal fun NutritionFoodLibrary(onBack: () -> Unit, onFood: (String) -> Unit) {
    val p = LocalProfilePalette.current
    var query by rememberSaveable { mutableStateOf("") }
    var group by rememberSaveable { mutableStateOf<FoodGroup?>(null) }
    val defaultOrder = remember { listOf("fdc:171477", "fdc:175168", "fdc:173424", "fdc:169967", "fdc:173904") }
    val results = remember(query, group) {
        val matches = NutritionFoodCatalog.search(query, group)
        if (query.isNotBlank() || group != null) matches else {
            val promoted = defaultOrder.mapNotNull(NutritionFoodCatalog::find)
            promoted + matches.filter { it.id !in defaultOrder }
        }
    }
    Box(Modifier.fillMaxSize().background(p.background), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 680.dp).fillMaxSize().statusBarsPadding().padding(horizontal = 16.dp)
            .testTag("nutrition_food_library"), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            WorkoutHeader(tr("Thư viện thực phẩm", "Food library"), onBack, "nutrition_library_back")
            NutritionSearchField(query, { query = it }, {})
            LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                item { FoodGroupTile(null, group == null) { group = null } }
                val priority = listOf(FoodGroup.MEAT_FISH, FoodGroup.VEGETABLES, FoodGroup.FRUIT, FoodGroup.GRAINS)
                items(priority + FoodGroup.entries.filter { it !in priority }, key = { it.name }) { entry ->
                    FoodGroupTile(entry, group == entry) { group = entry }
                }
            }
            Text(if (query.isBlank() && group == null) tr("🔥  Khám phá thực phẩm", "🔥  Explore foods")
                else tr("Kết quả", "Results"), fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.titleLarge)
            if (results.isEmpty()) {
                Text(tr("Không tìm thấy thực phẩm.", "No foods found."),
                    Modifier.padding(vertical = 16.dp), color = p.muted)
            } else {
                LazyColumn(Modifier.fillMaxWidth().weight(1f).testTag("nutrition_food_results"),
                    contentPadding = PaddingValues(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(results, key = { it.id }) { food -> LibraryFoodRow(food) { onFood(food.id) } }
                }
            }
        }
    }
}

@Composable
private fun FoodGroupTile(group: FoodGroup?, active: Boolean, onSelect: () -> Unit) {
    val p = LocalProfilePalette.current
    val (symbol, label) = when (group) {
        null -> "▦" to tr("Tất cả", "All")
        FoodGroup.MEAT_FISH -> "🥩" to tr("Thịt & cá", "Meat & fish")
        FoodGroup.EGGS_DAIRY -> "🥚" to tr("Trứng & sữa", "Eggs & dairy")
        FoodGroup.VEGETABLES -> "🥬" to tr("Rau củ", "Vegetables")
        FoodGroup.FRUIT -> "🍊" to tr("Trái cây", "Fruit")
        FoodGroup.GRAINS -> "🌾" to tr("Ngũ cốc", "Grains")
        FoodGroup.BEANS_NUTS -> "🥜" to tr("Đậu & hạt", "Beans & nuts")
        FoodGroup.PANTRY -> "🫙" to tr("Gia vị & dầu", "Pantry")
        FoodGroup.DISHES -> "🍽️" to tr("Món ăn", "Dishes")
    }
    Surface(selected = active, onClick = onSelect, shape = RoundedCornerShape(13.dp),
        color = if (active) p.accent else p.card,
        contentColor = if (active) MaterialTheme.colorScheme.onPrimary else p.text,
        border = BorderStroke(1.dp, if (active) p.accent else p.border),
        modifier = Modifier.width(74.dp).heightIn(min = 67.dp).testTag("nutrition_group_${group?.name ?: "all"}")) {
        Column(Modifier.padding(horizontal = 3.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)) {
            Text(symbol, style = MaterialTheme.typography.titleLarge)
            Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}

@Composable
private fun LibraryFoodRow(food: NutritionFood, onOpen: () -> Unit) {
    val p = LocalProfilePalette.current
    val label = tr(food.vi, food.en)
    val energy = food.reference[FoodNutrient.ENERGY]
    val serving = if (food.portion == FoodPortion.GRAMS) "100 g" else tr("1 phần", "1 serving")
    Surface(color = p.card, shape = RoundedCornerShape(17.dp), border = BorderStroke(1.dp, p.border)) {
        Row(Modifier.fillMaxWidth().padding(5.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = onOpen)
                .testTag("nutrition_food_${food.id}"), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FoodPhoto(food, Modifier.size(width = 86.dp, height = 64.dp).clip(RoundedCornerShape(13.dp)))
                Column(Modifier.weight(1f).padding(vertical = 3.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(if (energy == null) "$serving · —" else "$serving · 🔥 ${number(energy, 0)} kcal",
                        color = p.muted, style = MaterialTheme.typography.bodySmall)
                }
            }
            IconButton(onClick = onOpen) {
                Box(Modifier.size(33.dp).background(p.tint, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Add, tr("Chọn khẩu phần", "Choose portion"), tint = p.accent, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
internal fun ExplorerFoodTile(food: NutritionFood, modifier: Modifier, onClick: () -> Unit) {
    val palette = LocalProfilePalette.current
    Surface(onClick = onClick, modifier = modifier.testTag("nutrition_food_${food.id}"),
        color = palette.tint, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, palette.border)) {
        Column {
            FoodPhoto(food, Modifier.fillMaxWidth().aspectRatio(1.55f))
            Column(Modifier.padding(horizontal = 10.dp, vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(tr(food.vi, food.en), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                val energy = food.reference[FoodNutrient.ENERGY]
                val unit = if (food.portion == FoodPortion.GRAMS) "100 g" else tr("khẩu phần", "serving")
                Text(if (energy == null) tr("Chưa có số liệu", "Nutrition unavailable") else "🔥 ${number(energy, 0)} kcal / $unit",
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
    saving: Boolean = false,
    saveFailed: Boolean = false,
    logDestination: String? = null,
    onAdd: (Double) -> Unit,
) {
    val p = LocalProfilePalette.current
    val english = LocalProfileLanguage.current == "en"
    var input by rememberSaveable(food.id) { mutableStateOf(food.referenceQuantity.toInt().toString()) }
    var expanded by rememberSaveable(food.id) { mutableStateOf(false) }
    var selectedMacro by rememberSaveable(food.id) { mutableStateOf<FoodNutrient?>(null) }
    val quantity = portionAmount(input, food.portion)
    val adjusted = remember(food, quantity) { quantity?.let(food::forQuantity) ?: FoodNutrition() }
    val energy = adjusted[FoodNutrient.ENERGY]
    val portion = if (quantity == null) "—" else "${number(quantity)} ${portionLabel(food.portion)}"

    Box(Modifier.fillMaxSize().background(p.background), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 680.dp).fillMaxSize().statusBarsPadding().padding(horizontal = 16.dp)
            .testTag("nutrition_food_detail_${food.id}")) {
            WorkoutHeader(tr("Chi tiết thực phẩm", "Food details"), onBack, "nutrition_food_detail_back")
            Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(11.dp)) {
                Box(Modifier.fillMaxWidth().aspectRatio(1.62f).clip(RoundedCornerShape(22.dp))) {
                    FoodPhoto(food, Modifier.matchParentSize())
                    BotanicalPattern(Modifier.matchParentSize(), strong = false)
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(tr(food.vi, food.en), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
                        Text(tr(food.group.vi, food.group.en), color = p.muted, style = MaterialTheme.typography.bodyMedium)
                    }
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Surface(color = p.tint, shape = CircleShape) {
                            Text(portion, Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        }
                        Text(if (energy == null) "— kcal" else "🔥 ${number(energy, 0)} kcal",
                            style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
                            modifier = Modifier.testTag("nutrition_detail_kcal"))
                    }
                }
                HorizontalDivider(color = p.border)
                Text(tr("Giá trị dinh dưỡng", "Nutrition facts"), style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold)
                NutrientRows(adjusted)
                Surface(color = p.tint, shape = RoundedCornerShape(17.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(tr("ⓘ  Thông tin nhanh", "ⓘ  At a glance"), fontWeight = FontWeight.Bold)
                        when {
                            food.reference.amounts.isEmpty() -> Text(tr("Món này chưa có số liệu định lượng.",
                                "This dish has no quantified nutrition."), style = MaterialTheme.typography.bodySmall)
                            food.ingredient != null -> Text("USDA FoodData Central · ${food.ingredient.fdcId}",
                                style = MaterialTheme.typography.bodySmall)
                            else -> Text(tr("Ước tính theo công thức mẫu.", "Estimated from the reference recipe."),
                                style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                Surface(color = p.card, shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, p.border)) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(tr("Chỉnh khẩu phần", "Adjust portion"), style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold)
                        PortionControls(food.portion, input) { input = it }
                    }
                }
                TextButton(onClick = { expanded = !expanded }, modifier = Modifier.testTag("nutrition_compare_toggle")) {
                    Text(if (expanded) tr("Thu gọn so sánh", "Hide comparison")
                        else tr("So sánh và xem biểu đồ", "Compare and view chart"))
                }
                if (expanded) {
                    val colors = macroColors()
                    val shares = remember(adjusted) { adjusted.macroEnergyShares() }
                    val slices = macroNutrients.mapIndexed { i, nutrient -> (shares[nutrient] ?: 0f) to colors[i] }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        IntakeRing(slices, tr("Tỷ lệ năng lượng từ macro", "Macro energy share"), Modifier.size(104.dp)) {
                            val value = shares[selectedMacro]
                            Text(if (value == null) number(energy, 0) else "${number(value.toDouble() * 100, 0)}%",
                                fontWeight = FontWeight.Bold)
                            if (value == null) Text("kcal", style = MaterialTheme.typography.labelSmall)
                        }
                        Column(Modifier.weight(1f)) {
                            Text(tr("Tỷ lệ năng lượng từ macro", "Energy share from macros"), style = MaterialTheme.typography.labelMedium)
                            macroNutrients.forEach { key ->
                                FilterChip(selectedMacro == key, { selectedMacro = if (selectedMacro == key) null else key },
                                    { Text(nutrientLabel(key)) }, enabled = key in shares,
                                    modifier = Modifier.testTag("nutrition_macro_${key.name}"))
                            }
                        }
                    }
                    NutritionComparison(food, adjusted)
                    food.ingredient?.let { IngredientSourceDetails(it) }
                }
                food.meal?.let { meal ->
                    Text(tr("Công thức tham khảo", "Reference recipe"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    val recipe = meal.recipe
                    if (recipe != null) {
                        recipe.ingredients.forEach { ingredient ->
                            Text("${number(ingredient.grams / recipe.servings)} g · ${tr(ingredient.vi, ingredient.en)}")
                        }
                    } else Text(tr(meal.ingredientsVi, meal.ingredientsEn))
                    val steps = recipe?.let { if (english) it.stepsEn else it.stepsVi }
                        ?: meal.preparation?.let { if (english) it.stepsEn else it.stepsVi }
                    steps.orEmpty().forEachIndexed { index, step -> Text("${index + 1}. $step", style = MaterialTheme.typography.bodyMedium) }
                }
                Spacer(Modifier.height(5.dp))
            }
            if (canLog) {
                if (logDestination != null) {
                    Text(logDestination, style = MaterialTheme.typography.labelMedium, color = p.muted,
                        modifier = Modifier.padding(top = 6.dp).testTag("nutrition_log_destination"))
                }
                if (saveFailed) Text(tr("Chưa lưu được. Hãy thử lại.", "Could not save. Try again."),
                    color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                val shape = RoundedCornerShape(16.dp)
                val ready = quantity != null && !saving
                val tint = if (ready) listOf(Color(0xFFFFBA63), NutritionOrange) else listOf(p.tint, p.tint)
                Button(onClick = { quantity?.let(onAdd) }, enabled = ready, shape = shape,
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent,
                        contentColor = Color(0xFF341900), disabledContainerColor = Color.Transparent, disabledContentColor = p.muted),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).heightIn(min = 52.dp)
                        .clip(shape).background(Brush.verticalGradient(tint)).testTag("nutrition_food_add")) {
                    Icon(Icons.Default.Add, null, Modifier.size(20.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(if (saving) tr("Đang lưu…", "Saving…") else tr("Thêm vào bữa ăn", "Add to meal"),
                        fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
}

@Composable
private fun NutrientRows(values: FoodNutrition) {
    val p = LocalProfilePalette.current
    val colors = macroColors()
    val shares = remember(values) { values.macroMassShares() }
    val rows = macroNutrients + listOf(FoodNutrient.FIBER, FoodNutrient.SUGAR, FoodNutrient.SODIUM)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        rows.forEachIndexed { i, nutrient ->
            val value = values[nutrient]
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                Box(Modifier.size(34.dp).background(p.tint, CircleShape), contentAlignment = Alignment.Center) {
                    Text(listOf("💪", "🌾", "💧", "🍃", "◈", "⋮")[i], style = MaterialTheme.typography.titleMedium)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(nutrientLabel(nutrient), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                    if (i < colors.size) NutrientBar(shares[nutrient], colors[i])
                }
                Text(if (value == null) "—" else "${number(value)} ${nutrient.unit}",
                    style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            }
        }
        if (shares.isNotEmpty()) Text(tr("Thanh chỉ số · tỷ lệ khối lượng ba macro", "Bars · share of total macro grams"),
            color = p.muted, style = MaterialTheme.typography.labelSmall)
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
            val summary = listOf(FoodNutrient.ENERGY, FoodNutrient.PROTEIN, FoodNutrient.CARB,
                FoodNutrient.FAT, FoodNutrient.FIBER, FoodNutrient.SUGAR, FoodNutrient.SODIUM)
            summary.forEach { nutrient ->
                NutrientComparisonRow(nutrient, food.reference[nutrient], adjusted[nutrient])
            }
            val supplemental = FoodNutrient.entries.filter { it !in summary && food.reference[it] != null }
            if (supplemental.isNotEmpty()) {
                Text(tr("Vi chất và chỉ số bổ sung", "Micronutrients and other values"),
                    Modifier.padding(top = 6.dp), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                supplemental.forEach { nutrient ->
                    NutrientComparisonRow(nutrient, food.reference[nutrient], adjusted[nutrient],
                        decimals = 3, modifier = Modifier.testTag("nutrition_supplement_${nutrient.name}"))
                }
            }
            Text(tr("—  Chưa có dữ liệu", "—  Data unavailable"), color = palette.muted, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun NutrientComparisonRow(
    nutrient: FoodNutrient,
    reference: Double?,
    selected: Double?,
    decimals: Int = 1,
    modifier: Modifier = Modifier,
) {
    HorizontalDivider(color = LocalProfilePalette.current.border)
    Row(modifier.fillMaxWidth()) {
        Text(nutrientLabel(nutrient), Modifier.weight(1.1f), style = MaterialTheme.typography.bodySmall)
        Text(if (reference == null) "—" else "${number(reference, decimals)} ${nutrient.unit}",
            Modifier.weight(.8f), style = MaterialTheme.typography.bodySmall)
        Text(if (selected == null) "—" else "${number(selected, decimals)} ${nutrient.unit}",
            Modifier.weight(.8f), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun IngredientSourceDetails(ingredient: NutritionIngredient) {
    val palette = LocalProfilePalette.current
    val uriHandler = LocalUriHandler.current
    val state = when (ingredient.state) {
        IngredientState.Raw -> tr("Sống / trước khi nấu", "Raw / before cooking")
        IngredientState.Cooked -> tr("Đã nấu chín", "Cooked")
        IngredientState.Dry -> tr("Khô / trước khi pha hoặc nấu", "Dry / before preparation")
        IngredientState.Prepared -> tr("Dạng dùng trực tiếp", "Ready-to-use form")
    }
    val dataset = when (ingredient.dataset) {
        UsdaDataset.Foundation -> "Foundation Foods"
        UsdaDataset.SrLegacy -> "SR Legacy"
    }
    Column(Modifier.padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text("${tr("Nguồn USDA", "USDA source")} · $dataset ${ingredient.dataset.release}",
            style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        Text(ingredient.usdaDescription, color = palette.muted, style = MaterialTheme.typography.bodySmall)
        Text("$state · ${tr("trên 100 g phần ăn được", "per 100 g edible portion")}",
            color = palette.muted, style = MaterialTheme.typography.bodySmall)
        TextButton(onClick = { uriHandler.openUri(ingredient.sourceUrl) },
            contentPadding = PaddingValues(horizontal = 0.dp)) {
            Text("FDC ${ingredient.fdcId} ↗")
        }
    }
}
