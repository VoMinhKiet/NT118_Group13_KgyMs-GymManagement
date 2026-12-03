package com.kgyms.app.ui.admin.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import com.kgyms.app.ui.member.memberAccentBrush
import com.kgyms.app.ui.admin.components.AdminCardShape
import com.kgyms.app.ui.admin.components.AdminIconCircle
import com.kgyms.app.ui.admin.components.AdminIcons
import com.kgyms.app.ui.admin.components.AdminRatioCard
import com.kgyms.app.ui.admin.components.AdminInsight
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kgyms.app.ui.admin.components.AdminBarChartCard
import com.kgyms.app.ui.admin.components.AdminCard
import com.kgyms.app.ui.admin.components.AdminColors
import com.kgyms.app.ui.admin.components.AdminListRow
import com.kgyms.app.ui.admin.components.AdminLoading
import com.kgyms.app.ui.admin.components.AdminMessage
import com.kgyms.app.ui.admin.components.AdminPage
import com.kgyms.app.ui.admin.components.AdminSection
import com.kgyms.app.ui.admin.components.AdminStatCard
import com.kgyms.app.ui.admin.components.AdminStatRow
import com.kgyms.app.ui.admin.components.color
import com.kgyms.app.ui.admin.navigation.AdminRoute
import com.kgyms.app.viewmodel.admin.AdminDestination
import com.kgyms.app.viewmodel.admin.AdminTone
import com.kgyms.app.viewmodel.admin.DashboardViewModel
import com.kgyms.app.viewmodel.admin.ModuleUi

/** Đổi đích đến ngữ nghĩa của ViewModel thành route điều hướng. */
internal fun AdminDestination.toRoute(): AdminRoute = when (this) {
    AdminDestination.Revenue -> AdminRoute.Revenue
    AdminDestination.Members -> AdminRoute.Members
    AdminDestination.Traffic -> AdminRoute.Traffic
    AdminDestination.Staff -> AdminRoute.Staff
    AdminDestination.Assets -> AdminRoute.Assets
    AdminDestination.Packages -> AdminRoute.Packages
    AdminDestination.Invoice -> AdminRoute.Invoice
    AdminDestination.Complaints -> AdminRoute.Complaints
    AdminDestination.Notifications -> AdminRoute.Notifications
    AdminDestination.ActivityLogs -> AdminRoute.ActivityLogs
    AdminDestination.Exercises -> AdminRoute.Exercises
    AdminDestination.Bookings -> AdminRoute.Bookings
}

