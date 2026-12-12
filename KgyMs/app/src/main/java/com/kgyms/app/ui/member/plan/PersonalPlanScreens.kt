@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.kgyms.app.ui.member.plan

import com.kgyms.app.ui.member.MemberButton as Button
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.kgyms.app.data.local.PersonalPlanCodec
import com.kgyms.app.data.model.*
import com.kgyms.app.data.reference.ReferenceMemberWorkoutDataSource
import com.kgyms.app.data.repository.MemoryPersonalPlanRepository
import com.kgyms.app.data.repository.PersonalPlanStorage
import com.kgyms.app.data.repository.SyncedPersonalPlanRepository
import com.kgyms.app.ui.member.memberElevatedSurface
import com.kgyms.app.ui.member.FitnessTone
import com.kgyms.app.ui.member.MemberFeatureCard
import com.kgyms.app.ui.member.MemberFeatureHighlight
import com.kgyms.app.ui.member.MemberFeatureInk
import com.kgyms.app.ui.member.MemberIconTile
import com.kgyms.app.R
import com.kgyms.app.ui.member.profile.LocalProfilePalette
import com.kgyms.app.ui.member.profile.MemberShellAppearance as ProfileAppearance
import com.kgyms.app.ui.member.profile.profileText as tr
import com.kgyms.app.ui.member.progress.LocalWorkoutHistory
import com.kgyms.app.ui.member.progress.WorkoutHistoryLoadError
import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.kgyms.app.ui.member.workout.WorkoutArtwork
import com.kgyms.app.ui.member.workout.exerciseSuccessInk
import com.kgyms.app.ui.member.workout.WorkoutHeader
import com.kgyms.app.ui.member.workout.WorkoutPanel
import com.kgyms.app.ui.member.workout.localized
import com.kgyms.app.utils.PersonalPlanEditor
import com.kgyms.app.utils.PersonalPlanGenerator
import kotlinx.coroutines.launch
import java.util.TimeZone
import com.kgyms.app.ui.member.MemberOutlinedButton as OutlinedButton
import com.kgyms.app.ui.member.MemberTextButton as TextButton

@Composable
private fun storageNotice(state: PersonalPlanState): String? = if (state.repository is SyncedPersonalPlanRepository) when (state.syncStatus) {
    PersonalPlanSyncStatus.Device, PersonalPlanSyncStatus.Syncing, PersonalPlanSyncStatus.Synced -> null
    PersonalPlanSyncStatus.Pending -> if (state.archive.plans.isNotEmpty()) tr("Đang lưu tạm trên máy, sẽ tự đồng bộ khi có mạng.", "Saved on device, will sync when connected.") else null
    PersonalPlanSyncStatus.Failed, PersonalPlanSyncStatus.AccessDenied -> tr("Chưa đồng bộ được lên tài khoản. Lịch trên máy vẫn được giữ.", "Could not sync to account. Your device copy is safe.")
    PersonalPlanSyncStatus.Conflict -> tr("Có lịch khác trên thiết bị khác. Hãy chọn lịch muốn dùng.", "Another plan was selected elsewhere. Choose one to keep.")
} else when (state.repository.storage) {
    PersonalPlanStorage.Memory -> tr("Bản xem thử chỉ giữ trong lần mở này.", "Preview only for this visit.")
    PersonalPlanStorage.Device -> null
}

@Composable
private fun PersonalPlanReadNotice(state: PersonalPlanState, showRetry: Boolean = true) {
    val scope = rememberCoroutineScope()
    val loading = state.syncStatus in listOf(PersonalPlanSyncStatus.Device, PersonalPlanSyncStatus.Syncing)
    if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
    Text(
        if (loading) tr("Đang tải lịch tập…", "Loading your plan…")
        else tr("Chưa tải được lịch tập. Dữ liệu đã lưu vẫn an toàn.", "Could not load your plan. Saved plans are safe."),
        Modifier.testTag("personal_remote_unverified"),
        style = MaterialTheme.typography.bodySmall,
        color = LocalProfilePalette.current.muted,
    )
    if (showRetry && !loading) {
        TextButton(onClick = { scope.launch { state.synchronize() } }, modifier = Modifier.testTag("personal_sync_retry")) {
            Text(tr("Thử lại", "Retry"))
        }
    }
}

