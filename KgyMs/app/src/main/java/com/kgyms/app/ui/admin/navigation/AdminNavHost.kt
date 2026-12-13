package com.kgyms.app.ui.admin.navigation

import com.kgyms.app.viewmodel.admin.DashboardViewModel
import com.kgyms.app.ui.admin.components.AdminToastState
import com.kgyms.app.ui.admin.components.ProvideAdminToast
import com.kgyms.app.ui.admin.components.AdminToastHost
import com.kgyms.app.ui.admin.screens.toRoute
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import com.kgyms.app.ui.admin.components.AdminLoading
import com.kgyms.app.ui.admin.components.AdminPage
import com.kgyms.app.viewmodel.admin.MemberViewModel
import com.kgyms.app.ui.components.ScreenMotion
import androidx.compose.animation.AnimatedContent
import androidx.compose.runtime.remember
import androidx.compose.material3.MaterialTheme
import com.kgyms.app.ui.admin.components.AdminPrimaryButton
import com.kgyms.app.ui.admin.components.AdminKeyValueRow
import com.kgyms.app.ui.admin.components.AdminCard
import com.kgyms.app.ui.admin.components.AdminConfirmSheet
import com.kgyms.app.ui.admin.components.AdminSheet
import com.kgyms.app.viewmodel.admin.AdminAccountViewModel
import androidx.compose.runtime.collectAsState
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kgyms.app.BuildConfig
import com.kgyms.app.ui.admin.components.AdminAppearance
import com.kgyms.app.ui.admin.components.AdminBottomBar
import com.kgyms.app.ui.admin.components.AdminColors
import com.kgyms.app.ui.admin.components.AdminTopBar
import com.kgyms.app.ui.admin.screens.ActivityLogsScreen
import com.kgyms.app.ui.admin.screens.ExerciseVideoScreen
import com.kgyms.app.ui.admin.screens.AssetDetailScreen
import com.kgyms.app.ui.admin.screens.AssetScreen
import com.kgyms.app.ui.admin.screens.ComplaintDetailScreen
import com.kgyms.app.ui.admin.screens.ComplaintScreen
import com.kgyms.app.ui.admin.screens.DashboardScreen
import com.kgyms.app.ui.admin.screens.InvoiceScreen
import com.kgyms.app.ui.admin.screens.MemberDetailScreen
import com.kgyms.app.ui.admin.screens.MemberScreen
import com.kgyms.app.ui.admin.screens.NotificationScreen
import com.kgyms.app.ui.admin.screens.PackageScreen
import com.kgyms.app.ui.admin.screens.ReceiptScreen
import com.kgyms.app.ui.admin.screens.ReconciliationScreen
import com.kgyms.app.ui.admin.screens.PtBookingAdminScreen
import com.kgyms.app.ui.admin.screens.RevenueScreen
import com.kgyms.app.ui.admin.screens.StaffDetailScreen
import com.kgyms.app.ui.admin.screens.StaffScreen
import com.kgyms.app.ui.admin.screens.TrafficScreen
import com.kgyms.app.ui.admin.screens.TransactionsScreen
import com.kgyms.app.viewmodel.admin.BillingViewModel
import com.kgyms.app.viewmodel.admin.NotificationAdminViewModel
import com.kgyms.app.ui.member.bot.BobChatLauncher
import com.kgyms.app.ui.member.bot.BobChatSheet

/** Các màn thuộc tab chính (Báo cáo gồm Doanh thu và Ra vào) có bottom bar; còn lại là màn phụ. */
private val primaryRoutes = listOf(
    AdminRoute.Dashboard, AdminRoute.Members, AdminRoute.Invoice, AdminRoute.Revenue, AdminRoute.Traffic
)

/** Màn chi tiết quay về màn danh sách cha của nó. */
private val detailParents = mapOf(
    AdminRoute.MemberDetail to AdminRoute.Members,
    AdminRoute.StaffDetail to AdminRoute.Staff,
    AdminRoute.AssetDetail to AdminRoute.Assets,
    AdminRoute.Transactions to AdminRoute.Invoice,
    AdminRoute.Reconciliation to AdminRoute.Invoice,
    AdminRoute.ComplaintDetail to AdminRoute.Complaints
)

