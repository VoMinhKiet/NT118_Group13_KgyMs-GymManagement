@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.kgyms.app.ui.member.plan

import com.kgyms.app.ui.member.MemberButton as Button
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kgyms.app.data.model.*
import com.kgyms.app.R
import com.kgyms.app.ui.member.MemberCardShape
import com.kgyms.app.ui.member.MemberIconTile
import com.kgyms.app.ui.member.memberDesign
import com.kgyms.app.ui.member.profile.LocalProfileLanguage
import com.kgyms.app.ui.member.profile.LocalProfilePalette
import com.kgyms.app.ui.member.profile.profileText as tr
import com.kgyms.app.ui.member.workout.ExerciseThumbnail
import com.kgyms.app.ui.member.workout.localized
import java.util.Locale
import kotlin.math.ceil
import com.kgyms.app.ui.member.MemberOutlinedButton as OutlinedButton
import com.kgyms.app.ui.member.MemberTextButton as TextButton
import com.kgyms.app.ui.member.MemberIconButton as IconButton

internal val PersonalCalendarIcon = ImageVector.Builder("PersonalCalendar", 24.dp, 24.dp, 24f, 24f).apply {
    path(fill = null, stroke = SolidColor(Color.White), strokeLineWidth = 1.8f) {
        moveTo(5f, 5f); lineTo(19f, 5f); lineTo(19f, 21f); lineTo(5f, 21f); close()
        moveTo(8f, 2f); lineTo(8f, 8f); moveTo(16f, 2f); lineTo(16f, 8f)
        moveTo(5f, 11f); lineTo(19f, 11f); moveTo(8f, 15f); lineTo(10f, 15f)
    }
}.build()

@Composable
internal fun planDayName(day: Int): String = tr(
    listOf("T2", "T3", "T4", "T5", "T6", "T7", "CN")[day],
    listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")[day],
)

internal fun personalSessionTitle(session: PersonalPlanSession, catalog: WorkoutCatalog): WorkoutText {
    val focus = catalog.exercises.filter { it.id in session.exerciseIds }.flatMap { it.trainingFocus() }.toSet()
    val hasUpper = WorkoutTrainingFocus.Push in focus || WorkoutTrainingFocus.Pull in focus
    return when {
        WorkoutTrainingFocus.Legs in focus && hasUpper -> WorkoutText("Toàn thân cân bằng", "Balanced full body")
        hasUpper -> WorkoutText("Sức mạnh thân trên", "Upper body strength")
        WorkoutTrainingFocus.Legs in focus && WorkoutTrainingFocus.Core in focus -> WorkoutText("Thân dưới & cơ trung tâm", "Lower body & core")
        WorkoutTrainingFocus.Legs in focus -> WorkoutText("Sức mạnh thân dưới", "Lower body strength")
        WorkoutTrainingFocus.Core in focus -> WorkoutText("Cơ trung tâm & linh hoạt", "Core & mobility")
        else -> catalog.workouts.firstOrNull { it.id == session.templateId }?.title ?: WorkoutText("Buổi tập", "Workout session")
    }
}

internal data class PersonalPreviewDay(val date: String, val session: PersonalPlanSession?)

internal fun personalPreviewDay(
    plan: PersonalPlan,
    weekDates: List<String>,
    defaultDate: String,
    chosenDate: String,
    chosenSessionId: String?,
): PersonalPreviewDay {
    // Follow an explicitly selected session when it is moved within the displayed week.
    val moved = chosenSessionId?.let { id -> plan.sessions.firstOrNull { it.id == id && it.date in weekDates } }
    val date = moved?.date ?: chosenDate.takeIf { it in weekDates } ?: defaultDate
    return PersonalPreviewDay(date, moved ?: plan.sessions.firstOrNull { it.date == date })
}

