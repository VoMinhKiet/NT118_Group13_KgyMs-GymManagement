package com.kgyms.app.ui.member.nutrition

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kgyms.app.ui.member.plan.PersonalCalendarIcon
import com.kgyms.app.data.model.*
import com.kgyms.app.data.repository.NutritionIntakeState
import com.kgyms.app.ui.member.profile.LocalProfileLanguage
import com.kgyms.app.ui.member.profile.LocalProfilePalette
import com.kgyms.app.ui.member.profile.profileText as tr
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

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
    val palette = LocalProfilePalette.current
    val en = LocalProfileLanguage.current == "en"
    val day = remember(state.data, date) { state.data?.on(date).orEmpty() }
    val totals = remember(day) { intakeTotals(day) }
    val groups = remember(day) { day.groupBy { it.slot } }
    val featured = remember {
        listOfNotNull(NutritionFoodCatalog.find("fdc:171477"), NutritionFoodCatalog.find("fdc:173944"),
            NutritionFoodCatalog.find("meal:lu_chicken"), NutritionFoodCatalog.find("meal:di_chicken"))
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            Modifier.widthIn(max = 680.dp).fillMaxSize().statusBarsPadding().testTag("nutrition_dashboard"),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item("title") {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(tr("Dinh dưỡng", "Nutrition"), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        val locale = if (en) Locale.ENGLISH else Locale.forLanguageTag("vi-VN")
                        val formatted = remember(date, locale) {
                            DateFormat.getDateInstance(DateFormat.FULL, locale).apply {
                                timeZone = TimeZone.getTimeZone("UTC")
                            }.format(Date(PlanDates.pickerMillis(date)))
                        }
                        Text(if (date == today) tr("Hôm nay · ", "Today · ") + formatted else formatted,
                            color = palette.muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("nutrition_dashboard_date"))
                    }
                    IconButton(onClick = onDate, modifier = Modifier.testTag("nutrition_pick_date")) {
                        Icon(PersonalCalendarIcon, tr("Chọn ngày", "Choose date"))
                    }
                }
            }
            item("search") {
                Surface(onClick = { onLibrary(null) }, modifier = Modifier.fillMaxWidth().testTag("nutrition_open_library"),
                    color = palette.card, shape = RoundedCornerShape(16.dp)) {
                    Row(Modifier.heightIn(min = 52.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("⌕", color = palette.accent, style = MaterialTheme.typography.titleLarge)
                        Text(tr("Tìm thực phẩm và món ăn", "Find food and dishes"), color = palette.muted)
                    }
                }
            }
            if (state.data != null) {
                item("energy") { IntakeEnergyCard(totals, day.isEmpty(), state.data.energyGoal, onGoal) }
                item("macros") { NutritionMacroTiles(totals.known, incomplete = totals.missing) }
                item("diary") {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(tr("Nhật ký ăn uống", "Food diary"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        if (day.isEmpty()) Text(tr("Chưa có món nào được ghi nhận.", "No food logged for this day."), color = palette.muted)
                        Text(tr("Lưu trên thiết bị này", "Saved on this device"), style = MaterialTheme.typography.labelSmall, color = palette.muted)
                    }
                }
                items(MealSlot.entries, key = { it.name }) { slot ->
                    val menuItem = planned[slot]?.let { NutritionFoodCatalog.find("meal:$it") }
                    DiaryMeal(slot, groups[slot].orEmpty(), menuItem, { onLibrary(slot) }, { food -> onFood(food, slot) }, onEntry)
                }
            } else item("status") {
                when {
                    !hasAccount -> Text(tr("Đăng nhập để lưu nhật ký ăn uống.", "Sign in to save a food diary."), color = palette.muted)
                    state.failed -> Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(tr("Không đọc được nhật ký.", "Could not load the diary."), Modifier.weight(1f))
                        TextButton(onClick = onRetry) { Text(tr("Thử lại", "Retry")) }
                    }
                    else -> LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            }
            item("explore") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(tr("Khám phá thực phẩm", "Explore foods"), Modifier.weight(1f),
                            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        TextButton(onClick = { onLibrary(null) }) { Text(tr("Xem tất cả", "View all")) }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(featured, key = { it.id }) { food ->
                            ExplorerFoodTile(food, Modifier.width(148.dp)) { onFood(food.id, null) }
                        }
                    }
                }
            }
            item("menu") {
                Surface(onClick = onMenu, color = palette.tint, shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth().testTag("nutrition_open_meal_plan")) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(PersonalCalendarIcon, null, Modifier.size(26.dp), tint = palette.accent)
                        Column(Modifier.weight(1f)) {
                            Text(tr("Thực đơn của bạn", "Your meal plan"), fontWeight = FontWeight.SemiBold)
                            Text(tr("Lên kế hoạch và đổi món", "Plan meals and swap dishes"), style = MaterialTheme.typography.bodySmall, color = palette.muted)
                        }
                        Text("›", color = palette.accent, style = MaterialTheme.typography.titleLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun IntakeEnergyCard(totals: IntakeTotals, empty: Boolean, goal: Int?, onGoal: () -> Unit) {
    val palette = LocalProfilePalette.current
    val kcal = totals.known[FoodNutrient.ENERGY]
    val progress = intakeGoalProgress(if (empty) 0.0 else totals.complete(FoodNutrient.ENERGY), goal)
    val macro = if (macroNutrients.any { it in totals.missing }) emptyMap() else totals.known.macroEnergyShares()
    val colors = macroColors()
    val slices = if (progress != null) listOf(progress.ratio to MaterialTheme.colorScheme.tertiary)
        else macroNutrients.mapIndexedNotNull { index, key -> macro[key]?.let { it to colors[index] } }
    val partial = FoodNutrient.ENERGY in totals.missing
    val count = number(if (empty) 0.0 else kcal, 0)
    val amount = if (partial && kcal != null) "≥$count" else count
    val percent = progress?.let { number(it.ratio.toDouble() * 100, 0) + "%" }
    val ringLabel = when {
        percent != null -> tr("Tiến độ mục tiêu", "Energy goal progress")
        macro.isNotEmpty() -> tr("Tỷ lệ năng lượng từ macro", "Energy share from macros")
        else -> tr("Chưa có tỷ lệ", "No breakdown yet")
    }
    Surface(color = palette.card, shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth().testTag("nutrition_intake_energy")) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(tr("Đã ghi nhận", "Logged intake"), color = palette.muted, style = MaterialTheme.typography.labelLarge)
                    Text("$amount kcal", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    goal?.let { Text(tr("Mục tiêu ", "Goal ") + number(it.toDouble(), 0) + " kcal", color = palette.muted) }
                    progress?.let {
                        val diff = number(kotlin.math.abs(it.remainingKcal), 0)
                        Text((if (it.remainingKcal < 0) tr("Vượt ", "Over by ") else tr("Còn ", "Remaining ")) + "$diff kcal",
                            style = MaterialTheme.typography.labelMedium)
                    }
                }
                IntakeRing(slices, ringLabel, Modifier.size(98.dp)) {
                    Text(percent ?: if (macro.isNotEmpty()) "P · C · F" else "—",
                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
            }
            if (partial) Text(tr("Một số món chưa có dữ liệu dinh dưỡng.", "Some items have missing nutrition data."),
                style = MaterialTheme.typography.bodySmall, color = palette.muted)
            if (percent == null && macro.isNotEmpty()) Text(ringLabel, color = palette.muted, style = MaterialTheme.typography.labelSmall)
            TextButton(onClick = onGoal, modifier = Modifier.testTag("nutrition_edit_goal"),
                contentPadding = PaddingValues(horizontal = 0.dp)) {
                Text(if (goal == null) tr("Đặt mục tiêu kcal", "Set kcal goal") else tr("Chỉnh mục tiêu", "Edit goal"))
            }
        }
    }
}

@Composable
private fun DiaryMeal(
    slot: MealSlot,
    entries: List<NutritionIntakeEntry>,
    planned: NutritionFood?,
    onAdd: () -> Unit,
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
                IconButton(onClick = onAdd, modifier = Modifier.testTag("nutrition_add_${slot.name}")) {
                    Text("+", color = palette.accent, style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier, fontWeight = FontWeight.Medium)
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
