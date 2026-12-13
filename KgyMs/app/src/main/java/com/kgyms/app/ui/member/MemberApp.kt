package com.kgyms.app.ui.member

import androidx.compose.runtime.collectAsState
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import com.kgyms.app.ui.components.ScreenMotion
import com.kgyms.app.ui.member.bot.BobChatButton
import com.kgyms.app.ui.member.bot.BobOrange
import androidx.compose.runtime.LaunchedEffect
import com.kgyms.app.viewmodel.push.PaymentDeepLink
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.kgyms.app.BuildConfig
import com.kgyms.app.ui.member.profile.MemberShellAppearance
import com.kgyms.app.ui.member.profile.profileText as tr
import com.kgyms.app.ui.member.profile.LocalProfilePalette
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kgyms.app.viewmodel.membership.MembershipViewModel
import com.kgyms.app.ui.member.profile.LocalMembershipModel
import com.kgyms.app.ui.member.profile.MemberMembershipRoute
import com.kgyms.app.ui.member.profile.membershipState
import com.kgyms.app.ui.member.profile.ProfileFlow
import com.kgyms.app.ui.member.profile.LocalPackageCheckout
import com.kgyms.app.ui.member.profile.NotificationSettingsScreen
import com.kgyms.app.ui.member.booking.PtBookingScreen
import com.kgyms.app.ui.member.profile.ProfileNotificationInbox
import com.kgyms.app.data.model.EmptyProfile
import com.kgyms.app.data.model.ProfileUiData
import com.kgyms.app.ui.member.workout.MemberWorkoutScreen
import com.kgyms.app.ui.member.bot.BobChatScreen
import com.kgyms.app.ui.member.home.MemberHomeAction
import com.kgyms.app.ui.member.home.MemberHomeScreen
import com.kgyms.app.ui.member.qr.MemberQrScreen
import com.kgyms.app.ui.member.nutrition.MemberNutritionTab
import com.kgyms.app.ui.member.nutrition.rememberNutritionIntakeRepository
import com.kgyms.app.ui.member.nutrition.NutritionRecipeScreen
import com.kgyms.app.ui.member.nutrition.LocalNutritionRepository
import com.kgyms.app.ui.member.nutrition.LocalNutritionCalendar
import com.kgyms.app.ui.member.nutrition.rememberNutritionCalendar
import com.kgyms.app.ui.member.nutrition.rememberNutritionRepository
import com.kgyms.app.ui.member.progress.MemberProgressScreen
import com.kgyms.app.ui.member.plan.LocalPersonalPlans
import com.kgyms.app.ui.member.plan.rememberPersonalPlanState
import com.kgyms.app.ui.member.plan.PersonalPlanSetupScreen
import com.kgyms.app.ui.member.plan.PlanAppearance
import com.kgyms.app.ui.member.progress.LocalWorkoutHistory
import com.kgyms.app.ui.member.progress.rememberWorkoutHistoryState

private enum class MemberTab { Home, Plan, QR, Nutrition, Profile }

/** Độ sâu màn con của Trang chủ, để biết chuyển màn là "mở" hay "quay lại". */
private fun homeDepth(key: String): Int = when {
    key == "dashboard" -> 0
    key == "packages:trainer" -> 2
    else -> 1
}

@Composable
private fun MemberTab.title(): String = when (this) {
    MemberTab.Home -> tr("Trang chủ", "Home")
    MemberTab.Plan -> tr("Kế hoạch", "Plan")
    MemberTab.QR -> tr("Quét mã", "Scan")
    MemberTab.Nutrition -> tr("Dinh dưỡng", "Nutrition")
    MemberTab.Profile -> tr("Hồ sơ", "Profile")
}

