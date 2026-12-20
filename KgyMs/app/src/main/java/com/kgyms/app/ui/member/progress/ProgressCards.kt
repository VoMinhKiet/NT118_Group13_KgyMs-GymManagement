@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.kgyms.app.ui.member.progress

import com.kgyms.app.ui.member.MemberButton as Button
import com.kgyms.app.ui.member.memberElevatedSurface
import com.kgyms.app.ui.member.memberDesign
import com.kgyms.app.ui.member.MemberFeatureCard
import com.kgyms.app.ui.member.MemberFeatureHighlight
import com.kgyms.app.ui.member.MemberFeatureInk
import com.kgyms.app.ui.member.MemberFeatureMuted
import com.kgyms.app.ui.member.isMemberLightTheme
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import com.kgyms.app.ui.member.workout.WorkoutArtwork
import com.kgyms.app.ui.member.workout.exerciseSuccessInk
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kgyms.app.data.model.AttemptState
import com.kgyms.app.data.model.PlanDates
import com.kgyms.app.data.model.WorkoutAttempt
import com.kgyms.app.data.model.WorkoutCompletion
import com.kgyms.app.data.reference.WorkoutReferenceCatalog
import com.kgyms.app.ui.member.profile.LocalProfileLanguage
import com.kgyms.app.ui.member.profile.LocalProfilePalette
import com.kgyms.app.ui.member.profile.ProfileCard
import com.kgyms.app.ui.member.profile.profileText as tr
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import com.kgyms.app.ui.member.MemberOutlinedButton as OutlinedButton

@Composable
internal fun ProgressWeeklyCard(stats: ProgressAnalytics, date: DateFormat, load: ProgressLoad) {
    val week = stats.currentWeek
    val target = stats.target
    val completed = week.completed
    val remaining = stats.remaining

    MemberFeatureCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    tr("Mục tiêu tuần này", "This week's goal"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MemberFeatureInk,
                )
                Text(
                    "${date.format(Date(week.start))} – ${date.format(Date(week.endExclusive - 1))}",
                    color = MemberFeatureMuted,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (target > 0) {
                Surface(
                    color = MemberFeatureInk.copy(alpha = .12f),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.testTag("progress_weekly_target"),
                ) {
                    Text(
                        tr("$target buổi mỗi tuần", "$target sessions per week"),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = MemberFeatureInk,
                    )
                }
            } else {
                Text(
                    tr("Chưa đặt mục tiêu", "No target yet"),
                    Modifier.testTag("progress_weekly_target"),
                    style = MaterialTheme.typography.labelMedium,
                    color = MemberFeatureMuted,
                )
            }
        }

        if (completed == null) {
            val unread = when (load) {
                ProgressLoad.Loading -> tr("Đang tải kết quả tuần này…", "Loading this week's results…")
                ProgressLoad.Failed -> tr("Không thể tải kết quả tuần này.", "Could not load this week's results.")
                else -> tr("Chưa có số liệu tuần này.", "This week's results are unavailable.")
            }
            Text(unread, color = MemberFeatureMuted, style = MaterialTheme.typography.bodyMedium)
        } else {
            Row(Modifier.fillMaxWidth().testTag("progress_completed"),
                horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
                if (target > 0) {
                    val ratio = (completed.toFloat() / target).coerceIn(0f, 1f)
                    Box(Modifier.size(72.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(progress = { ratio }, modifier = Modifier.fillMaxSize(),
                            color = MemberFeatureHighlight, trackColor = MemberFeatureInk.copy(alpha = .24f), strokeWidth = 8.dp)
                        if (remaining == 0) Text("✓", color = MemberFeatureHighlight, style = MaterialTheme.typography.headlineSmall)
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(if (target > 0) "$completed / $target" else "$completed", Modifier.testTag("history_reported_unique"),
                        style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = MemberFeatureInk)
                    Text(tr("buổi đã tập", "sessions"), Modifier.testTag("history_completed_label"),
                        style = MaterialTheme.typography.bodySmall, color = MemberFeatureMuted)
                    if (remaining != null) Text(
                        if (remaining == 0) tr("Đạt mục tiêu!", "Goal reached!") else tr("Còn $remaining buổi", "$remaining left"),
                        Modifier.testTag("progress_weekly_remaining"),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isMemberLightTheme()) MemberFeatureHighlight else MemberFeatureMuted,
                    )
                }
            }
        }
    }
}

