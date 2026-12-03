package com.kgyms.app.ui.admin.screens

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
        Text(text = "Chào Admin", color = AdminColors.TextPrimary, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text(text = "Tình hình phòng tập • " + state.monthLabel, color = AdminColors.TextSecondary, fontSize = 13.sp)

        state.warning?.let {
            Spacer(modifier = Modifier.height(8.dp))
            AdminInsight(it, tone = AdminTone.Critical)
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (state.isLoading) {
            AdminLoading()
            return@AdminPage
        }

        AdminSection("Phòng tập hôm nay")
        AdminStatRow { cell ->
            AdminStatCard("Đang tập", state.inGymNow, modifier = cell, caption = "người trong phòng", tone = AdminTone.Positive,
                onClick = { onNavigate(AdminRoute.Traffic) })
            AdminStatCard("Check-in", state.checkInsToday, modifier = cell, caption = "lượt hôm nay", tone = AdminTone.Info,
                onClick = { onNavigate(AdminRoute.Traffic) })
        }
        Spacer(modifier = Modifier.height(8.dp))
        AdminBarChartCard(
            title = "Lượt vào 7 ngày",
            bars = state.checkInBars,
            explanation = state.checkInInsight,
            onClick = { onNavigate(AdminRoute.Traffic) }
        )

        AdminSection("Cần bạn xử lý (${state.alerts.size})")
        if (state.alerts.isEmpty()) {
            AdminInsight("Không còn việc tồn đọng. Mọi thứ đang ổn.", tone = AdminTone.Positive)
        }
        state.alerts.forEach { alert ->
            AdminListRow(
                title = alert.text,
                tone = alert.tone,
                trailingText = alert.action,
                onClick = { onNavigate(alert.target.toRoute()) }
            )
            Spacer(modifier = Modifier.height(6.dp))
        }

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

        AdminSection("Hoạt động gần đây")
        if (state.recentLogs.isEmpty()) {
            AdminMessage("Chưa có hoạt động nào được ghi lại.")
        } else {
            state.recentLogs.forEach { log ->
                AdminListRow(
                    title = log.title,
                    meta = log.time,
                    onClick = { onNavigate(AdminRoute.ActivityLogs) }
                )
                Spacer(modifier = Modifier.height(6.dp))
            }
        }
    }
}

@Composable
private fun ModuleCard(module: ModuleUi, modifier: Modifier, onClick: () -> Unit) {
    AdminCard(
        modifier = modifier
            .heightIn(min = 96.dp)
            .testTag("dashboard_module_${module.target.name}"),
        onClick = onClick
    ) {
        Text(text = module.name, color = module.tone.color, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = module.value,
            color = AdminColors.TextPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = module.caption,
            color = AdminColors.TextSecondary,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
