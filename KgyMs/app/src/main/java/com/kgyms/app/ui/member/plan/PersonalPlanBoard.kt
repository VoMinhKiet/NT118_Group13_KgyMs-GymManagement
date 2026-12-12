package com.kgyms.app.ui.member.plan

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.kgyms.app.R
import com.kgyms.app.data.model.*
import com.kgyms.app.data.reference.WorkoutReferenceCatalog
import com.kgyms.app.ui.member.profile.LocalProfilePalette
import com.kgyms.app.ui.member.profile.MemberShellAppearance as ProfileAppearance
import com.kgyms.app.ui.member.MemberCardShape
import com.kgyms.app.ui.member.MemberDesignAppearance
import com.kgyms.app.ui.member.FitnessTone
import com.kgyms.app.ui.member.MemberIconTile
import com.kgyms.app.ui.member.memberDesign
import com.kgyms.app.ui.member.profile.profileText as tr
import com.kgyms.app.ui.member.progress.LocalWorkoutHistory
import com.kgyms.app.ui.member.workout.ExerciseCard
import com.kgyms.app.ui.member.workout.exerciseSuccessInk
import com.kgyms.app.ui.member.workout.localized
import com.kgyms.app.ui.member.MemberTextButton as TextButton
import com.kgyms.app.ui.member.MemberIconButton as IconButton

@Composable
internal fun PlanAppearance(content: @Composable () -> Unit) = MemberDesignAppearance(content = content)

internal fun planHeroAsset(dark: Boolean, rest: Boolean): Int = when {
    dark && rest -> R.drawable.plan_hero_rest_dark
    dark -> R.drawable.plan_hero_workout_dark
    rest -> R.drawable.member_plan_recovery_light
    else -> R.drawable.member_plan_training_light
}

@Composable
internal fun planHeroImage(rest: Boolean = false): Int =
    planHeroAsset(dark = LocalProfilePalette.current.background.luminance() < .5f, rest = rest)

@Composable
internal fun PlanTitle() {
    Text(
        tr("Kế hoạch", "Plan"),
        Modifier.testTag("workout_plan").semantics { selected = true },
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
        color = LocalProfilePalette.current.text,
    )
}

