package com.kgyms.app.ui.member.progress

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kgyms.app.data.model.PersonalPlan
import com.kgyms.app.data.model.PlanDates
import com.kgyms.app.data.model.WorkoutAttempt
import com.kgyms.app.data.model.WorkoutCompletion
import com.kgyms.app.data.model.WorkoutHistoryArchive
import com.kgyms.app.data.model.WorkoutRecord
import com.kgyms.app.ui.member.plan.planDayName
import com.kgyms.app.ui.member.profile.LocalProfileLanguage
import com.kgyms.app.ui.member.profile.LocalProfilePalette
import com.kgyms.app.ui.member.profile.ProfileCard
import com.kgyms.app.ui.member.profile.profileText as tr
import com.kgyms.app.ui.member.workout.exerciseSuccessInk
import java.text.DateFormat
import java.util.TimeZone

@Composable
internal fun ProgressCalendar(
    week: ProgressWeek,
    zone: TimeZone,
    now: Long,
    plan: PersonalPlan?,
    archive: WorkoutHistoryArchive?,
    legacyRecords: List<WorkoutRecord>?,
    dateFormat: DateFormat,
    onAttempt: (WorkoutAttempt) -> Unit,
) {
    val p = LocalProfilePalette.current
    val language = LocalProfileLanguage.current
    val today = PlanDates.date(now, zone.id)
    val days = remember(week.start, zone) {
        val start = PlanDates.date(week.start, zone.id)
        List(7) { PlanDates.add(start, it, zone.id) }
    }
    val byDay = remember(archive, zone) {
        archive?.attempts.orEmpty().filter { it.completion != WorkoutCompletion.None }
            .groupBy { PlanDates.date(it.finishedAt, zone.id) }
    }
    val legacyByDay = remember(legacyRecords, zone) { legacyRecords.orEmpty().groupBy { PlanDates.date(it.occurredAtMillis, zone.id) } }
    val scheduled = remember(plan) { plan?.sessions.orEmpty().mapTo(mutableSetOf()) { it.date } }
    val end = remember(plan) { plan?.config?.let { PlanDates.add(it.startDate, 28, it.zoneId) } }
    val completeHistory = archive?.remoteKnown == true || legacyRecords != null
    var selected by rememberSaveable(week.start) { mutableStateOf<String?>(null) }
    fun hasWorkout(day: String) = !byDay[day].isNullOrEmpty() || !legacyByDay[day].isNullOrEmpty()
    val status: @Composable (String) -> String = { day ->
        when {
            hasWorkout(day) -> tr("Đã tập", "Workout recorded")
            day in scheduled && day > today -> tr("Có lịch tập", "Workout scheduled")
            !completeHistory && day <= today -> tr("Chưa có dữ liệu", "Data unavailable")
            day in scheduled -> tr("Chưa tập", "Not completed")
            plan != null && end != null && day >= plan.config.startDate && day < end -> tr("Ngày nghỉ", "Rest day")
            day > today -> tr("Sắp tới", "Upcoming")
            else -> tr("Không có buổi tập", "No recorded workout")
        }
    }

    ProfileCard {
        Text(tr("Lịch hoạt động", "Activity calendar"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            Row(
                Modifier.horizontalScroll(rememberScrollState()).width(maxOf(maxWidth, 48.dp * 7 + 12.dp))
                    .selectableGroup().testTag("progress_activity_calendar"),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                days.forEach { day ->
                    val active = day == selected
                    val workout = hasWorkout(day)
                    val dayLabel = planDayName(PlanDates.weekday(day, zone.id))
                    val state = status(day)
                    val description = "$dayLabel, ${PlanDates.display(day)}, $state"
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(11.dp)).background(if (active) p.tint else p.card)
                            .selectable(selected = active, role = Role.RadioButton, onClick = { selected = day })
                            .semantics { contentDescription = description }.testTag("progress_activity_day_$day")
                            .heightIn(min = 54.dp).padding(vertical = 5.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(dayLabel, style = MaterialTheme.typography.labelSmall, color = p.muted)
                        Text(day.takeLast(2), color = if (active || day == today) p.accent else p.text, style = MaterialTheme.typography.titleSmall)
                        Text(if (workout) "✓" else if (day in scheduled) "•" else " ",
                            color = if (workout) exerciseSuccessInk() else p.accent, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
        selected?.let { day ->
            Text("${PlanDates.display(day)} · ${status(day)}", Modifier.testTag("progress_activity_day_summary"),
                color = p.muted, style = MaterialTheme.typography.bodySmall)
            byDay[day].orEmpty().forEach { workout ->
                if (archive != null) ProgressAttemptCard(workout, archive.state(workout), dateFormat, language,
                    tag = "progress_day_attempt_${workout.id}", onOpen = { onAttempt(workout) })
            }
            legacyByDay[day].orEmpty().takeIf { it.isNotEmpty() }?.let { records ->
                Text(tr("${records.size} buổi đã ghi nhận", "${records.size} recorded sessions"),
                    style = MaterialTheme.typography.labelMedium, color = exerciseSuccessInk())
            }
        }
    }
}
