package com.kgyms.app.ui.admin.screens

import com.kgyms.app.ui.admin.components.AdminCountUpText
import com.kgyms.app.ui.admin.components.AdminType
import com.kgyms.app.ui.admin.components.AdminIcons
import com.kgyms.app.ui.admin.components.AdminHorizontalBarsCard
import com.kgyms.app.ui.admin.components.AdminDonutCard
import com.kgyms.app.ui.admin.components.AdminInsight
import com.kgyms.app.ui.admin.components.AdminSegmented
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kgyms.app.ui.admin.components.AdminBarChartCard
import com.kgyms.app.ui.admin.components.AdminCard
import com.kgyms.app.ui.admin.components.AdminColors
import com.kgyms.app.ui.admin.components.AdminKeyValueRow
import com.kgyms.app.ui.admin.components.AdminLabel
import com.kgyms.app.ui.admin.components.AdminListRow
import com.kgyms.app.ui.admin.components.AdminLoading
import com.kgyms.app.ui.admin.components.AdminMessage
import com.kgyms.app.ui.admin.components.AdminPage
import com.kgyms.app.ui.admin.components.AdminSection
import com.kgyms.app.ui.admin.components.AdminStatCard
import com.kgyms.app.ui.admin.components.AdminStatRow
import com.kgyms.app.ui.admin.components.color
import com.kgyms.app.viewmodel.admin.AdminTone
import com.kgyms.app.viewmodel.admin.ReportViewModel
import com.kgyms.app.viewmodel.admin.ShareRowUi

/* ============================ DOANH THU ============================ */

@Composable
fun RevenueScreen(
    onReceiptClick: (String) -> Unit,
    onOpenTraffic: () -> Unit = {},
    viewModel: ReportViewModel = viewModel()
) {
    val state by viewModel.revenue.collectAsState()

    AdminPage {
        AdminSegmented(REPORT_TABS, "revenue") { if (it == "traffic") onOpenTraffic() }
        Spacer(modifier = Modifier.height(12.dp))
        when {
            state.isLoading -> AdminLoading()
            state.errorMessage != null -> AdminMessage(state.errorMessage.orEmpty(), AdminTone.Critical)
            else -> {
                AdminCard {
                    AdminLabel(state.monthLabel)
                    Spacer(modifier = Modifier.height(4.dp))
                    AdminCountUpText(state.monthTotal, AdminType.score(34.sp, AdminColors.TextPrimary))
                    Spacer(modifier = Modifier.height(8.dp))
                    AdminInsight(state.growth, tone = state.growthTone)
                }
                Spacer(modifier = Modifier.height(8.dp))
                AdminStatRow { cell ->
                    AdminStatCard("Thu hôm nay", state.today, modifier = cell, tone = AdminTone.Positive)
                    AdminStatCard("Hoá đơn đã thu", state.paidCount, modifier = cell, caption = "trong tháng", tone = AdminTone.Info)
                }
                Spacer(modifier = Modifier.height(10.dp))
                AdminBarChartCard(title = "Doanh thu 7 ngày", bars = state.dailyBars, trailing = state.weekTotal, explanation = state.weekInsight)

                AdminSection("Tiền đến từ đâu")
                AdminDonutCard("Theo nguồn (tháng này)", state.sourceSlices, "Nguồn", "Chưa có hoá đơn nào trong tháng.")
                Spacer(modifier = Modifier.height(8.dp))
                AdminDonutCard("Theo cách trả tiền", state.methodSlices, "Cách trả", "Chưa có hoá đơn nào trong tháng.")

                if (state.packageSlices.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    AdminHorizontalBarsCard("Gói bán chạy", state.packageSlices)
                }

                AdminSection("Thanh toán gần đây")
                if (state.recent.isEmpty()) AdminMessage("Chưa có hoá đơn nào được thanh toán.")
                state.recent.forEach { payment ->
                    AdminListRow(
                        title = payment.title,
                        subtitle = payment.subtitle,
                        tone = AdminTone.Positive,
                        icon = AdminIcons.Receipt,
                        onClick = { onReceiptClick(payment.invoice) }
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                }
            }
        }
    }
}

/* ============================ LƯU LƯỢNG ============================ */

@Composable
fun TrafficScreen(
    onOpenRevenue: () -> Unit = {},
    viewModel: ReportViewModel = viewModel()
) {
    val state by viewModel.traffic.collectAsState()

    AdminPage {
        AdminSegmented(REPORT_TABS, "traffic") { if (it == "revenue") onOpenRevenue() }
        Spacer(modifier = Modifier.height(12.dp))
        when {
            state.isLoading -> AdminLoading()
            state.errorMessage != null -> AdminMessage(state.errorMessage.orEmpty(), AdminTone.Critical)
            else -> {
                AdminInsight(state.todayInsight, tone = AdminTone.Positive)
                Spacer(modifier = Modifier.height(8.dp))
                AdminStatRow { cell ->
                    AdminStatCard("Hôm nay", state.today, modifier = cell, caption = "lượt check-in", tone = AdminTone.Positive)
                    AdminStatCard("Đang ở gym", state.inGymNow, modifier = cell, tone = AdminTone.Info)
                }
                Spacer(modifier = Modifier.height(8.dp))
                AdminStatRow { cell ->
                    AdminStatCard("7 ngày qua", state.weekTotal, modifier = cell, caption = "lượt", tone = AdminTone.Brand)
                    AdminStatCard("Thời gian tập TB", state.avgDuration, modifier = cell, caption = "30 ngày qua", tone = AdminTone.Neutral)
                }
                Spacer(modifier = Modifier.height(10.dp))
                AdminBarChartCard(title = "Check-in 7 ngày", bars = state.weeklyBars, trailing = "${state.weekTotal} lượt")

                Spacer(modifier = Modifier.height(8.dp))
                AdminHorizontalBarsCard("Khung giờ (30 ngày qua)", state.slots)
                Spacer(modifier = Modifier.height(8.dp))
                AdminInsight(state.busiestInsight)

                AdminSection("Đang ở gym (${state.inGym.size})")
                if (state.inGym.isEmpty()) AdminMessage("Hiện không có ai trong phòng tập.", icon = AdminIcons.Person)
                state.inGym.forEach { person ->
                    AdminListRow(title = person.name, subtitle = person.since, tone = AdminTone.Positive, avatarName = person.name)
                    Spacer(modifier = Modifier.height(6.dp))
                }

                AdminSection("Lượt vào hôm nay (${state.todayVisits.size})")
                if (state.todayVisits.isEmpty()) AdminMessage("Hôm nay chưa có lượt check-in nào.", icon = AdminIcons.Clock)
                ShareRows(state.todayVisits)
            }
        }
    }
}

private val REPORT_TABS = listOf("revenue" to "Tiền thu", "traffic" to "Ra vào")

@Composable
private fun ShareRows(rows: List<ShareRowUi>) {
    rows.forEach { row ->
        AdminKeyValueRow(row.label, row.value, row.tone)
        Spacer(modifier = Modifier.height(8.dp))
    }
}