@Composable
internal fun PlanBoard(
    plan: PersonalPlan,
    version: Int?,
    catalog: WorkoutCatalog,
    now: Long,
    enabled: Boolean,
    onOpen: (String) -> Unit,
    onStartToday: ((String) -> Unit)?,
    onEdit: (PersonalPlanSession) -> Unit,
    historyPreview: WorkoutHistoryArchive? = null,
    onExercise: ((String) -> Unit)? = null,
    onProgress: (() -> Unit)? = null,
    shortcuts: @Composable () -> Unit = {},
) {
    val palette = LocalProfilePalette.current
    val state = LocalWorkoutHistory.current?.takeIf { it.uid == plan.uid }
    val history = historyPreview ?: state?.archive
    val today = PlanDates.date(now, plan.config.zoneId)
    var week by rememberSaveable(plan.id) {
        mutableIntStateOf((0..3).lastOrNull { PlanDates.add(plan.config.startDate, it * 7, plan.config.zoneId) <= today } ?: 0)
    }
    val days = remember(plan.config, week) { PlanDates.weekDates(plan, week) }
    var pickWeek by rememberSaveable(plan.id) { mutableStateOf(false) }
    var selected by rememberSaveable(plan.id, week) { mutableStateOf(today.takeIf { it in days } ?: days.first()) }
    val sessions = remember(plan.sessions, days) { plan.sessions.filter { it.date in days }.associateBy { it.date } }
    val completedDays = remember(history, sessions, now) {
        sessions.filterValues { history?.completed(it.id, now) != null }.keys
    }
    val session = sessions[selected]
    val draft = session?.let { history?.activeDraft(it.id) }
    val completed = selected in completedDays
    val canBegin = canStartWorkout(session?.date, plan.config.zoneId, now) &&
        draft == null && !completed && state?.let { !it.loading && !it.failed && !it.busy } != false
    val dateLabel = if (selected == today) tr("Hôm nay", "Today") else PlanDates.display(selected)
    val successInk = exerciseSuccessInk()

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(
            Modifier.fillMaxWidth().pointerInput(week, enabled) {
                if (enabled) {
                    var drag = 0f
                    detectHorizontalDragGestures(onDragStart = { drag = 0f }, onDragEnd = {
                        if (drag <= -48.dp.toPx() && week < 3) week++
                        if (drag >= 48.dp.toPx() && week > 0) week--
                    }) { change, delta -> change.consume(); drag += delta }
                }
            },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                PlanTitle()
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        version?.let { tr("Lịch tập $it", "Workout plan $it") } ?: tr("Lịch tập của tôi", "My plan"),
                        Modifier.testTag("personal_plan_name"), color = palette.muted, style = MaterialTheme.typography.bodySmall,
                    )
                    Text("· " + tr("Tuần ${week + 1}", "Week ${week + 1}"), color = palette.muted, style = MaterialTheme.typography.bodySmall)
                }
            }
            Box {
                IconButton(onClick = { pickWeek = true }, enabled = enabled, modifier = Modifier.testTag("personal_week_picker")) {
                    Icon(PersonalCalendarIcon, tr("Chọn tuần", "Choose week"), tint = palette.text, modifier = Modifier.size(21.dp))
                }
                DropdownMenu(expanded = pickWeek, onDismissRequest = { pickWeek = false }) {
                    (0..3).forEach { index ->
                        DropdownMenuItem(
                            text = { Text(tr("Tuần ${index + 1}", "Week ${index + 1}")) },
                            onClick = { week = index; pickWeek = false },
                            trailingIcon = if (week == index) ({ Text("✓", color = palette.accent) }) else null,
                            modifier = Modifier.testTag("personal_week_$index").semantics { this.selected = week == index },
                        )
                    }
                }
            }
        }
        BoxWithConstraints(Modifier.fillMaxWidth().testTag("personal_calendar_strip")) {
            Row(
                Modifier.horizontalScroll(rememberScrollState()).testTag("personal_calendar_scroll")
                    .width(maxOf(maxWidth, 48.dp * 7 + 12.dp)).selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                days.forEach { day ->
                    val active = day == selected
                    val done = day in completedDays
                    val planned = day in sessions
                    val weekday = planDayName(PlanDates.weekday(day, plan.config.zoneId))
                    val status = when {
                        done -> tr("Đã tập", "Completed")
                        planned -> tr("Có buổi tập", "Workout")
                        else -> tr("Ngày nghỉ", "Rest day")
                    }
                    val description = "$weekday, ${PlanDates.display(day)}, $status" + if (day == today) tr(", hôm nay", ", today") else ""
                    val text = if (active) MaterialTheme.colorScheme.onPrimary else palette.text
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                            .background(if (active) MaterialTheme.colorScheme.primary else Color.Transparent)
                            .selectable(active, enabled = enabled, role = Role.RadioButton, onClick = { selected = day })
                            .semantics { contentDescription = description }
                            .testTag("personal_calendar_$day").padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(weekday, color = if (active) text else palette.muted, style = MaterialTheme.typography.labelSmall)
                        Text(day.takeLast(2), color = text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(if (done) "✓" else if (planned) "•" else " ",
                            Modifier.then(if (planned) Modifier.testTag("personal_calendar_dot_$day") else Modifier),
                            color = if (active) text else if (done) successInk else palette.accent, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
        if (session != null) {
            val template = catalog.workouts.firstOrNull { it.id == session.templateId }
            val metadata = listOfNotNull(
                tr("${session.exerciseIds.size} bài tập", "${session.exerciseIds.size} exercises"),
                template?.durationMinutes?.takeIf { it > 0 }?.let { tr("~ $it phút", "~ $it min") },
            ).joinToString("  ·  ")
            val start = onStartToday?.takeIf { canBegin }
            val action = when {
                draft != null -> tr("Tiếp tục tập", "Continue workout")
                completed -> tr("Xem buổi đã tập", "Review workout")
                start != null && selected < today -> tr("Tập bù", "Make up workout")
                start != null -> tr("Bắt đầu tập", "Start workout")
                selected > today -> tr("Xem trước buổi tập", "Preview workout")
                else -> tr("Mở buổi tập", "Open workout")
            }
            PlanHero(
                imageRes = planHeroImage(),
                title = personalSessionTitle(session, catalog).localized(),
                label = when {
                    draft != null -> tr("Đang tập", "In progress")
                    completed -> tr("Đã tập", "Completed")
                    else -> dateLabel
                },
                detail = metadata,
                modifier = Modifier.testTag("personal_selected_session"),
                labelTag = when { draft != null -> "personal_session_active"; completed -> "personal_session_completed"; else -> null },
            ) {
                if (state?.loading == true) LinearProgressIndicator(Modifier.fillMaxWidth().testTag("personal_session_history_loading"))
                else if (state?.failed == true) {
                    Text(tr("Chưa tải được kết quả tập luyện.", "Workout results are unavailable."), color = palette.muted, style = MaterialTheme.typography.bodySmall)
                }
                Button(onClick = { (start ?: onOpen)(plan.runtimeSessionId(session)) }, enabled = enabled,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("personal_session_${session.id}")) {
                    if (!completed) {
                        Icon(painterResource(R.drawable.home_icon_play), null, Modifier.size(16.dp))
                        Spacer(Modifier.width(7.dp))
                    }
                    Text(action, fontWeight = FontWeight.SemiBold)
                }
            }
        } else {
            val start = plan.config.startDate
            val end = PlanDates.add(start, 28, plan.config.zoneId)
            val restTitle = when {
                today < start -> tr("Sắp bắt đầu", "Starts soon")
                today >= end -> tr("Đã hết chu kỳ", "Plan ended")
                else -> tr("Ngày nghỉ", "Rest day")
            }
            val restDetail = when {
                today < start -> tr("Bắt đầu ${PlanDates.display(start)}", "Starts ${PlanDates.display(start)}")
                today >= end -> tr("Xem lại lịch hoặc tạo lịch mới.", "Review this plan or create another.")
                else -> tr("Nghỉ để phục hồi trước buổi tiếp theo.", "Recover before your next workout.")
            }
            PlanHero(planHeroImage(rest = true), restTitle, dateLabel, restDetail, Modifier.testTag("personal_selected_rest"))
            plan.sessions.filter { it.date > maxOf(today, selected) }.minByOrNull { it.date }?.let { next ->
                Surface(onClick = { onOpen(plan.runtimeSessionId(next)) }, enabled = enabled, shape = RoundedCornerShape(14.dp),
                    color = palette.card, shadowElevation = 1.dp, modifier = Modifier.fillMaxWidth().testTag("personal_next_session")) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.size(38.dp).background(palette.tint, RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
                            Icon(PersonalCalendarIcon, null, Modifier.size(23.dp), tint = palette.accent)
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(tr("Buổi tiếp theo", "Next workout"), color = palette.muted, style = MaterialTheme.typography.labelSmall)
                            Text(personalSessionTitle(next, catalog).localized(), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleSmall)
                            Text(PlanDates.display(next.date), color = palette.muted, style = MaterialTheme.typography.labelSmall)
                        }
                        Text("›", color = palette.muted, style = MaterialTheme.typography.titleLarge)
                    }
                }
            }
        }
        if (sessions.isNotEmpty() && history != null && state?.let { !it.loading && !it.failed } != false) {
            Column(planProgressModifier(onProgress), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(tr("Tiến độ tuần", "Weekly progress") + if (onProgress != null) "  ›" else "", style = MaterialTheme.typography.labelLarge)
                    Text("${completedDays.size} / ${sessions.size} " + tr("buổi", "workouts"), style = MaterialTheme.typography.labelLarge)
                }
                LinearProgressIndicator(progress = { completedDays.size.toFloat() / sessions.size },
                    modifier = Modifier.fillMaxWidth().height(7.dp), color = MaterialTheme.colorScheme.tertiary, trackColor = palette.border)
            }
        } else PlanProgressLink(onProgress)
        shortcuts()
        if (session != null) {
            val exercises = remember(session, catalog) {
                val byId = catalog.exercises.associateBy { it.id }
                session.exerciseIds.mapNotNull(byId::get)
            }
            val performed = remember(history, draft, session, now) {
                draft?.performed ?: history?.completed(session.id, now)?.exercises
                    ?.filter { it.performed }?.mapTo(mutableSetOf()) { it.id }.orEmpty()
            }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(tr("Bài tập trong buổi", "Workout exercises"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(tr("${session.exerciseIds.size} bài tập", "${session.exerciseIds.size} exercises"),
                            style = MaterialTheme.typography.bodySmall, color = palette.muted)
                    }
                    TextButton(onClick = { onEdit(session) }, enabled = enabled,
                        modifier = Modifier.testTag("personal_edit_exercises")) {
                        Text(tr("Chỉnh sửa", "Edit"))
                    }
                }
                if (exercises.isNotEmpty()) BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val width = ((maxWidth - 16.dp) / 3).coerceIn(110.dp, 166.dp)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 3.dp),
                        modifier = Modifier.testTag("personal_session_exercises")) {
                        items(exercises, key = { it.id }) { exercise ->
                            ExerciseCard(exercise, "personal_session_exercise_${exercise.id}",
                                onClick = { onExercise?.invoke(exercise.id) ?: onOpen(plan.runtimeSessionId(session)) },
                                modifier = Modifier.width(width), enabled = enabled, done = exercise.id in performed,
                                detail = "${exercise.sets} × ${exercise.reps}")
                        }
                    }
                }
            }
        }
    }
}

