package com.kgyms.app.viewmodel.admin

import kotlinx.coroutines.Dispatchers
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kgyms.app.data.repository.DashboardRepository
import com.kgyms.app.data.repository.DashboardSummary
import com.kgyms.app.data.model.PtBookingStatus
import com.kgyms.app.data.repository.PtBookingRepository
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Nơi một mục trên Dashboard dẫn tới (UI tự đổi sang route điều hướng). */
enum class AdminDestination {
    Revenue, Members, Traffic, Staff, Assets, Packages, Invoice, Complaints, Notifications, ActivityLogs, Exercises, Bookings,
    /** Danh sách hội viên, lọc sẵn "Chờ gán PT". */
    MembersAwaitingTrainer
}

data class AlertUi(val text: String, val action: String, val tone: AdminTone, val target: AdminDestination)

data class ModuleUi(
    val name: String,
    val value: String,
    val caption: String,
    val tone: AdminTone,
    val target: AdminDestination
)

data class RecentLogUi(val title: String, val time: String, val tone: AdminTone = AdminTone.Neutral)

data class DashboardUiState(
    val isLoading: Boolean = true,
    val monthLabel: String = "",
    /** Lời chào theo giờ trong ngày. */
    val greeting: String = DashboardViewModel.greeting(),
    /** Số việc cần xử lý trên menu "Thêm": khiếu nại mới, lịch hẹn PT. */
    val moreBadges: Map<AdminDestination, Int> = emptyMap(),
    /** Cảnh báo khi có node không đọc được. */
    val warning: String? = null,
    // Phòng tập hôm nay
    val inGymNow: String = "0",
    val checkInsToday: String = "0",
    val checkInInsight: String = "",
    val checkInBars: List<BarUi> = emptyList(),
    // Hội viên
    val memberRatio: String = "0/0",
    val memberFraction: Float = 0f,
    val memberInsight: String = "",
    // Doanh thu
    val revenueMonth: String = "",
    val revenueInsight: String = "",
    val revenueTone: AdminTone = AdminTone.Neutral,
    val revenueTotal: String = "",
    val revenueBars: List<BarUi> = emptyList(),
    val alerts: List<AlertUi> = emptyList(),
    val modules: List<ModuleUi> = emptyList(),
    val recentLogs: List<RecentLogUi> = emptyList()
)