/** UI shell only. The authenticated host owns the session and logout. */
@Composable
fun MemberApp(
    modifier: Modifier = Modifier,
    onLogout: (() -> Unit)? = null,
    initialProfile: ProfileUiData = EmptyProfile,
    onPackageCheckout: ((String, com.kgyms.app.data.model.GymPackage) -> Unit)? = null,
    membershipViewModel: MembershipViewModel? = null,
    profileContent: @Composable (@Composable () -> Unit) -> Unit = { bar ->
        ProfileFlow(bottomBar = bar, onLogout = onLogout, initialProfile = initialProfile, onPackageCheckout = onPackageCheckout)
    },
) {
    val avatar = LocalMemberAvatar.current ?: rememberMemberAvatarState(LocalMemberAccount.current?.user?.fullName ?: initialProfile.name)
    key(LocalMemberAccount.current?.uid) {
        val uid=LocalMemberAccount.current?.uid
        val plans=LocalPersonalPlans.current ?: rememberPersonalPlanState(uid)
        val history=LocalWorkoutHistory.current ?: rememberWorkoutHistoryState(uid)
        val nutrition = LocalNutritionRepository.current ?: rememberNutritionRepository(uid)
        val mealCalendar = LocalNutritionCalendar.current?.takeIf { it.uid == uid }
            ?: rememberNutritionCalendar(uid, nutrition)
        val mediaLinks = rememberMemberMediaLinks(uid)
        val memberships = membershipViewModel ?: uid?.let { viewModel<MembershipViewModel>(key = "member-memberships") }
        val preferences=rememberMemberPreferences(uid,plans.active?.config?.sessionsPerWeek)
        CompositionLocalProvider(LocalMemberPreferences provides preferences,LocalMemberAvatar provides avatar,
            LocalPersonalPlans provides plans, LocalWorkoutHistory provides history, LocalMembershipModel provides memberships,
            LocalNutritionRepository provides nutrition, LocalNutritionCalendar provides mealCalendar,
            LocalMemberMediaLinks provides mediaLinks) {
            MemberShellAppearance(preferences.dark,preferences.language){MemberShell(modifier, profileContent, onPackageCheckout)}
        }
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun MemberShell(
    modifier: Modifier,
    profileContent: @Composable (@Composable () -> Unit) -> Unit,
    onCheckout: ((String, com.kgyms.app.data.model.GymPackage) -> Unit)?,
) {
    val nutritionIntake = rememberNutritionIntakeRepository(LocalMemberAccount.current?.uid)
    var workoutEntry by rememberSaveable { mutableStateOf("plan") }
    var workoutRequest by rememberSaveable { mutableIntStateOf(0) }
    var planSetup by rememberSaveable { mutableStateOf(false) }
    val workoutState = rememberSaveableStateHolder()
    var planSection by rememberSaveable { mutableStateOf(MemberPlanSection.Overview.name) }
    var nutritionReturn by rememberSaveable { mutableStateOf(MemberTab.Home.name) }
    var nutritionRequest by rememberSaveable { mutableIntStateOf(0) }
    var nutritionOpenMenu by rememberSaveable { mutableStateOf(false) }
    var progressFromHome by rememberSaveable { mutableStateOf(false) }
    var selectedName by rememberSaveable { mutableStateOf(MemberTab.Home.name) }
    val selected = MemberTab.entries.firstOrNull { it.name == selectedName } ?: MemberTab.Home
    LaunchedEffect(selectedName) {
        if (MemberTab.entries.none { it.name == selectedName }) selectedName = MemberTab.Home.name
    }
    var bobChatOpen by rememberSaveable { mutableStateOf(false) }
    val stateHolder = rememberSaveableStateHolder()
    val homeState = rememberSaveableStateHolder()
    var homeDiscovery by rememberSaveable { mutableStateOf(emptyList<String>()) }
    val closeDiscovery: () -> Unit = { homeDiscovery = homeDiscovery.dropLast(1) }
    var homePackages by rememberSaveable { mutableStateOf<String?>(null) }
    /** Màn Thông báo (cùng màn với Hồ sơ → Thông báo) mở từ chuông ở Trang chủ; quay lại về Trang chủ. */
    var homeInbox by rememberSaveable { mutableStateOf(false) }
    var homeBooking by rememberSaveable { mutableStateOf(false) }
    val showBob = BuildConfig.BOB_CHAT_ENABLED && selected == MemberTab.Home &&
        homePackages == null && !homeInbox && !homeBooking && homeDiscovery.isEmpty()
    val showBobSheet = showBob && bobChatOpen
    val model = LocalMembershipModel.current
    val select: (MemberTab) -> Unit = { selectedName = it.name }
    /** Gói cần mở sẵn ở màn thanh toán QR sau khi bấm "Đăng ký". */
    var qrPackage by rememberSaveable { mutableStateOf<String?>(null) }
    val checkout: (String, com.kgyms.app.data.model.GymPackage) -> Unit = onCheckout ?: { _, pkg ->
        qrPackage = pkg.id
        homePackages = null
        homeBooking = false
        select(MemberTab.QR)
    }
    val paidFromPush by PaymentDeepLink.paymentId.collectAsState()
    LaunchedEffect(paidFromPush) {
        if (paidFromPush != null) {
            bobChatOpen = false
            homePackages = null
            homeInbox = false
            homeBooking = false
            select(MemberTab.QR)
        }
    }
    val openNutrition: (MemberTab, Boolean) -> Unit = { origin, menu ->
        nutritionReturn = origin.name
        nutritionOpenMenu = menu
        nutritionRequest++
        select(MemberTab.Nutrition)
    }
    val closeNutrition: () -> Unit = {
        select(if (nutritionReturn == MemberTab.Plan.name) MemberTab.Plan else MemberTab.Home)
        nutritionReturn = MemberTab.Home.name
    }
    val openProgress: (Boolean) -> Unit = { fromHome ->
        progressFromHome = fromHome
        planSection = MemberPlanSection.Progress.name
        select(MemberTab.Plan)
    }
    val closeProgress: () -> Unit = {
        planSection = MemberPlanSection.Overview.name
        if (progressFromHome) select(MemberTab.Home)
        progressFromHome = false
    }
    // ProfileFlow registers its deeper BackHandler after this parent handler.
    BackHandler(enabled = !showBobSheet && (selected != MemberTab.Home || homePackages != null || homeInbox || homeBooking || homeDiscovery.isNotEmpty())) {
        if (selected == MemberTab.Home) {
            if (homeDiscovery.isNotEmpty()) {
                closeDiscovery()
                return@BackHandler
            }
            // Đang xem gói mở từ màn đặt lịch thì quay lại màn đặt lịch.
            if (homePackages == null) homeBooking = false
            homePackages = null
            homeInbox = false
            return@BackHandler
        }
        when {
            selected == MemberTab.Nutrition -> closeNutrition()
            selected == MemberTab.Plan && planSection == MemberPlanSection.Progress.name -> closeProgress()
            else -> select(MemberTab.Home)
        }
    }
    val bar: @Composable () -> Unit = {
        MemberBottomBar(selected) { tab ->
            if (tab == MemberTab.Home) homeDiscovery = emptyList()
            // Rời tab Kế hoạch khi đang ở Tiến độ thì lần sau vào lại phải thấy Kế hoạch, không phải Tiến độ.
            if (selected == MemberTab.Plan && tab != MemberTab.Plan) {
                planSection = MemberPlanSection.Overview.name
                progressFromHome = false
            }
            if (tab == MemberTab.Nutrition && selected != tab) {
                nutritionReturn = if (selected == MemberTab.Plan) MemberTab.Plan.name else MemberTab.Home.name
            }
            if (tab == MemberTab.Plan && selected == tab && planSection == MemberPlanSection.Progress.name) {
                planSection = MemberPlanSection.Overview.name
                progressFromHome = false
            }
            select(tab)
        }
    }

    CompositionLocalProvider(LocalPackageCheckout provides checkout) {
    Scaffold(
        modifier = modifier.fillMaxSize().testTag("member_app"),
        containerColor = LocalProfilePalette.current.background,
        contentColor = LocalProfilePalette.current.text,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            // Profile's existing Scaffold owns this slot on its root screen.
            if (selected != MemberTab.Profile && homePackages == null && !((homeInbox || homeBooking) && selected == MemberTab.Home)) {
                bar()
            }
        },
        floatingActionButton = {
            // Bob chỉ hiện ở Trang chủ, để không che nút ở màn quét QR, thanh toán, đặt lịch hay lúc đang tập.
            AnimatedVisibility(
                visible = showBob,
                enter = fadeIn() + scaleIn(initialScale = 0.8f),
                exit = fadeOut() + scaleOut(targetScale = 0.8f),
            ) {
                BobChatButton(
                    label = tr("Hỏi Bob", "Ask Bob"),
                    description = tr("Mở trò chuyện với Bob", "Chat with Bob"),
                    container = BobOrange,
                    content = Color.White,
                    onClick = { bobChatOpen = true },
                    modifier = Modifier.testTag("bob_chat_bubble"),
                )
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
            AnimatedContent(selected, transitionSpec = { ScreenMotion.fade() }, label = "member-tab") { tab ->
            stateHolder.SaveableStateProvider(tab.name) {
                if (tab == MemberTab.Home) {
                    // Màn con của Trang chủ: trượt vào khi mở, trượt ra khi quay lại.
                    val homeKey = when {
                        homeInbox -> "inbox"
                        homeBooking && homePackages == null -> "booking"
                        homePackages != null -> "packages:$homePackages"
                        else -> "dashboard"
                    }
                    AnimatedContent(homeKey, transitionSpec = {
                        ScreenMotion.forward(homeDepth(targetState) > homeDepth(initialState))
                    }, label = "member-home") { screen ->
                    if (screen == "inbox") {
                        val preferences = checkNotNull(LocalMemberPreferences.current)
                        val uid = LocalMemberAccount.current?.uid
                        MemberShellAppearance(preferences.dark, preferences.language) {
                            NotificationSettingsScreen({ homeInbox = false }, uid) { ProfileNotificationInbox(uid) }
                        }
                    } else if (screen == "booking") {
                        val preferences = checkNotNull(LocalMemberPreferences.current)
                        MemberShellAppearance(preferences.dark, preferences.language) {
                            run {
                                PtBookingScreen(onBack = { homeBooking = false }, onViewPackages = { homePackages = "trainer" })
                            }
                        }
                    } else if (screen.startsWith("packages:")) {
                        val packages = screen.removePrefix("packages:")
                        run {
                            MemberMembershipRoute(model, membershipState(model), { homePackages = null },
                                onCheckout, openCatalog = packages != "owned",
                                openTrainerOnly = packages == "trainer")
                        }
                    } else if (homeDiscovery.isNotEmpty()) {
                        val entry = homeDiscovery.last()
                        homeState.SaveableStateProvider("discovery:$entry") {
                            when {
                                entry.startsWith("recipe:") -> NutritionRecipeScreen(
                                    mealId = entry.substringAfter("recipe:"),
                                    onBack = closeDiscovery,
                                    onOpenMenu = { openNutrition(MemberTab.Home, true) },
                                )
                                else -> MemberWorkoutScreen(
                                    entry = entry, request = 0, onOverview = closeDiscovery, onHome = closeDiscovery,
                                    onEntryBack = closeDiscovery,
                                )
                            }
                        }
                    } else homeState.SaveableStateProvider("dashboard") {
                        MemberHomeScreen(hasFloatingAction = showBob, onAction = { action ->
                            select(when (action) {
                                MemberHomeAction.Profile -> MemberTab.Profile
                                MemberHomeAction.Booking -> {
                                    homeBooking = true; MemberTab.Home
                                }
                                MemberHomeAction.Notifications -> {
                                    homeInbox = true; MemberTab.Home
                                }
                                is MemberHomeAction.Membership -> {
                                    homePackages = if (action.openCatalog) "catalog" else "owned"
                                    MemberTab.Home
                                }
                                MemberHomeAction.CreatePersonalPlan -> {
                                    planSetup = true; planSection = MemberPlanSection.Workout.name; MemberTab.Plan
                                }
                                MemberHomeAction.PersonalSchedule -> {
                                    planSetup = false; workoutEntry = "plan"; workoutRequest++
                                    planSection = MemberPlanSection.Workout.name; MemberTab.Plan
                                }
                                is MemberHomeAction.PersonalSession -> {
                                    planSetup = false; workoutEntry = "session:${action.sessionId}"; workoutRequest++
                                    planSection = MemberPlanSection.Workout.name; MemberTab.Plan
                                }
                                MemberHomeAction.Workouts -> {
                                    workoutEntry = "hub"
                                    workoutRequest++
                                    planSection = MemberPlanSection.Workout.name; MemberTab.Plan
                                }
                                MemberHomeAction.WorkoutLibrary -> { homeDiscovery = listOf("library"); MemberTab.Home }
                                MemberHomeAction.Nutrition -> { openNutrition(MemberTab.Home, false); MemberTab.Nutrition }
                                is MemberHomeAction.OpenExerciseGuide -> { homeDiscovery = listOf("exercise:${action.exerciseId}"); MemberTab.Home }
                                is MemberHomeAction.OpenMealRecipe -> { homeDiscovery = listOf("recipe:${action.mealId}"); MemberTab.Home }
                                MemberHomeAction.Progress -> { openProgress(true); MemberTab.Plan }
                            })
                        })
                    }
                    }
                } else if (tab == MemberTab.Profile) {
                    profileContent(bar)
                } else if (tab == MemberTab.Plan) {
                    if (planSection == MemberPlanSection.Progress.name) {
                        MemberProgressScreen(
                            uid = LocalMemberAccount.current?.uid,
                            weeklyTarget = checkNotNull(LocalMemberPreferences.current).weeklyTarget,
                            onHome = { select(MemberTab.Home) },
                            onBack = closeProgress,
                            onPlan = {
                                planSection = MemberPlanSection.Overview.name
                                progressFromHome = false
                                workoutEntry = "plan"
                                workoutRequest++
                            },
                            onCreatePlan = {
                                planSection = MemberPlanSection.Overview.name
                                progressFromHome = false
                                planSetup = true
                            },
                        )
                    } else {
                        if (planSetup) workoutState.SaveableStateProvider("personal-setup") {
                            PersonalPlanSetupScreen(onBack = { planSetup = false }, onSaved = {
                                workoutState.removeState("personal-setup")
                                planSetup = false; workoutEntry = "plan"; workoutRequest++
                            })
                        } else workoutState.SaveableStateProvider("workout") {
                            MemberWorkoutScreen(workoutEntry, workoutRequest,
                                onOverview = { select(MemberTab.Home) },
                                onHome = { select(MemberTab.Home) },
                                onCreatePersonalPlan = { planSetup = true },
                                onProgress = { openProgress(false) },
                                onTrainer = { homePackages = null; homeInbox = false; homeBooking = true; select(MemberTab.Home) },
                                dataSource = com.kgyms.app.data.reference.ReferenceMemberWorkoutDataSource)
                        }
                    }
                } else if (tab == MemberTab.QR) {
                    MemberQrScreen(onHome = { select(MemberTab.Home) }, openPackageId = qrPackage, onPackageOpened = { qrPackage = null },
                        openTicketId = paidFromPush, onTicketOpened = PaymentDeepLink::consume)
                } else {
                    MemberNutritionTab(
                        uid = LocalMemberAccount.current?.uid,
                        request = nutritionRequest,
                        openMenu = nutritionOpenMenu,
                        intake = nutritionIntake,
                        onBack = closeNutrition,
                        onHome = { homeDiscovery = emptyList(); select(MemberTab.Home) },
                    )
                }
            }
            }
        }
    }
    if (showBobSheet) {
        MemberDesignAppearance {
            ModalBottomSheet(
                onDismissRequest = { bobChatOpen = false },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ) {
                stateHolder.SaveableStateProvider("bob-chat") {
                    BobChatScreen(
                        onHome = { bobChatOpen = false },
                        modifier = Modifier.fillMaxWidth().fillMaxHeight()
                    )
                }
            }
        }
    }
    }
}

@Composable
private fun MemberBottomBar(selected: MemberTab, onSelect: (MemberTab) -> Unit) {
    PlanAppearance {
        val p = LocalProfilePalette.current
        val colors = MaterialTheme.colorScheme
        Surface(shape = RoundedCornerShape(topStart = 23.dp, topEnd = 23.dp), color = p.card,
            border = BorderStroke(1.dp, p.border), shadowElevation = 6.dp, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth().navigationBarsPadding().selectableGroup().padding(horizontal = 5.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    MemberTab.entries.forEach { tab ->
                        val active = selected == tab
                        val icon = remember(tab) { tab.icon() }
                        val isQr = tab == MemberTab.QR
                        val tint = if (active) p.accent else p.muted
                        val iconBackground = when {
                            active -> colors.primary
                            isQr -> colors.secondary
                            else -> Color.Transparent
                        }
                        Column(
                            modifier = Modifier.weight(1f).heightIn(min = 62.dp)
                                .selectable(active, role = Role.Tab, onClick = { onSelect(tab) })
                                .testTag("member_tab_" + tab.name.lowercase()).padding(vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
                        ) {
                            Surface(
                                shape = RoundedCornerShape(if (isQr) 15.dp else 13.dp),
                                color = iconBackground,
                                shadowElevation = if (isQr) 2.dp else 0.dp,
                            ) {
                                Box(Modifier.size(width = if (isQr) 44.dp else 45.dp, height = if (isQr) 36.dp else 32.dp),
                                    contentAlignment = Alignment.Center) {
                                    Icon(icon, null, Modifier.size(if (isQr) 26.dp else 23.dp),
                                        tint = when {
                                            active -> colors.onPrimary
                                            isQr -> colors.onSecondary
                                            else -> tint
                                        })
                                }
                            }
                            Text(tab.title(), color = tint, style = MaterialTheme.typography.labelSmall,
                                textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium)
                        }
                    }
                }
        }
    }
}

@Preview(name = "Member navigation dark", widthDp = 390, showBackground = true)
@Composable
private fun MemberNavigationDarkPreview() {
    MemberShellAppearance(true, "vi") { MemberBottomBar(MemberTab.Home) {} }
}

@Preview(name = "Member navigation compact light", widthDp = 320, fontScale = 1.5f, showBackground = true)
@Composable
private fun MemberNavigationLightPreview() {
    MemberShellAppearance(false, "en") { MemberBottomBar(MemberTab.QR) {} }
}

/** Local vector paths: no icon dependency or downloaded assets. */
private fun MemberTab.icon(): ImageVector =
    ImageVector.Builder(name = name, defaultWidth = 24.dp, defaultHeight = 24.dp,
        viewportWidth = 24f, viewportHeight = 24f).apply {
        path(fill = null, stroke = SolidColor(Color.White), strokeLineWidth = 2.1f,
            strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
            when (this@icon) {
                MemberTab.Home -> {
                    moveTo(3f, 10f); lineTo(12f, 3f); lineTo(21f, 10f)
                    moveTo(5f, 9f); lineTo(5f, 21f); lineTo(10f, 21f)
                    lineTo(10f, 14f); lineTo(14f, 14f); lineTo(14f, 21f)
                    lineTo(19f, 21f); lineTo(19f, 9f)
                }
                MemberTab.Plan -> {
                    moveTo(5f, 5f); lineTo(19f, 5f); lineTo(19f, 21f)
                    lineTo(5f, 21f); close()
                    moveTo(8f, 2f); lineTo(8f, 8f)
                    moveTo(16f, 2f); lineTo(16f, 8f)
                    moveTo(8f, 12f); lineTo(16f, 12f)
                    moveTo(8f, 16f); lineTo(14f, 16f)
                }
                // Khung quét ôm quả tạ: một nút cho cả điểm danh và thanh toán.
                MemberTab.QR -> {
                    moveTo(2f, 7f); lineTo(2f, 2f); lineTo(7f, 2f)
                    moveTo(17f, 2f); lineTo(22f, 2f); lineTo(22f, 7f)
                    moveTo(22f, 17f); lineTo(22f, 22f); lineTo(17f, 22f)
                    moveTo(7f, 22f); lineTo(2f, 22f); lineTo(2f, 17f)
                    moveTo(5.5f, 10f); lineTo(5.5f, 14f)
                    moveTo(8f, 8f); lineTo(8f, 16f)
                    moveTo(8f, 12f); lineTo(16f, 12f)
                    moveTo(16f, 8f); lineTo(16f, 16f)
                    moveTo(18.5f, 10f); lineTo(18.5f, 14f)
                }
                MemberTab.Nutrition -> {
                    moveTo(5f, 3f); lineTo(5f, 9f); curveTo(5f, 11f, 6f, 12f, 8f, 12f)
                    curveTo(10f, 12f, 11f, 11f, 11f, 9f); lineTo(11f, 3f)
                    moveTo(8f, 3f); lineTo(8f, 21f)
                    moveTo(19f, 21f); lineTo(19f, 3f)
                    curveTo(16f, 4f, 14f, 8f, 14f, 13f); lineTo(19f, 13f)
                }
                MemberTab.Profile -> {
                    moveTo(8f, 7f); curveTo(8f, 1f, 16f, 1f, 16f, 7f)
                    curveTo(16f, 13f, 8f, 13f, 8f, 7f); close()
                    moveTo(4f, 22f); lineTo(4f, 19f)
                    curveTo(4f, 12f, 20f, 12f, 20f, 19f); lineTo(20f, 22f)
                }
            }
        }
    }.build()
