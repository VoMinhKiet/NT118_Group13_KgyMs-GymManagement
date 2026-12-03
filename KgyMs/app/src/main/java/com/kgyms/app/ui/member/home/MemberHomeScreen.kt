package com.kgyms.app.ui.member.home

import com.kgyms.app.viewmodel.booking.ptOptions
import com.kgyms.app.R
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import com.kgyms.app.data.util.BookingSlots
import com.kgyms.app.viewmodel.booking.PtBookingViewModel
import com.kgyms.app.viewmodel.membership.MembershipUiState
import com.kgyms.app.viewmodel.membership.daysLeft
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import com.kgyms.app.data.local.ProfileDevicePreferences
import com.kgyms.app.data.repository.LanguageRepository
import com.kgyms.app.ui.member.MemberDashboardAppearance
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.kgyms.app.ui.member.LocalMemberPreferences
import com.kgyms.app.ui.member.profile.LocalProfilePalette
import com.kgyms.app.ui.member.profile.LocalProfileLanguage
import com.kgyms.app.ui.member.profile.ProfileAppearance
import com.kgyms.app.ui.member.profile.profileText as tr
import com.kgyms.app.ui.theme.KgyMsTheme
import kotlinx.coroutines.delay
import com.kgyms.app.data.model.MemberHomeUiData
import com.kgyms.app.ui.member.profile.LocalMembershipModel
import com.kgyms.app.ui.member.profile.membershipState
import com.kgyms.app.ui.member.profile.membershipSummaryText
import com.kgyms.app.data.model.memberHome
import com.kgyms.app.ui.member.LocalMemberAccount
import com.kgyms.app.data.reference.referenceMemberHome
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kgyms.app.viewmodel.home.MemberNotificationViewModel
import com.kgyms.app.viewmodel.home.MemberNotificationUiState
import com.google.firebase.FirebaseApp

@Composable
fun MemberHomeScreen(
    onAction: (MemberHomeAction) -> Unit,
    modifier: Modifier = Modifier,
    data: MemberHomeUiData? = null,
) {
    MemberDashboardAppearance { MemberHomeDashboard(onAction, modifier, data) }
}