@Composable
private fun PersonalPlanSyncControls(state: PersonalPlanState) {
    if (state.repository !is SyncedPersonalPlanRepository) return
    val scope = rememberCoroutineScope()
    val palette = LocalProfilePalette.current
    if (!state.remoteNotChecked && !state.activeSyncConflict) {
        storageNotice(state)?.let {
            Text(it, Modifier.testTag("personal_sync_status"), style = MaterialTheme.typography.bodySmall, color = palette.muted)
        }
    }
    if (!state.activeSyncConflict && (state.syncStatus in listOf(PersonalPlanSyncStatus.Failed, PersonalPlanSyncStatus.AccessDenied, PersonalPlanSyncStatus.Conflict) ||
            state.remoteNotChecked && state.syncStatus == PersonalPlanSyncStatus.Pending)) {
        TextButton(
            onClick = { scope.launch { state.synchronize() } },
            modifier = Modifier.heightIn(min = 44.dp).testTag("personal_sync_retry"),
        ) { Text(tr("Đồng bộ lại", "Retry sync")) }
    }
    if (state.activeSyncConflict) {
        WorkoutPanel {
            Text(
                tr("Bạn vừa chọn lịch khác trên thiết bị khác. Chọn lịch bạn muốn dùng:", "You chose another plan on another device. Pick which one to use:"),
                style = MaterialTheme.typography.bodySmall,
                color = palette.text,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                state.active?.let { plan ->
                    OutlinedButton(
                        onClick = { scope.launch { if (state.selectActive(plan.id)) state.synchronize() } },
                        enabled = !state.busy,
                        modifier = Modifier.weight(1f).heightIn(min = 44.dp).testTag("personal_sync_keep_device"),
                    ) { Text(tr("Giữ lịch này", "Keep current")) }
                }
                state.remoteActiveId?.let { id ->
                    OutlinedButton(
                        onClick = { scope.launch { if (state.selectActive(id)) state.synchronize() } },
                        enabled = !state.busy,
                        modifier = Modifier.weight(1f).heightIn(min = 44.dp).testTag("personal_sync_use_remote"),
                    ) { Text(tr("Dùng lịch mới", "Use remote")) }
                }
            }
        }
    }
}