/** Four rolling weeks preserve the exact start/end dates of existing phase-1 plans. */
@Composable
internal fun PersonalPlanWeek(
    plan: PersonalPlan,
    catalog: WorkoutCatalog,
    onMove: ((PersonalPlanSession) -> Unit)? = null,
    onReplace: ((PersonalPlanSession) -> Unit)? = null,
    onEditExercises: ((PersonalPlanSession) -> Unit)? = null,
    enabled: Boolean = true,
) {
    val palette = LocalProfilePalette.current
    val previousLabel = tr("Tuần trước", "Previous week")
    val nextLabel = tr("Tuần sau", "Next week")
    val now = System.currentTimeMillis()
    val today = PlanDates.date(now, plan.config.zoneId)
    var week by rememberSaveable(plan.id) {
        mutableIntStateOf((0..3).lastOrNull { PlanDates.add(plan.config.startDate, it * 7, plan.config.zoneId) <= today } ?: 0)
    }
    val dates = remember(plan.config, week) { PlanDates.weekDates(plan, week) }
    val defaultDate = if (today in dates) today else dates.first()
    var chosenDate by rememberSaveable(plan.id, week) { mutableStateOf(defaultDate) }
    var chosenSessionId by rememberSaveable(plan.id, week) {
        mutableStateOf(plan.sessions.firstOrNull { it.date == chosenDate }?.id)
    }
    val (selected, session) = personalPreviewDay(plan, dates, defaultDate, chosenDate, chosenSessionId)
    val workoutDates = remember(plan.sessions) { plan.sessions.map { it.date }.toSet() }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(
                    onClick = { week-- },
                    enabled = week > 0 && enabled,
                    modifier = Modifier.size(48.dp).testTag("personal_week_previous"),
                ) {
                    Text("‹", fontSize = 24.sp, modifier = Modifier.semantics { contentDescription = previousLabel })
                }
                Text(
                    "${PlanDates.display(dates.first())} – ${PlanDates.display(dates.last())}",
                    modifier = Modifier.weight(1f),
                    color = palette.muted,
                    style = MaterialTheme.typography.labelMedium,
                    textAlign = TextAlign.Center,
                )
                IconButton(
                    onClick = { week++ },
                    enabled = week < 3 && enabled,
                    modifier = Modifier.size(48.dp).testTag("personal_week_next"),
                ) {
                    Text("›", fontSize = 24.sp, modifier = Modifier.semantics { contentDescription = nextLabel })
                }
            }

            Surface(
                color = palette.tint,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(4.dp).selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    (0..3).forEach { index ->
                        val isCurrent = week == index
                        Surface(
                            color = if (isCurrent) palette.accent else Color.Transparent,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .selectable(selected = isCurrent, enabled = enabled, role = Role.Tab, onClick = { week = index })
                                .testTag("personal_week_$index"),
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)) {
                                Text(
                                    tr("Tuần ${index + 1}", "W${index + 1}"),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (isCurrent) MaterialTheme.colorScheme.onPrimary else palette.muted,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }
                }
            }

            PersonalPlanDays(dates, plan.config.zoneId, selected, today, workoutDates, enabled) { date ->
                chosenDate = date
                chosenSessionId = plan.sessions.firstOrNull { it.date == date }?.id
            }
        }

        if (session == null) {
            val energy = memberDesign().energy
            Surface(color = palette.card, shape = MemberCardShape, border = BorderStroke(1.dp, palette.border),
                modifier = Modifier.fillMaxWidth().testTag("personal_selected_rest")) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    MemberIconTile(R.drawable.home_icon_recovery, energy)
                    Column {
                        Text(tr("Ngày nghỉ phục hồi", "Recovery day"), style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold)
                        Text(PlanDates.display(selected), color = palette.muted, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        } else {
            Column(Modifier.fillMaxWidth().testTag("personal_selected_session"), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(color = palette.card, border = BorderStroke(1.dp, palette.border), shape = MemberCardShape,
                    modifier = Modifier.fillMaxWidth().testTag("personal_preview_session_${session.id}")) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        MemberIconTile(R.drawable.home_icon_workout, memberDesign().activity)
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(personalSessionTitle(session, catalog).localized(), style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold)
                            Text("${PlanDates.display(session.date)} · ${session.exerciseIds.size} " + tr("bài tập", "exercises"),
                                Modifier.testTag("personal_selected_date"), style = MaterialTheme.typography.bodySmall, color = palette.muted)
                        }
                    }
                }
                session.exerciseIds.forEach { id ->
                    val exercise = catalog.exercises.firstOrNull { it.id == id }
                    if (exercise != null) {
                        Row(Modifier.fillMaxWidth().testTag("personal_preview_exercise_$id"),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            ExerciseThumbnail(exercise, Modifier.size(38.dp).clip(RoundedCornerShape(8.dp)))
                            Column(Modifier.weight(1f)) {
                                Text(exercise.title.localized(), style = MaterialTheme.typography.titleSmall)
                                Text("${exercise.sets} × ${exercise.reps}", style = MaterialTheme.typography.bodySmall, color = palette.muted)
                            }
                        }
                    }
                }
                onEditExercises?.let { edit ->
                    TextButton(onClick = { edit(session) }, enabled = enabled,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("personal_edit_exercises")) {
                        Text(tr("Chỉnh sửa bài tập", "Edit exercises"))
                    }
                }

                if (onMove != null && onReplace != null) {
                    val free = PlanDates.freeDates(plan, session, today)
                    val largeText = LocalDensity.current.fontScale > 1.2f
                    val changeDay: @Composable (Modifier) -> Unit = { modifier ->
                        OutlinedButton(
                            onClick = { onMove(session) },
                            enabled = enabled && free.isNotEmpty(),
                            shape = RoundedCornerShape(14.dp),
                            modifier = modifier.heightIn(min = 46.dp).testTag("personal_change_day"),
                        ) { Text(tr("Chuyển ngày tập", "Move session")) }
                    }
                    val replace: @Composable (Modifier) -> Unit = { modifier ->
                        OutlinedButton(
                            onClick = { onReplace(session) },
                            enabled = enabled,
                            shape = RoundedCornerShape(14.dp),
                            modifier = modifier.heightIn(min = 46.dp).testTag("personal_replace_workout"),
                        ) { Text(tr("Thay cả buổi", "Replace session")) }
                    }
                    BoxWithConstraints {
                        if (maxWidth < 300.dp || largeText) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                changeDay(Modifier.fillMaxWidth())
                                replace(Modifier.fillMaxWidth())
                            }
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                changeDay(Modifier.weight(1f))
                                replace(Modifier.weight(1f))
                            }
                        }
                    }
                    if (free.isEmpty()) {
                        Text(
                            tr("Tuần này không còn ngày trống để đổi.", "No free days left in this week."),
                            color = palette.muted,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
    }
}