@Composable
fun DashboardScreen(
    onNavigate: (AdminRoute) -> Unit,
    viewModel: DashboardViewModel = viewModel()
) {
    val state by viewModel.state.collectAsState()

    AdminPage {
        DashboardHero(state.monthLabel, state.inGymNow, state.checkInsToday, loading = state.isLoading) {
            onNavigate(AdminRoute.Traffic)
        }

        state.warning?.let {
            Spacer(modifier = Modifier.height(8.dp))
            AdminInsight(it, tone = AdminTone.Critical)
        }

        Spacer(modifier = Modifier.height(4.dp))

        if (state.isLoading) {
            AdminLoading()
            return@AdminPage
        }

        AdminSection("Cần bạn xử lý (${state.alerts.size})")
        if (state.alerts.isEmpty()) {
            AdminInsight("Không còn việc tồn đọng. Mọi thứ đang ổn.", tone = AdminTone.Positive)
        }
        state.alerts.forEach { alert ->
            AdminListRow(
                title = alert.text,
                tone = alert.tone,
                icon = AdminIcons.Alert,
                trailingText = alert.action,
                onClick = { onNavigate(alert.target.toRoute()) }
            )
            Spacer(modifier = Modifier.height(6.dp))
        }

        AdminSection("Quản lý")
        state.modules.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { module ->
                    ModuleCard(module, Modifier.weight(1f)) { onNavigate(module.target.toRoute()) }
                }
                if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
            }
            Spacer(modifier = Modifier.height(8.dp))
        }

        AdminSection("Số liệu phòng tập")
        AdminBarChartCard(
            title = "Lượt vào 7 ngày",
            bars = state.checkInBars,
            explanation = state.checkInInsight,
            onClick = { onNavigate(AdminRoute.Traffic) }
        )

        AdminSection("Hội viên")
        AdminRatioCard(
            title = "Đang có gói tập",
            value = state.memberRatio,
            fraction = state.memberFraction,
            explanation = state.memberInsight,
            onClick = { onNavigate(AdminRoute.Members) }
        )

        AdminSection("Tiền thu")
        AdminCard(onClick = { onNavigate(AdminRoute.Revenue) }) {
            Text("Doanh thu", color = AdminColors.TextSecondary, fontSize = 13.sp)
            Text(state.revenueMonth, color = AdminColors.TextPrimary, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))
            AdminInsight(state.revenueInsight, tone = state.revenueTone)
        }
        Spacer(modifier = Modifier.height(8.dp))
        AdminBarChartCard(
            title = "Tiền thu theo ngày",
            bars = state.revenueBars,
            trailing = state.revenueTotal,
            onClick = { onNavigate(AdminRoute.Revenue) },
            modifier = Modifier.testTag("dashboard_revenue_chart")
        )

        AdminSection("Hoạt động gần đây")
        if (state.recentLogs.isEmpty()) {
            AdminMessage("Chưa có hoạt động nào được ghi lại.")
        } else {
            state.recentLogs.forEach { log ->
                AdminListRow(
                    title = log.title,
                    meta = log.time,
                    icon = AdminIcons.Clock,
                    onClick = { onNavigate(AdminRoute.ActivityLogs) }
                )
                Spacer(modifier = Modifier.height(6.dp))
            }
        }
    }
}

/** Thẻ chào có dải màu: số người đang tập và lượt check-in hôm nay. */
@Composable
private fun DashboardHero(month: String, inGym: String, checkIns: String, loading: Boolean, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(AdminCardShape)
            .background(memberAccentBrush())
            .clickable(onClick = onClick)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column {
            Text("Chào Admin", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Text("Tình hình phòng tập • $month", color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp)
        }
        if (!loading) {
            Row(Modifier.fillMaxWidth()) {
                listOf(inGym to "người đang tập", checkIns to "lượt check-in hôm nay").forEach { (value, label) ->
                    Column(Modifier.weight(1f)) {
                        Text(value, color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Bold)
                        Text(label, color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

private fun AdminDestination.icon() = when (this) {
    AdminDestination.Members -> AdminIcons.Person
    AdminDestination.Staff -> AdminIcons.Badge
    AdminDestination.Assets -> AdminIcons.Dumbbell
    AdminDestination.Packages -> AdminIcons.Card
    AdminDestination.Invoice, AdminDestination.Revenue -> AdminIcons.Receipt
    AdminDestination.Complaints -> AdminIcons.Chat
    AdminDestination.Notifications -> AdminIcons.Bell
    AdminDestination.ActivityLogs, AdminDestination.Traffic -> AdminIcons.Clock
    AdminDestination.Exercises -> AdminIcons.Play
    AdminDestination.Bookings -> AdminIcons.Calendar
}

@Composable
private fun ModuleCard(module: ModuleUi, modifier: Modifier, onClick: () -> Unit) {
    AdminCard(
        modifier = modifier
            .heightIn(min = 128.dp)
            .testTag("dashboard_module_${module.target.name}"),
        onClick = onClick
    ) {
        AdminIconCircle(module.target.icon(), module.tone)
        Spacer(modifier = Modifier.height(8.dp))
        Text(module.name, color = AdminColors.TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Text(module.value, color = AdminColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(module.caption, color = AdminColors.TextSecondary, fontSize = 11.sp, maxLines = 1,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth())
    }
}
