package com.kgyms.app.ui.member.nutrition

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kgyms.app.ui.member.plan.PersonalCalendarIcon
import com.kgyms.app.data.model.*
import com.kgyms.app.data.repository.NutritionIntakeState
import com.kgyms.app.ui.member.profile.LocalProfilePalette
import com.kgyms.app.ui.member.profile.profileText as tr
import kotlin.math.abs

@Composable
internal fun NutritionDashboard(
    date: String,
    today: String,
    state: NutritionIntakeState,
    hasAccount: Boolean,
    planned: Map<MealSlot, String>,
    onDate: () -> Unit,
    onLibrary: (MealSlot?) -> Unit,
    onFood: (String, MealSlot?) -> Unit,
    onEntry: (String) -> Unit,
    onGoal: () -> Unit,
    onMenu: () -> Unit,
    onRetry: () -> Unit,
) {
    val p = LocalProfilePalette.current
    val day = remember(state.data, date) { state.data?.on(date).orEmpty() }
    val totals = remember(day) { intakeTotals(day) }
    val groups = remember(day) { day.groupBy { it.slot } }
    val featured = remember {
        listOfNotNull(NutritionFoodCatalog.find("meal:lu_chicken"), NutritionFoodCatalog.find("meal:bf_oats"),
            NutritionFoodCatalog.find("fdc:171477"), NutritionFoodCatalog.find("fdc:173944"))
    }
    Box(Modifier.fillMaxSize().background(p.background), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            Modifier.widthIn(max = 680.dp).fillMaxSize().statusBarsPadding().testTag("nutrition_dashboard"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(13.dp),
        ) {
            item("title") {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(tr("Dinh dưỡng", "Nutrition"), style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                        Surface(onClick = onDate, shape = CircleShape, border = BorderStroke(1.dp, p.border),
                            color = p.card, modifier = Modifier.testTag("nutrition_pick_date")) {
                            Row(Modifier.heightIn(min = 44.dp).padding(horizontal = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(PersonalCalendarIcon, tr("Chọn ngày", "Choose date"), Modifier.size(18.dp), p.accent)
                                Text(if (date == today) tr("Hôm nay", "Today") else PlanDates.display(date),
                                    style = MaterialTheme.typography.labelMedium, modifier = Modifier.testTag("nutrition_dashboard_date"))
                                Text("▾", color = p.accent)
                            }
                        }
                    }
                    Text(tr("Nhật ký và mục tiêu dinh dưỡng", "Food diary and nutrition goals"),
                        color = p.muted, style = MaterialTheme.typography.bodySmall)
                }
            }
            item("search") { NutritionSearchField(null, {}, { onLibrary(null) }) }
            if (state.data != null) {
                item("energy") {
                    Surface(shape = RoundedCornerShape(22.dp), color = p.card, shadowElevation = 2.dp,
                        border = BorderStroke(1.dp, p.border), modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy((-8).dp)) {
                            IntakeEnergyCard(totals, day.isEmpty(), state.data.energyGoal, onGoal)
                            Surface(shape = RoundedCornerShape(18.dp), color = p.card) {
                                Column(Modifier.fillMaxWidth().padding(horizontal = 3.dp, vertical = 5.dp)) {
                                    NutritionMacroTiles(totals.known, incomplete = totals.missing)
                                    if (totals.known.macroMassShares().isNotEmpty() && macroNutrients.none { it in totals.missing }) {
                                        Text(tr("Thanh chỉ số · tỷ lệ khối lượng ba macro", "Bars · share of total macro grams"),
                                            Modifier.padding(start = 10.dp, bottom = 3.dp),
                                            style = MaterialTheme.typography.labelSmall, color = p.muted)
                                    }
                                }
                            }
                        }
                    }
                }
                item("meal_tiles") {
                    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Text(tr("Ghi nhận bữa ăn", "Log a meal"), style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            MealSlot.entries.forEach { slot ->
                                MealQuickTile(slot, Modifier.weight(1f)) { onLibrary(slot) }
                            }
                        }
                    }
                }
                items(MealSlot.entries.filter { it in groups || it in planned }, key = { it.name }) { slot ->
                    val menuItem = planned[slot]?.let { NutritionFoodCatalog.find("meal:$it") }
                    DiaryMeal(slot, groups[slot].orEmpty(), menuItem, { food -> onFood(food, slot) }, onEntry)
                }
            } else item("status") {
                when {
                    !hasAccount -> Text(tr("Đăng nhập để lưu nhật ký ăn uống.", "Sign in to save a food diary."), color = p.muted)
                    state.failed -> Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(tr("Không đọc được nhật ký.", "Could not load the diary."), Modifier.weight(1f))
                        TextButton(onClick = onRetry) { Text(tr("Thử lại", "Retry")) }
                    }
                    else -> LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            }
            item("explore") {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(tr("Khám phá món ăn", "Explore food"), Modifier.weight(1f),
                            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
                        TextButton(onClick = { onLibrary(null) }) { Text(tr("Xem thêm ›", "See more ›")) }
                    }
                    BoxWithConstraints {
                        val tileWidth = (maxWidth - 9.dp) / 2
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            items(featured, key = { it.id }) { food ->
                                ExplorerFoodTile(food, Modifier.width(tileWidth)) { onFood(food.id, null) }
                            }
                        }
                    }
                }
            }
            item("menu") {
                Surface(onClick = onMenu, color = p.tint, shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth().testTag("nutrition_open_meal_plan")) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(PersonalCalendarIcon, null, Modifier.size(26.dp), tint = p.accent)
                        Column(Modifier.weight(1f)) {
                            Text(tr("Thực đơn của bạn", "Your meal plan"), fontWeight = FontWeight.SemiBold)
                            Text(tr("Lên kế hoạch và đổi món", "Plan meals and swap dishes"),
                                style = MaterialTheme.typography.bodySmall, color = p.muted)
                        }
                        Text("›", color = p.accent, style = MaterialTheme.typography.titleLarge)
                    }
                }
                if (state.data != null) Text(tr("Nhật ký lưu trên thiết bị này", "Diary saved on this device"),
                    Modifier.padding(top = 9.dp), style = MaterialTheme.typography.labelSmall, color = p.muted)
            }
        }
    }
}

