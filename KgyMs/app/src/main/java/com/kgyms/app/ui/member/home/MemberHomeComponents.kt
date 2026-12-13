package com.kgyms.app.ui.member.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kgyms.app.R
import com.kgyms.app.ui.member.LocalMemberAvatar
import com.kgyms.app.ui.member.FitnessTone
import com.kgyms.app.ui.member.MemberCardShape
import com.kgyms.app.ui.member.MemberCompactCardShape
import com.kgyms.app.ui.member.MemberIconTile
import com.kgyms.app.ui.member.memberDesign
import com.kgyms.app.ui.member.profile.LocalProfileLanguage
import com.kgyms.app.ui.member.profile.LocalProfilePalette
import com.kgyms.app.ui.member.profile.ProfileAvatar
import com.kgyms.app.ui.member.profile.profileText as tr
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import com.kgyms.app.data.model.HomeActivityDay
import com.kgyms.app.data.model.HomeWeeklyGoal
import com.kgyms.app.ui.member.recommendation.WeeklyAchievement
import com.kgyms.app.ui.member.workout.exerciseSuccessInk
import com.kgyms.app.data.model.MemberHomeUiData
import com.kgyms.app.ui.member.MemberIconButton as IconButton

@Composable
internal fun HomeHeader(home: MemberHomeUiData, onProfile: () -> Unit, onNotifications: () -> Unit) {
    val p = LocalProfilePalette.current
    val avatar = LocalMemberAvatar.current
    val profileLabel = tr("Mở hồ sơ", "Open Profile")
    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(home.greeting, color = p.muted, style = MaterialTheme.typography.bodyMedium)
                Text(avatar?.name ?: home.memberName, color = p.text, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            }
            IconButton(onClick = onNotifications, modifier = Modifier.size(48.dp).testTag("home_notifications")) {
                Box {
                    Icon(painterResource(R.drawable.home_icon_notification), tr("Thông báo", "Notifications"),
                        tint = p.text, modifier = Modifier.size(22.dp))
                    if (home.notifications.any { !it.isRead }) Box(Modifier.align(Alignment.TopEnd).size(6.dp)
                        .background(MaterialTheme.colorScheme.secondary, CircleShape))
                }
            }
            Surface(onClick = onProfile, shape = CircleShape, color = p.card, contentColor = p.text,
                modifier = Modifier.size(48.dp).testTag("home_avatar")
                    .semantics { contentDescription = profileLabel }) {
                // Milestone 1 renderer and shared bitmap are deliberately unchanged.
                ProfileAvatar(home.avatarUri, home.initials, Modifier.fillMaxSize())
            }
        }
    }
}

@Composable
internal fun WeeklyGoalCard(goal: HomeWeeklyGoal, days: List<HomeActivityDay> = emptyList()) {
    val p = LocalProfilePalette.current
    val language = LocalProfileLanguage.current
    val dates = remember(goal.weekStartMillis, goal.weekEndMillis, language) {
        val format = SimpleDateFormat("dd/MM", if (language == "vi") Locale.forLanguageTag("vi-VN") else Locale.ENGLISH)
        "${format.format(Date(goal.weekStartMillis))} – ${format.format(Date(goal.weekEndMillis))}"
    }
    val achievement = WeeklyAchievement(goal.completed, goal.target)
    val standaloneCount = achievement.exceeded > 0 || goal.target == 0
    val goalDescription = if (standaloneCount) tr("${goal.completed} buổi hoàn thành tuần này", "${goal.completed} workouts completed this week")
        else tr("${goal.completed} trên ${goal.target} buổi hoàn thành tuần này", "${goal.completed} of ${goal.target} workouts completed this week")
    Surface(shape = MemberCardShape, color = p.card, border = BorderStroke(1.dp, p.border)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(tr("Mục tiêu tuần", "Weekly goal"), Modifier.weight(1f), color = p.text,
                    style = MaterialTheme.typography.titleMedium)
                Text(dates, color = p.muted, style = MaterialTheme.typography.labelSmall)
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(Modifier.weight(1f).semantics { contentDescription = goalDescription }) {
                    Text(if (standaloneCount) "${goal.completed}" else "${goal.completed} / ${goal.target}",
                        color = p.text, style = MaterialTheme.typography.headlineSmall)
                    Text(tr("buổi hoàn thành", "workouts completed"), color = p.muted, style = MaterialTheme.typography.bodySmall)
                    if (achievement.exceeded > 0) {
                        Text(tr("Mục tiêu tuần: ${goal.target} buổi", "Weekly target: ${goal.target} sessions"), color = p.muted)
                        Text(tr("Vượt mục tiêu ${achievement.exceeded} buổi", "${achievement.exceeded} sessions above target"), color = exerciseSuccessInk())
                    }
                }
                if (goal.target > 0) Box(Modifier.size(56.dp).testTag("home_weekly_goal"), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(progress = { achievement.progress }, modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.tertiary, trackColor = p.border, strokeWidth = 5.dp)
                    Text("${(achievement.progress * 100).roundToInt()}%", color = p.text, style = MaterialTheme.typography.labelLarge)
                }
            }
            if (days.isNotEmpty()) {
                HorizontalDivider(color = p.border)
                HomeWeeklyActivity(days)
            }
        }
    }
}