@Composable
private fun PersonalPlanActivationNotice(state: PersonalPlanState) {
    val palette = LocalProfilePalette.current
    if (state.activatingPlanId != null) {
        Text(tr("Đang chuyển lịch…", "Switching plan…"), Modifier.testTag("personal_activation_loading"), color = palette.muted, style = MaterialTheme.typography.bodySmall)
        return
    }
    state.activationFailure?.let { failure ->
        val message = when (failure) {
            PlanActivationFailure.Offline -> tr("Không có mạng để đổi lịch. Lịch hiện tại vẫn giữ nguyên.", "Offline. Your current plan is unchanged.")
            PlanActivationFailure.Conflict -> tr("Lịch vừa thay đổi ở nơi khác. Hãy tải lại.", "Plan changed elsewhere. Please reload.")
            PlanActivationFailure.AccessDenied -> tr("Tài khoản hiện không thể đổi lịch tập.", "Cannot change workout plan right now.")
            PlanActivationFailure.Invalid -> tr("Không tìm thấy lịch đã chọn.", "Selected plan not found.")
            PlanActivationFailure.Failed -> tr("Không thể chọn lịch tập. Thử lại nhé.", "Could not select plan. Please retry.")
        }
        Text(message, Modifier.testTag("personal_activation_error"), color = palette.danger, style = MaterialTheme.typography.bodySmall)
    }
    if (state.activationSucceeded) {
        Text(
            tr("Đã áp dụng lịch tập này.", "Plan applied."),
            Modifier.testTag("personal_activation_success"),
            color = palette.accent,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
internal fun PersonalPlanToday(now: Long, onCreate: () -> Unit, onOpen: (String) -> Unit, onView: () -> Unit = {}) {
    val state = LocalPersonalPlans.current ?: return
    val reference = remember { ReferenceMemberWorkoutDataSource.snapshot(now) }
    val scope = rememberCoroutineScope()
    val palette = LocalProfilePalette.current
    val history = LocalWorkoutHistory.current
    val largeText = LocalDensity.current.fontScale > 1.2f
    WorkoutPanel(Modifier.testTag("personal_today")) {
        MemberFeatureCard {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically) {
                MemberIconTile(R.drawable.home_icon_workout,
                    FitnessTone(MemberFeatureHighlight, MemberFeatureInk.copy(alpha = .14f), MemberFeatureHighlight))
                Text(tr("Buổi tập hôm nay", "Today's workout"), Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (state.active != null) {
                    TextButton(onClick = onView, modifier = Modifier.testTag("personal_today_view"),
                        contentPadding = PaddingValues(horizontal = 7.dp, vertical = 3.dp)) {
                        Text(tr("Xem lịch ›", "Plan ›"), color = MemberFeatureInk, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
        when {
            state.loading -> LinearProgressIndicator(Modifier.fillMaxWidth().testTag("personal_loading"))
            state.failed -> {
                Text(tr("Không thể tải lịch cá nhân.", "Could not load your plan."), Modifier.testTag("personal_error"), color = palette.muted, style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = { scope.launch { state.load() } }, modifier = Modifier.heightIn(min = 44.dp)) { Text(tr("Thử lại", "Retry")) }
            }
            state.active == null && state.archive.plans.isNotEmpty() -> {
                Text(tr("Chưa chọn lịch đang tập", "No active plan selected"), color = palette.muted, style = MaterialTheme.typography.bodySmall)
                OutlinedButton(onClick = onView, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) { Text(tr("Chọn lịch tập", "Choose plan")) }
            }
            state.active == null -> {
                if (state.remoteNotChecked) PersonalPlanReadNotice(state)
                else Text(tr("Tạo lịch 4 tuần theo ngày rảnh của bạn.", "Build a 4-week schedule around your free days."), color = palette.muted, style = MaterialTheme.typography.bodySmall)
                Button(onClick = onCreate, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("personal_today_create")) {
                    Text(tr("Tạo lịch tập", "Create plan"))
                }
            }
            else -> {
                val plan = checkNotNull(state.active)
                val today = PlanDates.date(now, plan.config.zoneId)
                val session = plan.sessions.firstOrNull { it.date == today }
                val activeDraft = session?.let { history?.archive?.activeDraft(it.id) }
                val completed = session?.let { history?.archive?.completed(it.id, now) }
                val historyReady = history == null || (!history.loading && !history.failed)
                val nextSession = plan.sessions.filter { it.date > today }.minByOrNull { it.date }
                when {
                    today < plan.config.startDate -> Text(
                        tr("Lịch bắt đầu ngày ${PlanDates.display(plan.config.startDate)}", "Plan starts ${PlanDates.display(plan.config.startDate)}"),
                        Modifier.testTag("personal_not_started"),
                        color = palette.muted,
                    )
                    today >= PlanDates.add(plan.config.startDate, 28, plan.config.zoneId) -> {
                        Text(tr("Bạn đã hoàn thành chu kỳ 4 tuần!", "Your 4-week plan has ended!"), Modifier.testTag("personal_expired"), color = palette.text)
                        Button(onClick = onCreate, modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp)) { Text(tr("Tạo lịch mới", "Create a new plan")) }
                    }
                    session != null -> {
                        WorkoutArtwork(reference.workouts.firstOrNull { it.id == session.templateId },
                            Modifier.fillMaxWidth().aspectRatio(2.9f))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    personalSessionTitle(session, reference).localized(),
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.testTag("personal_today_exercises"),
                                )
                                Text(
                                    "${PlanDates.display(session.date)} · ${session.exerciseIds.size} " + tr("bài tập", "exercises"),
                                    color = palette.muted,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                            if (activeDraft != null) {
                                Surface(color = palette.tint, shape = RoundedCornerShape(999.dp), modifier = Modifier.testTag("personal_today_active")) {
                                    Text(tr("Đang tập", "In progress"), Modifier.padding(horizontal = 10.dp, vertical = 4.dp), style = MaterialTheme.typography.labelSmall, color = palette.accent)
                                }
                            } else if (completed != null) {
                                Surface(color = palette.tint, shape = RoundedCornerShape(999.dp), modifier = Modifier.testTag("personal_today_completed")) {
                                    Text(tr("Đã xong", "Done"), Modifier.padding(horizontal = 10.dp, vertical = 4.dp), style = MaterialTheme.typography.labelSmall, color = exerciseSuccessInk())
                                }
                            }
                        }
                        if (history?.loading == true) LinearProgressIndicator(Modifier.fillMaxWidth().testTag("personal_today_history_loading"))
                        else if (history?.failed == true) WorkoutHistoryLoadError(history)
                    }
                    else -> {
                        Image(painterResource(planHeroImage(rest = true)), null,
                            Modifier.fillMaxWidth().aspectRatio(2.9f).clip(RoundedCornerShape(16.dp)),
                            contentScale = ContentScale.Crop, alignment = Alignment.CenterEnd)
                        Text(tr("Hôm nay là ngày nghỉ phục hồi", "Today is a rest day"), Modifier.testTag("personal_rest"), color = palette.text)
                    }
                }
                if (session == null && nextSession != null) {
                    Text(tr("Buổi tiếp theo: ${PlanDates.display(nextSession.date)}", "Next session: ${PlanDates.display(nextSession.date)}"), color = palette.muted, style = MaterialTheme.typography.bodySmall)
                }
                if (session != null) {
                    val startBtn: @Composable (Modifier) -> Unit = { modifier ->
                        Button(
                            onClick = { onOpen(plan.runtimeSessionId(session)) },
                            enabled = historyReady,
                            modifier = modifier.heightIn(min = 48.dp).testTag("personal_today_start"),
                        ) {
                            Text(
                                when {
                                    activeDraft != null -> tr("Tiếp tục tập", "Continue")
                                    completed != null -> tr("Tập lại", "Train again")
                                    else -> tr("Bắt đầu tập", "Start workout")
                                },
                            )
                        }
                    }
                    if (largeText) startBtn(Modifier.fillMaxWidth()) else startBtn(Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
internal fun PersonalPlanOverview(
    onCreate: () -> Unit,
    onOpen: (String) -> Unit,
    onStartToday: ((String) -> Unit)? = null,
    now: Long = System.currentTimeMillis(),
    onExercise: ((String) -> Unit)? = null,
    onProgress: (() -> Unit)? = null,
    shortcuts: @Composable () -> Unit = {},
) {
    PlanAppearance { PersonalPlanOverviewContent(onCreate, onOpen, onStartToday, now, onExercise, onProgress, shortcuts) }
}

@Composable
private fun PersonalPlanOverviewContent(
    onCreate: () -> Unit,
    onOpen: (String) -> Unit,
    onStartToday: ((String) -> Unit)?,
    now: Long,
    onExercise: ((String) -> Unit)?,
    onProgress: (() -> Unit)?,
    shortcuts: @Composable () -> Unit,
) {
    val state = LocalPersonalPlans.current
    if (state == null) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            PlanTitle()
            PlanProgressLink(onProgress)
            shortcuts()
        }
        return
    }
    val catalog = remember { ReferenceMemberWorkoutDataSource.snapshot(System.currentTimeMillis()) }
    var selected by rememberSaveable(state.uid, state.active?.id) { mutableStateOf(state.active?.id) }
    var versions by rememberSaveable { mutableStateOf(false) }
    var editingPlan by rememberSaveable(state.uid) { mutableStateOf<String?>(null) }
    var editingSession by rememberSaveable(state.uid) { mutableStateOf<String?>(null) }
    var expectedActive by rememberSaveable(state.uid) { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    val palette = LocalProfilePalette.current

    Column(Modifier.fillMaxWidth().testTag("personal_plan_overview"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when {
            state.loading -> WorkoutPanel {
                PlanTitle()
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text(tr("Đang tải lịch tập…", "Loading your plan…"), color = palette.muted, style = MaterialTheme.typography.bodySmall)
                PlanProgressLink(onProgress)
            }
            state.failed -> WorkoutPanel {
                PlanTitle()
                Text(tr("Không thể tải lịch tập.", "Could not load your plans."), color = palette.danger)
                TextButton(onClick = { scope.launch { state.load() } }) { Text(tr("Thử lại", "Retry")) }
                PlanProgressLink(onProgress)
            }
            else -> {
                if (state.saveNotice) {
                    Surface(color = palette.tint, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                        Text(
                            tr("Đã lưu lịch tập mới!", "Workout plan saved!"),
                            Modifier.padding(horizontal = 14.dp, vertical = 10.dp).testTag("personal_saved_notice"),
                            color = palette.accent,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                if (state.archive.plans.isEmpty()) {
                    PlanTitle()
                    WorkoutPanel {
                        if (state.remoteNotChecked) PersonalPlanReadNotice(state, showRetry = false)
                        Text(
                            if (state.remoteNotChecked) tr("Lịch tập cá nhân", "Your workout plan")
                            else tr("Bạn chưa có lịch tập", "You don't have a workout plan yet"),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = palette.text,
                        )
                        Text(
                            tr("Chọn những ngày bạn rảnh. KgyMs sẽ gợi ý các buổi tập phù hợp trong 4 tuần.", "Choose the days you're free. KgyMs will suggest workouts for the next four weeks."),
                            color = palette.muted,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        androidx.compose.material3.Button(
                            onClick = onCreate,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("personal_create"),
                        ) { Text(tr("Tạo lịch tập", "Create my plan")) }
                    }
                    PlanProgressLink(onProgress)
                    shortcuts()
                } else {
                    val plan = state.archive.plans.firstOrNull { it.id == selected } ?: state.active ?: state.archive.plans.lastOrNull()
                    if (plan != null) {
                        PlanBoard(
                            plan = plan, version = state.versionNumber(plan.id), catalog = catalog, now = now,
                            enabled = !state.busy, onOpen = onOpen,
                            onStartToday = onStartToday?.takeIf { plan.id == state.active?.id },
                            onEdit = {
                                editingPlan = plan.id
                                editingSession = it.id
                                expectedActive = state.archive.activeId
                            },
                            onExercise = onExercise,
                            onProgress = onProgress,
                            shortcuts = shortcuts,
                        )
                        if (state.repository is SyncedPersonalPlanRepository && plan.id != state.active?.id) {
                            OutlinedButton(
                                onClick = { scope.launch { if (state.selectActive(plan.id)) state.synchronize() } },
                                enabled = !state.busy,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth().testTag("personal_activate_plan"),
                            ) {
                                Text(if (state.activatingPlanId == plan.id) tr("Đang áp dụng…", "Applying…") else tr("Áp dụng lịch này làm lịch chính", "Set as active plan"))
                            }
                        }

                        PersonalPlanActivationNotice(state)

                        PlanManagement(onSaved = { versions = true }, onCreate = onCreate)
                    }
                }
                if (state.repository is SyncedPersonalPlanRepository) {
                    Box(Modifier.testTag("personal_local_status")) { Column { PersonalPlanSyncControls(state) } }
                } else {
                    storageNotice(state)?.let {
                        Text(it, Modifier.testTag("personal_local_status"), color = palette.muted, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }

    val original = state.archive.plans.firstOrNull { it.id == editingPlan }
    val editedSession = original?.sessions?.firstOrNull { it.id == editingSession }
    if (original != null && editedSession != null) {
        PersonalExerciseEditor(
            original,
            editedSession,
            catalog,
            busy = state.saving,
            onDismiss = { editingPlan = null; editingSession = null },
            onSave = { ids, editScope -> state.saveExercises(original, editedSession.id, ids, editScope, catalog, expectedActive) },
        )
    }

    if (versions) {
        ModalBottomSheet(onDismissRequest = { versions = false }, containerColor = memberElevatedSurface(palette.card), contentColor = palette.text) {
            Column(
                Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(tr("Chọn lịch tập", "Your saved plans"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                state.archive.plans.forEachIndexed { index, plan ->
                    val number = state.versionNumber(plan.id)
                    val isActive = plan.id == state.active?.id
                    val isSelected = plan.id == selected
                    Surface(
                        onClick = { selected = plan.id; versions = false },
                        color = if (isSelected) palette.tint else palette.card,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, if (isSelected) palette.accent else palette.border),
                        modifier = Modifier.fillMaxWidth().testTag("personal_version_$index"),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    if (number != null) tr("Lịch tập $number", "Workout plan $number") else tr("Lịch tập", "Workout plan"),
                                    Modifier.testTag("personal_version_name_$index"),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    "${PlanDates.display(plan.config.startDate)} · ${plan.config.sessionsPerWeek} " + tr("buổi/tuần", "sessions/wk"),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.muted,
                                )
                            }
                            if (isActive) {
                                Surface(color = palette.accent, shape = RoundedCornerShape(999.dp)) {
                                    Text(
                                        tr("Đang dùng", "Active"),
                                        Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Preview(name = "Create plan · light compact", widthDp = 320, heightDp = 700)
@Composable
private fun CreatePlanPreview() {
    val state = remember { PersonalPlanState(MemoryPersonalPlanRepository("preview")) }
    ProfileAppearance(false, "vi") {
        CompositionLocalProvider(LocalPersonalPlans provides state) { PersonalPlanSetupScreen({}, {}) }
    }
}

@Preview(name = "Suggested plan · dark", widthDp = 390, heightDp = 840)
@Composable
private fun SuggestedPlanPreview() {
    val catalog = remember { ReferenceMemberWorkoutDataSource.snapshot(System.currentTimeMillis()) }
    val plan = remember(catalog) {
        val now = System.currentTimeMillis()
        val zone = TimeZone.getDefault().id
        val today = PlanDates.date(now, zone)
        val day = PlanDates.weekday(today, zone)
        PersonalPlanGenerator.generate("preview", PersonalPlanConfig(WorkoutLevel.Beginner, 3, today, zone,
            listOf(day, (day + 2) % 7, (day + 4) % 7).sorted()), catalog, now)
    }
    ProfileAppearance(true, "vi") {
        PlanAppearance {
            Column(Modifier.fillMaxSize().background(LocalProfilePalette.current.background).padding(16.dp)
                .verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                WorkoutHeader(tr("Xem trước lịch", "Preview plan"), {})
                PlanSetupSteps(review = true)
                PersonalPlanWeek(plan, catalog, onMove = {}, onReplace = {}, onEditExercises = {})
            }
        }
    }
}

@Composable
private fun PlanSetupSteps(review: Boolean) {
    val p = LocalProfilePalette.current
    val labels = listOf(tr("Trình độ", "Level"), tr("Ngày tập", "Training days"), tr("Xem trước", "Preview"))
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.Top) {
        labels.forEachIndexed { index, label ->
            val active = review || index < 2
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Surface(shape = androidx.compose.foundation.shape.CircleShape, color = if (active) MaterialTheme.colorScheme.primary else p.tint) {
                    Box(Modifier.size(25.dp), contentAlignment = Alignment.Center) {
                        Text(if (review && index < 2) "✓" else "${index + 1}",
                            color = if (active) MaterialTheme.colorScheme.onPrimary else p.muted,
                            style = MaterialTheme.typography.labelMedium)
                    }
                }
                Text(label, style = MaterialTheme.typography.labelSmall, color = if (active) p.text else p.muted)
            }
        }
    }
}

@Composable
private fun PlanLevelOption(level: WorkoutLevel, selected: Boolean, onSelect: () -> Unit) {
    val p = LocalProfilePalette.current
    val descriptions = when (level) {
        WorkoutLevel.Beginner -> tr("Làm quen và xây dựng thói quen", "Build a training habit")
        WorkoutLevel.Intermediate -> tr("Tăng sức mạnh và sức bền", "Build strength and endurance")
        WorkoutLevel.Advanced -> tr("Tập với thử thách cao hơn", "Train at a higher difficulty")
    }
    val shape = RoundedCornerShape(15.dp)
    Surface(
        color = if (selected) p.tint else p.card, shape = shape, shadowElevation = 1.dp,
        border = if (selected) BorderStroke(1.dp, p.accent) else null,
        modifier = Modifier.fillMaxWidth().clip(shape)
            .selectable(selected, onClick = onSelect).testTag("personal_level_${level.name}"),
    ) {
        Row(Modifier.padding(12.dp).heightIn(min = 36.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.size(32.dp), horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                repeat(3) { bar ->
                    Box(Modifier.width(5.dp).height((10 + bar * 7).dp)
                        .background(if (bar <= level.ordinal) p.accent else p.border, RoundedCornerShape(2.dp)))
                }
            }
            Column(Modifier.weight(1f)) {
                Text(level.label.localized(), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(descriptions, style = MaterialTheme.typography.bodySmall, color = p.muted)
            }
            if (selected) Text("✓", color = p.accent, style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
internal fun PersonalPlanSetupScreen(onBack: () -> Unit, onSaved: () -> Unit) {
    val state = LocalPersonalPlans.current ?: return
    val scope = rememberCoroutineScope()
    val catalog = remember { ReferenceMemberWorkoutDataSource.snapshot(System.currentTimeMillis()) }
    val zone = rememberSaveable { TimeZone.getDefault().id }
    var level by rememberSaveable { mutableStateOf(WorkoutLevel.Beginner.name) }
    var days by rememberSaveable { mutableStateOf(listOf(0, 2, 4)) }
    var start by rememberSaveable { mutableStateOf(PlanDates.date(System.currentTimeMillis(), zone)) }
    var draftJson by rememberSaveable { mutableStateOf<String?>(null) }
    var preview by rememberSaveable { mutableStateOf(draftJson != null) }
    val savedDraft = remember(draftJson, state.uid) { draftJson?.let { PersonalPlanCodec.decode(it, state.uid).active } }
    val draft = savedDraft.takeIf { preview }
    val setupScroll = rememberLazyListState()
    val previewScroll = rememberLazyListState()
    fun setDraft(value: PersonalPlan?) {
        draftJson = value?.let { PersonalPlanCodec.encode(PersonalPlanArchive(it.id, listOf(it)), state.uid) }
        preview = value != null
    }
    var error by rememberSaveable { mutableStateOf(false) }
    var showSuggestions by rememberSaveable { mutableStateOf(false) }
    var datePicker by rememberSaveable { mutableStateOf(false) }
    var moving by rememberSaveable { mutableStateOf<String?>(null) }
    var replacing by rememberSaveable { mutableStateOf<String?>(null) }
    var editing by rememberSaveable(state.uid) { mutableStateOf<String?>(null) }
    val config = PersonalPlanConfig(WorkoutLevel.valueOf(level), days.size, start, zone, days)
    val reusableDraft = savedDraft?.takeIf { it.config == config }
    val back = { if (!state.saving) { if (draft != null) { preview = false; error = false } else onBack() } }
    BackHandler { back() }

    PlanAppearance {
        val palette = LocalProfilePalette.current
        val today = PlanDates.date(System.currentTimeMillis(), zone)
        Column(Modifier.fillMaxSize().background(palette.background).safeDrawingPadding()) {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth().testTag("personal_setup"),
                state = if (draft == null) setupScroll else previewScroll,
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item {
                    WorkoutHeader(if (draft == null) tr("Tạo lịch tập", "Create a plan") else tr("Xem trước lịch", "Preview plan"),
                        back, "personal_setup_back", enabled = !state.saving)
                    PlanSetupSteps(review = draft != null)
                }

                if (draft == null) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(tr("Chọn trình độ", "Choose a level"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            WorkoutLevel.entries.forEach { value ->
                                PlanLevelOption(value, level == value.name) { level = value.name; error = false }
                            }
                        }
                    }

                    item {
                        WorkoutPanel {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(tr("Ngày bạn có thể tập", "Days you can train"), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                Surface(color = palette.tint, shape = RoundedCornerShape(999.dp)) {
                                    Text(
                                        tr("${days.size} buổi/tuần", "${days.size} sessions/week"),
                                        Modifier.padding(horizontal = 10.dp, vertical = 4.dp).testTag("personal_days_count"),
                                        color = palette.accent,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                            PersonalWeekdayChips(days) { days = it; showSuggestions = false; error = false }
                            val chosenDays = days.map { planDayName(it) }.joinToString(" · ")
                            Text(
                                chosenDays.ifBlank { tr("Chọn ít nhất 1 ngày để tạo lịch.", "Choose at least one day.") },
                                color = palette.muted,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.testTag("personal_selected_days"),
                            )
                            TextButton(
                                onClick = { showSuggestions = !showSuggestions },
                                enabled = days.isNotEmpty(),
                                contentPadding = PaddingValues(horizontal = 4.dp),
                                modifier = Modifier.heightIn(min = 40.dp).testTag("personal_suggest"),
                            ) {
                                Text(if (showSuggestions) tr("Ẩn gợi ý lịch mẫu", "Hide presets") else tr("Xem gợi ý chia ngày hợp lý", "Suggest balanced days"), color = palette.accent)
                            }
                            if (showSuggestions && days.isNotEmpty()) {
                                PersonalPlanGenerator.weekdayOptions(days.size).forEachIndexed { index, option ->
                                    val label = option.map { planDayName(it) }.joinToString(" · ")
                                    FilterChip(
                                        selected = days == option,
                                        onClick = { days = option; showSuggestions = false; error = false },
                                        label = { Text(label) },
                                        modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp).testTag("personal_suggestion_$index"),
                                    )
                                }
                            }
                            if (days.size >= 6) {
                                Surface(color = palette.tint, shape = RoundedCornerShape(12.dp)) {
                                    Text(
                                        tr("Tập ${days.size} buổi/tuần khá dày — nhớ ngủ đủ và giãn cơ để phục hồi nhé.", "Training ${days.size} days/week is intense — make sure to rest and recover."),
                                        Modifier.padding(12.dp).testTag("personal_recovery_hint"),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.muted,
                                    )
                                }
                            }
                        }
                    }

                    item {
                        Surface(
                            onClick = { datePicker = true },
                            shape = RoundedCornerShape(18.dp),
                            color = palette.card,
                            border = BorderStroke(1.dp, palette.border),
                            modifier = Modifier.fillMaxWidth().testTag("personal_start_date"),
                        ) {
                            Row(
                                Modifier.padding(16.dp).heightIn(min = 48.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(Modifier.size(40.dp).background(palette.tint, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                                    Icon(PersonalCalendarIcon, null, Modifier.size(22.dp), tint = palette.accent)
                                }
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(tr("Ngày bắt đầu", "Start date"), color = palette.muted, style = MaterialTheme.typography.labelMedium)
                                    Text(PlanDates.display(start), Modifier.testTag("personal_start_date_value"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                }
                                Text("›", color = palette.accent, style = MaterialTheme.typography.titleLarge)
                            }
                        }
                    }
                } else {
                    item {
                        Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = palette.card, shadowElevation = 1.dp) {
                            Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(PersonalCalendarIcon, null, Modifier.size(28.dp), tint = palette.accent)
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(tr("Lịch tập 4 tuần", "4-week plan"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text("${draft.sessions.size} " + tr("buổi • 4 tuần", "sessions • 4 weeks"),
                                        Modifier.testTag("personal_preview_count"), style = MaterialTheme.typography.bodySmall, color = palette.muted)
                                    Text("${draft.config.sessionsPerWeek} " + tr("buổi/tuần", "sessions/week") + " · " + draft.config.level.label.localized(),
                                        style = MaterialTheme.typography.bodySmall, color = palette.muted)
                                    if (draft.repeated) Text(tr("Lặp lại theo chu kỳ", "Repeating routine"),
                                        Modifier.testTag("personal_repeat_notice"), style = MaterialTheme.typography.labelSmall, color = palette.muted)
                                }
                            }
                        }
                    }
                    item {
                        PersonalPlanWeek(
                            draft,
                            catalog,
                            enabled = !state.saving,
                            onMove = { moving = it.id; error = false },
                            onReplace = { replacing = it.id; error = false },
                            onEditExercises = { editing = it.id },
                        )
                    }
                }
            }

            HorizontalDivider(color = palette.border)
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (error) {
                    Text(
                        if (draft == null) tr("Chưa tạo được lịch. Hãy kiểm tra ngày bắt đầu và ngày tập.", "Could not create the plan. Check the start date and training days.")
                        else tr("Chưa lưu được lịch. Bản xem trước vẫn còn để bạn thử lại.", "Could not save the plan. Your preview is still available to retry."),
                        Modifier.testTag("personal_validation_error"),
                        color = palette.danger,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                if (draft == null) {
                    if (savedDraft != null && reusableDraft == null) {
                        Text(tr("Đổi thiết lập sẽ tạo bản đề xuất mới.", "Changing these settings creates a new preview."), color = palette.muted, style = MaterialTheme.typography.bodySmall)
                    }
                    Button(
                        onClick = {
                            runCatching {
                                reusableDraft ?: PersonalPlanGenerator.generate(
                                    state.uid,
                                    config,
                                    catalog,
                                    System.currentTimeMillis(),
                                )
                            }.onSuccess { setDraft(it); error = false }.onFailure { error = true }
                        },
                        enabled = days.isNotEmpty() && start >= today && !state.loading && !state.failed,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("personal_preview"),
                    ) { Text(tr("Xem lịch đề xuất", "Review suggested plan")) }
                } else {
                    Button(
                        onClick = {
                            scope.launch {
                                if (state.save(draft, catalog, System.currentTimeMillis())) {
                                    setDraft(null)
                                    level = WorkoutLevel.Beginner.name
                                    days = listOf(0, 2, 4)
                                    start = PlanDates.date(System.currentTimeMillis(), zone)
                                    showSuggestions = false
                                    error = false
                                    onSaved()
                                } else error = true
                            }
                        },
                        enabled = !state.busy && !state.loading && !state.failed,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("personal_save"),
                    ) {
                        Text(if (state.saving) tr("Đang lưu…", "Saving…") else tr("Dùng lịch này", "Use this plan"))
                    }
                }
                if (state.repository.storage == PersonalPlanStorage.Memory) {
                    storageNotice(state)?.let { Text(it, color = palette.muted, style = MaterialTheme.typography.labelSmall) }
                }
            }
        }

        val editingSession = draft?.sessions?.firstOrNull { it.id == editing }
        if (draft != null && editingSession != null) {
            PersonalExerciseEditor(
                draft,
                editingSession,
                catalog,
                busy = state.saving,
                onDismiss = { editing = null },
                previewOnly = true,
                onSave = { ids, editScope ->
                    runCatching { PersonalPlanEditor.apply(draft, editingSession.id, ids, editScope, catalog) }
                        .fold(onSuccess = { setDraft(it); true }, onFailure = { false })
                },
            )
        }
        if (datePicker) {
            PersonalStartDatePicker(start, today, onDismiss = { datePicker = false }, onSelected = {
                start = it
                datePicker = false
                error = false
            })
        }
        val moveSession = draft?.sessions?.firstOrNull { it.id == moving }
        if (draft != null && moveSession != null) {
            ModalBottomSheet(onDismissRequest = { moving = null }, containerColor = memberElevatedSurface(palette.card), contentColor = palette.text) {
                Column(Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(tr("Chuyển sang ngày trống", "Move to a free day"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    PlanDates.freeDates(draft, moveSession, PlanDates.date(System.currentTimeMillis(), draft.config.zoneId)).forEach { date ->
                        OutlinedButton(
                            onClick = {
                                runCatching { PersonalPlanGenerator.move(draft, moveSession.id, date, catalog, System.currentTimeMillis()) }
                                    .onSuccess { setDraft(it); moving = null; error = false }.onFailure { error = true }
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("personal_move_$date"),
                        ) {
                            Text(planDayName(PlanDates.weekday(date, draft.config.zoneId)) + " · " + PlanDates.display(date))
                        }
                    }
                    if (error) Text(tr("Ngày này không còn khả dụng.", "This date is no longer available."), color = palette.danger)
                }
            }
        }
        val replaceSession = draft?.sessions?.firstOrNull { it.id == replacing }
        if (draft != null && replaceSession != null) {
            ModalBottomSheet(onDismissRequest = { replacing = null }, containerColor = memberElevatedSurface(palette.card), contentColor = palette.text) {
                Column(Modifier.fillMaxWidth().heightIn(max = 480.dp).verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(tr("Chọn buổi tập thay thế", "Choose a replacement"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    PersonalPlanGenerator.candidates(catalog, draft.config.level).forEach { workout ->
                        val option = replaceSession.copy(templateId = workout.id, exerciseIds = workout.exerciseIds)
                        OutlinedButton(
                            onClick = {
                                runCatching { PersonalPlanGenerator.replace(draft, replaceSession.id, workout.id, catalog, System.currentTimeMillis()) }
                                    .onSuccess { setDraft(it); replacing = null; error = false }.onFailure { error = true }
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp).testTag("personal_replace_${workout.id}"),
                        ) {
                            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(personalSessionTitle(option, catalog).localized(), fontWeight = FontWeight.SemiBold)
                                Text("${draft.config.level.label.localized()} · ${workout.exerciseIds.size} " + tr("bài tập", "exercises"), style = MaterialTheme.typography.bodySmall, color = palette.muted)
                            }
                        }
                    }
                    if (error) Text(tr("Chưa thể thay buổi tập. Hãy chọn buổi khác hoặc thử lại.", "Could not replace this workout. Choose another or retry."), color = palette.danger)
                }
            }
        }
    }
}
