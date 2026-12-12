package com.kgyms.app.ui.member.workout

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.kgyms.app.R
import com.kgyms.app.data.model.HomeWeeklyGoal
import com.kgyms.app.ui.member.profile.LocalProfilePalette
import com.kgyms.app.ui.member.profile.LocalProfileLanguage
import com.kgyms.app.ui.member.profile.profileText as tr
import com.kgyms.app.data.model.ExerciseUiModel
import com.kgyms.app.data.model.SessionStatus
import com.kgyms.app.data.model.WorkoutSummaryUiModel
import com.kgyms.app.data.model.WorkoutText
import com.kgyms.app.ui.member.MemberTextButton as TextButton

@Composable internal fun WorkoutText.localized() = inLanguage(LocalProfileLanguage.current)

@Composable
internal fun GuidedExercise(
    exercise: ExerciseUiModel,
    index: Int,
    total: Int,
    done: Boolean,
    enabled: Boolean,
    video: com.kgyms.app.viewmodel.workout.ExerciseVideoGuide,
    onExternalVideo: (() -> Unit)?,
    onGuide: () -> Unit,
    onPrevious: (() -> Unit)?,
    onNext: (() -> Unit)?,
    onToggle: () -> Unit,
) {
    val p = LocalProfilePalette.current
    var playing by rememberSaveable(exercise.id, video.url) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().testTag("workout_focused_${exercise.id}"), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (video.url != null && playing) {
            key(exercise.id, video.url) { ExerciseGuideVideo(video.url) }
        } else {
            val play = video.url?.let { onExternalVideo ?: { playing = true } }
            GuideCover(exercise, onPlay = play, modifier = Modifier.testTag("workout_focused_media"))
            ExerciseVideoNotice(video.status)
        }
        Text(tr("Bài $index / $total", "Exercise $index / $total"), color = p.accent, style = MaterialTheme.typography.labelLarge)
        Text(exercise.title.localized(), style = MaterialTheme.typography.headlineSmall)
        Text("${exercise.muscleGroup.localized()} · ${exercise.equipment.localized()}", color = p.muted, style = MaterialTheme.typography.bodySmall)
        ExerciseMetrics(exercise)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedIconButton(onClick = { onPrevious?.invoke() }, enabled = onPrevious != null,
                modifier = Modifier.testTag("workout_previous_exercise")) {
                Icon(painterResource(R.drawable.home_icon_arrow), tr("Bài trước", "Previous exercise"),
                    Modifier.size(19.dp).rotate(180f))
            }
            if (!done) {
                Button(onClick = onToggle, enabled = enabled,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("workout_complete_exercise")) {
                    Text(tr("Hoàn thành bài này", "Complete this exercise"), textAlign = TextAlign.Center)
                }
            } else {
                Text(tr("✓ Đã tập", "✓ Done"), Modifier.weight(1f), color = exerciseSuccessInk(), textAlign = TextAlign.Center)
            }
            OutlinedIconButton(onClick = { onNext?.invoke() }, enabled = onNext != null,
                modifier = Modifier.testTag("workout_next_exercise")) {
                Icon(painterResource(R.drawable.home_icon_arrow), tr("Bài sau", "Next exercise"), Modifier.size(19.dp))
            }
        }
        TextButton(onClick = onGuide, modifier = Modifier.align(Alignment.CenterHorizontally).testTag("workout_exercise_guide")) {
            Text(tr("Xem hướng dẫn tập", "View exercise guide"))
        }
    }
}

@Composable
internal fun GuidedExerciseRow(
    exercise: ExerciseUiModel,
    index: Int,
    focused: Boolean,
    done: Boolean,
    showMark: Boolean,
    canMark: Boolean,
    onSelect: () -> Unit,
    onToggle: () -> Unit,
) {
    val p = LocalProfilePalette.current
    val name = exercise.title.localized()
    val status = when {
        focused && done -> tr("Đang xem · Đã tập", "Selected · Done")
        focused -> tr("Đang chọn", "Selected")
        done -> tr("Đã tập", "Done")
        else -> tr("Chưa tập", "Not done")
    }
    Surface(color = if (focused) p.tint else p.card, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, if (focused) p.accent else p.border)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).selectable(selected = focused, onClick = onSelect)
                    .heightIn(min = 48.dp).testTag("exercise_${exercise.id}").padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (showMark) Text(index.toString(), color = p.accent, style = MaterialTheme.typography.labelLarge)
                ExerciseThumbnail(exercise, Modifier.size(46.dp).clip(RoundedCornerShape(9.dp)))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(name, style = MaterialTheme.typography.titleSmall)
                    Text("${exercise.sets} × ${exercise.reps}", style = MaterialTheme.typography.bodySmall, color = p.muted)
                    if (showMark) Text(status, style = MaterialTheme.typography.labelMedium, color = if (done) exerciseSuccessInk() else if (focused) p.accent else p.muted)
                }
            }
            if (!showMark) {
                Icon(painterResource(R.drawable.home_icon_arrow), null, Modifier.padding(end = 12.dp).size(18.dp), tint = p.accent)
            } else {
                val toggleLabel = if (done) tr("Bỏ đánh dấu $name", "Unmark $name") else tr("Đánh dấu đã tập $name", "Mark $name done")
                Checkbox(done, onCheckedChange = { onToggle() }, enabled = canMark,
                    colors = CheckboxDefaults.colors(checkedColor = MaterialTheme.colorScheme.primary,
                        disabledCheckedColor = exerciseSuccessInk()),
                    modifier = Modifier.testTag("mark_${exercise.id}").semantics { contentDescription = toggleLabel })
            }
        }
    }
}