@Composable
private fun MealQuickTile(slot: MealSlot, modifier: Modifier, onAdd: () -> Unit) {
    val p = LocalProfilePalette.current
    val symbol = when (slot) {
        MealSlot.BREAKFAST -> "🥗"
        MealSlot.LUNCH -> "🥣"
        MealSlot.DINNER -> "🍲"
        MealSlot.SNACK -> "🍎"
    }
    Surface(onClick = onAdd, shape = RoundedCornerShape(15.dp), color = p.card,
        border = BorderStroke(1.dp, p.border), shadowElevation = 1.dp,
        modifier = modifier.heightIn(min = 100.dp).testTag("nutrition_add_${slot.name}")) {
        Column(Modifier.padding(horizontal = 3.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)) {
            Text(symbol, style = MaterialTheme.typography.headlineSmall)
            Text(tr(slot.vi, slot.en), style = MaterialTheme.typography.labelSmall,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center, fontWeight = FontWeight.Bold)
            Box(Modifier.size(24.dp).background(p.tint, CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.Add, null, Modifier.size(16.dp), tint = p.accent)
            }
        }
    }
}

@Composable
private fun IntakeEnergyCard(totals: IntakeTotals, empty: Boolean, goal: Int?, onGoal: () -> Unit) {
    val kcal = totals.known[FoodNutrient.ENERGY]
    val progress = intakeGoalProgress(if (empty) 0.0 else totals.complete(FoodNutrient.ENERGY), goal)
    val macro = if (macroNutrients.any { it in totals.missing }) emptyMap() else totals.known.macroEnergyShares()
    val colors = macroColors()
    val slices = if (progress != null) listOf(progress.ratio to NutritionGold)
        else macroNutrients.mapIndexed { i, key -> (macro[key] ?: 0f) to colors[i] }
    val partial = FoodNutrient.ENERGY in totals.missing
    val count = number(if (empty) 0.0 else kcal, 0)
    val amount = if (partial && kcal != null) "≥$count" else count
    val percent = progress?.let { number(it.ratio.toDouble() * 100, 0) + "%" }
    val ringLabel = when {
        percent != null -> tr("Mục tiêu", "Goal")
        macro.isNotEmpty() -> tr("Tỷ lệ năng lượng từ macro", "Macro energy share")
        else -> tr("Chưa có dữ liệu", "No breakdown")
    }
    val gradient = Brush.linearGradient(listOf(Color(0xFF087D50), Color(0xFF066140), Color(0xFF389D4E)))
    val ringGradient = if (progress == null) null else Brush.sweepGradient(listOf(NutritionGold, NutritionOrange, NutritionGold))
    Box(Modifier.fillMaxWidth().background(gradient).testTag("nutrition_intake_energy")) {
        BotanicalPattern(Modifier.matchParentSize())
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 13.dp, top = 16.dp, bottom = 15.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(tr("Đã ghi nhận", "Logged intake"), color = Color.White, style = MaterialTheme.typography.labelLarge)
                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(amount, color = Color.White, style = MaterialTheme.typography.displaySmall,
                            fontWeight = FontWeight.ExtraBold, modifier = Modifier.testTag("nutrition_logged_kcal"))
                        Text("kcal", color = Color.White, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(bottom = 6.dp))
                    }
                    if (goal != null) Text("/ ${number(goal.toDouble(), 0)} kcal", color = Color(0xFFFFE69B),
                        style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    progress?.let {
                        val diff = number(abs(it.remainingKcal), 0)
                        Text((if (it.remainingKcal < 0) tr("Vượt ", "Over by ") else tr("Còn ", "Remaining ")) + "$diff kcal",
                            color = Color.White, style = MaterialTheme.typography.labelSmall)
                    }
                }
                IntakeRing(slices, ringLabel, Modifier.size(111.dp), track = Color(0xFFC9EFCF),
                    gradient = ringGradient, thickness = 13.dp) {
                    Text(percent ?: if (macro.isNotEmpty()) "P · C · F" else "—", color = Color.White,
                        style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
                    if (percent != null) Text(ringLabel, color = Color.White, style = MaterialTheme.typography.labelSmall)
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (partial || (percent == null && macro.isNotEmpty())) {
                    Text(if (partial) tr("Tổng chưa đủ dữ liệu", "Totals are incomplete") else ringLabel,
                        Modifier.weight(1f), color = Color.White, style = MaterialTheme.typography.labelSmall)
                }
                TextButton(onClick = onGoal, modifier = Modifier.testTag("nutrition_edit_goal"),
                    colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFFFFE69B)),
                    contentPadding = PaddingValues(horizontal = 0.dp)) {
                    Text(if (goal == null) tr("Đặt mục tiêu kcal", "Set kcal goal") else tr("Chỉnh mục tiêu", "Edit goal"))
                }
            }
        }
    }
}