@Composable
private fun MemberHomeDashboard(
    onAction: (MemberHomeAction) -> Unit,
    modifier: Modifier,
    data: MemberHomeUiData?,
) {
    val preferences = LocalMemberPreferences.current
    val language = LocalProfileLanguage.current
    // Refresh the week when an open screen crosses midnight/week boundaries.
    val clock by produceState(System.currentTimeMillis()) {
        while (true) { value = System.currentTimeMillis(); delay(60_000) }
    }
    val account = LocalMemberAccount.current
    val baseHome = data ?: remember(account?.user, language, preferences?.weeklyTarget, clock) {
        if (account != null) (account.user ?: com.kgyms.app.data.model.User(uid = account.uid))
            .memberHome(language, preferences?.weeklyTarget ?: 0, clock)
        else referenceMemberHome(language, preferences?.weeklyTarget ?: 0, clock)
    }
    // Thông báo thật từ Firebase (notifications/{uid}) khi đã đăng nhập; chưa đăng nhập thì để trống.
    val hasDefaultFirebase = remember {
        try { FirebaseApp.getInstance(); true } catch (_: IllegalStateException) { false }
    }
    val notificationViewModel = if (account != null && hasDefaultFirebase)
        viewModel<MemberNotificationViewModel>(key = "member-notifications:${account.uid}") else null
    val notificationState = notificationViewModel?.state?.collectAsState()?.value ?: MemberNotificationUiState()
    val liveNotifications = data == null && notificationState.isLive
    val context = LocalContext.current.applicationContext
    val inbox = remember(context, account?.uid) {
        account?.uid?.let { uid ->
            ProfileDevicePreferences(context.getSharedPreferences(LanguageRepository.PREFS_NAME, 0), uid).notificationInbox()
        }
    }
    val home = if (liveNotifications) {
        baseHome.copy(notifications = notificationState.notifications.filter { inbox?.shows(it) != false })
    } else baseHome
    val membership = membershipState(LocalMembershipModel.current)
    val membershipStatus = membershipSummaryText(membership)
    val membershipName = membership.owned.firstOrNull()?.pkg?.name
        ?: tr("Gói tập & hội viên", "Packages & Membership")
    val p = LocalProfilePalette.current
    val workouts = remember(home.workouts) { home.workouts.filter { it.id.isNotBlank() }.distinctBy { it.id } }
    val meals = remember(home.meals) { home.meals.filter { it.id.isNotBlank() }.distinctBy { it.id } }
    var previewKey by rememberSaveable { mutableStateOf<String?>(null) }
    Box(modifier.fillMaxSize().background(p.background), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier.widthIn(max = 640.dp).fillMaxSize().safeDrawingPadding().testTag("member_screen_home"),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            item(key = "header") {
                HomeHeader(home, { onAction(MemberHomeAction.Profile) }, { onAction(MemberHomeAction.Notifications) })
            }
            item(key = "personal_today") {
                com.kgyms.app.ui.member.plan.PersonalPlanToday(clock,
                    onCreate = { onAction(MemberHomeAction.CreatePersonalPlan) },
                    onOpen = { onAction(MemberHomeAction.PersonalSession(it)) },
                    onView = { onAction(MemberHomeAction.PersonalSchedule) })
            }
            item(key = "services") {
                HomeMemberServices(account?.uid.takeIf { hasDefaultFirebase }, membership,
                    onBooking = { onAction(MemberHomeAction.Booking) },
                    onRenew = { onAction(MemberHomeAction.Membership(openCatalog = true)) })
            }
            item(key = "goal") {
                val history=com.kgyms.app.ui.member.progress.LocalWorkoutHistory.current
                if(history!=null) com.kgyms.app.ui.member.profile.ProfileCard {
                    com.kgyms.app.ui.member.progress.WorkoutHistorySummaryContent(history,preferences?.weeklyTarget ?: 0,clock)
                }
                else if (account == null) WeeklyGoalCard(home.weeklyGoal, home.activity)
                else com.kgyms.app.ui.member.profile.ProfileCard {
                    Text(tr("Mục tiêu tuần", "Weekly goal"), style = MaterialTheme.typography.titleMedium)
                    Text(tr("${home.weeklyGoal.target} buổi mỗi tuần", "${home.weeklyGoal.target} sessions per week"), color = p.accent)
                    Text(tr("Kết quả sẽ hiện khi tải được lịch sử tập luyện.", "Results will appear once your workout history is available."), color = p.muted)
                }
            }
            item(key = "actions") { HomeQuickActions(onAction, { onAction(MemberHomeAction.AssignedWorkout) }) }
            item(key = "workouts") {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    HomeSectionHeading(tr("Bài tập tham khảo", "Reference workouts"), "home_workouts_all") { onAction(MemberHomeAction.WorkoutLibrary) }
                    if (workouts.isEmpty()) Text(tr("Chưa có bài tập tham khảo. Bạn có thể mở thư viện.", "No reference workouts yet. You can open the library."), color = p.muted)
                    workouts.forEach { workout -> WorkoutRecommendationCard(workout) { onAction(MemberHomeAction.RecommendedWorkout(workout.id)) } }
                }
            }
            item(key = "meals") {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    HomeSectionHeading(tr("Bữa ăn tham khảo", "Reference meals"), "home_meals_all") { onAction(MemberHomeAction.Nutrition) }
                    if (meals.isEmpty()) Text(tr("Chưa có bữa ăn tham khảo.", "No reference meals yet."), color = p.muted)
                    meals.forEach { meal -> MealRecommendationCard(meal) { previewKey = "meal:${meal.id}" } }
                }
            }
            item(key = "membership") {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    HomeMembershipCard(membershipName, membershipStatus) { onAction(MemberHomeAction.Membership(openCatalog = false)) }
                }
            }
        }
    }
    previewKey?.let { key ->
        HomePreviewDialog(key, home, onDismiss = {
            previewKey = if (key.startsWith("pt-")) "pt" else null
        }, onPreview = { previewKey = it }, onAction = { action -> previewKey = null; onAction(action) })
    }
}

