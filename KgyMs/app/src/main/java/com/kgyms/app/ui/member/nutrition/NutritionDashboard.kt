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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kgyms.app.ui.member.isMemberLightTheme
import com.kgyms.app.ui.member.plan.PersonalCalendarIcon
import com.kgyms.app.data.model.*
import com.kgyms.app.data.repository.NutritionIntakeState
import com.kgyms.app.ui.member.profile.LocalProfilePalette
import com.kgyms.app.ui.member.profile.profileText as tr
import kotlin.math.abs
import com.kgyms.app.ui.member.MemberTextButton as TextButton
import com.kgyms.app.ui.member.MemberIconButton as IconButton

@Composable
internal fun NutritionDashboard(
    date: String,
    today: String,
    state: NutritionIntakeState,
    hasAccount: Boolean,
    planned: Map<MealSlot, String>,
    onDate: () -> Unit,
    onLibrary: (MealSlot?) -> Unit,
    onFood: (String) -> Unit,
    onEntry: (String) -> Unit,
    onGoal: () -> Unit,
    onMenu: () -> Unit,
    onRetry: () -> Unit,
    plannedSaving: Set<PlannedMealIntake> = emptySet(),
    plannedFailed: Set<PlannedMealIntake> = emptySet(),
    onLogPlanned: (PlannedMealIntake) -> Unit,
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
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        IntakeEnergyCard(totals, day.isEmpty(), state.data.energyGoal, onGoal)
                        NutritionMacroTiles(totals.known, incomplete = totals.missing)
                        if (totals.known.macroMassShares().isNotEmpty() && macroNutrients.none { it in totals.missing }) {
                            Text(tr("Thanh chỉ số · tỷ lệ khối lượng ba macro", "Bars · share of total macro grams"),
                                Modifier.padding(horizontal = 3.dp),
                                style = MaterialTheme.typography.labelSmall, color = p.muted)
                        }
                    }
                }
                item("diary_heading") {
                    Column {
                        Text(tr("Nhật ký ăn uống", "Food diary"),
                            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
                        val notice = when {
                            state.sync in setOf(IntakeSyncStatus.Denied, IntakeSyncStatus.Invalid, IntakeSyncStatus.Error) ->
                                tr("Không thể đồng bộ nhật ký", "Couldn't sync food diary")
                            state.conflicts > 0 -> tr("Có thay đổi trùng · đã giữ bản khác trên thiết bị",
                                "Conflicting changes · other versions kept on this device")
                            else -> null
                        }
                        if (notice != null) {
                            if (state.sync in setOf(IntakeSyncStatus.Denied, IntakeSyncStatus.Invalid, IntakeSyncStatus.Error)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(notice, Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = p.muted)
                                    TextButton(onClick = onRetry) { Text(tr("Thử lại", "Retry")) }
                                }
                            } else Text(notice, style = MaterialTheme.typography.labelSmall, color = p.muted)
                        }
                    }
                }
                items(MealSlot.entries, key = { it.name }) { slot ->
                    val entries = groups[slot].orEmpty()
                    val source = planned[slot]?.let { PlannedMealIntake(date, slot, it) }
                        ?.takeUnless { meal -> entries.any(meal::matches) }
                    DiaryMeal(
                        slot = slot,
                        entries = entries,
                        planned = source?.let { NutritionFoodCatalog.find(it.foodId) },
                        loggingPlanned = source in plannedSaving,
                        plannedFailed = source in plannedFailed,
                        onAdd = { onLibrary(slot) },
                        onLogPlanned = { source?.let(onLogPlanned) },
                        onEntry = onEntry,
                    )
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
                                ExplorerFoodTile(food, Modifier.width(tileWidth)) { onFood(food.id) }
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
    val dark = !isMemberLightTheme()
    val gradient = Brush.linearGradient(
        if (dark) listOf(Color(0xFF4A2616), Color(0xFF6B3320), Color(0xFF3A1D10))
        else listOf(Color(0xFF097449), Color(0xFF065337), Color(0xFF24884A)),
    )
    val captionColor = if (dark) Color(0xFFFFE9DF) else Color(0xFFE0F4E6)
    val ringGradient = if (progress == null) null else Brush.sweepGradient(listOf(NutritionGold, NutritionOrange, NutritionGold))
    Surface(shape = RoundedCornerShape(24.dp), shadowElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().background(gradient).testTag("nutrition_intake_energy")) {
            BotanicalPattern(Modifier.matchParentSize())
            BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp)) {
                val stacked = maxWidth < 240.dp || LocalDensity.current.fontScale >= 1.45f
                val ringSize = if (stacked) minOf(maxWidth, 150.dp) else minOf(maxWidth * .52f, 158.dp)
                val drawRing: @Composable () -> Unit = {
                    IntakeRing(
                        slices, ringLabel, Modifier.size(ringSize),
                        track = if (dark) Color(0xFFFFD9C7) else Color(0xFFC5EAD2), gradient = ringGradient, thickness = 17.dp,
                    ) {
                        Text(percent ?: if (macro.isNotEmpty()) "P · C · F" else "—", color = Color.White,
                            style = if (percent == null) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.ExtraBold)
                        if (percent != null) {
                            Text(ringLabel, color = Color.White, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
                val figures: @Composable (Modifier) -> Unit = { modifier ->
                    EnergyFigures(amount, goal, progress, onGoal, captionColor, modifier)
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (stacked) {
                        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                            figures(Modifier.fillMaxWidth())
                            drawRing()
                        }
                    } else {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            figures(Modifier.weight(1f))
                            drawRing()
                        }
                    }
                    if (partial || (percent == null && macro.isNotEmpty())) {
                        Text(
                            if (partial) tr("Tổng chưa đủ dữ liệu", "Totals are incomplete") else ringLabel,
                            color = captionColor, style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EnergyFigures(
    amount: String,
    goal: Int?,
    progress: IntakeGoalProgress?,
    onGoal: () -> Unit,
    captionColor: Color,
    modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(tr("Đã ghi nhận · kcal", "Logged intake · kcal"), color = captionColor,
            style = MaterialTheme.typography.labelLarge)
        Text(amount, color = Color.White, style = MaterialTheme.typography.displaySmall,
            fontWeight = FontWeight.ExtraBold, modifier = Modifier.testTag("nutrition_logged_kcal"))
        TextButton(
            onClick = onGoal,
            modifier = Modifier.testTag("nutrition_edit_goal"),
            colors = ButtonDefaults.textButtonColors(containerColor = Color(0x24FFFFFF), contentColor = Color.White),
            contentPadding = PaddingValues(horizontal = 9.dp, vertical = 5.dp),
        ) {
            val goalLabel = if (goal == null) tr("Đặt mục tiêu", "Set a goal")
                else tr("Mục tiêu ", "Goal ") + number(goal.toDouble(), 0) + " kcal"
            Text(goalLabel, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        }
        if (progress != null) {
            val diff = number(abs(progress.remainingKcal), 0)
            Text(
                (if (progress.remainingKcal < 0) tr("Vượt ", "Over by ") else tr("Còn ", "Remaining ")) + "$diff kcal",
                color = Color(0xFFFFE69B), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun DiaryMeal(
    slot: MealSlot,
    entries: List<NutritionIntakeEntry>,
    planned: NutritionFood?,
    loggingPlanned: Boolean,
    plannedFailed: Boolean,
    onAdd: () -> Unit,
    onLogPlanned: () -> Unit,
    onEntry: (String) -> Unit,
) {
    val palette = LocalProfilePalette.current
    val label = tr(slot.vi, slot.en)
    val totals = remember(entries) { intakeTotals(entries) }
    val kcal = totals.known[FoodNutrient.ENERGY]
    val shownKcal = number(kcal, 0)
    val status = when {
        entries.isEmpty() -> tr("Chưa ghi nhận", "Nothing logged")
        kcal == null -> tr("Chưa có số liệu kcal", "Energy unavailable")
        FoodNutrient.ENERGY in totals.missing -> "≥$shownKcal kcal"
        else -> "$shownKcal kcal"
    }
    Surface(
        color = palette.card,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, palette.border),
        shadowElevation = 1.dp,
        modifier = Modifier.fillMaxWidth().testTag("nutrition_meal_${slot.name}"),
    ) {
        Column(Modifier.padding(horizontal = 13.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                Box(Modifier.size(44.dp).background(palette.tint, RoundedCornerShape(13.dp)), contentAlignment = Alignment.Center) {
                    Text(slot.emoji, Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.titleLarge)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(label, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(status, color = palette.muted, style = MaterialTheme.typography.bodySmall)
                }
                IconButton(onClick = onAdd, modifier = Modifier.testTag("nutrition_add_${slot.name}")) {
                    Box(Modifier.size(36.dp).background(palette.tint, CircleShape), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Add, tr("Thêm món · $label", "Add food · $label"),
                            Modifier.size(22.dp), tint = palette.accent)
                    }
                }
            }
            planned?.let { food ->
                PlannedMealCard(food, slot, loggingPlanned, plannedFailed, onLogPlanned)
            }
            entries.forEach { row ->
                HorizontalDivider(color = palette.border)
                LoggedFoodRow(row) { onEntry(row.id) }
            }
        }
    }
}

@Composable
private fun PlannedMealCard(food: NutritionFood, slot: MealSlot, logging: Boolean, failed: Boolean, onLog: () -> Unit) {
    val palette = LocalProfilePalette.current
    val energy = food.reference[FoodNutrient.ENERGY]
    Surface(
        color = palette.background, shape = RoundedCornerShape(13.dp),
        border = BorderStroke(1.dp, palette.border),
        modifier = Modifier.fillMaxWidth().testTag("nutrition_planned_${slot.name}"),
    ) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FoodPhoto(food, Modifier.size(width = 60.dp, height = 54.dp).clip(RoundedCornerShape(10.dp)))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(tr("Từ thực đơn", "From meal plan"), color = palette.accent, style = MaterialTheme.typography.labelMedium)
                    Text(tr(food.vi, food.en), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    val plannedEnergy = if (energy == null) tr("Chưa có kcal", "Energy unavailable")
                        else tr("${number(energy, 0)} kcal dự kiến", "${number(energy, 0)} kcal planned")
                    Text("1 ${portionLabel(food.portion)} · $plannedEnergy",
                        color = palette.muted, style = MaterialTheme.typography.bodySmall)
                }
            }
            if (failed) Text(tr("Chưa lưu được. Hãy thử lại.", "Could not save. Try again."),
                color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            FilledTonalButton(
                onClick = onLog, enabled = !logging,
                modifier = Modifier.align(Alignment.End).testTag("nutrition_log_planned_${slot.name}"),
            ) {
                Icon(Icons.Default.Add, null, Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (logging) tr("Đang ghi…", "Logging…") else tr("Ghi nhận", "Log meal"))
            }
        }
    }
}

@Composable
private fun LoggedFoodRow(row: NutritionIntakeEntry, onClick: () -> Unit) {
    val palette = LocalProfilePalette.current
    val food = NutritionFoodCatalog.find(row.foodId)
    val energy = row.nutrition[FoodNutrient.ENERGY]
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = onClick)
            .testTag("nutrition_entry_${row.id}").padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        FoodPhoto(food, Modifier.size(width = 52.dp, height = 46.dp).clip(RoundedCornerShape(11.dp)))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(tr(row.vi, row.en), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Text("${number(row.quantity)} ${portionLabel(row.portion)}",
                color = palette.muted, style = MaterialTheme.typography.bodySmall)
        }
        Text(if (energy == null) "—" else "${number(energy, 0)} kcal",
            color = palette.muted, style = MaterialTheme.typography.labelMedium)
        Text("›", color = palette.muted)
    }
}
