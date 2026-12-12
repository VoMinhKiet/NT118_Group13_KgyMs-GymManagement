package com.kgyms.app.ui.member.progress

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kgyms.app.data.model.HistorySyncState
import com.kgyms.app.data.model.WorkoutRecord
import com.kgyms.app.data.repository.MemberWorkoutHistorySource
import com.kgyms.app.data.repository.UnconnectedWorkoutHistory
import com.kgyms.app.ui.member.MemberDesignAppearance
import com.kgyms.app.ui.member.plan.LocalPersonalPlans
import com.kgyms.app.ui.member.workout.WorkoutHeader
import com.kgyms.app.ui.member.profile.LocalProfileLanguage
import com.kgyms.app.ui.member.profile.LocalProfilePalette
import com.kgyms.app.ui.member.profile.ProfileCard
import com.kgyms.app.ui.member.profile.profileText as tr
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import com.kgyms.app.ui.member.MemberTextButton as TextButton

private data class LegacyRead(val load: ProgressLoad, val records: List<WorkoutRecord>? = null)

@Composable
internal fun MemberProgressScreen(
    uid: String?,
    weeklyTarget: Int,
    onHome: () -> Unit,
    onPlan: () -> Unit,
    historySource: MemberWorkoutHistorySource = UnconnectedWorkoutHistory,
    onCreatePlan: () -> Unit = onPlan,
    onBack: (() -> Unit)? = null,
) {
    key(uid) {
        val shared = LocalWorkoutHistory.current?.takeIf { it.uid == uid && historySource === UnconnectedWorkoutHistory }
        val plans = LocalPersonalPlans.current?.takeIf { it.uid == uid }
        val scope = rememberCoroutineScope()
        var retry by remember(historySource) { mutableIntStateOf(0) }
        val legacy = if (!uid.isNullOrBlank() && historySource !== UnconnectedWorkoutHistory) {
            key(historySource, retry) {
                val result by produceState(LegacyRead(ProgressLoad.Loading), uid, historySource) {
                    value = try {
                        historySource.load(uid)?.let { LegacyRead(ProgressLoad.Ready, it) } ?: LegacyRead(ProgressLoad.Unavailable)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        LegacyRead(ProgressLoad.Failed)
                    }
                }
                result
            }
        } else null
        val now by produceState(System.currentTimeMillis()) {
            while (true) {
                value = System.currentTimeMillis()
                delay(60_000)
            }
        }
        val zone = TimeZone.getDefault()
        val archive = shared?.archive
        val history = remember(uid, shared, archive, shared?.loading, shared?.failed, legacy, now) {
            if (legacy != null) ProgressHistory(legacy.load)
            else progressHistory(uid, shared?.uid, archive, now, shared?.loading == true, shared?.failed == true)
        }
        val legacyRecords = remember(legacy, now, weeklyTarget, zone) { memberProgressData(weeklyTarget, legacy?.records, now, zone).history }
        val stats = remember(history, weeklyTarget, now, zone, legacyRecords) {
            progressAnalytics(history, weeklyTarget, now, zone, legacyRecords = legacyRecords)
        }
        val planArchive = plans?.archive
        val planReady = plans != null && !plans.loading && !plans.failed
        val plan = remember(uid, planArchive, planReady, history, now) {
            planArchive?.takeIf { planReady }?.let { activePlanProgress(uid, it, history, now) }
        }
        var selectedAttempt by rememberSaveable { mutableStateOf<String?>(null) }
        var activityWeekStart by rememberSaveable { mutableStateOf<Long?>(null) }
        val activityWeek = stats.weeks.firstOrNull { it.start == activityWeekStart } ?: stats.currentWeek
        var showAllHistory by rememberSaveable { mutableStateOf(false) }
        val ownedArchive = history.archive
        val attempts = ownedArchive?.attempts.orEmpty()
        val visibleAttempts = if (showAllHistory || attempts.size <= 5) attempts else attempts.take(5)
        val connected = shared?.repository?.remote?.available?.collectAsState()?.value

        MemberDesignAppearance {
            val palette = LocalProfilePalette.current
            val language = LocalProfileLanguage.current
            val locale = if (language == "vi") Locale.forLanguageTag("vi-VN") else Locale.ENGLISH
            val date = remember(locale, zone) { DateFormat.getDateInstance(DateFormat.MEDIUM, locale).apply { timeZone = zone } }
            Box(Modifier.fillMaxSize().background(palette.background), contentAlignment = Alignment.TopCenter) {
                LazyColumn(
                    modifier = Modifier.widthIn(max = 640.dp).fillMaxSize().safeDrawingPadding().testTag("member_screen_progress"),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    item("title") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (onBack != null) {
                                Box(Modifier.weight(1f)) {
                                    WorkoutHeader(tr("Tiến độ", "Progress"), onBack, "progress_back")
                                }
                            } else Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    tr("Tiến độ", "Progress"),
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = palette.text,
                                )
                            }
                            if (shared != null && !shared.loading && !shared.failed) {
                                when {
                                    connected == false -> Surface(
                                        color = palette.tint,
                                        shape = RoundedCornerShape(999.dp),
                                        modifier = Modifier.testTag("progress_offline"),
                                    ) {
                                        Text(
                                            tr("Ngoại tuyến", "Offline"),
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = palette.muted,
                                        )
                                    }
                                    shared.sync == HistorySyncState.Syncing -> Surface(
                                        color = palette.tint,
                                        shape = RoundedCornerShape(999.dp),
                                    ) {
                                        Text(
                                            tr("Đang đồng bộ…", "Syncing…"),
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = palette.accent,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item("weekly_goal") { ProgressWeeklyCard(stats, date, history.load) }
                    if (history.load == ProgressLoad.Ready) item("activity") {
                        ProgressActivityCard(stats.weeks, locale, zone, activityWeek.start) { activityWeekStart = it }
                    }
                    item("activity_calendar") {
                        ProgressCalendar(activityWeek, zone, now, plan?.plan, ownedArchive, legacyRecords, date) { selectedAttempt = it.id }
                    }
                    item("plan") {
                        ProgressPlanCard(
                            progress = plan,
                            version = plan?.let { plans?.versionNumber(it.plan.id) },
                            loading = plans?.loading == true,
                            unavailable = uid != null && (plans == null || plans.failed || plans.remoteNotChecked),
                            hasSavedPlans = planArchive?.plans?.any { it.uid == uid } == true,
                            onPlan = onPlan,
                            onCreatePlan = onCreatePlan,
                            locale = locale,
                        )
                    }

                    item("history_header") {
                        val totalCount = attempts.size + legacyRecords.orEmpty().size
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                tr("Lịch sử gần đây", "Recent workouts"),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.text,
                            )
                            if (totalCount > 0) {
                                Text(
                                    tr("$totalCount buổi", "$totalCount sessions"),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = palette.muted,
                                )
                            }
                        }
                    }

                    val showHistoryStatus = history.load != ProgressLoad.Ready ||
                        (attempts.isEmpty() && legacyRecords.orEmpty().isEmpty()) ||
                        (shared != null && shared.sync in listOf(HistorySyncState.Pending, HistorySyncState.AccessDenied, HistorySyncState.Error, HistorySyncState.Conflict))

                    if (showHistoryStatus) {
                        item("history") {
                            ProfileCard {
                                when (history.load) {
                                    ProgressLoad.Unavailable -> Text(
                                        tr("Chưa có dữ liệu lịch sử tập.", "Workout history is not available yet."),
                                        Modifier.testTag("progress_history_unavailable"),
                                        color = palette.muted,
                                    )
                                    ProgressLoad.Loading -> {
                                        LinearProgressIndicator(Modifier.fillMaxWidth())
                                        Text(tr("Đang tải lịch sử…", "Loading history…"), color = palette.muted)
                                    }
                                    ProgressLoad.Failed -> {
                                        Text(tr("Không thể tải lịch sử tập.", "Could not load workout history."), color = palette.danger)
                                        TextButton(
                                            onClick = { if (shared != null) scope.launch { shared.retry() } else retry++ },
                                            modifier = Modifier.testTag("history_retry"),
                                        ) { Text(tr("Thử lại", "Retry")) }
                                    }
                                    ProgressLoad.Ready -> if (attempts.isEmpty() && legacyRecords.orEmpty().isEmpty()) {
                                        Text(
                                            tr("Bạn chưa hoàn thành buổi tập nào. Bắt đầu từ tab Kế hoạch nhé!", "No completed workouts yet. Start one from Plan!"),
                                            Modifier.testTag("progress_history_empty"),
                                            color = palette.muted,
                                        )
                                    }
                                }
                                if (shared != null) WorkoutHistorySyncNotice(shared)
                            }
                        }
                    }

                    items(visibleAttempts, key = { "attempt:${it.id}" }) { attempt ->
                        ProgressAttemptCard(attempt, checkNotNull(ownedArchive).state(attempt), date, language) {
                            selectedAttempt = attempt.id
                        }
                    }

                    if (attempts.size > 5) {
                        item("history_toggle") {
                            TextButton(
                                onClick = { showAllHistory = !showAllHistory },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
                            ) {
                                Text(
                                    if (showAllHistory) tr("Thu gọn lịch sử", "Show less")
                                    else tr("Xem tất cả (${attempts.size} buổi)", "View all (${attempts.size} sessions)"),
                                    color = palette.accent,
                                )
                            }
                        }
                    }

                    items(legacyRecords.orEmpty(), key = { "record:${it.sessionId}" }) { record ->
                        ProfileCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(date.format(Date(record.occurredAtMillis)), style = MaterialTheme.typography.titleSmall, color = palette.text)
                                Text(tr("Đã xong", "Done"), style = MaterialTheme.typography.labelMedium, color = palette.accent)
                            }
                        }
                    }

                    if (history.load == ProgressLoad.Ready) {
                        item("overview") { ProgressOverviewCard(stats) }
                    }

                    item("home") {
                        TextButton(
                            onClick = onHome,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp).testTag("progress_open_home"),
                        ) {
                            Text(tr("Về Trang chủ", "Back to Home"), color = palette.muted)
                        }
                    }
                }
            }
            val attempt = attempts.firstOrNull { it.id == selectedAttempt }
            if (attempt != null && ownedArchive != null) {
                ProgressAttemptDetails(attempt, ownedArchive.state(attempt), date, language) { selectedAttempt = null }
            }
        }
    }
}