/** Hai thẻ hành động dưới buổi tập hôm nay; xếp dọc khi màn hẹp hoặc chữ lớn. */
@Composable
private fun HomeMemberServices(uid: String?, membership: MembershipUiState, onBooking: () -> Unit, onRenew: () -> Unit) {
    val largeText = LocalDensity.current.fontScale > 1.3f
    val bookings = if (uid != null) viewModel<PtBookingViewModel>(key = "pt-booking:$uid") { PtBookingViewModel(uid) } else null
    val next = bookings?.state?.collectAsState()?.value?.upcoming?.firstOrNull()
    val daysLeft = membership.owned.mapNotNull { it.daysLeft(membership.now) }.maxOrNull()

    val nextLabel = next?.let { BookingSlots.label(it.scheduledAt) }
    val bookingDetail = if (nextLabel != null) tr("Lịch tới: $nextLabel", "Next: $nextLabel")
    else tr("Hẹn giờ tập với PT", "Book time with your trainer")
    val renewDetail = when {
        daysLeft == null -> tr("Chọn gói để bắt đầu tập", "Pick a package to start")
        daysLeft == 0 -> tr("Gói hết hạn hôm nay", "Expires today")
        else -> tr("Gói còn $daysLeft ngày", "$daysLeft days left")
    }
    if (uid != null) {
        val trainers = membership.ptOptions(com.kgyms.app.data.util.AppDates::parseDay).associate { it.trainerUid to it.trainerName }
        com.kgyms.app.ui.member.chat.MemberChatButtons(uid, trainers)
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val stacked = maxWidth < 280.dp || largeText
        val booking: @Composable (Modifier) -> Unit = { modifier ->
            ServiceCard(R.drawable.home_icon_booking, tr("Đặt lịch", "Bookings"), bookingDetail, MaterialTheme.colorScheme.secondary,
                onClick = onBooking, modifier = modifier.testTag("home_booking"))
        }
        val renew: @Composable (Modifier) -> Unit = { modifier ->
            ServiceCard(R.drawable.home_icon_membership, if (daysLeft == null) tr("Mở thẻ", "Join") else tr("Gia hạn", "Renew"),
                renewDetail, MaterialTheme.colorScheme.primary, onClick = onRenew, modifier = modifier.testTag("home_card_request"))
        }
        if (stacked) Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            booking(Modifier.fillMaxWidth())
            renew(Modifier.fillMaxWidth())
        } else Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            booking(Modifier.weight(1f).fillMaxHeight())
            renew(Modifier.weight(1f).fillMaxHeight())
        }
    }
}

@Composable
private fun ServiceCard(
    icon: Int, title: String, detail: String, tint: Color, onClick: () -> Unit, modifier: Modifier,
) {
    val p = LocalProfilePalette.current
    Surface(onClick = onClick, modifier = modifier.heightIn(min = 112.dp), shape = RoundedCornerShape(20.dp),
        color = p.card, contentColor = p.text) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp).background(tint.copy(alpha = 0.16f), CircleShape), contentAlignment = Alignment.Center) {
                    Icon(painterResource(icon), null, Modifier.size(22.dp), tint = tint)
                }
                Spacer(Modifier.weight(1f))
                Icon(painterResource(R.drawable.home_icon_arrow), null, Modifier.size(20.dp), tint = p.muted)
            }
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = p.muted)
        }
    }
}