private data class HomeShortcut(
    val id: String,
    val label: String,
    val icon: Int,
    val tone: FitnessTone,
    val action: MemberHomeAction?,
)

@Composable
internal fun HomeQuickActions(onAction: (MemberHomeAction) -> Unit, onPT: () -> Unit) {
    val p = LocalProfilePalette.current
    val design = memberDesign()
    val primary = FitnessTone(p.accent, p.tint, p.accent)
    val shortcuts = listOf(
        HomeShortcut("workouts", tr("Tập luyện", "Workouts"), R.drawable.home_icon_workout, design.activity, MemberHomeAction.Workouts),
        HomeShortcut("nutrition", tr("Dinh dưỡng", "Nutrition"), R.drawable.home_icon_nutrition, primary, MemberHomeAction.Nutrition),
        HomeShortcut("progress", tr("Tiến độ", "Progress"), R.drawable.home_icon_progress, design.energy, MemberHomeAction.Progress),
        HomeShortcut("pt", tr("PT của tôi", "My trainer"), R.drawable.home_icon_pt, primary, null),
    )
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        shortcuts.forEach { shortcut ->
            Surface(onClick = { shortcut.action?.let(onAction) ?: onPT() },
                modifier = Modifier.weight(1f).fillMaxHeight().testTag("home_action_${shortcut.id}"),
                color = p.card, shape = MemberCompactCardShape, border = BorderStroke(1.dp, p.border)) {
                Column(Modifier.heightIn(min = 92.dp).padding(horizontal = 3.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    MemberIconTile(shortcut.icon, shortcut.tone)
                    Text(shortcut.label, color = p.text, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

@Composable
internal fun HomeMembershipCard(packageName: String, status: String, onClick: () -> Unit) {
    val p = LocalProfilePalette.current
    Surface(onClick = onClick, shape = RoundedCornerShape(20.dp), color = p.card,
        border = BorderStroke(1.dp, p.border), modifier = Modifier.fillMaxWidth().testTag("home_membership")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(tr("THẺ HỘI VIÊN", "MEMBERSHIP"), color = p.muted, style = MaterialTheme.typography.labelSmall)
                    Text(packageName, color = p.text, style = MaterialTheme.typography.titleMedium)
                }
                Icon(painterResource(R.drawable.home_icon_arrow), null, tint = p.muted, modifier = Modifier.size(20.dp))
            }
            Text(status,
                color = p.muted, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
internal fun HomeWeeklyActivity(days: List<HomeActivityDay>) {
    val p = LocalProfilePalette.current
    val rhythmLabel = tr("Nhịp tập tuần này", "This week's rhythm")
    Row(Modifier.fillMaxWidth().testTag("home_weekly_activity").semantics { contentDescription = rhythmLabel },
        horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        days.forEachIndexed { index, day ->
            val description = tr("Ngày mẫu ${index + 1}: ${if (day.completed) "đã tập" else "nghỉ"}",
                "Sample day ${index + 1}: ${if (day.completed) "workout completed" else "rest day"}")
            Column(Modifier.weight(1f).semantics { contentDescription = description },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Surface(shape = CircleShape, color = if (day.completed) MaterialTheme.colorScheme.tertiaryContainer else p.background,
                    modifier = Modifier.size(26.dp), border = if (day.completed) null else BorderStroke(1.dp, p.border)) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(if (day.completed) "✓" else "·", style = MaterialTheme.typography.labelMedium,
                            color = if (day.completed) MaterialTheme.colorScheme.onTertiaryContainer else p.muted)
                    }
                }
                Text(day.label, color = p.muted, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}