private fun AdminRoute.title(): String = when (this) {
    AdminRoute.Dashboard -> "KgyMs Admin"
    AdminRoute.Members -> "Quản lý hội viên"
    AdminRoute.MemberDetail -> "Chi tiết hội viên"
    AdminRoute.Staff -> "Nhân sự & PT"
    AdminRoute.StaffDetail -> "Hồ sơ nhân sự"
    AdminRoute.Assets -> "Danh mục tài sản"
    AdminRoute.AssetDetail -> "Chi tiết tài sản"
    AdminRoute.Packages -> "Quản lý gói tập"
    AdminRoute.Invoice -> "Quản lý hóa đơn"
    AdminRoute.Transactions -> "Lịch sử giao dịch"
    AdminRoute.Receipt -> "Biên lai"
    AdminRoute.Reconciliation -> "Đối soát ngân hàng"
    AdminRoute.Revenue -> "Báo cáo"
    AdminRoute.Traffic -> "Báo cáo"
    AdminRoute.Complaints -> "Quản lý khiếu nại"
    AdminRoute.ComplaintDetail -> "Xử lý khiếu nại"
    AdminRoute.Notifications -> "Quản lý thông báo"
    AdminRoute.ActivityLogs -> "Nhật ký hoạt động"
    AdminRoute.Exercises -> "Video bài tập"
    AdminRoute.Bookings -> "Lịch hẹn PT"
}

@Composable
fun AdminNavHost(accountUid: String? = null, onLogout: () -> Unit = {}) {
    // Cùng MaterialTheme và màu status bar với Member.
    AdminAppearance {
        AdminNavHostContent(accountUid, onLogout)
    }
}