private fun planProgressModifier(onProgress: (() -> Unit)?): Modifier =
    if (onProgress == null) Modifier else Modifier.fillMaxWidth().heightIn(min = 48.dp)
        .testTag("plan_open_progress").clickable(role = Role.Button, onClick = onProgress)

@Composable
internal fun PlanProgressLink(onProgress: (() -> Unit)?) {
    if (onProgress != null) {
        TextButton(onClick = onProgress, modifier = Modifier.testTag("plan_open_progress")) {
            Text(tr("Tiến độ và lịch sử", "Progress and history"))
        }
    }
}

@Composable
internal fun PlanManagement(onSaved: () -> Unit, onCreate: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(tr("Quản lý lịch tập", "Manage plans"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PlanManagementTile(tr("Lịch đã lưu", "Saved plans"), "personal_versions", true, Modifier.weight(1f), onSaved)
            PlanManagementTile(tr("Tạo lịch mới", "New plan"), "personal_create", false, Modifier.weight(1f), onCreate)
        }
    }
}

@Composable
private fun PlanManagementTile(label: String, tag: String, filled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val p = LocalProfilePalette.current
    Surface(onClick = onClick, modifier = modifier.heightIn(min = 84.dp).testTag(tag), shape = RoundedCornerShape(18.dp),
        color = if (filled) p.tint else p.card, border = if (filled) null else BorderStroke(1.dp, p.border)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Icon(PersonalCalendarIcon, null, Modifier.size(22.dp), tint = p.accent)
                if (!filled) Text("+", color = p.accent, style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.weight(1f))
                Text("↗", color = p.accent, style = MaterialTheme.typography.labelMedium)
            }
            Text(label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun PlanHero(imageRes: Int, title: String, label: String, detail: String, modifier: Modifier,
    labelTag: String? = null, action: (@Composable () -> Unit)? = null) {
    val palette = LocalProfilePalette.current
    val dark = palette.background.luminance() < .5f
    Surface(modifier.fillMaxWidth(), shape = MemberCardShape, color = palette.card, shadowElevation = 2.dp) {
        Box {
            Image(painterResource(imageRes), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
            if (dark) {
                val ink = palette.background
                Box(Modifier.matchParentSize().background(Brush.horizontalGradient(
                    0f to ink.copy(alpha = .45f),
                    .68f to ink.copy(alpha = .45f),
                    .81f to ink.copy(alpha = .12f),
                    .91f to Color.Transparent,
                )))
            } else {
                val neutral = palette.background
                Box(Modifier.matchParentSize().background(Brush.horizontalGradient(
                    0f to neutral.copy(alpha = .94f),
                    .48f to neutral.copy(alpha = .67f),
                    1f to neutral.copy(alpha = .04f),
                )))
                Box(Modifier.matchParentSize().background(Brush.verticalGradient(
                    .34f to Color.Transparent, 1f to neutral.copy(alpha = .96f),
                )))
            }
            Column(
                Modifier.fillMaxWidth().heightIn(min = if (action != null) 225.dp else 218.dp).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(11.dp, if (action != null) Alignment.Top else Alignment.Bottom),
            ) {
                Surface(shape = RoundedCornerShape(20.dp),
                    color = if (action != null) MaterialTheme.colorScheme.primary else palette.tint) {
                    Text(label, Modifier.padding(horizontal = 10.dp, vertical = 4.dp).then(if (labelTag != null) Modifier.testTag(labelTag) else Modifier),
                        color = if (action != null) MaterialTheme.colorScheme.onPrimary else palette.accent, style = MaterialTheme.typography.labelSmall)
                }
                Text(title, Modifier.fillMaxWidth(.69f), color = palette.text, fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.headlineSmall)
                Text(detail, Modifier.fillMaxWidth(if (action != null) .78f else .65f).testTag("personal_selected_date"),
                    color = if (dark) palette.text else palette.muted, style = MaterialTheme.typography.bodySmall)
                if (action != null) Spacer(Modifier.weight(1f))
                action?.invoke()
            }
        }
    }
}

@Composable
internal fun PlanShortcuts(onWorkouts: () -> Unit, onTrainer: () -> Unit) {
    val p = LocalProfilePalette.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PlanShortcut(tr("Bài tập", "Workouts"), R.drawable.home_icon_workout, "plan_explore",
            memberDesign().activity, Modifier.weight(1f), onWorkouts)
        PlanShortcut(tr("PT của tôi", "My trainer"), R.drawable.home_icon_pt, "workout_assigned",
            FitnessTone(p.accent, p.tint, p.accent), Modifier.weight(1f), onTrainer)
    }
}

@Composable
private fun PlanShortcut(label: String, image: Int, tag: String, tone: FitnessTone, modifier: Modifier, onClick: () -> Unit) {
    val palette = LocalProfilePalette.current
    Surface(onClick = onClick, modifier = modifier.testTag(tag), color = palette.card, shape = MemberCardShape,
        border = BorderStroke(1.dp, palette.border), shadowElevation = 1.dp) {
        Row(Modifier.fillMaxWidth().heightIn(min = 62.dp).padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            MemberIconTile(image, tone, size = 38.dp)
            Text(label, Modifier.weight(1f), color = palette.text, style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold)
        }
    }
}

@Preview(name = "Plan · training", widthDp = 390, heightDp = 800, showBackground = true)
@Composable
private fun TrainingPlanPreview() = PlanBoardPreview(dark = false, rest = false)

@Preview(name = "Plan · rest compact", widthDp = 320, heightDp = 780, showBackground = true)
@Composable
private fun RestPlanPreview() = PlanBoardPreview(dark = false, rest = true)

@Preview(name = "Plan · dark", widthDp = 390, heightDp = 800, showBackground = true)
@Composable
private fun DarkPlanPreview() = PlanBoardPreview(dark = true, rest = false)

@Preview(name = "Plan · dark rest", widthDp = 390, heightDp = 800, showBackground = true)
@Composable
private fun DarkRestPlanPreview() = PlanBoardPreview(dark = true, rest = true)

@Composable
private fun PlanBoardPreview(dark: Boolean, rest: Boolean) {
    val zone = "UTC"
    val start = "2026-11-16"
    val catalog = remember { WorkoutReferenceCatalog.snapshot() }
    val workout = remember(catalog) { catalog.workouts.first { it.id == "upper-body" } }
    val sessions = remember(workout) {
        listOf("2026-12-07", "2026-12-09", "2026-12-12").map { PersonalPlanSession(it, it, workout.id, workout.exerciseIds) }
    }
    val plan = remember(sessions) {
        PersonalPlan("preview", "preview", PersonalPlanConfig(WorkoutLevel.Intermediate, 3, start, zone, listOf(0, 2, 5)), sessions, true)
    }
    val now = PlanDates.millis(if (rest) "2026-12-10" else "2026-12-09", zone) + 43_200_000L
    val history = remember(now) {
        WorkoutHistoryArchive(attempts = listOf(WorkoutAttempt("preview-attempt", plan.uid, sessions.first().id, plan.id, workout.id,
            workout.title.vi, workout.title.en, now - 129_600_000L, now - 126_000_000L, emptyList())))
    }
    ProfileAppearance(dark, "vi") {
        PlanAppearance {
            Column(Modifier.fillMaxSize().background(LocalProfilePalette.current.background).verticalScroll(rememberScrollState()).padding(20.dp)) {
                PlanBoard(plan, 5, catalog, now, true, {}, {}, {}, history) {
                    PlanShortcuts({}, {})
                }
                Spacer(Modifier.height(14.dp))
                PlanManagement({}, {})
            }
        }
    }
}