/** Tổng quan Admin: mọi số liệu tính realtime từ Firebase. */
class DashboardViewModel(
    private val repository: DashboardRepository = DashboardRepository(),
    private val bookings: PtBookingRepository = PtBookingRepository(),
    private val members: com.kgyms.app.data.repository.MemberRepository = com.kgyms.app.data.repository.MemberRepository()
) : ViewModel() {

    private val _state = MutableStateFlow(
        DashboardUiState(monthLabel = "Tháng " + SimpleDateFormat("MM/yyyy", Locale.ROOT).format(Date()))
    )
    val state: StateFlow<DashboardUiState> = _state.asStateFlow()

    init {
        // Dọn gói đã quá hạn; lỗi mạng hay thiếu quyền thì bỏ qua, lần mở Tổng quan sau sẽ thử lại.
        viewModelScope.launch(Dispatchers.IO) { runCatching { members.expireOverdueMemberships() } }
        viewModelScope.launch(Dispatchers.Default) { // tính toán ở luồng nền, không chặn giao diện
            // Lịch hẹn cần admin đọc riêng; lỗi (vd chưa deploy rules) không làm hỏng Tổng quan.
            val pendingBookings = bookings.observeAll()
                .map { list ->
                    val now = System.currentTimeMillis()
                    list.count { it.adminCanDecide(now) || it.awaitsRecord(now) }
                }
                .catch { emit(0) }
                .onStart { emit(0) }
            combine(repository.observeSummary(), pendingBookings) { summary, pending -> summary to pending }
                .collect { (summary, pending) ->
                    _state.value = summary.toUiState(_state.value.monthLabel).withBookings(pending)
                }
        }
    }

    private fun DashboardUiState.withBookings(pending: Int) = copy(
        moreBadges = moreBadges + (AdminDestination.Bookings to pending),
        alerts = if (pending == 0) alerts else
            listOf(AlertUi("$pending lịch hẹn PT cần admin xử lý", "Xem", AdminTone.Warning, AdminDestination.Bookings)) + alerts,
        modules = modules + ModuleUi("Lịch hẹn PT", "$pending cần xử lý", "PT duyệt, admin hỗ trợ",
            if (pending > 0) AdminTone.Warning else AdminTone.Neutral, AdminDestination.Bookings)
    )

    private fun DashboardSummary.toUiState(monthLabel: String): DashboardUiState {
        val samePeriod = AdminInsights.lastMonthSamePeriod(System.currentTimeMillis())
        val previous = paidHistory.filter { it.first in samePeriod }.sumOf { it.second }
        val visits = checkInsLast7Days.map { it.amount }
        return DashboardUiState(
        isLoading = false,
        monthLabel = monthLabel,
        moreBadges = mapOf(AdminDestination.Complaints to openComplaints),
        warning = failedNodes.takeIf { it.isNotEmpty() }?.let { "Không đọc được dữ liệu: ${it.joinToString(", ")}" },
        inGymNow = inGymNow.toString(),
        checkInsToday = checkInsToday.toString(),
        checkInInsight = AdminInsights.checkIns(checkInsToday, visits.getOrElse(visits.size - 2) { 0L }.toInt()),
        checkInBars = AdminFormat.bars(checkInsLast7Days.map { it.label }, visits),
        memberRatio = "$activeMemberUsers/$totalUsers",
        memberFraction = AdminInsights.fraction(activeMemberUsers.toLong(), totalUsers.toLong()),
        memberInsight = AdminInsights.members(activeMemberUsers, totalUsers),
        revenueMonth = AdminFormat.vnd(revenueThisMonth),
        revenueInsight = AdminInsights.revenue(revenueThisMonth, previous),
        revenueTone = AdminInsights.revenueTone(revenueThisMonth, previous),
        revenueTotal = "7 ngày: " + AdminFormat.compact(revenueLast7Days.sumOf { it.amount }),
        revenueBars = AdminFormat.bars(revenueLast7Days.map { it.label }, revenueLast7Days.map { it.amount }, AdminFormat::compact),
        alerts = buildList {
            if (ptUnassigned > 0) add(AlertUi(
                "$ptUnassigned gói PT chưa phân công huấn luyện viên", "Gán PT", AdminTone.Warning, AdminDestination.MembersAwaitingTrainer))
            if (openComplaints + inProgressComplaints > 0) add(AlertUi(
                "$openComplaints khiếu nại mới, $inProgressComplaints đang xử lý", "Xử lý", AdminTone.Critical, AdminDestination.Complaints))
            if (pendingPayments > 0) add(AlertUi(
                "$pendingPayments hóa đơn chờ thanh toán", "Xem", AdminTone.Warning, AdminDestination.Invoice))
            if (assetNeedFixTypes > 0) add(AlertUi(
                "$assetNeedFixTypes loại máy cần sửa/bảo trì ($assetNeedFixQuantity thiết bị)", "Kiểm tra", AdminTone.Warning, AdminDestination.Assets))
            if (expiringSoon > 0) add(AlertUi(
                "$expiringSoon gói hội viên hết hạn trong 7 ngày", "Nhắc", AdminTone.Info, AdminDestination.Notifications))
        },
        modules = listOf(
            ModuleUi("Hội viên", "$totalUsers tài khoản", "$expiringSoon gói sắp hết hạn", AdminTone.Info, AdminDestination.Members),
            ModuleUi("Nhân sự & PT", "$staffActive đang làm", "Tổng $staffTotal nhân sự", AdminTone.Brand, AdminDestination.Staff),
            ModuleUi("Tài sản", "$assetQuantity thiết bị", "$assetNeedFixQuantity cần sửa/bảo trì",
                if (assetNeedFixQuantity > 0) AdminTone.Warning else AdminTone.Positive, AdminDestination.Assets),
            ModuleUi("Gói tập", "$packagesActive đang bán", "Tổng $packagesTotal gói", AdminTone.Brand, AdminDestination.Packages),
            ModuleUi("Hóa đơn", "$pendingPayments chờ thanh toán", "$paidThisMonthCount đã thu tháng này",
                if (pendingPayments > 0) AdminTone.Warning else AdminTone.Positive, AdminDestination.Invoice),
            ModuleUi("Khiếu nại", "$openComplaints mới", "$inProgressComplaints đang xử lý",
                if (openComplaints > 0) AdminTone.Critical else AdminTone.Neutral, AdminDestination.Complaints),
            ModuleUi("Thông báo", "$broadcastsCount lần đã gửi",
                if (reminderEnabled) "Nhắc hạn: bật (${reminderDays.replace(",", ", ")} ngày)" else "Nhắc hạn: tắt",
                AdminTone.Positive, AdminDestination.Notifications),
            ModuleUi("Nhật ký", "$logsToday hôm nay", "Xem toàn bộ hoạt động", AdminTone.Neutral, AdminDestination.ActivityLogs),
            ModuleUi("Bài tập", "Video hướng dẫn", "Tải lên, thay hoặc gỡ", AdminTone.Brand, AdminDestination.Exercises)
        ),
        recentLogs = recentLogs.map { RecentLogUi(it.title, it.createdAt, activityLogTone(it.action)) }
    )
    }

    companion object {
        /** "Chào buổi sáng/chiều/tối" theo giờ hiện tại. */
        fun greeting(hour: Int = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)): String = when (hour) {
            in 5..10 -> "Chào buổi sáng"
            in 11..12 -> "Chào buổi trưa"
            in 13..17 -> "Chào buổi chiều"
            else -> "Chào buổi tối"
        }
    }
}