@Composable
private fun AdminNavHostContent(accountUid: String?, onLogout: () -> Unit) {
    // Mỗi lần admin vào app: tự quét và gửi nhắc hết hạn gói (nếu đang bật).
    val notificationViewModel: NotificationAdminViewModel = viewModel()
    LaunchedEffect(Unit) { notificationViewModel.runAutoRemindersOnce() }

    val screenState = rememberSaveableStateHolder()
    var logoutConfirmation by rememberSaveable { mutableStateOf(false) }
    var feedback by rememberSaveable { mutableStateOf<String?>(null) }

    var currentRoute by rememberSaveable(stateSaver = AdminRouteSaver) { mutableStateOf<AdminRoute>(AdminRoute.Dashboard) }
    var bobChatOpen by rememberSaveable(accountUid) { mutableStateOf(false) }
    val showBob = BuildConfig.BOB_CHAT_ENABLED && currentRoute == AdminRoute.Dashboard
    // Tab chính đã mở màn phụ hiện tại (để nút back quay đúng tab).
    var primaryParent by rememberSaveable(stateSaver = AdminRouteSaver) { mutableStateOf<AdminRoute>(AdminRoute.Dashboard) }

    // Id bản ghi đang mở ở các màn chi tiết.
    var memberId by rememberSaveable { mutableStateOf("") }
    var staffId by rememberSaveable { mutableStateOf("") }
    var assetId by rememberSaveable { mutableStateOf("") }
    var invoiceId by rememberSaveable { mutableStateOf("") }
    var complaintId by rememberSaveable { mutableStateOf("") }

    // Màn mở được từ nhiều nơi (Biên lai, Hoá đơn, Thông báo) nhớ màn đã mở nó để back quay đúng chỗ.
    // Chuỗi rỗng = dùng quy tắc mặc định.
    var receiptReturn by rememberSaveable { mutableStateOf("") }
    var invoiceReturn by rememberSaveable { mutableStateOf("") }
    var notificationReturn by rememberSaveable { mutableStateOf("") }

    val billingViewModel: BillingViewModel = viewModel()
    // Cùng instance với màn Hội viên, để Tổng quan mở sẵn bộ lọc "Chờ gán PT".
    val memberViewModel: MemberViewModel = viewModel()
    // Cùng instance với Tổng quan: lấy số việc chờ xử lý cho menu "Thêm".
    val dashboardViewModel: DashboardViewModel = viewModel()
    val dashboard by dashboardViewModel.state.collectAsState()
    val toast = remember { AdminToastState() }
    val accountViewModel: AdminAccountViewModel = viewModel()
    val account by accountViewModel.state.collectAsState()
    var showAccount by rememberSaveable { mutableStateOf(false) }
    // Hướng chuyển màn gần nhất, để hiệu ứng trượt đúng chiều.

    fun navigate(target: AdminRoute) {
        if (target != AdminRoute.Dashboard) bobChatOpen = false
        if (target in primaryRoutes) primaryParent = target
        else if (currentRoute in primaryRoutes) primaryParent = currentRoute
        when (target) {
            AdminRoute.Receipt -> receiptReturn = currentRoute.route
            AdminRoute.Invoice -> invoiceReturn = ""
            AdminRoute.Notifications -> notificationReturn = ""
            else -> Unit
        }
        currentRoute = target
    }

    /** Mở màn [target] từ chi tiết hội viên; back sẽ quay lại chi tiết hội viên. */
    fun openFromMember(target: AdminRoute) {
        navigate(target)
        when (target) {
            AdminRoute.Invoice -> invoiceReturn = AdminRoute.MemberDetail.route
            AdminRoute.Notifications -> notificationReturn = AdminRoute.MemberDetail.route
            else -> Unit
        }
    }

    fun goBack() {
        val override = when (currentRoute) {
            AdminRoute.Receipt -> adminRouteOf(receiptReturn) ?: AdminRoute.Transactions
            AdminRoute.Invoice -> adminRouteOf(invoiceReturn)
            AdminRoute.Notifications -> adminRouteOf(notificationReturn)
            else -> null
        }
        currentRoute = override
            ?: detailParents[currentRoute]
            ?: primaryParent.takeIf { currentRoute != it }
            ?: AdminRoute.Dashboard
    }

    BackHandler(enabled = currentRoute != AdminRoute.Dashboard) { goBack() }

    val showBottomBar = currentRoute in primaryRoutes

    CompositionLocalProvider(LocalAdminFeedback provides { feedback = it }) {
      ProvideAdminToast(toast) { Box(Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize().background(AdminColors.Background)) {
            AdminTopBar(
                title = currentRoute.title(),
                showBackButton = currentRoute != AdminRoute.Dashboard,
                onBack = ::goBack,
                onProfileClick = { accountViewModel.load(); showAccount = true },
                onLogoutClick = { logoutConfirmation = true }
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    // Màn phụ không có bottom bar nên tự chừa chỗ cho thanh điều hướng hệ thống.
                    .then(if (showBottomBar) Modifier else Modifier.navigationBarsPadding())
                    .testTag("admin_route_${currentRoute.route}")
            ) {
                // Mọi màn Admin chỉ mờ chéo nhanh (nhẹ hơn trượt, đỡ giật khi màn nhiều dữ liệu).
                AnimatedContent(currentRoute, transitionSpec = { ScreenMotion.fade() }, label = "admin-route") { route ->
                // Hiện khung chờ trong lúc hiệu ứng chạy, xong mới vẽ nội dung thật để bấm là chuyển ngay.
                var ready by remember { mutableStateOf(!transition.isRunning) }
                LaunchedEffect(transition.isRunning) { if (!transition.isRunning) ready = true }
                if (!ready) {
                    AdminPage { AdminLoading(rows = 5) }
                    return@AnimatedContent
                }
                val recordKey = when (route) {
                    AdminRoute.MemberDetail -> memberId
                    AdminRoute.StaffDetail -> staffId
                    AdminRoute.AssetDetail -> assetId
                    AdminRoute.Receipt -> invoiceId
                    AdminRoute.ComplaintDetail -> complaintId
                    else -> ""
                }
                screenState.SaveableStateProvider("${route.route}:$recordKey") {
                    when (route) {
                        AdminRoute.Dashboard -> DashboardScreen(
                            onNavigate = ::navigate,
                            onAwaitingTrainer = {
                                memberViewModel.onFilterSelected(MemberViewModel.FILTER_NO_TRAINER)
                                navigate(AdminRoute.Members)
                            },
                            hasFloatingAction = BuildConfig.BOB_CHAT_ENABLED,
                        )
                        AdminRoute.Members -> MemberScreen(onMemberClick = { memberId = it; navigate(AdminRoute.MemberDetail) })
                        AdminRoute.MemberDetail -> MemberDetailScreen(
                            memberId = memberId,
                            onCreateInvoice = { uid ->
                                billingViewModel.openDeskForm(uid)
                                openFromMember(AdminRoute.Invoice)
                            },
                            onSendNotification = { uid ->
                                notificationViewModel.openComposeFor(uid)
                                openFromMember(AdminRoute.Notifications)
                            },
                            onReceiptClick = { invoiceId = it; navigate(AdminRoute.Receipt) }
                        )
                        AdminRoute.Staff -> StaffScreen(onStaffClick = { staffId = it; navigate(AdminRoute.StaffDetail) })
                        AdminRoute.StaffDetail -> StaffDetailScreen(staffId)
                        AdminRoute.Assets -> AssetScreen(onNavigate = ::navigate, onAssetClick = { assetId = it; navigate(AdminRoute.AssetDetail) })
                        AdminRoute.AssetDetail -> AssetDetailScreen(assetId, onBack = ::goBack)
                        AdminRoute.Packages -> PackageScreen()
                        AdminRoute.Invoice -> InvoiceScreen(
                            onTransactionClick = { navigate(AdminRoute.Transactions) },
                            onReconciliationClick = { navigate(AdminRoute.Reconciliation) },
                            onReceiptClick = { invoiceId = it; navigate(AdminRoute.Receipt) },
                            viewModel = billingViewModel
                        )
                        AdminRoute.Transactions -> TransactionsScreen(onReceiptClick = { invoiceId = it; navigate(AdminRoute.Receipt) }, viewModel = billingViewModel)
                        AdminRoute.Receipt -> ReceiptScreen(invoiceId, onMissing = ::goBack, viewModel = billingViewModel)
                        AdminRoute.Reconciliation -> ReconciliationScreen(onReceiptClick = { invoiceId = it; navigate(AdminRoute.Receipt) })
                        AdminRoute.Revenue -> RevenueScreen(
                            onReceiptClick = { invoiceId = it; navigate(AdminRoute.Receipt) },
                            onOpenTraffic = { navigate(AdminRoute.Traffic) }
                        )
                        AdminRoute.Traffic -> TrafficScreen(onOpenRevenue = { navigate(AdminRoute.Revenue) })
                        AdminRoute.Complaints -> ComplaintScreen(onComplaintClick = { complaintId = it; navigate(AdminRoute.ComplaintDetail) })
                        AdminRoute.ComplaintDetail -> ComplaintDetailScreen(complaintId, onMissing = { currentRoute = AdminRoute.Complaints })
                        AdminRoute.Notifications -> NotificationScreen(notificationViewModel)
                        AdminRoute.ActivityLogs -> ActivityLogsScreen()
                        AdminRoute.Exercises -> ExerciseVideoScreen()
                        AdminRoute.Bookings -> PtBookingAdminScreen()
                    }
                }
                }
                BobChatLauncher(
                    visible = showBob,
                    onClick = { bobChatOpen = true },
                    modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
                )
            }

            if (showBottomBar) {
                AdminBottomBar(
                    currentRoute = currentRoute,
                    onNavigate = ::navigate,
                    moreBadges = dashboard.moreBadges.filterValues { it > 0 }.mapKeys { it.key.toRoute() }
                )
            }
        }
        // Thông báo kết quả (đã lưu / lỗi) nổi phía trên thanh điều hướng.
        Box(Modifier.fillMaxSize().padding(bottom = if (showBottomBar) 100.dp else 24.dp).navigationBarsPadding(),
            contentAlignment = Alignment.BottomCenter) {
            AdminToastHost(toast)
        }
      } }
    }

    if (showBob && bobChatOpen) {
        BobChatSheet(onDismissRequest = { bobChatOpen = false }, accountUid = accountUid)
    }

    if (showAccount) {
        AdminSheet({ showAccount = false }) {
            Text("Tài khoản quản trị", color = AdminColors.TextPrimary, style = MaterialTheme.typography.titleLarge)
            AdminCard {
                listOf(
                    "Họ tên" to account.name, "Email" to account.email,
                    "Số điện thoại" to account.phone, "Vai trò" to "Quản trị viên"
                ).forEach { (label, value) -> AdminKeyValueRow(label, value.ifBlank { "Chưa cập nhật" }) }
            }
            AdminPrimaryButton("Đóng", onClick = { showAccount = false })
        }
    }

    if (logoutConfirmation) {
        AdminConfirmSheet(
            title = "Đăng xuất khỏi KgyMs?",
            message = "Bạn sẽ quay về màn hình đăng nhập.",
            confirmText = "Đăng xuất",
            onConfirm = { logoutConfirmation = false; onLogout() },
            onDismiss = { logoutConfirmation = false },
            confirmTag = "admin_confirm_logout"
        )
    }

    feedback?.let { message ->
        AdminSheet({ feedback = null }) {
            Text("Chức năng đang phát triển", color = AdminColors.TextPrimary, style = MaterialTheme.typography.titleLarge)
            Text("$message\n\nThao tác này chưa ghi dữ liệu, tạo chứng từ hay xuất tệp thật.", color = AdminColors.TextSecondary)
            AdminPrimaryButton("Đã hiểu", onClick = { feedback = null }, tag = "admin_feedback_ok")
        }
    }
}