/** Shared by preview and saved schedules. Week dates are supplied unchanged by PersonalPlanWeek. */
@Composable
internal fun PersonalPlanDays(
    dates: List<String>,
    zoneId: String,
    selected: String,
    today: String,
    scheduledDates: Set<String>,
    enabled: Boolean = true,
    onSelect: (String) -> Unit,
) {
    val palette = LocalProfilePalette.current
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val dayStyle = MaterialTheme.typography.labelSmall
    val dateStyle = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
    val labels = dates.map { planDayName(PlanDates.weekday(it, zoneId)) }
    val daySizes = labels.map { measurer.measure(it, dayStyle, maxLines = 1).size }
    val dateSizes = dates.map { measurer.measure(it.takeLast(2), dateStyle, maxLines = 1).size }
    val diameter = with(density) { maxOf(38.dp, dateSizes.maxOf { it.width }.toDp() + 12.dp, dateSizes.maxOf { it.height }.toDp() + 12.dp) }
    val target = with(density) { maxOf(44.dp, diameter, daySizes.maxOf { it.width }.toDp() + 4.dp) }
    val gap = 2.dp
    val minimumWidth = with(density) { (ceil(target.toPx()).toInt() * dates.size + gap.roundToPx() * (dates.size - 1)).toDp() }
    BoxWithConstraints(Modifier.fillMaxWidth().testTag("personal_calendar_strip")) {
        val rowWidth = maxOf(maxWidth, minimumWidth)
        Box(Modifier.horizontalScroll(rememberScrollState()).testTag("personal_calendar_scroll")) {
            Row(Modifier.width(rowWidth).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                dates.forEachIndexed { index, date ->
                    val active = date == selected
                    val scheduled = date in scheduledDates
                    val isToday = date == today
                    val description = "${labels[index]}, ${PlanDates.display(date)}, " +
                        (if (scheduled) tr("Có buổi tập", "Workout") else tr("Ngày nghỉ", "Rest")) +
                        if (isToday) tr(", Hôm nay", ", Today") else ""
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .selectable(active, enabled = enabled, role = Role.RadioButton, onClick = { onSelect(date) })
                            .semantics { contentDescription = description }
                            .testTag("personal_calendar_$date"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            labels[index],
                            Modifier.testTag("personal_calendar_day_$date"),
                            style = dayStyle,
                            color = if (isToday || active) palette.accent else palette.muted,
                            fontWeight = if (isToday || active) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1,
                            softWrap = false,
                        )
                        Surface(
                            shape = CircleShape,
                            color = if (active) palette.accent else if (scheduled) palette.tint else palette.card,
                            border = BorderStroke(
                                width = if (isToday) 2.dp else 1.dp,
                                color = if (isToday) palette.accent else if (active) palette.accent else palette.border,
                            ),
                            modifier = Modifier.size(diameter).testTag("personal_calendar_circle_$date"),
                        ) {
                            Box(
                                modifier = Modifier.fillMaxSize().testTag(if (isToday) "personal_calendar_today_$date" else "personal_calendar_content_$date"),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    date.takeLast(2),
                                    Modifier.testTag("personal_calendar_number_$date"),
                                    style = dateStyle,
                                    color = if (active) MaterialTheme.colorScheme.onPrimary else palette.text,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                        Box(
                            Modifier
                                .size(5.dp)
                                .then(if (scheduled) Modifier.background(palette.accent, CircleShape).testTag("personal_calendar_dot_$date") else Modifier),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun PersonalStartDatePicker(initial: String, today: String, onDismiss: () -> Unit, onSelected: (String) -> Unit) {
    val language = LocalProfileLanguage.current
    var selection by rememberSaveable { mutableStateOf<Long?>(PlanDates.pickerMillis(initial)) }
    val selectable = remember(today) {
        object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis >= PlanDates.pickerMillis(today)
            override fun isSelectableYear(year: Int) = year >= today.take(4).toInt()
        }
    }
    val state = remember(language, today) {
        DatePickerState(
            locale = Locale.forLanguageTag(if (language == "vi") "vi-VN" else "en"),
            initialSelectedDateMillis = selection,
            selectableDates = selectable,
        )
    }
    LaunchedEffect(state.selectedDateMillis) { selection = state.selectedDateMillis }
    DatePickerDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("personal_date_picker"),
        confirmButton = {
            TextButton(
                onClick = { state.selectedDateMillis?.let { onSelected(PlanDates.pickerDate(it)) } },
                enabled = state.selectedDateMillis?.let { selectable.isSelectableDate(it) } == true,
                modifier = Modifier.heightIn(min = 48.dp).testTag("personal_date_confirm"),
            ) { Text(tr("Chọn ngày", "Choose date")) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text(tr("Hủy", "Cancel")) }
        },
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 400.dp)
                .horizontalScroll(rememberScrollState())
                .verticalScroll(rememberScrollState())
                .testTag("personal_date_picker_scroll"),
        ) {
            DatePicker(
                state,
                modifier = Modifier.width(360.dp),
                showModeToggle = false,
                title = {
                    Text(
                        tr("Chọn ngày bắt đầu", "Choose start date"),
                        Modifier.padding(start = 24.dp, top = 16.dp),
                        style = MaterialTheme.typography.labelLarge,
                    )
                },
            )
        }
    }
}