@Composable
private fun HomePreviewDialog(
    key: String, home: MemberHomeUiData, onDismiss: () -> Unit,
    onPreview: (String) -> Unit, onAction: (MemberHomeAction) -> Unit,
) {
    val workout = home.workouts.firstOrNull { key == "workout:${it.id}" }
    val meal = home.meals.firstOrNull { key == "meal:${it.id}" }
    val title = when {
        workout != null -> workout.name
        meal != null -> meal.name
        key == "pt" -> tr("Huấn luyện viên của tôi", "My PT")
        key == "pt-chat" -> tr("Trao đổi với HLV", "Contact your trainer")
        key == "pt-workout" -> tr("Bài tập HLV giao", "Trainer-assigned workouts")
        key == "pt-meal" -> tr("Thực đơn HLV giao", "Trainer-assigned meals")
        else -> tr("Đặt lịch", "Bookings")
    }
    AlertDialog(
        modifier = Modifier.testTag("home_preview"), onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(tr("NỘI DUNG THAM KHẢO", "REFERENCE CONTENT"),
                    style = MaterialTheme.typography.labelSmall, color = LocalProfilePalette.current.accent)
                when {
                    workout != null -> {
                        Text("${workout.minutes} ${tr("phút", "min")} • ${workout.level} • ${workout.category}")
                        Text(tr("Khám phá bài tập trong khu vực tập luyện. Màn chi tiết sẽ được bổ sung sau.",
                            "Explore this session in the Workout area. Full details are coming soon."))
                    }
                    meal != null -> {
                        Text("${meal.mealType} • ${meal.calories} kcal • ${meal.proteinGrams} g ${tr("đạm", "protein")}")
                        Text(tr("Gợi ý bữa ăn cân đối. Thành phần và thực đơn đầy đủ sẽ được bổ sung sau.",
                            "A balanced meal idea. Ingredients and complete meal plans are coming soon."))
                    }
                    key == "pt" -> {
                        val trainer = home.trainer
                        if (trainer == null) Text(tr("Bạn chưa có HLV phụ trách. Có thể xem trước yêu cầu đặt lịch tư vấn bên dưới.",
                            "You have no assigned trainer. You can preview a consultation booking below."))
                        else {
                            Text(trainer.name, style = MaterialTheme.typography.titleMedium)
                            Text(trainer.specialty)
                            TextButton(onClick = { onPreview("pt-chat") }, modifier = Modifier.testTag("pt_chat")) { Text(tr("Trao đổi với HLV", "Contact trainer")) }
                            TextButton(onClick = { onAction(MemberHomeAction.AssignedWorkout) }, modifier = Modifier.testTag("pt_workout")) { Text(tr("Kế hoạch tập HLV giao", "Trainer Workout Plan")) }
                            TextButton(onClick = { onPreview("pt-meal") }) { Text(tr("Thực đơn HLV giao", "Trainer Meal Plan")) }
                        }
                        TextButton(onClick = { onAction(MemberHomeAction.Booking) }, modifier = Modifier.testTag("pt_booking")) { Text(tr("Đặt lịch với HLV", "Book a trainer")) }
                    }
                    key == "pt-chat" -> Text(tr("Chưa có nhắn tin trực tiếp. Không có tin nhắn nào được gửi.", "Live messaging is not available. No message has been sent."))
                    key == "pt-workout" || key == "pt-meal" -> Text(tr("Chưa có kế hoạch HLV giao thật. Khu vực này đang ở chế độ xem trước.", "No real trainer-assigned plan is available. This area is a preview."))
                    else -> Unit
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("home_preview_close")) {
                Text(if (key.startsWith("pt-")) tr("Quay lại", "Back") else tr("Đóng", "Close"))
            }
        },
        dismissButton = {
            if (workout != null || meal != null) TextButton(onClick = {
                onAction(if (meal != null) MemberHomeAction.Nutrition else MemberHomeAction.Workouts)
            }, modifier = Modifier.testTag("home_preview_plan")) {
                Text(if (meal != null) tr("Mở Dinh dưỡng", "Open Nutrition") else tr("Mở Tập luyện", "Open Workout"))
            }
        },
    )
}

@Preview(name = "Home dark", widthDp = 390, heightDp = 844, showBackground = true)
@Preview(name = "Home compact", widthDp = 320, heightDp = 640, fontScale = 1.5f, showBackground = true)
@Composable
private fun MemberHomePreview() {
    KgyMsTheme {
        ProfileAppearance(true, "vi") { MemberHomeScreen(onAction = {}) }
    }
}

@Preview(name = "Home light English", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
private fun MemberHomeLightPreview() {
    KgyMsTheme {
        ProfileAppearance(false, "en") { MemberHomeScreen(onAction = {}) }
    }
}

@Preview(name = "Dashboard light VI", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
private fun DashboardLightViPreview() {
    ProfileAppearance(false, "vi") { MemberHomeScreen(onAction = {}) }
}

@Preview(name = "Dashboard dark EN", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
private fun DashboardDarkEnPreview() {
    ProfileAppearance(true, "en") { MemberHomeScreen(onAction = {}) }
}

@Preview(name = "Dashboard compact light EN", widthDp = 320, heightDp = 640, fontScale = 1.5f, showBackground = true)
@Composable
private fun DashboardCompactPreview() {
    ProfileAppearance(false, "en") { MemberHomeScreen(onAction = {}) }
}
