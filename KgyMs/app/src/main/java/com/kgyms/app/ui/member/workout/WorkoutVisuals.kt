package com.kgyms.app.ui.member.workout

import androidx.compose.foundation.Image
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kgyms.app.R
import com.kgyms.app.data.model.ExerciseUiModel
import com.kgyms.app.data.model.WorkoutSummaryUiModel
import com.kgyms.app.ui.components.InlineExerciseVideo
import com.kgyms.app.ui.components.VideoLabels
import com.kgyms.app.viewmodel.workout.ExerciseVideoStatus
import com.kgyms.app.ui.member.MemberDarkSuccess
import com.kgyms.app.ui.member.LocalMemberDesign
import com.kgyms.app.ui.member.MemberCompactCardShape
import com.kgyms.app.ui.member.FitnessTone
import com.kgyms.app.ui.member.memberDesign
import com.kgyms.app.ui.member.MemberContentPhoto
import com.kgyms.app.ui.member.plan.planHeroImage
import com.kgyms.app.ui.member.profile.LocalProfilePalette
import com.kgyms.app.ui.member.profile.profileText as tr
import com.kgyms.app.ui.member.MemberIconButton as IconButton

@Composable
internal fun WorkoutHeader(
    title: String,
    onBack: () -> Unit,
    tag: String = "workout_back",
    enabled: Boolean = true,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack, enabled = enabled, modifier = Modifier.testTag(tag)) {
            Icon(painterResource(R.drawable.home_icon_arrow), tr("Quay lại", "Back"), Modifier.size(22.dp).rotate(180f))
        }
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        actions()
    }
}

@Composable
internal fun exerciseSuccessInk(): Color =
    LocalMemberDesign.current?.success?.ink
        ?: if (LocalProfilePalette.current.background.luminance() < .5f) MemberDarkSuccess else Color(0xFF14745D)

internal fun exercisePhoto(id: String): Int? = when (id) {
    "squat" -> R.drawable.exercise_goblet_squat
    "plank" -> R.drawable.exercise_forearm_plank
    "bridge" -> R.drawable.exercise_glute_bridge
    "split-squat" -> R.drawable.exercise_split_squat
    "press" -> R.drawable.exercise_dumbbell_chest_press
    "row" -> R.drawable.exercise_seated_cable_row
    "curl" -> R.drawable.exercise_dumbbell_curl
    "incline-push-up" -> R.drawable.exercise_incline_push_up
    "tempo-squat" -> R.drawable.exercise_tempo_squat
    "incline-db-press" -> R.drawable.exercise_incline_db_press
    "lat-pulldown" -> R.drawable.exercise_lat_pulldown
    "pull-up" -> R.drawable.exercise_pull_up
    "lateral-raise" -> R.drawable.exercise_lateral_raise
    "db-shoulder-press" -> R.drawable.exercise_db_shoulder_press
    "hammer-curl" -> R.drawable.exercise_hammer_curl
    "triceps-pressdown" -> R.drawable.exercise_triceps_pressdown
    "step-up" -> R.drawable.exercise_step_up
    "seated-leg-curl" -> R.drawable.exercise_seated_leg_curl
    "db-romanian-deadlift" -> R.drawable.exercise_db_romanian_deadlift
    "single-leg-rdl" -> R.drawable.exercise_single_leg_rdl
    "side-lying-hip-abduction" -> R.drawable.exercise_side_lying_hip_abduction
    "standing-calf-raise" -> R.drawable.exercise_standing_calf_raise
    "dead-bug" -> R.drawable.exercise_dead_bug
    "bird-dog" -> R.drawable.exercise_bird_dog
    "suitcase-carry" -> R.drawable.exercise_suitcase_carry
    "db-squat-to-press" -> R.drawable.exercise_db_squat_to_press
    else -> null
}

@Composable
internal fun ExerciseThumbnail(exercise: ExerciseUiModel, modifier: Modifier = Modifier) {
    val palette = LocalProfilePalette.current
    val photo = exercisePhoto(exercise.id)
    val photoMatte = LocalMemberDesign.current?.mediaMatte
        ?: if (palette.background.luminance() < .5f) MaterialTheme.colorScheme.surfaceContainerHigh else Color(0xFFD6CCDE)
    Box(modifier.background(if (photo == null) palette.tint else photoMatte), contentAlignment = Alignment.Center) {
        if (photo != null) {
            MemberContentPhoto("exercise:${exercise.id}", photo, modifier = Modifier.fillMaxSize(), scale = ContentScale.Fit)
        } else {
            // The catalog's generic vectors are not photographs of these exercises.
            Icon(painterResource(R.drawable.home_icon_workout), null, Modifier.fillMaxHeight(.42f).aspectRatio(1f), tint = palette.accent)
        }
    }
}