@Composable
internal fun ProgressOverviewCard(stats: ProgressAnalytics) {
    ProfileCard {
        Text(tr("Tổng quan quá trình tập", "Training overview"), style = MaterialTheme.typography.titleMedium)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CompactStatTile(
                label = tr("Tổng buổi", "Sessions"),
                value = stats.totalSessions?.toString() ?: "—",
                tag = "progress_total_sessions",
                modifier = Modifier.weight(1f),
            )
            CompactStatTile(
                label = tr("Bài đã tập", "Exercises"),
                value = stats.performedExercises?.toString() ?: "—",
                tag = "progress_exercises_performed",
                modifier = Modifier.weight(1f),
            )
            CompactStatTile(
                label = tr("Tuần đạt", "Weeks hit"),
                value = stats.weeksAtCurrentTarget?.let { "$it/${stats.weeks.size}" } ?: "—",
                tag = "progress_weeks_at_target",
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun CompactStatTile(label: String, value: String, tag: String, modifier: Modifier = Modifier) {
    val p = LocalProfilePalette.current
    Surface(
        color = p.tint,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                value,
                modifier = Modifier.testTag(tag),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = p.text,
                maxLines = 1,
            )
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = p.muted,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ProgressPillBar(ratio: Float, modifier: Modifier = Modifier) {
    val p = LocalProfilePalette.current
    val clamped = ratio.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .height(9.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(memberElevatedSurface(p.tint)),
    ) {
        if (clamped > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(clamped)
                    .clip(RoundedCornerShape(999.dp))
                    .background(MaterialTheme.colorScheme.tertiary),
            )
        }
    }
}

@Composable
internal fun ProgressActivityCard(weeks: List<ProgressWeek>, locale: Locale, zone: TimeZone, selected: Long, onSelect: (Long) -> Unit) {
    val p = LocalProfilePalette.current
    val activity = memberDesign().activity
    val shortDate = remember(locale, zone) {
        SimpleDateFormat(if (locale.language == "vi") "d/M" else "M/d", locale).apply { timeZone = zone }
    }
    val longDate = remember(locale, zone) { DateFormat.getDateInstance(DateFormat.MEDIUM, locale).apply { timeZone = zone } }
    var showAllWeeks by rememberSaveable { mutableStateOf(false) }
    val displayed = if (showAllWeeks || weeks.size <= 4) weeks else weeks.takeLast(4)
    val scale = (displayed.mapNotNull { it.completed }.maxOrNull() ?: 0).coerceAtLeast(1)

    ProfileCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    tr("Nhịp độ tập", "Workout rhythm"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = p.text,
                )
                Text(
                    tr("Số buổi hoàn thành mỗi tuần", "Completed sessions per week"),
                    color = p.muted,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (weeks.size > 4) {
                Surface(
                    color = p.tint,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable { showAllWeeks = !showAllWeeks },
                ) {
                    Text(
                        if (showAllWeeks) tr("Thu gọn 4 tuần", "Last 4w") else tr("Xem ${weeks.size} tuần", "Show ${weeks.size}w"),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = p.accent,
                    )
                }
            }
        }

        Column(Modifier.fillMaxWidth().testTag("progress_activity_chart"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            displayed.chunked(4).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { week ->
                        val isCurrent = week == weeks.lastOrNull()
                        val active = week.start == selected
                        val count = week.completed
                        val start = longDate.format(Date(week.start))
                        val end = longDate.format(Date(week.endExclusive - 1))
                        val description = if (count == null) tr("Tuần $start đến $end, chưa có số liệu", "Week $start to $end, data unavailable")
                        else tr("Tuần $start đến $end, $count buổi hoàn thành", "Week $start to $end, $count completed sessions")
                        val barColor = if (active) activity.ink else activity.fill
                        Column(
                            modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                                .background(if (active) activity.surface else p.card)
                                .selectable(active, role = Role.Tab, onClick = { onSelect(week.start) })
                                .semantics { contentDescription = description }.testTag("progress_activity_week_${week.start}").padding(vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                count?.toString() ?: "—",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                color = if (isCurrent) activity.ink else p.text,
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.58f)
                                    .height(84.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(memberElevatedSurface(p.tint)),
                                contentAlignment = Alignment.BottomCenter,
                            ) {
                                if (count != null && count > 0) {
                                    val height = (84.dp * (count.toFloat() / scale)).coerceAtLeast(10.dp)
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(height)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(barColor),
                                    )
                                }
                            }
                            Text(
                                if (isCurrent) tr("Tuần này", "Now") else shortDate.format(Date(week.start)),
                                textAlign = TextAlign.Center,
                                color = if (isCurrent) p.accent else p.muted,
                                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ProgressPlanCard(
    progress: PlanProgress?,
    version: Int?,
    loading: Boolean,
    unavailable: Boolean,
    hasSavedPlans: Boolean,
    onPlan: () -> Unit,
    onCreatePlan: () -> Unit,
    locale: Locale,
) {
    val p = LocalProfilePalette.current
    ProfileCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                tr("Kế hoạch đang tập", "Active plan"),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = p.text,
            )
            if (progress != null) {
                val level = progress.plan.config.level.label.inLanguage(LocalProfileLanguage.current)
                Surface(color = p.tint, shape = RoundedCornerShape(999.dp)) {
                    Text(
                        level,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = p.accent,
                    )
                }
            }
        }

        when {
            loading -> {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text(tr("Đang tải kế hoạch…", "Loading plan…"), color = p.muted, style = MaterialTheme.typography.bodySmall)
            }
            progress != null -> {
                val plan = progress.plan
                val zone = PlanDates.zone(plan.config.zoneId)
                val date = remember(locale, zone) { DateFormat.getDateInstance(DateFormat.MEDIUM, locale).apply { timeZone = zone } }
                val start = date.format(Date(PlanDates.millis(plan.config.startDate, plan.config.zoneId)))
                val ratio = if (progress.completed != null && progress.scheduled > 0) {
                    (progress.completed.toFloat() / progress.scheduled).coerceIn(0f, 1f)
                } else 0f

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            if (version == null) tr("Lịch tập cá nhân", "Personal plan") else tr("Lịch tập #$version", "Plan #$version"),
                            Modifier.testTag("progress_plan_title"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = p.text,
                        )
                        Text(tr("Bắt đầu $start", "Starts $start"), color = p.muted, style = MaterialTheme.typography.bodySmall)
                    }
                    Text(
                        "${progress.completed ?: "—"} / ${progress.scheduled}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = p.accent,
                    )
                }

                ProgressPillBar(ratio = ratio, modifier = Modifier.fillMaxWidth().testTag("progress_plan_bar"))

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CompactStatTile(
                        label = tr("Đã tập", "Done"),
                        value = progress.completed?.toString() ?: "—",
                        tag = "progress_plan_completed",
                        modifier = Modifier.weight(1f),
                    )
                    CompactStatTile(
                        label = tr("Sắp tới", "Upcoming"),
                        value = progress.upcoming.toString(),
                        tag = "progress_plan_upcoming",
                        modifier = Modifier.weight(1f),
                    )
                    if ((progress.pastIncomplete ?: 0) > 0) {
                        CompactStatTile(
                            label = tr("Bỏ lỡ", "Missed"),
                            value = progress.pastIncomplete.toString(),
                            tag = "progress_plan_past",
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        CompactStatTile(
                            label = tr("Tổng buổi", "Total"),
                            value = progress.scheduled.toString(),
                            tag = "progress_plan_scheduled",
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                OutlinedButton(
                    onClick = onPlan,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp).testTag("progress_open_plan"),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text(tr("Xem lịch tập", "View plan"))
                }
            }
            unavailable -> {
                Text(
                    tr("Chưa tải được kế hoạch. Mở tab Kế hoạch để kiểm tra.", "Plan unavailable. Open Plan tab to check."),
                    color = p.muted,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.testTag("progress_plan_unavailable"),
                )
                OutlinedButton(
                    onClick = onPlan,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp).testTag("progress_open_plan"),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text(tr("Mở Kế hoạch", "Open Plan"))
                }
            }
            hasSavedPlans -> {
                Text(tr("Bạn chưa chọn lịch tập nào để áp dụng.", "No active plan selected yet."), color = p.muted, style = MaterialTheme.typography.bodySmall)
                OutlinedButton(
                    onClick = onPlan,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp).testTag("progress_open_plan"),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text(tr("Chọn lịch tập", "Choose plan"))
                }
            }
            else -> {
                Text(
                    tr("Tạo lịch tập cá nhân để theo dõi buổi tập mỗi ngày.", "Create a personal plan to track your daily sessions."),
                    color = p.muted,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.testTag("progress_plan_empty"),
                )
                Button(
                    onClick = onCreatePlan,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("progress_create_plan"),
                ) {
                    Text(tr("Tạo kế hoạch ngay", "Create workout plan"))
                }
            }
        }
    }
}

@Composable
private fun attemptTitle(attempt: WorkoutAttempt, language: String): String =
    (if (language == "vi") attempt.titleVi else attempt.titleEn).ifBlank { tr("Buổi tập", "Workout session") }

@Composable
private fun attemptStatus(attempt: WorkoutAttempt, status: AttemptState): String = when (attempt.completion) {
    WorkoutCompletion.None -> tr("Không tính tiến độ", "Not counted")
    WorkoutCompletion.Partial -> tr("Tập một phần", "Partial workout")
    WorkoutCompletion.Complete -> when (status) {
        AttemptState.LocalPending -> tr("Chờ đồng bộ", "Pending sync")
        AttemptState.SelfReported, AttemptState.Confirmed -> tr("Đã hoàn thành", "Completed")
    }
}

@Composable
internal fun ProgressAttemptCard(attempt: WorkoutAttempt, status: AttemptState, date: DateFormat, language: String,
    tag: String = "history_attempt_${attempt.id}", onOpen: () -> Unit) {
    val p = LocalProfilePalette.current
    val done = attempt.performedCount
    val confirmed = status == AttemptState.Confirmed && attempt.completion == WorkoutCompletion.Complete
    Surface(
        onClick = onOpen,
        color = p.card,
        contentColor = p.text,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, p.border),
        modifier = Modifier.fillMaxWidth().testTag(tag),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WorkoutArtwork(null, Modifier.size(42.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    attemptTitle(attempt, language),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${date.format(Date(attempt.finishedAt))} · " + tr("$done/${attempt.exercises.size} bài", "$done/${attempt.exercises.size} exercises"),
                    style = MaterialTheme.typography.bodySmall,
                    color = p.muted,
                )
            }
            Surface(
                color = p.tint,
                shape = RoundedCornerShape(999.dp),
            ) {
                Text(
                    attemptStatus(attempt, status),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = if (confirmed) exerciseSuccessInk() else p.accent,
                )
            }
            Text("›", style = MaterialTheme.typography.titleMedium, color = p.muted)
        }
    }
}

@Composable
internal fun ProgressAttemptDetails(attempt: WorkoutAttempt, status: AttemptState, date: DateFormat, language: String, onDismiss: () -> Unit) {
    val p = LocalProfilePalette.current
    val exerciseNames = remember { WorkoutReferenceCatalog.snapshot().exercises.associate { it.id to it.title } }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = memberElevatedSurface(p.card),
        contentColor = p.text,
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth().fillMaxHeight(0.75f).testTag("progress_attempt_detail"),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(attemptTitle(attempt, language), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(date.format(Date(attempt.finishedAt)), color = p.muted, style = MaterialTheme.typography.bodySmall)
                        Surface(color = p.tint, shape = RoundedCornerShape(999.dp)) {
                            Text(
                                attemptStatus(attempt, status),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = p.accent,
                            )
                        }
                    }
                    if (attempt.exercises.isNotEmpty()) {
                        Text(tr("Đã tập ${attempt.performedCount}/${attempt.exercises.size} bài",
                            "${attempt.performedCount}/${attempt.exercises.size} exercises done"), color = p.muted)
                    }
                }
            }
            if (attempt.exercises.isEmpty()) {
                item {
                    Text(tr("Không có chi tiết bài tập cho buổi này.", "No exercise details for this session."), color = p.muted)
                }
            }
            items(attempt.exercises) { exercise ->
                val name = exerciseNames[exercise.id]?.inLanguage(language)
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp).testTag("progress_detail_exercise_${exercise.id}"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        name ?: tr("Bài tập đã xóa khỏi thư viện", "Exercise removed from library"),
                        modifier = Modifier.weight(1f).padding(end = 12.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                    Surface(
                        color = p.tint,
                        shape = RoundedCornerShape(999.dp),
                    ) {
                        Text(
                            if (exercise.performed) tr("Đã tập", "Done") else tr("Bỏ qua", "Skipped"),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (exercise.performed) MaterialTheme.colorScheme.tertiary else p.muted,
                        )
                    }
                }
                HorizontalDivider(color = p.border)
            }
            item {
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp).testTag("progress_close_detail"),
                ) {
                    Text(tr("Đóng", "Close"))
                }
            }
        }
    }
}
