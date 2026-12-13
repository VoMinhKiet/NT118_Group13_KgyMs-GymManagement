@file:OptIn(ExperimentalMaterial3Api::class)

package com.kgyms.app.ui.member.nutrition

import com.kgyms.app.ui.member.MemberButton as Button
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kgyms.app.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.kgyms.app.data.model.*
import com.kgyms.app.data.repository.NutritionCalendarSave
import com.kgyms.app.ui.member.profile.LocalProfileLanguage
import com.kgyms.app.ui.member.profile.LocalProfilePalette
import com.kgyms.app.ui.member.profile.profileText as tr
import com.kgyms.app.ui.member.memberElevatedSurface
import com.kgyms.app.ui.member.workout.WorkoutHeader
import com.kgyms.app.ui.member.MemberContentPhoto
import com.kgyms.app.ui.member.fitnessColors
import com.kgyms.app.ui.member.fitnessGridColumns
import com.kgyms.app.ui.member.FitnessTone
import java.util.Locale
import com.kgyms.app.ui.member.MemberOutlinedButton as OutlinedButton
import com.kgyms.app.ui.member.MemberTextButton as TextButton
import com.kgyms.app.ui.member.MemberIconButton as IconButton

private data class MealWrite(val target: DatedMealTarget, val mealId: String?)
private const val MAX_PREVIEW_SERVINGS = 12

private data class NutritionColors(
    val accent: Color,
    val accentSoft: Color,
    val mint: Color,
)

@Composable
private fun nutritionColors(): NutritionColors {
    val p = LocalProfilePalette.current
    val tones = fitnessColors()
    return NutritionColors(
        accent = p.accent,
        accentSoft = p.tint,
        mint = tones.mint.surface,
    )
}

/** Drop-in Nutrition entry screen. Parent MemberShell supplies the existing bottom navigation. */
@Composable
internal fun NutritionScreen(uid: String?, onBack: () -> Unit, onHome: () -> Unit = onBack, initialDate: String? = null) {
    NutritionAppearance { NutritionContent(uid, onBack, onHome, initialDate) }
}

@Composable
internal fun NutritionRecipeScreen(mealId: String, onBack: () -> Unit, onOpenMenu: () -> Unit) {
    NutritionAppearance {
        val en = LocalProfileLanguage.current == "en"
        val palette = LocalProfilePalette.current
        val meal = NutritionMealCatalog.byId(mealId)
        Column(Modifier.fillMaxSize().background(palette.background).statusBarsPadding().testTag("nutrition_recipe_screen_$mealId")) {
            WorkoutHeader(if (en) "Recipe" else "Công thức", onBack, "nutrition_back")
            if (meal == null) {
                Text(if (en) "Recipe unavailable" else "Công thức không khả dụng", Modifier.padding(20.dp))
            } else {
                MealRecipeContent(
                    en = en, meal = meal, onBack = onBack, onPrimary = onOpenMenu,
                    primaryLabel = if (en) "Open meal plan" else "Mở thực đơn",
                    primaryTag = "nutrition_recipe_open_menu",
                    backLabel = if (en) "Back" else "Quay lại",
                )
            }
        }
    }
}