@Composable
private fun DiaryMeal(
    slot: MealSlot,
    entries: List<NutritionIntakeEntry>,
    planned: NutritionFood?,
    onPlanned: (String) -> Unit,
    onEntry: (String) -> Unit,
) {
    val palette = LocalProfilePalette.current
    val label = tr(slot.vi, slot.en)
    val totals = remember(entries) { intakeTotals(entries) }
    val kcal = totals.known[FoodNutrient.ENERGY]
    Surface(color = palette.card, shape = RoundedCornerShape(17.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(slot.emoji, style = MaterialTheme.typography.titleMedium)
                Column(Modifier.weight(1f)) {
                    Text(label, fontWeight = FontWeight.SemiBold)
                    val displayed = number(kcal, 0)
                    Text(when {
                        entries.isEmpty() -> tr("Chưa ghi nhận", "Nothing logged")
                        kcal == null -> tr("Thiếu kcal", "Energy unavailable")
                        FoodNutrient.ENERGY in totals.missing -> "≥$displayed kcal"
                        else -> "$displayed kcal"
                    }, color = palette.muted, style = MaterialTheme.typography.bodySmall)
                }

            }
            planned?.let { food ->
                TextButton(onClick = { onPlanned(food.id) }) {
                    Text(tr("Từ thực đơn · ", "From meal plan · ") + tr(food.vi, food.en))
                }
            }
            entries.forEach { row ->
                val food = NutritionFoodCatalog.find(row.foodId)
                val labelPortion = portionLabel(row.portion)
                HorizontalDivider(color = palette.border)
                Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable { onEntry(row.id) }
                    .testTag("nutrition_entry_${row.id}").padding(vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FoodPhoto(food, Modifier.size(38.dp).clip(RoundedCornerShape(8.dp)))
                    Column(Modifier.weight(1f)) {
                        Text(tr(row.vi, row.en), style = MaterialTheme.typography.bodyMedium)
                        Text("${number(row.quantity)} $labelPortion", color = palette.muted, style = MaterialTheme.typography.bodySmall)
                    }
                    val energy = row.nutrition[FoodNutrient.ENERGY]
                    Text(if (energy == null) "—" else "${number(energy, 0)} kcal", style = MaterialTheme.typography.labelMedium)
                    Text("›", color = palette.accent)
                }
            }
        }
    }
}
