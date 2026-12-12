package com.kgyms.app.ui.member.workout

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.mapSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.kgyms.app.R
import com.kgyms.app.data.model.MemberWorkoutDataSource
import com.kgyms.app.utils.calculateWeeklyGoal
import com.kgyms.app.utils.confirmedRecords
import com.kgyms.app.data.model.VideoSourceUiModel
import com.kgyms.app.data.model.WorkoutCatalog
import com.kgyms.app.data.model.WorkoutCompletion
import com.kgyms.app.data.model.WorkoutCategory
import com.kgyms.app.data.model.WorkoutLevel
import com.kgyms.app.data.model.WorkoutRunContext
import com.kgyms.app.data.model.WorkoutSessionUiModel
import com.kgyms.app.data.model.WorkoutSummaryUiModel
import com.kgyms.app.data.model.runtimeSessionId
import com.kgyms.app.ui.member.plan.PlanAppearance
import com.kgyms.app.ui.member.MemberDashboardAppearance
import com.kgyms.app.ui.member.plan.PersonalExerciseEditor
import com.kgyms.app.ui.member.plan.PersonalPlanOverview
import com.kgyms.app.ui.member.plan.PlanShortcuts
import com.kgyms.app.ui.member.LocalMemberPreferences
import com.kgyms.app.ui.member.plan.personalSessionTitle
import com.kgyms.app.ui.member.profile.LocalProfileLanguage
import com.kgyms.app.ui.member.profile.LocalProfilePalette
import com.kgyms.app.ui.member.profile.MemberShellAppearance as ProfileAppearance
import com.kgyms.app.ui.member.profile.profileText as tr
import com.kgyms.app.ui.member.progress.WorkoutHistoryLoadError
import com.kgyms.app.ui.member.progress.WorkoutHistorySummaryContent
import com.kgyms.app.utils.filterCatalogExercises
import com.kgyms.app.utils.workoutMonday
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.kgyms.app.ui.member.MemberOutlinedButton as OutlinedButton
import com.kgyms.app.ui.member.MemberTextButton as TextButton

@Composable
internal fun MemberWorkoutScreen(
    entry: String,
    request: Int,
    onOverview: () -> Unit,
    onHome: () -> Unit,
    dataSource: MemberWorkoutDataSource? = null,
    catalog: WorkoutCatalog? = null,
    onPlayVideo: ((VideoSourceUiModel) -> Unit)? = null,
    onCreatePersonalPlan: () -> Unit = {},
    onProgress: (() -> Unit)? = null,
    onEntryBack: (() -> Unit)? = null,
    /** Mở màn "PT của tôi" thật (HLV admin gán, chat, đặt lịch). Không có thì dùng màn HLV mẫu. */
    onTrainer: (() -> Unit)? = null,
) {
    val owner = com.kgyms.app.ui.member.LocalMemberAccount.current?.uid?.let { "uid:$it" } ?: "demo"
    key(owner) {
        PlanAppearance {
            CompositionLocalProvider(LocalContentColor provides LocalProfilePalette.current.text) {
                MemberWorkoutContent(
                    entry,
                    request,
                    onOverview,
                    onHome,
                    dataSource ?: com.kgyms.app.data.reference.ReferenceMemberWorkoutDataSource,
                    catalog,
                    onPlayVideo,
                    owner,
                    onCreatePersonalPlan,
                    onProgress,
                    onEntryBack,
                    onTrainer,
                )
            }
        }
    }
}

