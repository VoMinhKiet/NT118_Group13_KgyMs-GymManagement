package com.kgyms.app.ui.member.nutrition

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.kgyms.app.BuildConfig
import com.kgyms.app.data.firebase.NutritionIntakeFirebase
import com.kgyms.app.data.local.LocalNutritionIntakeStore
import com.kgyms.app.data.model.*
import com.kgyms.app.data.repository.NutritionIntakeRepository
import com.kgyms.app.data.repository.NutritionIntakeState
import com.kgyms.app.ui.member.profile.profileText as tr
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.TimeZone
import java.util.UUID
import com.kgyms.app.ui.member.MemberTextButton as TextButton

@Composable
internal fun rememberNutritionIntakeRepository(uid: String?): NutritionIntakeRepository? {
    val context = LocalContext.current.applicationContext
    val repository = remember(uid, context) {
        uid?.takeIf(String::isNotBlank)?.let { owner ->
            val cloud = if (BuildConfig.NUTRITION_INTAKE_SYNC) {
                runCatching { NutritionIntakeFirebase.production(context, owner) }.getOrNull()
            } else null
            NutritionIntakeRepository(owner, LocalNutritionIntakeStore(context), cloud)
        }
    }
    LaunchedEffect(repository) { repository?.run() }
    DisposableEffect(repository) { onDispose { repository?.close() } }
    return repository
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MemberNutritionTab(
    uid: String?, request: Int, onBack: () -> Unit, onHome: () -> Unit,
    openMenu: Boolean = false,
    intake: NutritionIntakeRepository?,
) {
    NutritionAppearance {
        val scope = rememberCoroutineScope()
        val calendarRepository = LocalNutritionCalendar.current?.takeIf { it.uid == uid }
            ?: rememberNutritionCalendar(uid, LocalNutritionRepository.current)
        val mealCalendar = calendarRepository?.state?.collectAsState()?.value?.data
        val diary = intake?.state?.collectAsState()?.value ?: NutritionIntakeState()
        LaunchedEffect(intake) { intake?.load() }
        val today by produceState(nutritionToday()) {
            while (true) {
                val now = System.currentTimeMillis()
                value = PlanDates.date(now, TimeZone.getDefault().id)
                delay(30_000 - now % 30_000)
            }
        }
        var chosenDate by rememberSaveable { mutableStateOf<String?>(null) }
        val date = chosenDate ?: today
        val scheduled = remember(mealCalendar, date) { mealCalendar?.on(date)?.mapValues { it.value.mealId }.orEmpty() }
        var page by rememberSaveable { mutableStateOf("dashboard") }
        val showingDashboard = page == "dashboard"
        LaunchedEffect(intake, date, showingDashboard) { if (showingDashboard) intake?.watch(date) }
        if (showingDashboard) DisposableEffect(calendarRepository, date) {
            calendarRepository?.selectWeek(date)
            onDispose { calendarRepository?.clearWeek(date) }
        }
        var foodId by rememberSaveable { mutableStateOf<String?>(null) }
        var foodParent by rememberSaveable { mutableStateOf("dashboard") }
        var addSlot by rememberSaveable { mutableStateOf<MealSlot?>(null) }
        var addDate by rememberSaveable { mutableStateOf<String?>(null) }
        var handledRequest by rememberSaveable { mutableIntStateOf(0) }
        var menuFromOutside by rememberSaveable { mutableStateOf(false) }
        var calendar by rememberSaveable { mutableStateOf(false) }
        var goal by rememberSaveable { mutableStateOf(false) }
        var editingId by rememberSaveable { mutableStateOf<String?>(null) }
        var pendingId by rememberSaveable { mutableStateOf<String?>(null) }
        var pendingQuantity by rememberSaveable { mutableDoubleStateOf(0.0) }
        var foodSaving by remember { mutableStateOf(false) }
        var foodSaveFailed by remember { mutableStateOf(false) }
        var plannedSaving by remember { mutableStateOf(emptySet<PlannedMealIntake>()) }
        var plannedFailed by remember { mutableStateOf(emptySet<PlannedMealIntake>()) }
        val pageState = rememberSaveableStateHolder()

        fun clearFood() {
            foodId?.let { pageState.removeState("food:$it") }
            foodId = null
            pendingId = null
            foodSaveFailed = false
        }
        fun clearAddContext() {
            addDate = null
            addSlot = null
        }
        fun startAdd(slot: MealSlot?) {
            addDate = date
            addSlot = slot
        }
        fun returnToDiary(savedDate: String) {
            clearFood()
            pageState.removeState("library")
            clearAddContext()
            chosenDate = savedDate.takeUnless { it == today }
            page = "dashboard"
        }
        suspend fun saveFood(id: String, date: String, slot: MealSlot, food: NutritionFood, amount: Double): Boolean {
            val repository = intake ?: return false
            val owner = uid ?: return false
            val entry = NutritionIntakeEntry.fromFood(id, owner, date, slot, food, amount)
            return repository.add(entry).also { saved ->
                if (saved && page == "food" && pendingId == id) returnToDiary(date)
            }
        }
        LaunchedEffect(request) {
            if (request != handledRequest) {
                handledRequest = request
                clearFood()
                pageState.removeState("library")
                clearAddContext()
                page = if (openMenu) "menu" else "dashboard"
                menuFromOutside = openMenu
            }
        }
        fun back() {
            when (page) {
                "food" -> {
                    if (foodSaving) return
                    clearFood()
                    page = foodParent
                    if (page == "dashboard") clearAddContext()
                }
                "library" -> {
                    pageState.removeState("library")
                    clearAddContext()
                    page = "dashboard"
                }
                "menu" -> {
                    page = "dashboard"
                    if (menuFromOutside) onBack()
                    menuFromOutside = false
                }
                else -> onBack()
            }
        }
        fun openFood(id: String, parent: String) {
            foodId = id
            foodParent = parent
            page = "food"
        }
        BackHandler(enabled = page != "dashboard") { back() }

        when (page) {
            "menu" -> pageState.SaveableStateProvider("menu") {
                CompositionLocalProvider(LocalNutritionCalendar provides calendarRepository) {
                    NutritionScreen(uid, ::back, onHome = onHome, initialDate = date)
                }
            }
            "library" -> pageState.SaveableStateProvider("library") {
                NutritionFoodLibrary(::back) { openFood(it, "library") }
            }
            "food" -> {
                val food = foodId?.let(NutritionFoodCatalog::find)
                if (food != null) pageState.SaveableStateProvider("food:${food.id}") {
                    val targetDate = addDate
                    val targetSlot = addSlot
                    NutritionFoodDetails(food, diary.data != null && targetDate != null, ::back,
                        saving = foodSaving, saveFailed = foodSaveFailed,
                        logDestination = if (targetSlot != null && targetDate != null) {
                            "${tr(targetSlot.vi, targetSlot.en)} · ${PlanDates.display(targetDate)}"
                        } else null,
                    ) { amount ->
                        if (intake != null && uid != null && targetDate != null && !foodSaving) {
                            val id = pendingId ?: UUID.randomUUID().toString().also { pendingId = it }
                            if (targetSlot == null) {
                                pendingQuantity = amount
                            } else {
                                foodSaving = true
                                foodSaveFailed = false
                                scope.launch {
                                    try {
                                        if (!saveFood(id, targetDate, targetSlot, food, amount) && pendingId == id) {
                                            foodSaveFailed = true
                                        }
                                    } finally {
                                        foodSaving = false
                                    }
                                }
                            }
                        }
                    }
                }
            }
            else -> pageState.SaveableStateProvider("dashboard") {
                NutritionDashboard(date, today, diary, intake != null, scheduled,
                    onDate = { calendar = true },
                    onLibrary = { startAdd(it); page = "library" },
                    onFood = { id -> startAdd(null); openFood(id, "dashboard") },
                    plannedSaving = plannedSaving,
                    plannedFailed = plannedFailed,
                    onLogPlanned = { source ->
                        if (intake != null && source !in plannedSaving) {
                            plannedSaving = plannedSaving + source
                            plannedFailed = plannedFailed - source
                            scope.launch {
                                try {
                                    if (!intake.logPlannedMeal(source)) plannedFailed = plannedFailed + source
                                } finally {
                                    plannedSaving = plannedSaving - source
                                }
                            }
                        }
                    },
                    onEntry = { editingId = it },
                    onGoal = { goal = true },
                    onMenu = { menuFromOutside = false; page = "menu" },
                    onRetry = { scope.launch { intake?.load(); intake?.retry() } })
            }
        }

        if (calendar) {
            val picker = rememberDatePickerState(initialSelectedDateMillis = PlanDates.pickerMillis(date))
            DatePickerDialog(
                onDismissRequest = { calendar = false },
                confirmButton = { TextButton(onClick = {
                    picker.selectedDateMillis?.let { chosenDate = PlanDates.pickerDate(it).takeUnless { it == today } }
                    calendar = false
                }, enabled = picker.selectedDateMillis != null, modifier = Modifier.testTag("nutrition_date_confirm")) {
                    Text(tr("Xem ngày", "View date"))
                } },
                dismissButton = { TextButton(onClick = { chosenDate = null; calendar = false }) { Text(tr("Hôm nay", "Today")) } },
            ) { DatePicker(picker, modifier = Modifier.testTag("nutrition_date_picker")) }
        }
        if (intake != null && goal && diary.data != null) {
            NutritionGoalDialog(diary.data.energyGoal, onClose = { goal = false }, onSave = intake::setGoal)
        }
        val editEntry = diary.data?.entries?.find { it.id == editingId && it.date == date }
        if (intake != null && editEntry != null) {
            EditIntakeDialog(editEntry, { editingId = null },
                { id, quantity -> intake.changeQuantity(id, quantity, editEntry.date) },
                { id -> intake.remove(id, editEntry.date) })
        }
        val addFood = foodId?.let(NutritionFoodCatalog::find)
        val addId = pendingId
        val targetDate = addDate
        if (page == "food" && addSlot == null && intake != null && uid != null &&
            addId != null && addFood != null && targetDate != null) {
            ConfirmIntakeDialog(
                addFood, targetDate, pendingQuantity, addFood.meal?.slot,
                onClose = { if (pendingId == addId) pendingId = null },
                onConfirm = { slot -> saveFood(addId, targetDate, slot, addFood, pendingQuantity) },
            )
        }
    }
}

@Composable
private fun NutritionGoalDialog(current: Int?, onClose: () -> Unit, onSave: suspend (Int?) -> Boolean) {
    var input by rememberSaveable { mutableStateOf(current?.toString().orEmpty()) }
    val amount = input.toIntOrNull()?.takeIf { it in 1..20_000 }
    IntakeDialog(
        title = tr("Mục tiêu năng lượng", "Energy goal"), confirm = tr("Lưu", "Save"),
        canConfirm = amount != null, onClose = onClose, onConfirm = { amount?.let { onSave(it) } ?: false },
    ) { busy, perform ->
        OutlinedTextField(input, { input = it.take(5) }, label = { Text(tr("Mục tiêu mỗi ngày (kcal)", "Daily goal (kcal)")) },
            singleLine = true, isError = input.isNotBlank() && amount == null,
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
            modifier = Modifier.fillMaxWidth().testTag("nutrition_goal_input"))
        if (current != null) TextButton(onClick = { perform { onSave(null) } }, enabled = !busy) {
            Text(tr("Bỏ mục tiêu", "Remove goal"))
        }
    }
}

@Composable
private fun ConfirmIntakeDialog(
    food: NutritionFood, date: String, quantity: Double, suggestedSlot: MealSlot?,
    onClose: () -> Unit, onConfirm: suspend (MealSlot) -> Boolean,
) {
    var slot by rememberSaveable { mutableStateOf(suggestedSlot) }
    IntakeDialog(tr("Ghi vào nhật ký", "Log food"), tr("Xác nhận", "Confirm"), slot != null,
        onClose, { slot?.let { onConfirm(it) } ?: false }) { _, _ ->
        Text(tr(food.vi, food.en), style = MaterialTheme.typography.titleMedium)
        Text("${number(quantity)} ${portionLabel(food.portion)} · ${PlanDates.display(date)}")
        MealSlot.entries.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                pair.forEach { meal ->
                    FilterChip(slot == meal, { slot = meal }, { Text(tr(meal.vi, meal.en)) },
                        modifier = Modifier.testTag("nutrition_confirm_slot_${meal.name}"))
                }
            }
        }
    }
}