@Composable
internal fun ExerciseCard(
    exercise: ExerciseUiModel,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    done: Boolean = false,
    enabled: Boolean = true,
    detail: String = exercise.muscleGroup.localized(),
) {
    val p = LocalProfilePalette.current
    Surface(onClick = onClick, enabled = enabled, modifier = modifier.testTag(tag),
        color = p.card, shape = MemberCompactCardShape,
        border = BorderStroke(1.dp, p.border), shadowElevation = 1.dp) {
        Column {
            ExerciseThumbnail(exercise, Modifier.fillMaxWidth().aspectRatio(1.12f))
            Column(Modifier.padding(horizontal = 10.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(exercise.title.localized(), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                if (detail.isNotBlank()) Text(detail, style = MaterialTheme.typography.bodySmall, color = p.muted)
                if (done) Text(tr("✓ Đã tập", "✓ Done"), style = MaterialTheme.typography.labelSmall, color = exerciseSuccessInk())
            }
        }
    }
}

/** A workout photo may represent equipment rather than an individual movement. */
@Composable
internal fun WorkoutArtwork(workout: WorkoutSummaryUiModel?, modifier: Modifier = Modifier) {
    val image = if (workout?.thumbnailRes == R.drawable.home_workout_upper_body) {
        if (LocalMemberDesign.current != null) R.drawable.member_workout_upper_body else R.drawable.home_workout_upper_body
    } else planHeroImage()
    Image(painterResource(image), null, modifier.clip(RoundedCornerShape(18.dp)), contentScale = ContentScale.Crop,
        alignment = Alignment.CenterEnd)
}

@Composable
internal fun ExerciseMetrics(exercise: ExerciseUiModel) {
    val design = memberDesign()
    val amount = exercise.reps.trim()
    val quantity = amount.removeSuffix(" / side")
    val perSide = quantity != amount
    val seconds = quantity.endsWith(" s")
    val amountLabel = when {
        seconds && perSide -> tr("Giây / bên", "Seconds / side")
        seconds -> tr("Giây / hiệp", "Seconds / set")
        perSide -> tr("Lần / bên", "Reps / side")
        else -> tr("Lần / hiệp", "Reps / set")
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        @Composable fun RowScope.Metric(value: String, label: String, tone: FitnessTone) {
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(tone.surface)
                    .padding(horizontal = 4.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, color = tone.ink)
                Text(label, style = MaterialTheme.typography.labelSmall, color = tone.ink, textAlign = TextAlign.Center)
            }
        }
        Metric(exercise.sets.toString(), tr("Hiệp", "Sets"), design.activity)
        if (quantity.isNotBlank()) Metric(quantity.removeSuffix(" s"), amountLabel, design.success)
        if (exercise.restSeconds > 0) Metric(exercise.restSeconds.toString(), tr("Giây nghỉ", "Seconds rest"), design.energy)
    }
}

@Composable
internal fun ExerciseGuideVideo(url: String) {
    InlineExerciseVideo(url, VideoLabels(
        fullscreen = tr("Toàn màn hình", "Fullscreen"),
        exitFullscreen = tr("Thu nhỏ", "Exit fullscreen"),
        paused = tr("Chạm để phát", "Tap to play"),
        error = tr("Không phát được video. Kiểm tra mạng rồi thử lại.", "Could not play the video. Check your connection and retry."),
    ), Modifier.fillMaxWidth().aspectRatio(16f / 9).clip(RoundedCornerShape(18.dp)))
}

@Composable
internal fun GuideCover(exercise: ExerciseUiModel, onPlay: (() -> Unit)?, modifier: Modifier = Modifier) {
    val p = LocalProfilePalette.current
    val playBackground = (if (p.background.luminance() < .5f) p.background else p.text).copy(alpha = .8f)
    val content: @Composable () -> Unit = {
        Box(Modifier.fillMaxWidth().aspectRatio(1.65f), contentAlignment = Alignment.Center) {
            ExerciseThumbnail(exercise, Modifier.matchParentSize())
            if (onPlay != null) Surface(shape = CircleShape, color = playBackground) {
                Icon(painterResource(R.drawable.home_icon_play), tr("Phát hướng dẫn", "Play guide"),
                    Modifier.padding(14.dp).size(25.dp), tint = Color.White)
            }
        }
    }
    val shape = RoundedCornerShape(18.dp)
    if (onPlay == null) Surface(modifier.fillMaxWidth(), shape = shape, color = p.tint, content = content)
    else Surface(onClick = onPlay, modifier = modifier.fillMaxWidth(), shape = shape, color = p.tint, content = content)
}

@Composable
internal fun ExerciseVideoNotice(status: ExerciseVideoStatus) {
    val label = when (status) {
        ExerciseVideoStatus.Loading -> tr("Đang tải liên kết video…", "Loading video link…")
        ExerciseVideoStatus.Missing -> tr("Chưa có video. Bạn có thể xem hướng dẫn bằng chữ.", "No video yet. Follow the written guide.")
        ExerciseVideoStatus.Offline -> tr("Đang ngoại tuyến. Bạn có thể xem hướng dẫn bằng chữ.", "Offline. The written guide is available.")
        ExerciseVideoStatus.Error -> tr("Không tải được liên kết video.", "Could not load the video link.")
        ExerciseVideoStatus.Available -> return
    }
    Text(label, Modifier.testTag("exercise_video_${status.name.lowercase()}"),
        color = LocalProfilePalette.current.muted, style = MaterialTheme.typography.bodySmall)
}