@Composable
internal fun WorkoutPanel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val p = LocalProfilePalette.current
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), color = p.card,
        contentColor = p.text, border = BorderStroke(1.dp, p.border)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

/** A projection of the existing goal calculation, never another goal state/source. */
@Composable
internal fun WorkoutGoalSummary(goal: HomeWeeklyGoal, available: Boolean = true) {
    val p = LocalProfilePalette.current
    if (!available) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("workout_history_unavailable")) {
            Text(tr("Mục tiêu tuần", "Weekly goal"), style = MaterialTheme.typography.titleMedium)
            Text(tr("${goal.target} buổi mỗi tuần", "${goal.target} sessions per week"), color = p.accent)
            Text(tr("Chưa cập nhật • Chưa kết nối lịch sử tập luyện.", "Not updated • Workout history is not connected."), color = p.muted)
        }
        return
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(tr("Mục tiêu tuần", "Weekly goal"), color = p.muted, style = MaterialTheme.typography.labelMedium)
            Text("${goal.completed} / ${goal.target}", color = p.text,
                style = MaterialTheme.typography.headlineSmall, modifier = Modifier.testTag("workout_weekly_goal_count"))
            Text(tr("buổi đã hoàn thành", "workouts completed"), color = p.muted, style = MaterialTheme.typography.bodySmall)
        }
        Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(progress = { goal.progress }, modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.secondary, trackColor = p.border, strokeWidth = 5.dp)
            Text("${goal.percentage}%", color = p.text, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
internal fun WorkoutBadge(text: String, modifier: Modifier = Modifier) {
    Surface(modifier, color = LocalProfilePalette.current.tint, shape = RoundedCornerShape(10.dp)) {
        Text(text, Modifier.padding(horizontal = 10.dp, vertical = 6.dp), color = LocalProfilePalette.current.accent,
            style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
internal fun WorkoutStatusBadge(status: SessionStatus) {
    val c = MaterialTheme.colorScheme
    val background = when (status) {
        SessionStatus.Confirmed -> c.tertiaryContainer
        SessionStatus.Booked -> c.secondaryContainer
        SessionStatus.Planned -> c.primaryContainer
    }
    val foreground = when (status) {
        SessionStatus.Confirmed -> c.onTertiaryContainer
        SessionStatus.Booked -> c.onSecondaryContainer
        SessionStatus.Planned -> c.onPrimaryContainer
    }
    Surface(color = background, contentColor = foreground, shape = RoundedCornerShape(8.dp)) {
        Text(statusLabel(status), Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
internal fun WorkoutTile(workout: WorkoutSummaryUiModel, subtitle: String? = null,
    tag: String = "session_${workout.id}", status: SessionStatus? = null, artwork: Boolean = false, onClick: () -> Unit) {
    val p = LocalProfilePalette.current
    Surface(onClick = onClick, shape = RoundedCornerShape(20.dp), color = p.card, contentColor = p.text,
        border = BorderStroke(1.dp, p.border), modifier = Modifier.fillMaxWidth().heightIn(min = 92.dp).testTag(tag)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (artwork) WorkoutArtwork(workout, Modifier.size(64.dp))
            else Image(painterResource(workout.thumbnailRes), null, Modifier.size(64.dp).clip(RoundedCornerShape(14.dp)), contentScale = ContentScale.Crop)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(workout.title.localized(), style = MaterialTheme.typography.titleSmall)
                Text("${workout.durationMinutes} ${tr("phút", "min")} · ${workout.exerciseCount} ${tr("bài", "exercises")}",
                    style = MaterialTheme.typography.bodySmall, color = p.muted)
                Text(subtitle ?: workout.level.label.localized(), style = MaterialTheme.typography.bodySmall, color = p.muted)
                if (status != null) WorkoutStatusBadge(status)
            }
            Icon(painterResource(R.drawable.home_icon_arrow), null, Modifier.size(18.dp), tint = p.accent)
        }
    }
}

@Composable internal fun statusLabel(status: SessionStatus) = when(status) {
    SessionStatus.Planned -> tr("Sắp tới", "Upcoming")
    SessionStatus.Booked -> tr("Đã đặt lịch", "Booked")
    SessionStatus.Confirmed -> tr("Hoàn thành", "Completed")
}