@Composable
private fun NutritionContent(uid: String?, onBack: () -> Unit, onHome: () -> Unit, initialDate: String?) {
    val en = LocalProfileLanguage.current == "en"
    val p = LocalProfilePalette.current
    val legacy = LocalNutritionRepository.current?.takeIf { it.uid == uid }
    val repository = LocalNutritionCalendar.current?.takeIf { it.uid == uid } ?: rememberNutritionCalendar(uid, legacy)
    val state = repository?.state?.collectAsState()?.value
    val legacyView = legacy?.view?.collectAsState()?.value
    val calendar = state?.data
    val scope = rememberCoroutineScope()
    val today by produceState(nutritionToday()) {
        while (true) {
            delay(30_000)
            value = nutritionToday()
        }
    }
    var selected by rememberSaveable(uid, initialDate) { mutableStateOf(initialDate ?: today) }
    DisposableEffect(repository, selected) {
        repository?.selectWeek(selected)
        onDispose { repository?.clearWeek(selected) }
    }
    val setupState = rememberSaveableStateHolder()
    var from by rememberSaveable(uid) { mutableStateOf(selected) }
    var to by rememberSaveable(uid) { mutableStateOf(selected) }
    var setupOpen by rememberSaveable(uid) { mutableStateOf(false) }
    var draft by remember(uid) { mutableStateOf<NutritionCalendarDraft?>(null) }
    var choosing by remember(uid, repository) { mutableStateOf<DatedMealTarget?>(null) }
    var openedRecipe by remember(uid, repository) { mutableStateOf<Pair<DatedMealTarget, NutritionMeal>?>(null) }
    var pendingMeal by remember(uid, repository) { mutableStateOf<MealWrite?>(null) }
    var failedMeal by remember(uid, repository) { mutableStateOf<MealWrite?>(null) }
    var showOverlap by remember(uid) { mutableStateOf(false) }
    var chooseManualSlot by remember(uid) { mutableStateOf(false) }
    var deleteRange by remember(uid) { mutableStateOf<Pair<String, String>?>(null) }
    var showConflict by remember(uid) { mutableStateOf(false) }
    var slotConflict by remember(uid) { mutableStateOf<DatedMealTarget?>(null) }
    var working by remember(uid) { mutableStateOf(false) }
    var error by remember(uid) { mutableStateOf(false) }

    fun exitStep() {
        if (working) return
        if (draft != null) {
            draft = null
            error = false
        } else if (setupOpen) {
            setupOpen = false
            error = false
        } else onBack()
    }
    androidx.activity.compose.BackHandler(enabled = setupOpen || draft != null || working) { exitStep() }

    if (repository == null || calendar == null) {
        Column(Modifier.fillMaxSize().background(p.background).statusBarsPadding().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            NutritionHeader(en, onBack)
            when {
                repository == null -> {
                    Text(tr("Đăng nhập để lên thực đơn cá nhân.", "Sign in to plan your meals."))
                    TextButton(onClick = onHome) { Text(tr("Về trang chủ", "Back to Home")) }
                }
                state?.failed == true -> {
                    Text(tr("Không đọc được thực đơn trên thiết bị.", "Could not load the saved calendar."), color = p.danger)
                    TextButton(onClick = {
                        scope.launch { repository.load(today, legacyView?.plan.takeUnless { legacyView?.cloudConflict != null }) }
                    }) { Text(tr("Thử lại", "Retry")) }
                }
                else -> LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        }
        return
    }

    fun openSetup() {
        setupState.removeState("settings")
        from = selected
        to = selected
        error = false
        setupOpen = true
    }
    fun openPicker(target: DatedMealTarget) {
        failedMeal = null
        openedRecipe = null
        choosing = target
    }
    val submitMeal: (MealWrite) -> Unit = submit@{ request ->
        if (pendingMeal != null) return@submit
        val preview = draft
        if (preview != null) {
            val id = request.mealId ?: return@submit
            draft = preview.change(request.target, id)
            choosing = null
            return@submit
        }
        val preferences = calendar.meals[request.target]?.setup
            ?: calendar.on(request.target.date).values.firstOrNull()?.setup ?: calendar.lastSetup ?: defaultMenuSetup
        pendingMeal = request
        failedMeal = null
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                val meal = request.mealId?.let { ScheduledMeal(it, preferences) }
                if (repository.edit(request.target, meal)) choosing = null
                else failedMeal = request
            } finally {
                pendingMeal = null
            }
        }
    }
    val saveDraft: (NutritionOverlapPolicy?) -> Unit = save@{ policy ->
        val preview = draft ?: return@save
        if (working) return@save
        working = true
        error = false
        scope.launch {
            try {
                when (repository.save(preview, policy)) {
                    NutritionCalendarSave.NeedsOverlapChoice -> showOverlap = true
                    NutritionCalendarSave.Failed -> error = true
                    NutritionCalendarSave.Saved -> {
                        selected = preview.from
                        draft = null
                        setupOpen = false
                        showOverlap = false
                    }
                }
            } finally {
                working = false
            }
        }
    }
    val shownDraft = draft
    when {
        shownDraft != null -> CalendarPreview(en, shownDraft, working, error && !showOverlap, ::exitStep,
            onSave = { saveDraft(null) }, onChange = ::openPicker)
        setupOpen -> setupState.SaveableStateProvider("settings") {
            NutritionSetupContent(calendar.on(selected).values.firstOrNull()?.setup ?: calendar.lastSetup,
            en, from, to, { from = it; if (to < it) to = it }, { to = it },
            onCancel = ::exitStep, busy = working, error = error,
            onPreview = { slots, preferences ->
                val start = from
                val end = to
                working = true
                error = false
                scope.launch {
                    try {
                        draft = withContext(kotlinx.coroutines.Dispatchers.Default) {
                            NutritionCalendarDraft.generate(start, end, slots, preferences)
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        error = true
                    } finally {
                        working = false
                    }
                }
            })
        }
        else -> {
            val day = calendar.on(selected)
            val dates = remember(selected) {
                val monday = nutritionWeekStart(selected)
                nutritionDateRange(monday, PlanDates.add(monday, 6, "UTC")).toList()
            }
            val plannedDays = remember(calendar, dates) { dates.filter { calendar.on(it).isNotEmpty() }.toSet() }
            val summary = remember(day) { summarizePlannedMeals(day.values.map { it.mealId }) }
            val mealAnchors = remember { MealSlot.entries.associateWith { BringIntoViewRequester() } }
            Column(Modifier.fillMaxSize().background(p.background).statusBarsPadding()
                .verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp).testTag("nutrition_hub"),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                NutritionHeader(en, onBack)
                if (state?.failed == true) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(tr("Chưa cập nhật được lịch đã lưu.", "Could not update the saved calendar."),
                            color = p.danger, modifier = Modifier.weight(1f))
                        TextButton(onClick = {
                            scope.launch { repository.load(today, legacyView?.plan.takeUnless { legacyView?.cloudConflict != null }) }
                        }) { Text(tr("Thử lại", "Retry")) }
                    }
                }
                if (legacy != null && legacyView != null &&
                    (!calendar.legacyImported || legacyView.pendingSync || legacyView.cloudConflict != null)) {
                    NutritionSyncBanner(en, legacyView, onRetry = { scope.launch { legacy.retry() } }, onConflict = { showConflict = true })
                }
                fun shiftWeek(delta: Int) { selected = PlanDates.add(selected, delta * 7, "UTC") }
                WeekToolbar(dates.first(), dates.last(), ::shiftWeek)
                DayPicker(en, dates.indexOf(selected), dates, today, plannedDays, ::shiftWeek) { selected = dates[it] }
                SelectedDayHeading(dateHeading(selected, today))
                if (state?.sync in setOf(IntakeSyncStatus.Error, IntakeSyncStatus.Denied, IntakeSyncStatus.Invalid)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(tr("Chưa đồng bộ được thực đơn. Dữ liệu trên máy vẫn an toàn.", "Could not sync the calendar. Your device copy is safe."),
                            color = p.danger, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = repository::retrySync) { Text(tr("Thử lại", "Retry")) }
                    }
                }
                calendar.sync?.conflicts?.keys?.filter { it.date == selected }?.forEach { target ->
                    TextButton(onClick = { error = false; slotConflict = target }) {
                        Text(tr("Xem thay đổi trùng · ${target.slot.vi}", "Review conflicting changes · ${target.slot.en}"))
                    }
                }
                if (day.isEmpty()) {
                    Surface(shape = RoundedCornerShape(18.dp), color = p.card, border = BorderStroke(1.dp, p.border),
                        modifier = Modifier.fillMaxWidth().testTag("nutrition_calendar_empty")) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(tr("Chưa có thực đơn", "No meals planned"), style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold)
                            Button(onClick = ::openSetup, modifier = Modifier.fillMaxWidth().testTag("nutrition_create_calendar")) {
                                Text(tr("Lên thực đơn", "Plan meals"))
                            }
                            TextButton(onClick = { chooseManualSlot = true }, modifier = Modifier.testTag("nutrition_manual_add")) {
                                Text(tr("Thêm món thủ công", "Add a meal manually"))
                            }
                        }
                    }
                } else {
                    DayNutritionCard(en, summary)
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MealSlot.entries.forEach { slot ->
                            val tone = mealTone(slot)
                            Surface(onClick = { scope.launch { mealAnchors.getValue(slot).bringIntoView() } },
                                color = tone.surface, contentColor = tone.ink, shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.heightIn(min = 48.dp).testTag("nutrition_jump_${slot.name.lowercase(Locale.ROOT)}")) {
                                Box(Modifier.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                                    Text(tr(slot.vi, slot.en), style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                    MealSlot.entries.forEach { slot ->
                        val target = DatedMealTarget(selected, slot)
                        val meal = day[slot]?.mealId?.let(NutritionMealCatalog::byId)
                        MealCard(en, slot, meal, onRecipe = { if (meal != null) openedRecipe = target to meal },
                            onChange = { openPicker(target) }, modifier = Modifier.bringIntoViewRequester(mealAnchors.getValue(slot)))
                    }
                    Button(onClick = ::openSetup, modifier = Modifier.fillMaxWidth().testTag("nutrition_create_calendar")) {
                        Text(tr("Lên thực đơn", "Plan meals"))
                    }
                }
                if (calendar.meals.isNotEmpty()) {
                    TextButton(onClick = { error = false; deleteRange = selected to selected },
                        modifier = Modifier.testTag("nutrition_delete_range")) {
                        Text(tr("Xóa thực đơn theo ngày", "Delete meals by date"), color = p.danger)
                    }
                }
                if (error && deleteRange == null) Text(tr("Chưa lưu được. Hãy thử lại.", "Could not save. Try again."), color = p.danger)
            }
        }
    }

    choosing?.let { target ->
        val selectedMeal = if (shownDraft != null) shownDraft.meals[target] else calendar.meals[target]
        val preferences = selectedMeal?.setup
            ?: calendar.on(target.date).values.firstOrNull()?.setup ?: calendar.lastSetup ?: defaultMenuSetup
        key(target) {
            MealChooser(en, target.slot, dateHeading(target.date, today), preferences, selectedMeal?.mealId,
                pendingId = pendingMeal?.mealId, failedId = failedMeal?.mealId, isSaving = pendingMeal != null,
                onRetry = failedMeal?.let { request -> { submitMeal(request) } },
                onDismiss = { if (pendingMeal == null) { choosing = null; failedMeal = null } },
                onChoose = { submitMeal(MealWrite(target, it)) },
                onRemove = if (shownDraft == null) ({ submitMeal(MealWrite(target, null)) }) else null)
        }
    }
    openedRecipe?.let { (target, meal) ->
        ModalBottomSheet(onDismissRequest = { openedRecipe = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = memberElevatedSurface(p.card), contentColor = p.text) {
            MealRecipeContent(en, meal, onBack = { openedRecipe = null }, onPrimary = { openPicker(target) },
                primaryLabel = tr("Đổi món", "Change meal"), backLabel = tr("Đóng", "Close"))
        }
    }
    if (chooseManualSlot) AlertDialog(
        onDismissRequest = { chooseManualSlot = false },
        title = { Text(tr("Thêm món · ${PlanDates.display(selected)}", "Add meal · ${PlanDates.display(selected)}")) },
        text = {
            Column {
                MealSlot.entries.forEach { slot ->
                    TextButton(onClick = {
                        chooseManualSlot = false
                        openPicker(DatedMealTarget(selected, slot))
                    }, modifier = Modifier.testTag("nutrition_manual_${slot.name}")) { Text(tr(slot.vi, slot.en)) }
                }
            }
        },
        confirmButton = { TextButton(onClick = { chooseManualSlot = false }) { Text(tr("Hủy", "Cancel")) } },
    )
    if (showOverlap) AlertDialog(
        onDismissRequest = { if (!working) showOverlap = false },
        title = { Text(tr("Có bữa đã lên lịch", "Some meals already exist")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(tr("Giữ món cũ hoặc thay các bữa trùng trong bản xem trước. Các bữa và ngày khác được giữ nguyên.",
                    "Keep existing meals or replace the overlapping slots. Other dates and meals are retained."))
                if (error) Text(tr("Chưa lưu được. Hãy thử lại.", "Could not save. Try again."), color = p.danger)
            }
        },
        confirmButton = {
            Column(horizontalAlignment = Alignment.End) {
                TextButton(onClick = { saveDraft(NutritionOverlapPolicy.KeepExisting) },
                    enabled = !working, modifier = Modifier.testTag("nutrition_overlap_keep")) { Text(tr("Giữ món cũ", "Keep existing")) }
                TextButton(onClick = { saveDraft(NutritionOverlapPolicy.ReplaceOverlaps) },
                    enabled = !working, modifier = Modifier.testTag("nutrition_overlap_replace")) { Text(tr("Thay món trùng", "Replace overlaps")) }
                TextButton(onClick = { showOverlap = false }, enabled = !working) { Text(tr("Hủy", "Cancel")) }
            }
        },
    )
    deleteRange?.let { range ->
        AlertDialog(
            onDismissRequest = { if (!working) deleteRange = null },
            title = { Text(tr("Xóa thực đơn trong khoảng này?", "Delete planned meals in this range?")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DateRangeFields(range.first, range.second, { deleteRange = it to maxOf(it, range.second) },
                        { deleteRange = range.first to it }, !working, "nutrition_delete")
                    Text(tr("Nhật ký đã ăn được giữ nguyên.", "Your food diary is retained."), style = MaterialTheme.typography.bodySmall)
                    if (state?.sync == IntakeSyncStatus.Offline) {
                        Text(tr("Ngoại tuyến: chỉ xóa các món có trên thiết bị.", "Offline: only meals available on this device will be removed."),
                            style = MaterialTheme.typography.bodySmall)
                    }
                    if (error) Text(tr("Chưa xóa được. Hãy thử lại.", "Could not delete. Try again."), color = p.danger)
                }
            },
            confirmButton = {
                TextButton(enabled = !working && range.first <= range.second,
                    modifier = Modifier.testTag("nutrition_delete_calendar_confirm"),
                    onClick = {
                        working = true
                        error = false
                        scope.launch {
                            try {
                                if (repository.delete(range.first, range.second)) deleteRange = null else error = true
                            } finally {
                                working = false
                            }
                        }
                    }) { Text(tr("Xác nhận xóa", "Confirm deletion"), color = p.danger) }
            },
            dismissButton = { TextButton(onClick = { deleteRange = null; error = false }, enabled = !working) { Text(tr("Hủy", "Cancel")) } },
        )
    }
    val cloud = legacyView?.cloudConflict
    val legacyPlan = legacyView?.plan
    if (showConflict && legacy != null && cloud != null && legacyPlan != null) NutritionConflictDialog(en, legacyPlan, cloud.plan,
        onDismiss = { showConflict = false },
        onResolve = { keepDevice ->
            scope.launch {
                try {
                    error = !legacy.resolveConflict(cloud, keepDevice)
                    if (!error) showConflict = false
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    error = true
                }
            }
        },
    )
    val target = slotConflict
    val changed = target?.let { calendar.sync?.conflicts?.get(it) }
    if (target != null && changed != null) {
        val confirmed = calendar.sync?.confirmed?.get(target)?.meal
        CalendarSlotConflictDialog(target, changed.meal, confirmed, working, error,
            onDismiss = { slotConflict = null; error = false },
            onResolve = { keepLocal ->
                working = true
                error = false
                scope.launch {
                    try {
                        if (repository.resolve(target, keepLocal)) slotConflict = null else error = true
                    } finally {
                        working = false
                    }
                }
            })
    }
}

@Composable
private fun CalendarSlotConflictDialog(target: DatedMealTarget, local: ScheduledMeal?, synced: ScheduledMeal?,
    busy: Boolean, error: Boolean, onDismiss: () -> Unit, onResolve: (Boolean) -> Unit) {
    @Composable fun label(meal: ScheduledMeal?): String =
        meal?.mealId?.let(NutritionMealCatalog::byId)?.let { tr(it.vi, it.en) } ?: tr("Xóa món", "Remove meal")
    AlertDialog(onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(tr("Chọn thay đổi cho ${target.slot.vi.lowercase(Locale.ROOT)}", "Choose the change for ${target.slot.en}")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(PlanDates.display(target.date))
                Text(tr("Bản của bạn · ${label(local)}", "Your change · ${label(local)}"))
                Text(tr("Bản đã đồng bộ · ${label(synced)}", "Synced change · ${label(synced)}"))
                if (error) Text(tr("Chưa lưu được lựa chọn.", "Could not save your choice."), color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            Column(horizontalAlignment = Alignment.End) {
                TextButton(onClick = { onResolve(true) }, enabled = !busy) { Text(tr("Dùng bản của tôi", "Use my change")) }
                TextButton(onClick = { onResolve(false) }, enabled = !busy) { Text(tr("Giữ bản đã đồng bộ", "Keep synced version")) }
                TextButton(onClick = onDismiss, enabled = !busy) { Text(tr("Để sau", "Decide later")) }
            }
        },
    )
}

private val defaultMenuSetup = NutritionSetup(NutritionGoal.MAINTAIN, NutritionActivity.MODERATE, NutritionDiet.REGULAR)

@Composable
private fun NutritionHeader(en: Boolean, onBack: () -> Unit) {
    WorkoutHeader(if (en) "My meal plan" else "Thực đơn của tôi", onBack, "nutrition_back")
}

@Composable
private fun Modifier.swipeMealWeek(shiftWeek: (Int) -> Unit): Modifier {
    val shift by rememberUpdatedState(shiftWeek)
    return pointerInput(Unit) {
        var distance = 0f
        detectHorizontalDragGestures(onDragStart = { distance = 0f }, onDragEnd = {
            if (distance >= 48.dp.toPx()) shift(-1)
            if (distance <= -48.dp.toPx()) shift(1)
        }) { change, delta -> change.consume(); distance += delta }
    }
}

@Composable
private fun WeekToolbar(first: String, last: String, onShift: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().testTag("nutrition_week_toolbar").swipeMealWeek(onShift), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { onShift(-1) }, modifier = Modifier.testTag("nutrition_previous_week")) {
            Icon(painterResource(R.drawable.home_icon_arrow), tr("Tuần trước", "Previous week"), Modifier.size(20.dp).rotate(180f))
        }
        Text("${PlanDates.display(first)} – ${PlanDates.display(last)}", Modifier.weight(1f).testTag("nutrition_week_range"),
            textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
        IconButton(onClick = { onShift(1) }, modifier = Modifier.testTag("nutrition_next_week")) {
            Icon(painterResource(R.drawable.home_icon_arrow), tr("Tuần sau", "Next week"), Modifier.size(20.dp))
        }
    }
}

@Composable
private fun SelectedDayHeading(title: String) {
    Text(title, style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold, modifier = Modifier.testTag("nutrition_selected_day"))
}

@Composable
private fun dateHeading(date: String, today: String): String =
    if (date == today) tr("Hôm nay", "Today") + " · ${PlanDates.display(date)}" else PlanDates.display(date)

@Composable
private fun DateRangeFields(from: String, to: String, setFrom: (String) -> Unit, setTo: (String) -> Unit,
    enabled: Boolean, tag: String) {
    var picking by rememberSaveable { mutableStateOf<String?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        listOf(Triple("from", tr("Từ ngày", "From"), from), Triple("to", tr("Đến ngày", "To"), to)).forEach { (key, label, value) ->
            OutlinedButton(onClick = { picking = key }, enabled = enabled,
                modifier = Modifier.fillMaxWidth().testTag("${tag}_$key")) {
                Text(label, Modifier.weight(1f))
                Text(PlanDates.display(value), fontWeight = FontWeight.SemiBold)
            }
        }
        if (to < from) Text(tr("Ngày kết thúc phải từ ngày bắt đầu trở đi.", "End date must be on or after the start date."),
            color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
    }
    picking?.let { field ->
        key(field) {
            val picker = rememberDatePickerState(initialSelectedDateMillis = PlanDates.pickerMillis(if (field == "from") from else to))
            DatePickerDialog(onDismissRequest = { picking = null },
                confirmButton = {
                    TextButton(onClick = {
                        picker.selectedDateMillis?.let(PlanDates::pickerDate)?.let(if (field == "from") setFrom else setTo)
                        picking = null
                    }, enabled = picker.selectedDateMillis != null, modifier = Modifier.testTag("${tag}_date_confirm")) {
                        Text(tr("Chọn ngày", "Choose date"))
                    }
                },
                dismissButton = { TextButton(onClick = { picking = null }) { Text(tr("Hủy", "Cancel")) } }) {
                DatePicker(picker, modifier = Modifier.testTag("${tag}_date_picker"))
            }
        }
    }
}

@Composable
private fun NutritionSetupContent(
    existing: NutritionSetup?, en: Boolean, from: String, to: String, setFrom: (String) -> Unit, setTo: (String) -> Unit,
    onCancel: () -> Unit, busy: Boolean, error: Boolean, onPreview: (Set<MealSlot>, NutritionSetup) -> Unit,
) {
    val p = LocalProfilePalette.current
    var goal by rememberSaveable { mutableStateOf(existing?.goal) }
    var activity by rememberSaveable { mutableStateOf(existing?.activity) }
    var diet by rememberSaveable { mutableStateOf(existing?.diet) }
    var slots by rememberSaveable { mutableStateOf(ArrayList(MealSlot.entries)) }
    Column(Modifier.fillMaxSize().background(p.background).statusBarsPadding()
        .verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp).testTag("nutrition_setup"),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        WorkoutHeader(tr("Lên thực đơn", "Plan meals"), onCancel, "nutrition_setup_back")
        DateRangeFields(from, to, setFrom, setTo, !busy, "nutrition_setup")
        Text(tr("Bữa cần lên lịch", "Meals to plan"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        MealSlot.entries.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { slot ->
                    FilterChip(slot in slots, {
                        slots = ArrayList(if (slot in slots) slots - slot else slots + slot)
                    }, { Text(tr(slot.vi, slot.en)) }, enabled = !busy,
                        modifier = Modifier.testTag("nutrition_setup_slot_${slot.name}"))
                }
            }
        }
        ChoiceGroup("01", tr("Mục tiêu của bạn", "What's your goal?"), goal, NutritionGoal.entries,
            { goalLabel(it, en) }, !busy, { goal = it })
        ChoiceGroup("02", tr("Mức độ vận động", "How active are you?"), activity, NutritionActivity.entries,
            { activityLabel(it, en) }, !busy, { activity = it })
        ChoiceGroup("03", tr("Chế độ ăn", "Your eating style"), diet, NutritionDiet.entries,
            { dietLabel(it, en) }, !busy, { diet = it })
        if (error) Text(tr("Chưa thể tạo bản xem trước. Hãy kiểm tra khoảng ngày.", "Could not create the preview. Check the dates."),
            color = p.danger)
        Button(onClick = {
            val g = goal
            val a = activity
            val d = diet
            if (g != null && a != null && d != null) onPreview(slots.toSet(), NutritionSetup(g, a, d))
        }, enabled = !busy && from <= to && slots.isNotEmpty() && goal != null && activity != null && diet != null,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("nutrition_save_setup")) {
            Text(if (busy) tr("Đang tạo…", "Preparing…") else tr("Xem trước thực đơn", "Preview meals"))
        }
    }
}

@Composable
private fun CalendarPreview(en: Boolean, draft: NutritionCalendarDraft, working: Boolean, error: Boolean,
    onBack: () -> Unit, onSave: () -> Unit, onChange: (DatedMealTarget) -> Unit) {
    val p = LocalProfilePalette.current
    val byDate = remember(draft) { draft.meals.entries.groupBy { it.key.date }.toList() }
    Column(Modifier.fillMaxSize().background(p.background).statusBarsPadding().padding(horizontal = 16.dp)
        .testTag("nutrition_calendar_preview")) {
        WorkoutHeader(tr("Xem trước thực đơn", "Preview meal plan"), onBack, "nutrition_preview_back")
        Text("${PlanDates.display(draft.from)} – ${PlanDates.display(draft.to)}", color = p.muted)
        LazyColumn(Modifier.weight(1f).testTag("nutrition_preview_list"),
            contentPadding = PaddingValues(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            byDate.forEach { (date, meals) ->
                item("day:$date") { Text(PlanDates.display(date), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
                items(meals, key = { "${it.key.date}:${it.key.slot}" }) { (target, item) ->
                    Box(Modifier.testTag("nutrition_preview_${target.date}_${target.slot.name}")) {
                        MealCard(en, target.slot, NutritionMealCatalog.byId(item.mealId), onRecipe = null,
                            onChange = { if (!working) onChange(target) })
                    }
                }
            }
        }
        if (error) Text(tr("Chưa lưu được. Hãy thử lại.", "Could not save. Try again."), color = p.danger)
        Button(onClick = onSave, enabled = !working && draft.meals.isNotEmpty(),
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).heightIn(min = 52.dp).testTag("nutrition_confirm_calendar")) {
            Text(if (working) tr("Đang lưu…", "Saving…") else tr("Lưu thực đơn", "Save meal plan"))
        }
    }
}

@Composable
private fun <T> ChoiceGroup(
    index: String,
    title: String,
    selected: T?,
    values: List<T>,
    label: (T) -> String,
    enabled: Boolean,
    onChange: (T) -> Unit,
) {
    val p = LocalProfilePalette.current
    val colors = nutritionColors()
    Surface(
        color = p.card,
        border = BorderStroke(1.dp, p.border),
        shape = RoundedCornerShape(22.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(11.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(shape = CircleShape, color = colors.accentSoft) {
                    Text(index, color = colors.accent, fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                }
                Text(title, color = p.text, fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.titleMedium)
            }
            values.forEach { item ->
                val active = item == selected
                Surface(
                    onClick = { onChange(item) },
                    enabled = enabled,
                    shape = RoundedCornerShape(16.dp),
                    color = if (active) colors.accentSoft else p.background,
                    border = BorderStroke(
                        if (active) 1.5.dp else 1.dp,
                        if (active) colors.accent else p.border,
                    ),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                ) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(
                            selected = active,
                            onClick = null,
                            colors = RadioButtonDefaults.colors(selectedColor = colors.accent),
                        )
                        Text(label(item), color = p.text,
                            style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

private fun goalLabel(value: NutritionGoal, en: Boolean): String = when (value) {
    NutritionGoal.FAT_LOSS -> if (en) "Fat loss" else "Giảm mỡ"
    NutritionGoal.MUSCLE_GAIN -> if (en) "Muscle gain" else "Tăng cơ"
    NutritionGoal.MAINTAIN -> if (en) "Maintain" else "Duy trì"
}

private fun activityLabel(value: NutritionActivity, en: Boolean): String = when (value) {
    NutritionActivity.LOW -> if (en) "Low" else "Ít"
    NutritionActivity.MODERATE -> if (en) "Moderate" else "Vừa"
    NutritionActivity.HIGH -> if (en) "High" else "Nhiều"
}

private fun dietLabel(value: NutritionDiet, en: Boolean): String = when (value) {
    NutritionDiet.REGULAR -> if (en) "Regular" else "Bình thường"
    NutritionDiet.VEGETARIAN -> if (en) "Vegetarian" else "Ăn chay"
}

@Composable
private fun DayPicker(
    en: Boolean,
    selectedDay: Int,
    dates: List<String>,
    today: String,
    plannedDays: Set<String>,
    onShift: (Int) -> Unit,
    onSelect: (Int) -> Unit,
) {
    val p = LocalProfilePalette.current
    val colors = nutritionColors()
    val labels = if (en) listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
        else listOf("T2", "T3", "T4", "T5", "T6", "T7", "CN")
    BoxWithConstraints(Modifier.fillMaxWidth().testTag("nutrition_day_picker")) {
        val gap = 4.dp
        val density = LocalDensity.current
        val minWidth = 42.dp * density.fontScale.coerceAtLeast(1f)
        val itemWidth = maxOf(minWidth, (maxWidth - gap * 6) / 7)
        val viewportWidth = with(density) { maxWidth.roundToPx() }
        val itemStep = with(density) { (itemWidth + gap).roundToPx() }
        val scroll = rememberScrollState()
        LaunchedEffect(selectedDay, viewportWidth, itemStep) {
            val start = selectedDay * itemStep
            val end = start + with(density) { itemWidth.roundToPx() }
            when {
                start < scroll.value -> scroll.scrollTo(start)
                end > scroll.value + viewportWidth -> scroll.scrollTo((end - viewportWidth).coerceAtLeast(0))
            }
        }
        val fits = itemWidth * 7 + gap * 6 <= maxWidth
        val gestures = if (fits) Modifier.swipeMealWeek(onShift) else Modifier.horizontalScroll(scroll)
        Row(Modifier.fillMaxWidth().then(gestures).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.Top) {
            dates.forEachIndexed { index, date ->
                val selected = index == selectedDay
                val isToday = date == today
                val hasPlan = date in plannedDays
                val dateText = PlanDates.display(date).take(5)
                val description = (if (en) {
                    "${labels[index]}, $dateText" + if (isToday) ", today" else ""
                } else {
                    "${labels[index]}, ngày $dateText" + if (isToday) ", hôm nay" else ""
                }) + if (hasPlan) tr(", có thực đơn", ", meals planned") else ""
                Column(
                    Modifier.width(itemWidth).heightIn(min = 68.dp)
                        .selectable(selected = selected, role = Role.Tab, onClick = { onSelect(index) })
                        .semantics { contentDescription = description }
                        .testTag("nutrition_day_$index"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Text(labels[index], color = if (selected) colors.accent else p.muted,
                        style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold,
                    )
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) MaterialTheme.colorScheme.primary else p.card,
                        border = if (selected && !isToday) null else BorderStroke(
                            if (isToday) 1.5.dp else 1.dp,
                            if (isToday && selected) MaterialTheme.colorScheme.onPrimary
                            else if (isToday) colors.accent else p.border,
                        ),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(dateText, Modifier.padding(horizontal = 3.dp, vertical = 7.dp),
                                color = if (selected) MaterialTheme.colorScheme.onPrimary else p.text,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (selected || isToday) FontWeight.Bold else FontWeight.Medium,
                                textAlign = TextAlign.Center)
                        }
                    }
                    Box(Modifier.size(4.dp).background(
                        if (hasPlan) colors.accent else Color.Transparent,
                        CircleShape,
                    ))
                }
            }
        }
    }
}

@Composable
private fun MealCard(
    en: Boolean,
    slot: MealSlot,
    meal: NutritionMeal?,
    onRecipe: (() -> Unit)?,
    onChange: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = LocalProfilePalette.current
    val colors = nutritionColors()
    val tag = slot.name.lowercase(Locale.ROOT)
    Surface(shape = RoundedCornerShape(18.dp), color = p.card, contentColor = p.text,
        border = BorderStroke(1.dp, p.border), modifier = modifier.fillMaxWidth().testTag("nutrition_meal_$tag")) {
        Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 4.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                val recipeLabel = if (en) "View recipe" else "Xem công thức"
                MealThumbnail(meal, slot, Modifier.size(68.dp).then(
                    if (meal != null && onRecipe != null) Modifier.clickable(onClickLabel = recipeLabel, onClick = onRecipe) else Modifier,
                ))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    MealTypeChip(if (en) slot.en else slot.vi, slot)
                    val name = if (en) meal?.en ?: "No meal selected" else meal?.vi ?: "Chưa chọn món"
                    Text(name, Modifier.testTag("nutrition_meal_name_$tag"),
                        color = if (meal == null) p.muted else p.text,
                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    meal?.nutritionPerServing?.let { nutrients ->
                        Text("≈ ${number(nutrients.kcal, 0, en)} kcal / " + if (en) "serving" else "phần",
                            color = p.muted, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                if (meal != null && onRecipe != null) {
                    TextButton(onClick = onRecipe, modifier = Modifier.weight(1f).testTag("nutrition_recipe_$tag"),
                        contentPadding = PaddingValues(horizontal = 4.dp)) {
                        Text(if (en) "View recipe" else "Xem công thức", color = colors.accent)
                    }
                }
                TextButton(onClick = onChange, modifier = Modifier.weight(1f).testTag("nutrition_change_$tag"),
                    contentPadding = PaddingValues(horizontal = 4.dp)) {
                    Text(if (meal == null) {
                        if (en) "Choose meal" else "Chọn món"
                    } else if (en) "Change meal" else "Đổi món",
                        fontWeight = FontWeight.SemiBold, color = colors.accent)
                }
            }
        }
    }
}

@Composable
private fun MealTypeChip(text: String, slot: MealSlot) {
    val tone = mealTone(slot)
    Surface(
        shape = RoundedCornerShape(9.dp),
        color = tone.surface,
    ) {
        Text(text, modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            color = tone.ink,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun mealTone(slot: MealSlot): FitnessTone {
    val tones = fitnessColors()
    return when (slot) {
        MealSlot.BREAKFAST -> tones.peach
        MealSlot.LUNCH -> tones.mint
        MealSlot.DINNER -> tones.accent
        MealSlot.SNACK -> tones.sky
    }
}

@Composable
private fun MealThumbnail(
    meal: NutritionMeal?,
    slot: MealSlot,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
) {
    val tone = mealTone(slot)
    val photo = mealPhoto(meal?.id)
    if (photo != null) {
        MemberContentPhoto(
            id = meal?.let { "meal:${it.id}" },
            bundled = photo,
            modifier = modifier.clip(RoundedCornerShape(18.dp)).background(tone.surface),
            scale = contentScale,
        )
    } else {
        Surface(
            modifier = modifier,
            shape = RoundedCornerShape(18.dp),
            color = tone.surface,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(meal?.symbol ?: slot.emoji, Modifier.clearAndSetSemantics {}, fontSize = 27.sp)
            }
        }
    }
}

@Composable
private fun MealChooser(
    en: Boolean,
    slot: MealSlot,
    day: String,
    setup: NutritionSetup,
    selectedId: String?,
    pendingId: String?,
    failedId: String?,
    isSaving: Boolean,
    onRetry: (() -> Unit)?,
    onDismiss: () -> Unit,
    onChoose: (String) -> Unit,
    onRemove: (() -> Unit)?,
) {
    val p = LocalProfilePalette.current
    val colors = nutritionColors()
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(NutritionMealFilter.All) }
    var preview by remember { mutableStateOf<NutritionMeal?>(null) }
    var confirmRemove by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val focusManager = LocalFocusManager.current
    fun updateSearch(value: String, selection: NutritionMealFilter = filter) {
        query = value
        filter = selection
        listState.requestScrollToItem(0)
    }
    val selectMeal: (String) -> Unit = { mealId ->
        focusManager.clearFocus()
        onChoose(mealId)
    }
    val options = remember(slot, setup, query, filter) { NutritionMealCatalog.search(slot, setup, query, filter) }
    val gridColumns = fitnessGridColumns()
    val selectedNutrition = selectedId?.let(NutritionMealCatalog::byId)?.nutritionPerServing
    ModalBottomSheet(
        onDismissRequest = { if (!isSaving) onDismiss() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        sheetGesturesEnabled = !isSaving,
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = !isSaving),
        containerColor = memberElevatedSurface(p.card),
        contentColor = p.text,
        modifier = Modifier.testTag("nutrition_meal_chooser"),
    ) {
        val recipe = preview
        if (recipe != null) {
            MealRecipeContent(
                en = en, meal = recipe,
                onBack = { preview = null },
                primaryLabel = if (en) "Choose meal" else "Chọn món này",
                onPrimary = { selectMeal(recipe.id) },
                backLabel = if (en) "Back to meals" else "Quay lại",
                isSaving = isSaving, onRetry = onRetry,
                comparison = selectedNutrition?.takeIf { selectedId != recipe.id }?.let { current ->
                    recipe.nutritionPerServing?.let { next -> next.kcal - current.kcal }
                },
            )
        } else {
            Column(Modifier.fillMaxWidth().fillMaxHeight(.91f).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(if (en) "Choose a meal · ${slot.en}" else "Chọn món · ${slot.vi}",
                            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(day, color = p.muted, style = MaterialTheme.typography.bodyMedium)
                    }
                    TextButton(onClick = onDismiss, enabled = !isSaving) { Text(if (en) "Close" else "Đóng") }
                }
                MealWriteNotice(en, isSaving, onRetry)
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxWidth().weight(1f).testTag("nutrition_meal_options"),
                    contentPadding = PaddingValues(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    stickyHeader {
                        Box(Modifier.fillMaxWidth().background(p.card).padding(bottom = 4.dp)) {
                            OutlinedTextField(
                                value = query, onValueChange = { updateSearch(it) }, singleLine = true,
                                enabled = !isSaving,
                                label = { Text(if (en) "Search meals" else "Tìm món ăn") },
                                trailingIcon = if (query.isNotEmpty()) ({
                                    IconButton(onClick = { updateSearch("") }, enabled = !isSaving,
                                        modifier = Modifier.testTag("nutrition_clear_search")
                                            .semantics { contentDescription = if (en) "Clear search" else "Xóa từ khóa" }) {
                                        Text("×", fontSize = 22.sp)
                                    }
                                }) else null,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                                modifier = Modifier.fillMaxWidth().testTag("nutrition_meal_search"),
                                shape = RoundedCornerShape(16.dp),
                            )
                        }
                    }
                    item {
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            NutritionMealFilter.entries.forEach { option ->
                                FilterChip(selected = filter == option, onClick = { updateSearch(query, option) },
                                    enabled = !isSaving,
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("nutrition_filter_${option.name}"),
                                    label = { Text(mealFilterLabel(option, en)) })
                            }
                        }
                    }
                    if (selectedId != null) item {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            val selected = NutritionMealCatalog.byId(selectedId)
                            val name = if (en) selected?.en else selected?.vi
                            Text((if (en) "Selected: " else "Đang chọn: ") + name.orEmpty(),
                                Modifier.weight(1f).testTag("nutrition_selected_meal"),
                                color = colors.accent, style = MaterialTheme.typography.bodySmall)
                            if (onRemove != null) TextButton(onClick = { confirmRemove = true }, enabled = !isSaving,
                                modifier = Modifier.testTag("nutrition_remove_meal")) {
                                Text(if (en) "Remove meal" else "Bỏ món", color = p.danger)
                            }
                        }
                    }
                    if (options.isEmpty()) item {
                        Column(Modifier.fillMaxWidth().padding(vertical = 14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(if (en) "No matching meals." else "Không có món phù hợp.",
                                Modifier.testTag("nutrition_no_matching_meals"), color = p.muted,
                                textAlign = TextAlign.Center)
                            if (query.isNotBlank() || filter != NutritionMealFilter.All) {
                                TextButton(onClick = { updateSearch("", NutritionMealFilter.All) }, enabled = !isSaving,
                                    modifier = Modifier.testTag("nutrition_reset_search")) {
                                    Text(if (en) "Clear search and filters" else "Xóa từ khóa và bộ lọc")
                                }
                            }
                        }
                    }
                    items(options.chunked(gridColumns), key = { "meals:${it.first().id}" }) { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { meal ->
                                MealOptionTile(
                                    en, meal, chosen = meal.id == selectedId, enabled = !isSaving,
                                    saving = meal.id == pendingId,
                                    failed = meal.id == failedId,
                                    modifier = Modifier.weight(1f),
                                    onChoose = { selectMeal(meal.id) },
                                    onPreview = { focusManager.clearFocus(); preview = meal },
                                )
                            }
                            repeat(gridColumns - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
    }
    if (confirmRemove) AlertDialog(
        onDismissRequest = { confirmRemove = false },
        title = { Text(if (en) "Remove this meal?" else "Bỏ món này?") },
        confirmButton = { TextButton(onClick = {
            confirmRemove = false
            onRemove?.invoke()
        }, modifier = Modifier.testTag("nutrition_confirm_remove")) {
            Text(if (en) "Remove" else "Bỏ món", color = p.danger)
        } },
        dismissButton = { TextButton(onClick = { confirmRemove = false }) {
            Text(if (en) "Cancel" else "Hủy", color = colors.accent)
        } },
    )
}

@Composable
private fun MealOptionTile(en: Boolean, meal: NutritionMeal, chosen: Boolean, enabled: Boolean, saving: Boolean, failed: Boolean,
    modifier: Modifier, onChoose: () -> Unit, onPreview: () -> Unit) {
    val palette = LocalProfilePalette.current
    val tone = mealTone(meal.slot)
    Surface(modifier, shape = RoundedCornerShape(16.dp),
        color = if (chosen) tone.surface else palette.background,
        border = BorderStroke(if (chosen) 2.dp else 1.dp, if (chosen) tone.ink else palette.border),
    ) {
        Column(Modifier.padding(8.dp)) {
            Column(
                Modifier.fillMaxWidth().testTag("nutrition_choice_${meal.id}")
                    .clickable(enabled = enabled, role = Role.Button, onClick = onChoose),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                MealThumbnail(meal, meal.slot, Modifier.fillMaxWidth().height(94.dp))
                Text(if (en) meal.en else meal.vi, style = MaterialTheme.typography.titleSmall, color = palette.text)
                meal.nutritionPerServing?.let {
                    Text("≈ ${number(it.kcal, 0, en)} kcal", style = MaterialTheme.typography.labelMedium, color = tone.ink)
                }
                val status = when {
                    saving -> if (en) "Saving…" else "Đang lưu…"
                    failed -> if (en) "Could not save" else "Chưa lưu được"
                    chosen -> if (en) "✓ Current meal" else "✓ Món hiện tại"
                    else -> null
                }
                if (status != null) Text(status, color = if (failed) palette.danger else tone.ink, style = MaterialTheme.typography.labelMedium)
            }
            TextButton(onClick = onPreview, enabled = enabled,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("nutrition_preview_${meal.id}"),
                contentPadding = PaddingValues(horizontal = 4.dp),
            ) {
                Text(if (en) "View recipe" else "Xem công thức", textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun MealWriteNotice(en: Boolean, isSaving: Boolean, onRetry: (() -> Unit)?) {
    val palette = LocalProfilePalette.current
    when {
        isSaving -> {
            LinearProgressIndicator(Modifier.fillMaxWidth().testTag("nutrition_meal_saving"))
            Text(if (en) "Saving…" else "Đang lưu…",
                style = MaterialTheme.typography.bodySmall, color = palette.muted)
        }
        onRetry != null -> {
            Row(Modifier.fillMaxWidth().testTag("nutrition_meal_save_error"), verticalAlignment = Alignment.CenterVertically) {
                Text(if (en) "Could not save the meal on this device." else "Không lưu được món trên thiết bị.",
                    Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = palette.danger)
                TextButton(onClick = onRetry, modifier = Modifier.testTag("nutrition_meal_save_retry")) {
                    Text(if (en) "Retry" else "Thử lại")
                }
            }
        }
    }
}

private fun mealFilterLabel(filter: NutritionMealFilter, en: Boolean): String = when (filter) {
    NutritionMealFilter.All -> if (en) "All" else "Tất cả"
    NutritionMealFilter.Vegetarian -> if (en) "Vegetarian" else "Ăn chay"
    NutritionMealFilter.Protein -> if (en) "High protein" else "Giàu đạm"
    NutritionMealFilter.Light -> if (en) "Light meals" else "Món nhẹ"
}

@Composable
private fun MealRecipeContent(
    en: Boolean,
    meal: NutritionMeal,
    onBack: () -> Unit,
    primaryLabel: String,
    onPrimary: () -> Unit,
    backLabel: String,
    isSaving: Boolean = false,
    onRetry: (() -> Unit)? = null,
    comparison: Double? = null,
    primaryTag: String = "nutrition_details_change",
) {
    val p = LocalProfilePalette.current
    val colors = nutritionColors()
    val recipe = meal.recipe
    var servings by rememberSaveable(meal.id) { mutableIntStateOf(1) }
    val estimated = remember(recipe, servings) { recipe?.perServing?.times(servings.toDouble()) }
    val uriHandler = LocalUriHandler.current
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).testTag("nutrition_meal_details")
            .padding(start = 20.dp, end = 20.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            MealThumbnail(meal, meal.slot, Modifier.fillMaxWidth().height(150.dp), contentScale = ContentScale.Fit)
            Text(if (en) "Serving illustration" else "Ảnh minh họa món ăn", style = MaterialTheme.typography.labelSmall, color = p.muted)
        }
        MealTypeChip(if (en) meal.slot.en else meal.slot.vi, meal.slot)
        Text(if (en) meal.en else meal.vi,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold, color = p.text)
        if (recipe != null) {
            PortionPreview(en, servings, enabled = !isSaving, onServings = { servings = it })
        }
        NutritionValuesCard(
            en = en,
            title = when {
                recipe == null -> if (en) "Nutrition" else "Dinh dưỡng"
                !en -> "Xem trước · $servings khẩu phần"
                servings == 1 -> "Preview · 1 serving"
                else -> "Preview · $servings servings"
            },
            values = estimated,
            modifier = Modifier.testTag("nutrition_portion_totals"),
        )
        comparison?.let {
            val difference = (if (it > 0) "+" else "") + number(it, 0, en)
            Text(if (en) "$difference kcal vs current meal, per serving" else "$difference kcal so với món hiện tại, mỗi khẩu phần",
                color = colors.accent, style = MaterialTheme.typography.labelLarge)
        }
        MealWriteNotice(en, isSaving, onRetry)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = onBack, enabled = !isSaving,
                modifier = Modifier.weight(1f).heightIn(min = 50.dp),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, colors.accent),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accent),
            ) { Text(backLabel, textAlign = TextAlign.Center) }
            Button(
                onClick = onPrimary, enabled = !isSaving,
                modifier = Modifier.weight(1f).heightIn(min = 50.dp).testTag(primaryTag),
                shape = RoundedCornerShape(16.dp),
            ) { Text(primaryLabel, textAlign = TextAlign.Center) }
        }
        Surface(
            color = p.background,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, p.border),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (en) "Ingredients" else "Nguyên liệu",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold, color = p.text)
                if (recipe == null) {
                    Text(if (en) meal.ingredientsEn else meal.ingredientsVi, color = p.text)
                } else recipe.ingredients.forEach { ingredient ->
                    val grams = ingredient.grams * servings / recipe.servings
                    val amount = number(grams, if (grams % 1 == 0.0) 0 else 1, en)
                    Text("• ${if (en) ingredient.en else ingredient.vi} — $amount g",
                        color = p.text, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        val steps = if (en) recipe?.stepsEn ?: meal.preparation?.stepsEn else recipe?.stepsVi ?: meal.preparation?.stepsVi
        if (!steps.isNullOrEmpty()) {
            Text(if (en) "Preparation" else "Cách chế biến", color = p.text,
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            steps.forEachIndexed { index, step ->
                Text("${index + 1}. $step", color = p.text, style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (recipe != null) {
            var showSources by remember(meal.id) { mutableStateOf(false) }
            TextButton(onClick = { showSources = !showSources }) {
                Text(if (en) "USDA ingredient sources ${if (showSources) "−" else "+"}"
                    else "Nguồn nguyên liệu USDA ${if (showSources) "−" else "+"}", color = colors.accent)
            }
            if (showSources) {
                Text(if (en) "FoodData Central • SR Legacy, April 2018 • checked 16/11/2026. Values per 100 g edible portion."
                    else "FoodData Central • SR Legacy, tháng 4/2018 • đối chiếu 16/11/2026. Giá trị trên 100 g phần ăn được.",
                    color = p.muted, style = MaterialTheme.typography.bodySmall)
                recipe.ingredients.distinctBy { it.fdcId }.forEach { ingredient ->
                    Column {
                        Text(ingredient.usdaDescription, color = p.muted, style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = { uriHandler.openUri(ingredient.sourceUrl) }) {
                            Text("USDA FDC ${ingredient.fdcId} ↗", color = colors.accent)
                        }
                    }
                }
            }
        }
        Surface(color = colors.mint, shape = RoundedCornerShape(16.dp)) {
            Text(if (recipe == null) {
                if (en) "Verified nutrition values are not available for this recipe yet." else "Công thức này chưa có số liệu dinh dưỡng đã kiểm chứng."
            } else {
                if (en) "USDA estimates. Ingredient brands, preparation and extra sauces can change the values."
                else "Số liệu ước tính từ USDA. Nhãn hàng, cách nấu và sốt thêm có thể làm thay đổi số liệu."
            },
                Modifier.fillMaxWidth().padding(14.dp),
                color = p.muted, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun PortionPreview(en: Boolean, servings: Int, enabled: Boolean, onServings: (Int) -> Unit) {
    val p = LocalProfilePalette.current
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp),
            itemVerticalAlignment = Alignment.CenterVertically) {
            Text(if (en) "Preview servings" else "Xem trước khẩu phần",
                color = p.text, style = MaterialTheme.typography.titleMedium)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalIconButton(onClick = { onServings(servings - 1) }, enabled = enabled && servings > 1,
                    modifier = Modifier.size(48.dp).testTag("nutrition_portion_less")
                        .semantics { contentDescription = if (en) "Decrease portions" else "Giảm khẩu phần" }) {
                    Text("−", style = MaterialTheme.typography.titleLarge)
                }
                Text(servings.toString(), Modifier.widthIn(min = 36.dp).testTag("nutrition_portion_count")
                    .semantics { liveRegion = LiveRegionMode.Polite },
                    color = p.text, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                FilledTonalIconButton(onClick = { onServings(servings + 1) },
                    enabled = enabled && servings < MAX_PREVIEW_SERVINGS,
                    modifier = Modifier.size(48.dp).testTag("nutrition_portion_more")
                        .semantics { contentDescription = if (en) "Increase portions" else "Tăng khẩu phần" }) {
                    Text("+", style = MaterialTheme.typography.titleLarge)
                }
            }
        }
        Text(if (en) "Your plan counts 1 serving when you save this dish."
            else "Khi lưu món, thực đơn tính 1 khẩu phần.",
            color = p.muted, style = MaterialTheme.typography.bodySmall)
    }
}

private fun number(value: Double, decimals: Int, en: Boolean): String =
    String.format(if (en) Locale.US else Locale.forLanguageTag("vi-VN"), "%.${decimals}f", value)

@Composable
private fun DayNutritionCard(en: Boolean, summary: NutritionDaySummary) {
    NutritionValuesCard(
        en = en,
        title = if (en) "Planned nutrition" else "Dinh dưỡng dự kiến",
        values = summary.knownTotal,
        partial = !summary.complete && summary.knownTotal != null,
        note = when {
            summary.selectedMeals == 0 -> if (en) "Choose a meal below to see its nutrition here."
                else "Chọn món ở một bữa bên dưới để xem dinh dưỡng tại đây."
            summary.missingMeals > 0 -> if (en) "${summary.missingMeals} selected meals have no verified nutrition data."
                else "${summary.missingMeals} món đã chọn chưa có số liệu kiểm chứng."
            else -> if (en) "Planned nutrition for one serving of each selected dish."
                else "Ước tính cho mỗi món đã chọn một khẩu phần."
        },
        modifier = Modifier.testTag("nutrition_daily_totals"),
    )
}

@Composable
private fun NutritionValuesCard(
    en: Boolean,
    title: String,
    values: NutritionValues?,
    modifier: Modifier = Modifier,
    partial: Boolean = false,
    note: String? = null,
) {
    val p = LocalProfilePalette.current
    val colors = nutritionColors()
    Surface(color = p.card, shape = RoundedCornerShape(22.dp), border = BorderStroke(1.dp, p.border),
        modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, color = p.text, fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.titleMedium)
            if (partial) Text(if (en) "Incomplete data / subtotal" else "Chưa đủ dữ liệu / Tạm tính",
                color = colors.accent, style = MaterialTheme.typography.labelLarge)
            if (values != null) {
                NutritionMacroChart(en, values)
            } else if (note == null) {
                Text(if (en) "No verified nutrition values" else "Chưa có số liệu dinh dưỡng kiểm chứng",
                    color = p.muted, style = MaterialTheme.typography.bodyMedium)
            }
            if (note != null) Text(note, color = p.muted, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun NutritionMacroChart(en: Boolean, values: NutritionValues) {
    val palette = LocalProfilePalette.current
    val tones = fitnessColors()
    val macros = listOf(
        Triple(if (en) "Protein" else "Chất đạm", values.protein, tones.mint),
        Triple(if (en) "Carbs" else "Bột đường", values.carb, tones.sky),
        Triple(if (en) "Fat" else "Chất béo", values.fat, tones.peach),
    )
    val weights = macros.map { (_, amount, _) ->
        androidx.compose.animation.core.animateFloatAsState(amount.toFloat().coerceAtLeast(0f), label = "macro grams").value
    }
    val total = weights.sum()
    val ring: @Composable () -> Unit = {
        Box(Modifier.size(144.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.matchParentSize().padding(5.dp)) {
                val stroke = Stroke(10.dp.toPx())
                drawArc(palette.border, 0f, 360f, false, style = stroke)
                if (total > 0f) {
                    var start = -90f
                    weights.forEachIndexed { index, weight ->
                        val sweep = 360f * weight / total
                        if (sweep > 0f) {
                            val gap = minOf(3f, sweep * .18f)
                            drawArc(macros[index].third.fill, start + gap / 2, sweep - gap, false, style = stroke)
                            start += sweep
                        }
                    }
                }
            }
            Text(
                "≈ ${number(values.kcal, 0, en)} kcal",
                Modifier.padding(horizontal = 18.dp).testTag("nutrition_energy"),
                color = palette.text, style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
            )
        }
    }
    val legend: @Composable (Modifier) -> Unit = { modifier ->
        Column(modifier, verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Text(if (en) "Macro split by weight" else "Tỷ lệ macro theo gram", color = palette.muted, style = MaterialTheme.typography.labelSmall)
            macros.forEach { (label, amount, tone) ->
                Surface(color = tone.surface, contentColor = tone.ink, shape = RoundedCornerShape(10.dp)) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
                        Text("${number(amount, 1, en)} g", style = MaterialTheme.typography.titleSmall)
                    }
                }
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth >= 300.dp && LocalDensity.current.fontScale <= 1.2f) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ring()
                legend(Modifier.weight(1f))
            }
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ring()
                legend(Modifier.fillMaxWidth())
            }
        }
    }
}