@Composable
private fun EditIntakeDialog(
    row: NutritionIntakeEntry, onClose: () -> Unit,
    onSave: suspend (String, Double) -> Boolean, onRemove: suspend (String) -> Boolean,
) {
    var input by rememberSaveable(row.id) { mutableStateOf(row.quantity.toString().removeSuffix(".0")) }
    var deleting by rememberSaveable(row.id) { mutableStateOf(false) }
    val amount = portionAmount(input, row.portion)
    if (deleting) {
        IntakeDialog(tr("Xóa món đã ghi nhận?", "Remove logged food?"), tr("Xóa", "Remove"),
            true, { deleting = false }, { onRemove(row.id).also { if (it) onClose() } }, confirmTag = "nutrition_delete_confirm") { _, _ ->
            Text(tr(row.vi, row.en))
        }
    } else {
        IntakeDialog(tr("Chỉnh lượng ăn", "Edit portion"), tr("Lưu", "Save"), amount != null,
            onClose, { amount?.let { onSave(row.id, it) } ?: false }) { busy, _ ->
            Text(tr(row.vi, row.en))
            PortionControls(row.portion, input) { input = it }
            TextButton(onClick = { deleting = true }, enabled = !busy, modifier = Modifier.testTag("nutrition_delete_entry")) {
                Text(tr("Xóa khỏi nhật ký", "Remove from diary"), color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun IntakeDialog(
    title: String, confirm: String, canConfirm: Boolean, onClose: () -> Unit,
    onConfirm: suspend () -> Boolean,
    confirmTag: String = "nutrition_intake_confirm",
    content: @Composable (busy: Boolean, run: (suspend () -> Boolean) -> Unit) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val run: (suspend () -> Boolean) -> Unit = { action ->
        if (!busy) {
            busy = true
            failed = false
            scope.launch {
                try {
                    if (action()) onClose() else failed = true
                } finally {
                    busy = false
                }
            }
        }
    }
    AlertDialog(
        onDismissRequest = { if (!busy) onClose() }, title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                content(busy, run)
                if (failed) Text(tr("Chưa lưu được. Hãy thử lại.", "Could not save. Try again."),
                    color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = { TextButton(onClick = { run(onConfirm) }, enabled = canConfirm && !busy,
            modifier = Modifier.testTag(confirmTag)) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onClose, enabled = !busy) { Text(tr("Hủy", "Cancel")) } },
    )
}