@Composable
private fun MemberWorkoutContent(
    entry: String,
    request: Int,
    onOverview: () -> Unit,
    onHome: () -> Unit,
    dataSource: MemberWorkoutDataSource,
    catalog: WorkoutCatalog?,
    onPlayVideo: ((VideoSourceUiModel) -> Unit)?,
    owner: String,
    onCreatePersonalPlan: () -> Unit,
    onProgress: (() -> Unit)?,
    onEntryBack: (() -> Unit)?,
    openTrainer: (() -> Unit)?,
) {
    var stack by rememberSaveable { mutableStateOf(listOf(entry)) }
    var handled by rememberSaveable { mutableIntStateOf(request) }
    val rehearsalSaver = remember(owner) {
        mapSaver(
            save = { state: WorkoutRehearsal ->
                mapOf(
                    "owner" to owner,
                    "active" to ArrayList(state.active),
                    "finished" to ArrayList(state.finished),
                    "marks" to ArrayList(state.marks),
                )
            },
            restore = { saved ->
                if (saved["owner"] != owner) null else WorkoutRehearsal(
                    (saved["active"] as? List<*>)?.filterIsInstance<String>().orEmpty(),
                    (saved["finished"] as? List<*>)?.filterIsInstance<String>().orEmpty(),
                    (saved["marks"] as? List<*>)?.filterIsInstance<String>().orEmpty(),
                )
            },
        )
    }
    var rehearsal by rememberSaveable(owner, stateSaver = rehearsalSaver) { mutableStateOf(WorkoutRehearsal()) }
    var level by rememberSaveable { mutableStateOf(WorkoutLevel.Beginner.name) }
    var query by rememberSaveable { mutableStateOf("") }
    var filterLevel by rememberSaveable { mutableStateOf("") }
    var muscle by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf("") }
    var dialog by rememberSaveable { mutableStateOf<String?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    val videos = exerciseVideoCatalog()
    // Admin thêm/sửa/ẩn bài thì đọc lại catalog.
    val library = LocalExerciseVideos.current?.library?.collectAsState()?.value
    val scrollHolder = rememberSaveableStateHolder()
    LaunchedEffect(request) { if (handled != request) { stack = listOf(entry); handled = request; dialog = null } }
    val clock by produceState(System.currentTimeMillis()) { while (true) { value = System.currentTimeMillis(); delay(60_000) } }
    val snapshot = remember(clock, dataSource, catalog, retry, library) { runCatching { catalog ?: dataSource.snapshot(clock) } }
    val base = remember(snapshot) { snapshot.getOrNull()?.safeCatalog() ?: WorkoutCatalog(emptyList(), emptyList(), emptyList(), null, null, emptyList()) }
    val personalPlans = com.kgyms.app.ui.member.plan.LocalPersonalPlans.current
    val history = com.kgyms.app.ui.member.progress.LocalWorkoutHistory.current
    val historyScope = rememberCoroutineScope()
    val archive = personalPlans?.archive
    val loadingPlans = personalPlans?.loading == true
    val failedPlans = personalPlans?.failed == true
    val data = remember(base, personalPlans, archive, loadingPlans, failedPlans) {
        val projected = personalPlans?.catalog(base)
        if (projected == null || projected === base) base else projected.safeCatalog()
    }
    val language = LocalProfileLanguage.current
    val week = remember(clock) { workoutMonday(clock) }
    val weeklyTarget = LocalMemberPreferences.current?.weeklyTarget ?: personalPlans?.active?.config?.sessionsPerWeek ?: 0
    val personalIds = remember(archive) {
        archive?.plans?.asSequence()?.flatMap { plan -> plan.sessions.asSequence().map { plan.runtimeSessionId(it) } }
            ?.toSet().orEmpty()
    }
    val weeklySessions = remember(data, clock, personalIds) { data.weekSessions(clock).filter { it.id !in personalIds } }
    val route = stack.lastOrNull() ?: "plan"
    val navigate: (String) -> Unit = { stack = stack + it }
    fun runContext(workout: WorkoutSummaryUiModel, session: WorkoutSessionUiModel?, now: Long): WorkoutRunContext {
        return workoutHistoryRunContext(workout, session, archive, workout.exerciseIds, now)
    }
    val startToday: ((String) -> Unit)? = history?.let { workoutHistory ->
        { id ->
            val destinationRoute = "session:${id}"
            val selectedSession = data.destination(destinationRoute)
            val now = System.currentTimeMillis()
            selectedSession.workout?.let { todayWorkout ->
                val run = runContext(todayWorkout, selectedSession.session, now)
                if (run.canStart(now) && run.exerciseIds.isNotEmpty() && workoutHistory.archive.activeDraft(run) == null &&
                    workoutHistory.archive.displayedCompletion(run, now, java.util.TimeZone.getDefault().id) == null
                ) {
                    historyScope.launch { workoutHistory.begin(run, now) }
                }
            }
            navigate(destinationRoute)
        }
    }
    val back: () -> Unit = {
        when {
            stack.size > 1 -> stack = stack.dropLast(1)
            onEntryBack != null -> onEntryBack()
            route != "plan" -> stack = listOf("plan")
            else -> onOverview()
        }
    }
    BackHandler { back() }
    val destination = data.destination(route)
    val workout = destination.workout
    val exercise = data.exercises.firstOrNull { route == "exercise:${it.id}" }
    var sessionEditor by rememberSaveable(route) { mutableStateOf(false) }
    var expectedActive by rememberSaveable(route) { mutableStateOf<String?>(null) }
    var confirmEarlyFinish by remember(route, request) { mutableStateOf<(() -> Unit)?>(null) }
    var endingEmpty by remember(route, request) { mutableStateOf(false) }
    val invalidRoute = workout == null && exercise == null && route !in listOf("plan", "hub", "library", "assigned", "chat")
    val locale = if (language == "vi") Locale.forLanguageTag("vi-VN") else Locale.ENGLISH
    fun date(time: Long) = SimpleDateFormat("EEE, dd/MM", locale).format(Date(time))
    val title = when {
        exercise != null -> tr("Hướng dẫn", "Exercise guide")
        route == "library" -> tr("Thư viện bài tập", "Exercise library")
        route == "assigned" -> tr("Huấn luyện viên", "My trainer")
        route == "chat" -> tr("Trao đổi với HLV", "Trainer conversation")
        route == "hub" -> tr("Bài tập", "Workouts")
        workout != null -> tr("Buổi tập", "Workout")
        else -> tr("Kế hoạch", "Plan")
    }

    WorkoutRouteAppearance(route) {
    val p = LocalProfilePalette.current
    Column(Modifier.fillMaxSize().background(p.background).safeDrawingPadding().imePadding().testTag("plan_content_workout")) {
        if (route != "plan") {
            WorkoutHeader(title, back) {
                if (stack.size == 1 && workout == null) {
                    TextButton(onClick = onHome, modifier = Modifier.testTag("member_entry_home")) {
                        Text(tr("Trang chủ", "Home"), color = p.muted)
                    }
                }
            }
        }
        scrollHolder.SaveableStateProvider(route) {
            val listState = rememberLazyListState()
            var selectedExercise by rememberSaveable { mutableStateOf<String?>(null) }
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().testTag("workout_list"),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = if (route == "plan") 16.dp else 6.dp,
                    bottom = if (route == "assigned" || route == "chat") 24.dp else 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                when {
                    route.startsWith("session:plan-") && personalPlans?.loading == true -> item { CircularProgressIndicator() }
                    route.startsWith("session:plan-") && personalPlans?.failed == true -> item {
                        WorkoutPanel { Text(tr("Không thể tải lịch cá nhân. Hãy về kế hoạch để thử lại.", "Could not load your personal plan. Return to Plan to retry.")) }
                    }
                    snapshot.isFailure -> item {
                        WorkoutPanel {
                            Text(tr("Không thể tải danh mục bài tập.", "Could not load the workout catalog."), Modifier.testTag("workout_source_failed"))
                            TextButton(onClick = { retry++ }, modifier = Modifier.testTag("workout_source_retry")) { Text(tr("Thử lại", "Retry")) }
                        }
                    }
                    invalidRoute -> item {
                        WorkoutPanel {
                            Text(tr("Nội dung không khả dụng", "Content unavailable"), Modifier.testTag("workout_unavailable"))
                            Text(tr("Bài tập hoặc buổi tập không tồn tại trong danh mục hiện tại.", "This exercise or session is missing from the current catalog."), color = p.muted)
                            TextButton(onClick = { stack = listOf("plan") }) { Text(tr("Về kế hoạch", "Back to Plan")) }
                        }
                    }
                    workout != null -> {
                        val session = destination.session
                        val trackingId = workoutRunKey(route, week)
                        val proposedRun = runContext(workout, session, clock)
                        val draft = history?.archive?.activeDraft(proposedRun)
                        val run = draft?.context ?: proposedRun
                        val exercises = run.exerciseIds.mapNotNull { id -> data.exercises.firstOrNull { it.id == id } }
                        val zone = java.util.TimeZone.getDefault().id
                        val completedAttempt = history?.archive?.displayedCompletion(run, clock, zone)
                        val result = completedAttempt ?: history?.archive?.displayedPartial(run, clock, zone)
                        val active = if (history != null) draft != null else trackingId in rehearsal.active
                        val finished = if (history != null) !active && completedAttempt != null else trackingId in rehearsal.finished
                        val partial = !active && (result?.completion == WorkoutCompletion.Partial ||
                            (history == null && !finished && run.exerciseIds.any { rehearsal.isDone(trackingId, it) }))
                        fun marked(id: String) = if (history == null) rehearsal.isDone(trackingId, id)
                        else if (draft != null) id in draft.performed else result?.exercises?.any { it.id == id && it.performed } == true
                        val done = if (!active && result != null) result.performedCount else run.exerciseIds.count { marked(it) }
                        val required = if (!active && result != null) result.exercises.size else run.exerciseIds.size
                        val allDone = required > 0 && done == required
                        val focused = exercises.firstOrNull { it.id == selectedExercise }
                            ?: exercises.firstOrNull { !marked(it.id) }
                        val planSession = archive?.plans?.firstOrNull { it.id == run.planVersionId }
                            ?.sessions?.firstOrNull { it.id == run.logicalSessionId }
                        val sessionTitle = (planSession?.let { personalSessionTitle(it, base) } ?: workout.title).inLanguage(language)
                        val canWrite = history == null || (!history.loading && !history.failed && !history.busy)
                        val finish: () -> Unit = {
                            if (history != null) {
                                historyScope.launch {
                                    if (history.finish(run.key, System.currentTimeMillis())) {
                                        selectedExercise = null
                                        dialog = when (history.archive.finished(run.key)?.completion) {
                                            WorkoutCompletion.Complete -> "finish"
                                            WorkoutCompletion.Partial -> "finish-partial"
                                            else -> "finish-empty"
                                        }
                                    }
                                }
                            } else {
                                rehearsal = if (allDone) rehearsal.finish(trackingId)
                                    else rehearsal.copy(active = rehearsal.active - trackingId)
                                selectedExercise = null
                                dialog = if (done == 0) "finish-empty" else "finish"
                            }
                        }
                        fun toggleExercise(id: String) {
                            val advance = !marked(id) && selectedExercise == id
                            if (history != null) {
                                historyScope.launch {
                                    if (history.mark(run.key, id) && advance && selectedExercise == id) selectedExercise = null
                                }
                            } else {
                                rehearsal = rehearsal.toggle(trackingId, id)
                                if (advance) selectedExercise = null
                            }
                        }

                        if (!active) item("session_artwork") {
                            WorkoutArtwork(workout, Modifier.fillMaxWidth().aspectRatio(2.4f))
                        }

                        item("session_header") {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(sessionTitle, Modifier.testTag("workout_session_${workout.id}"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                                if (active || finished || partial) {
                                    Text(tr("Đã tập $done / $required bài", "$done / $required exercises done"), Modifier.testTag("workout_session_progress"), color = if (finished) exerciseSuccessInk() else p.muted)
                                    LinearProgressIndicator(
                                        progress = { if (required == 0) 0f else done.toFloat() / required },
                                        modifier = Modifier.fillMaxWidth(),
                                        color = MaterialTheme.colorScheme.tertiary,
                                        trackColor = p.border,
                                    )
                                } else {
                                    Text(
                                        listOfNotNull(tr("${exercises.size} bài tập", "${exercises.size} exercises"), workout.durationMinutes.takeIf { it > 0 }?.let { tr("~ $it phút", "~ $it min") })
                                            .joinToString(" · "),
                                        color = p.muted,
                                    )
                                }
                                when {
                                    history?.loading == true -> LinearProgressIndicator(Modifier.fillMaxWidth().testTag("workout_history_loading"))
                                    history?.failed == true -> WorkoutHistoryLoadError(history)
                                }
                                if (history?.actionFailed == true) {
                                    Text(tr("Chưa lưu được thay đổi. Hãy thử lại.", "Could not save the change. Please retry."), Modifier.testTag("history_save_error"), color = p.danger)
                                }
                                if (exercises.size != workout.exerciseCount || exercises.isEmpty()) {
                                    Text(tr("Một số bài chưa khả dụng.", "Some exercises are unavailable."), Modifier.testTag("workout_missing_exercises"), color = p.muted)
                                }
                            }
                        }

                        val editedPlan = archive?.plans?.firstOrNull { it.id == run.planVersionId }
                        if (!active && editedPlan != null && planSession != null) {
                            item("session_edit") {
                                TextButton(onClick = {
                                    expectedActive = personalPlans.archive.activeId
                                    sessionEditor = true
                                }, enabled = !personalPlans.busy, modifier = Modifier.testTag("workout_edit_exercises")) {
                                    Text(tr("Chỉnh sửa bài tập", "Edit exercises"))
                                }
                                if (sessionEditor) PersonalExerciseEditor(
                                    editedPlan, planSession, base, busy = personalPlans.saving,
                                    onDismiss = { sessionEditor = false },
                                    onSave = { ids, editScope ->
                                        personalPlans.saveExercises(editedPlan, planSession.id, ids, editScope, base, expectedActive)
                                    },
                                )
                            }
                        }

                        if (active && focused != null) {
                            item("focused_exercise") {
                                GuidedExercise(
                                    focused,
                                    index = exercises.indexOf(focused) + 1,
                                    total = exercises.size,
                                    done = marked(focused.id),
                                    enabled = canWrite,
                                    video = videos.guide(focused.id, focused.video.sourceUrl.takeIf { onPlayVideo != null }),
                                    onExternalVideo = onPlayVideo?.takeIf { videos.guide(focused.id).url == null }?.let { play ->
                                        { runCatching { play(focused.video) }.onFailure { dialog = "video-error" }; Unit }
                                    },
                                    onGuide = { navigate("exercise:${focused.id}") },
                                    onPrevious = exercises.getOrNull(exercises.indexOf(focused) - 1)?.let { previous ->
                                        { selectedExercise = previous.id }
                                    },
                                    onNext = exercises.getOrNull(exercises.indexOf(focused) + 1)?.let { next ->
                                        { selectedExercise = next.id }
                                    },
                                    onToggle = { if (!marked(focused.id)) toggleExercise(focused.id) },
                                )
                            }
                        }
                        if (active && allDone) {
                            item("all_done") {
                                Text(tr("Bạn đã tập xong tất cả các bài.", "You've completed every exercise."), Modifier.testTag("workout_all_done"), color = p.accent)
                                Button(onClick = finish, enabled = canWrite, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("workout_start")) {
                                    Text(tr("Kết thúc buổi tập", "Finish workout"))
                                }
                            }
                        }

                        if (exercises.isNotEmpty()) item("exercise_list_title") {
                            Text(tr("Danh sách bài tập", "Workout exercises"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        items(exercises.size, key = { "exercise:${exercises[it].id}" }) { index ->
                            val ex = exercises[index]
                            val isFocused = active && focused?.id == ex.id
                            GuidedExerciseRow(
                                exercise = ex,
                                index = index + 1,
                                focused = isFocused,
                                done = marked(ex.id),
                                showMark = active || finished || partial,
                                canMark = active && canWrite,
                                onSelect = {
                                    if (active) {
                                        selectedExercise = ex.id
                                        historyScope.launch { listState.scrollToItem(0) }
                                    } else navigate("exercise:${ex.id}")
                                },
                                onToggle = { toggleExercise(ex.id) },
                            )
                        }
                        if (!active) {
                            item("start") {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (!run.canStart(clock)) {
                                        Text(tr("Buổi này chưa đến ngày tập. Bạn có thể xem bài trước.", "This session is scheduled for a future date. You can preview its exercises."), color = p.muted)
                                    } else if (finished) {
                                        Text(tr("✓ Đã hoàn thành", "✓ Completed"), Modifier.testTag("workout_finished"), color = exerciseSuccessInk())
                                    } else if (partial) {
                                        Text(tr("Tập một phần", "Partial workout"), Modifier.testTag("workout_partial"), color = p.muted)
                                    } else {
                                        Text(tr("Khởi động nhẹ trước khi tập.", "Warm up before you start."), color = p.muted)
                                    }
                                    Button(
                                        onClick = {
                                             if (!run.canStart(System.currentTimeMillis())) return@Button
                                            selectedExercise = null
                                            if (history != null) {
                                                historyScope.launch {
                                                    if (history.begin(run.retakeOf(result), System.currentTimeMillis())) {
                                                        rehearsal = rehearsal.start(trackingId)
                                                        listState.scrollToItem(0)
                                                    }
                                                }
                                            } else {
                                                rehearsal = rehearsal.start(trackingId)
                                                historyScope.launch { listState.scrollToItem(0) }
                                            }
                                        },
                                         enabled = canWrite && run.canStart(clock) && exercises.isNotEmpty(),
                                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("workout_start"),
                                     ) { Text(if (finished || partial) tr("Tập lại", "Start again") else tr("Bắt đầu tập", "Start workout")) }
                                }
                            }
                        }
                        if (active && !allDone) item("finish_early") {
                            TextButton(
                                onClick = { endingEmpty = done == 0; confirmEarlyFinish = finish },
                                enabled = canWrite,
                                modifier = Modifier.heightIn(min = 48.dp).testTag("workout_start"),
                            ) { Text(tr("Kết thúc buổi tập", "Finish workout")) }
                        }
                    }
                    exercise != null -> {
                        item {
                            val uploaded = videos.guide(exercise.id).url
                            val guide = videos.guide(exercise.id, exercise.video.sourceUrl.takeIf { onPlayVideo != null })
                            var playing by rememberSaveable(exercise.id, uploaded) { mutableStateOf(false) }
                            if (uploaded != null && playing) {
                                key(uploaded) { ExerciseGuideVideo(uploaded) }
                            } else {
                                val play = guide.url?.let {
                                    {
                                        if (uploaded != null) playing = true
                                        else runCatching { onPlayVideo?.invoke(exercise.video) }.onFailure { dialog = "video-error" }
                                        Unit
                                    }
                                }
                                GuideCover(exercise, onPlay = play,
                                    modifier = if (play != null) Modifier.testTag("exercise_play") else Modifier)
                                ExerciseVideoNotice(guide.status)
                            }
                        }
                        item {
                            Text(exercise.title.localized(), Modifier.testTag("exercise_detail_${exercise.id}"),
                                style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                            Text("${exercise.muscleGroup.localized()} · ${exercise.equipment.localized()}", Modifier.padding(top = 4.dp), color = p.muted, style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.height(10.dp))
                            ExerciseMetrics(exercise)
                            if (exercise.id == "tempo-squat") Text(
                                tr("Ảnh minh họa tư thế. Nhịp tập xem trong hướng dẫn.", "Photo shows the position. See the instructions for tempo."),
                                Modifier.padding(top = 8.dp), color = p.muted, style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        item {
                            WorkoutPanel {
                                Text(tr("Cách thực hiện", "How to perform"), Modifier.testTag("workout_exercise_instructions"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                if (exercise.instructions.isEmpty()) Text(tr("Hướng dẫn đang được cập nhật.", "Instructions are being updated."), color = p.muted)
                                exercise.instructions.forEachIndexed { index, text ->
                                    Text("${index + 1}. ${text.localized()}", style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                        item { Text(exercise.safety.localized(), color = p.muted, style = MaterialTheme.typography.bodySmall) }
                    }
                    route == "hub" -> {
                        item {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                WorkoutLevel.entries.forEach { choice ->
                                    val selected = level == choice.name
                                    Surface(
                                        onClick = { level = choice.name },
                                        color = if (selected) p.accent else p.tint,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.weight(1f).heightIn(min = 44.dp).testTag("level_${choice.name}"),
                                    ) {
                                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp)) {
                                            Text(
                                                choice.label.localized(),
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (selected) MaterialTheme.colorScheme.onPrimary else p.text,
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        val selected = data.workouts.filter { it.level.name == level && !it.id.startsWith("personal-workout-") }
                        selected.firstOrNull()?.let { featured ->
                            item {
                                Surface(onClick = { navigate("workout:${featured.id}") }, shape = RoundedCornerShape(20.dp),
                                    color = p.card, shadowElevation = 2.dp, modifier = Modifier.fillMaxWidth().testTag("hero_${featured.id}")) {
                                    Column {
                                        WorkoutArtwork(featured, Modifier.fillMaxWidth().aspectRatio(2.25f))
                                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(tr("Buổi tập gợi ý", "Suggested workout"), style = MaterialTheme.typography.labelMedium, color = p.accent)
                                            Text(featured.title.localized(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                            Text(tr("${featured.exerciseCount} bài · ${featured.durationMinutes} phút", "${featured.exerciseCount} exercises · ${featured.durationMinutes} min"),
                                                style = MaterialTheme.typography.bodySmall, color = p.muted)
                                        }
                                    }
                                }
                            }
                        }
                        item {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(tr("Danh sách buổi tập", "Workouts"), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                TextButton(onClick = { navigate("library") }, modifier = Modifier.heightIn(min = 44.dp).testTag("workout_library")) {
                                    Text(tr("Thư viện bài ›", "Library ›"), color = p.accent)
                                }
                            }
                        }
                        if (selected.isEmpty()) {
                            item {
                                WorkoutPanel {
                                    Text(tr("Chưa có buổi tập ở trình độ này", "No sessions at this level"), style = MaterialTheme.typography.titleMedium)
                                    Text(tr("Thử chọn trình độ khác hoặc mở thư viện bài tập.", "Try another level or browse the exercise library."), color = p.muted, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                        items(selected, key = { it.id }) { w -> WorkoutTile(w, artwork = true) { navigate("workout:${w.id}") } }
                    }
                    route == "library" -> {
                        item {
                            OutlinedTextField(
                                query,
                                { query = it },
                                singleLine = true,
                                leadingIcon = { Icon(Icons.Default.Search, null, Modifier.size(20.dp)) },
                                placeholder = { Text(tr("Tìm bài tập", "Search exercises")) },
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp).testTag("workout_search"),
                            )
                            FilterStrip(tr("Nhóm cơ", "Muscle"), muscle, data.exercises.filterNot { it.hiddenFromLibrary }.map { it.muscleGroup }.distinctBy { it.en }.map { it.en to it.localized() }) { muscle = it }
                            var moreFilters by rememberSaveable { mutableStateOf(false) }
                            TextButton(onClick = { moreFilters = !moreFilters }) {
                                Text(if (moreFilters) tr("Ẩn bộ lọc", "Hide filters") else tr("Thêm bộ lọc", "More filters"))
                            }
                            if (moreFilters) {
                                FilterStrip(tr("Trình độ", "Level"), filterLevel, WorkoutLevel.entries.map { it.name to it.label.localized() }) { filterLevel = it }
                                FilterStrip(tr("Loại bài", "Type"), category, WorkoutCategory.entries.map { it.name to it.label.localized() }) { category = it }
                            }
                            if (query.isNotBlank() || filterLevel.isNotBlank() || muscle.isNotBlank() || category.isNotBlank()) {
                                TextButton(onClick = { query = ""; filterLevel = ""; muscle = ""; category = "" }, modifier = Modifier.heightIn(min = 44.dp).testTag("workout_clear_filters")) {
                                    Text(tr("Xóa bộ lọc", "Clear filters"), color = p.accent)
                                }
                            }
                        }
                        val results = filterCatalogExercises(data.exercises, query, filterLevel, muscle, category)
                        if (results.isEmpty()) {
                            item {
                                WorkoutPanel {
                                    Text(tr("Không tìm thấy bài phù hợp", "No matching exercises"), style = MaterialTheme.typography.titleMedium)
                                    Text(tr("Thử từ khóa khác hoặc bỏ bớt bộ lọc.", "Try another search or remove a filter."), color = p.muted, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                        items(results.chunked(2), key = { it.first().id }) { row ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                row.forEach { ex ->
                                    ExerciseCard(ex, "library_${ex.id}", { navigate("exercise:${ex.id}") }, Modifier.weight(1f))
                                }
                                if (row.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                    route == "assigned" -> {
                        val trainer = data.trainer
                        if (trainer == null) {
                            item {
                                WorkoutPanel {
                                    Icon(painterResource(R.drawable.home_icon_pt), null, Modifier.size(44.dp), tint = p.accent)
                                    Text(tr("Chưa có HLV phụ trách", "No trainer assigned yet"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                    Text(tr("Đăng ký gói có PT hoặc liên hệ quầy lễ tân để được gán HLV kèm riêng.", "Subscribe to a PT package or ask reception to match you with a trainer."), color = p.muted, style = MaterialTheme.typography.bodyMedium)
                                    Button(onClick = { dialog = "trainer" }, modifier = Modifier.fillMaxWidth()) { Text(tr("Tìm hiểu thêm", "Learn more")) }
                                }
                            }
                        } else {
                            item {
                                WorkoutPanel {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                        Box(Modifier.size(56.dp).background(p.tint, CircleShape), contentAlignment = Alignment.Center) {
                                            Text(trainer.initials, color = p.accent, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                        }
                                        Column(Modifier.weight(1f)) {
                                            Text(trainer.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                            Text(trainer.specialty.localized(), color = p.muted, style = MaterialTheme.typography.bodySmall)
                                        }
                                    }
                                    OutlinedButton(onClick = { navigate("chat") }, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth().testTag("pt_chat")) {
                                        Text(tr("Trao đổi với HLV", "Message trainer"))
                                    }
                                }
                            }
                            val plan = data.trainerPlan
                            if (plan == null) {
                                item { Text(tr("Giáo án của HLV sẽ hiện tại đây.", "Your trainer's plan will appear here."), color = p.muted, style = MaterialTheme.typography.bodySmall) }
                            } else {
                                item {
                                    Text(plan.title.localized(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                    Text("${tr("Ngày giao", "Assigned")} ${date(plan.assignedAt)}", color = p.muted, style = MaterialTheme.typography.bodySmall)
                                }
                                items(data.sessions.filter { it.id in plan.sessionIds }, key = { it.id }) { s ->
                                    data.workouts.firstOrNull { it.id == s.workoutId }?.let { w ->
                                        WorkoutTile(w, date(s.scheduledAt), tag = "scheduled_${s.id}", status = s.status, artwork = true) { navigate("session:${s.id}") }
                                    }
                                }
                            }
                        }
                    }
                    route == "chat" -> {
                        item { Text(data.trainer?.name ?: tr("HLV của bạn", "Your trainer"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
                        items(data.messages, key = { it.id }) { message ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = if (message.fromTrainer) Arrangement.Start else Arrangement.End) {
                                Surface(Modifier.fillMaxWidth(.88f), color = if (message.fromTrainer) p.card else p.tint, shape = RoundedCornerShape(18.dp)) {
                                    Text(message.text.localized(), Modifier.padding(14.dp), style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                        item { OutlinedTextField(value = "", onValueChange = {}, enabled = false, modifier = Modifier.fillMaxWidth(), label = { Text(tr("Nhắn tin sẽ sớm có mặt", "Messaging is coming soon")) }) }
                    }
                    else -> {
                        item {
                            PersonalPlanOverview(
                                onCreate = onCreatePersonalPlan,
                                onOpen = { navigate("session:$it") },
                                onStartToday = startToday,
                                now = clock,
                                onExercise = { navigate("exercise:$it") },
                                onProgress = onProgress,
                            ) {
                                PlanShortcuts(
                                    onWorkouts = { navigate("hub") },
                                    onTrainer = { openTrainer?.invoke() ?: navigate("assigned") },
                                )
                            }
                        }
                        if (history == null && personalPlans?.active == null && weeklyTarget > 0) {
                            item("reference_goal") {
                                val goal = remember(data, weeklyTarget, clock) { calculateWeeklyGoal(weeklyTarget, data.confirmedRecords(), clock) }
                                WorkoutPanel { WorkoutGoalSummary(goal, data.historyAvailable) }
                            }
                        }
                        if (personalPlans?.active == null && weeklySessions.isNotEmpty()) {
                            item {
                                Text(tr("Buổi tập trong tuần", "This week's sessions"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            }
                            items(weeklySessions, key = { it.id }) { s ->
                                val w = data.workouts.firstOrNull { it.id == s.workoutId }
                                if (w != null) WorkoutTile(w, date(s.scheduledAt), tag = "scheduled_${s.id}", status = s.status, artwork = true) { navigate("session:${s.id}") }
                                else WorkoutPanel { Text(tr("Buổi tập không khả dụng", "Session unavailable")); Text(date(s.scheduledAt), color = p.muted) }
                            }
                        }
                        if (history != null && (history.loading || history.failed ||
                            !history.archive.remoteKnown && history.archive.attempts.none { it.finishedAt <= clock })) {
                            item("history_notice") { WorkoutPanel { WorkoutHistorySummaryContent(history, weeklyTarget, clock) } }
                        }
                    }
                }
            }
        }
    }

    confirmEarlyFinish?.let { finish ->
        AlertDialog(
            onDismissRequest = { confirmEarlyFinish = null },
            title = { Text(if (endingEmpty) tr("Hủy buổi tập?", "Cancel workout?") else tr("Kết thúc khi còn bài chưa tập?", "Finish with exercises left?")) },
            text = { Text(if (endingEmpty) tr("Bạn chưa tập bài nào. Buổi này sẽ không được lưu.", "No exercises were done. This workout will not be saved.")
                else tr("Kết quả sẽ được lưu dưới dạng tập một phần.", "This result will be saved as a partial workout.")) },
            confirmButton = {
                TextButton(onClick = { confirmEarlyFinish = null; finish() }, modifier = Modifier.testTag("workout_confirm_finish")) {
                    Text(if (endingEmpty) tr("Hủy buổi tập", "Cancel workout") else tr("Kết thúc và lưu", "Finish and save"))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmEarlyFinish = null }, modifier = Modifier.testTag("workout_keep_training")) {
                    Text(tr("Tập tiếp", "Keep training"))
                }
            },
        )
    }

    dialog?.takeUnless { it == "intro" }?.let { selected ->
        AlertDialog(
            onDismissRequest = { dialog = null },
            title = {
                Text(
                    when {
                        selected == "video-error" -> tr("Video hướng dẫn", "Video guide")
                        selected == "finish" -> tr("Bạn đã tập rất tốt!", "Great effort!")
                        selected == "finish-partial" -> tr("Tập một phần", "Partial workout")
                        selected == "finish-empty" -> tr("Đã hủy buổi tập", "Workout canceled")
                        else -> tr("Tìm hiểu thêm", "Learn more")
                    },
                )
            },
            text = {
                Text(
                    when {
                        selected == "video-error" -> tr("Không phát được video. Bạn có thể xem hướng dẫn bằng chữ.", "Could not play the video. The written guide is available.")
                        selected == "finish" && history != null -> tr("Bạn đã hoàn thành buổi tập. Kết quả đã được lưu vào tab Tiến độ.", "Workout completed. Your result has been saved to Progress.")
                        selected == "finish" -> tr("Bạn đã kết thúc buổi tập. Đăng nhập để lưu kết quả vào tiến độ cá nhân.", "Workout finished. Sign in to save results to your progress.")
                        selected == "finish-partial" -> tr("Các bài đã tập được lưu trong lịch sử. Buổi này chưa tính vào mục tiêu tuần.", "Your exercises were saved in history. This session does not count toward your weekly goal.")
                        selected == "finish-empty" -> tr("Buổi này không được ghi vào lịch sử hoặc tiến độ.", "Nothing was added to your history or progress.")
                        else -> tr("Lễ tân sẽ giúp bạn chọn HLV phù hợp với mục tiêu và lịch tập.", "Reception can help match a trainer to your goals and schedule.")
                    },
                )
            },
            confirmButton = {
                if (selected in listOf("finish", "finish-partial") && history != null && onProgress != null) {
                    TextButton(onClick = { dialog = null; onProgress() }, modifier = Modifier.testTag("workout_open_progress")) {
                        Text(tr("Xem tiến độ", "View progress"))
                    }
                } else {
                    TextButton(onClick = { dialog = null }) { Text(tr("Đã hiểu", "Got it")) }
                }
            },
            dismissButton = if (selected in listOf("finish", "finish-partial") && history != null && onProgress != null) {
                { TextButton(onClick = { dialog = null }, modifier = Modifier.testTag("workout_close_result")) { Text(tr("Đóng", "Close")) } }
            } else null,
        )
    }
    }
}

@Composable
private fun WorkoutRouteAppearance(route: String, content: @Composable () -> Unit) {
    // Cùng bảng màu xanh lá của Member, không đổi sang bảng tím cũ.
    content()
}

@Composable
internal fun FilterStrip(title: String, selected: String, values: List<Pair<String, String>>, onSelect: (String) -> Unit) {
    Text(title, Modifier.padding(top = 10.dp), style = MaterialTheme.typography.labelLarge)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected.isEmpty(), { onSelect("") }, label = { Text(tr("Tất cả", "All")) }, modifier = Modifier.heightIn(min = 44.dp))
        values.forEach { (id, label) ->
            FilterChip(selected == id, { onSelect(id) }, label = { Text(label) }, modifier = Modifier.heightIn(min = 44.dp))
        }
    }
}

@Preview(widthDp = 390, heightDp = 844)
@Composable private fun WorkoutDarkPreview() { ProfileAppearance(true, "vi") { MemberWorkoutScreen("hub", 0, {}, {}) } }
@Preview(widthDp = 320, heightDp = 640, fontScale = 1.3f)
@Composable private fun WorkoutLightPreview() { ProfileAppearance(false, "en") { MemberWorkoutScreen("workout:upper-body", 0, {}, {}) } }
@Preview(widthDp = 390, heightDp = 844)
@Composable private fun TrainerEmptyPreview() {
    ProfileAppearance(false, "vi") {
        MemberWorkoutScreen("assigned", 0, {}, {}, catalog = com.kgyms.app.data.reference.ReferenceMemberWorkoutDataSource.snapshot(System.currentTimeMillis()))
    }
}
@Preview(name = "Plan compact light", widthDp = 320, heightDp = 640, fontScale = 1.5f)
@Composable private fun PlanCompactPreview() { ProfileAppearance(false, "vi") { MemberWorkoutScreen("plan", 0, {}, {}) } }
@Preview(name = "Library dark", widthDp = 390, heightDp = 844)
@Composable private fun LibraryDarkPreview() { ProfileAppearance(true, "vi") { MemberWorkoutScreen("library", 0, {}, {}) } }

@Preview(name = "Guided workout · light compact", widthDp = 320, heightDp = 640)
@Composable private fun GuidedLightPreview() = GuidedWorkoutPreview(dark = false)

@Preview(name = "Guided workout · dark", widthDp = 390, heightDp = 844)
@Composable private fun GuidedDarkPreview() = GuidedWorkoutPreview(dark = true)

@Composable
private fun GuidedWorkoutPreview(dark: Boolean) {
    val exercise = remember { com.kgyms.app.data.reference.WorkoutReferenceCatalog.snapshot().exercises.first { it.id == "squat" } }
    ProfileAppearance(dark, "vi") {
        PlanAppearance {
            LazyColumn(Modifier.fillMaxSize().background(LocalProfilePalette.current.background),
                contentPadding = PaddingValues(horizontal = 16.dp)) {
                item { WorkoutHeader(tr("Buổi tập", "Workout"), {}) }
                item { GuidedExercise(exercise, 1, 3, false, true, exerciseVideoCatalog().guide(exercise.id), null, {}, null, {}, {}) }
            }
        }
    }
}
