package com.kgyms.app.ui.admin.components

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kgyms.app.ui.admin.navigation.AdminRoute
import com.kgyms.app.ui.member.profile.LocalProfilePalette

data class AdminBottomItem(
    val title: String,
    val icon: String,
    val route: AdminRoute
)

/*
 * ================================================================
 * ADMIN BOTTOM BAR
 * ================================================================
 *
 * Cùng kiểu với thanh điều hướng của Member: một thanh bo tròn 28dp
 * có viền, icon vector nét mảnh, mục đang chọn có nền "pill".
 * Route, testTag và menu "Thêm" giữ nguyên như cũ.
 */

@Composable
fun AdminBottomBar(
    currentRoute: AdminRoute,
    onNavigate: (AdminRoute) -> Unit,
    /** Số việc cần xử lý theo màn trong menu "Thêm" (khiếu nại mới, lịch hẹn PT). */
    moreBadges: Map<AdminRoute, Int> = emptyMap()
) {
    val moreTotal = moreBadges.values.sum()

    var moreExpanded by remember {
        mutableStateOf(false)
    }

    val items = listOf(
        AdminBottomItem(
            title = "Tổng quan",
            icon = "dashboard",
            route = AdminRoute.Dashboard
        ),
        AdminBottomItem(
            title = "Hội viên",
            icon = "members",
            route = AdminRoute.Members
        ),
        AdminBottomItem(
            title = "Hóa đơn",
            icon = "invoice",
            route = AdminRoute.Invoice
        ),
        AdminBottomItem(
            title = "Báo cáo",
            icon = "reports",
            route = AdminRoute.Revenue
        )
    )

    run {

        val p = AdminColors.palette

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(p.background)
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {

            Surface(
                shape = RoundedCornerShape(28.dp),
                color = p.card,
                border = BorderStroke(1.dp, p.border),
                shadowElevation = 2.dp
            ) {

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectableGroup()
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {

                    items.forEach { item ->

                        AdminBarItem(
                            title = item.title,
                            icon = adminBarIcon(item.icon),
                            active = currentRoute == item.route ||
                                (item.route == AdminRoute.Revenue && currentRoute == AdminRoute.Traffic),
                            tag = "admin_tab_${item.route.route}",
                            modifier = Modifier.weight(1f),
                            onClick = {
                                moreExpanded = false
                                onNavigate(item.route)
                            }
                        )
                    }

                    /*
                     * ====================================================
                     * MORE
                     * ====================================================
                     */

                    Box(modifier = Modifier.weight(1f)) {

                        AdminBarItem(
                            title = "Thêm",
                            icon = adminBarIcon("more"),
                            active = moreExpanded,
                            tag = "admin_more",
                            modifier = Modifier.fillMaxWidth(),
                            badge = moreTotal,
                            onClick = {
                                moreExpanded = !moreExpanded
                            }
                        )

                        AdminMoreMenu(
                            badges = moreBadges,
                            expanded = moreExpanded,
                            onDismiss = { moreExpanded = false },
                            onNavigate = { route ->
                                moreExpanded = false
                                onNavigate(route)
                            }
                        )
                    }
                }
            }
        }
    }
}


/*
 * ================================================================
 * BAR ITEM (giống mục tab của Member)
 * ================================================================
 */

@Composable
private fun AdminBarItem(
    title: String,
    icon: ImageVector,
    active: Boolean,
    tag: String,
    modifier: Modifier,
    badge: Int = 0,
    onClick: () -> Unit
) {

    val p = LocalProfilePalette.current
    val tint = if (active) p.accent else p.muted

    val (press, flex) = rememberPressScale()
    Column(
        modifier = modifier
            .heightIn(min = 64.dp)
            .then(flex)
            .clip(RoundedCornerShape(16.dp))
            .selectable(active, press, LocalIndication.current, role = Role.Tab, onClick = onClick)
            .testTag(tag)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
    ) {

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = if (active) p.tint else Color.Transparent
        ) {

            Box(
                modifier = Modifier.size(width = 42.dp, height = 28.dp),
                contentAlignment = Alignment.Center
            ) {

                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                    tint = tint
                )
                if (badge > 0) AdminCountBadge(badge, Modifier.align(Alignment.TopEnd).testTag("${tag}_badge"))
            }
        }

        Text(
            text = title,
            color = tint,
            style = MaterialTheme.typography.labelSmall,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
        )
    }
}


/*
 * ================================================================
 * MORE MENU
 * ================================================================
 */

private data class AdminMoreEntry(
    val title: String,
    val subtitle: String,
    val route: AdminRoute
)

private val moreEntries = listOf(
    AdminMoreEntry("Quản lý gói tập", "Tạo và quản lý các gói tập", AdminRoute.Packages),
    AdminMoreEntry("Nhân sự & PT", "Hồ sơ, ca làm, phân công PT", AdminRoute.Staff),
    AdminMoreEntry("Lịch hẹn PT", "Duyệt thay PT, ghi nhận buổi tập", AdminRoute.Bookings),
    AdminMoreEntry("Tài sản", "Máy móc và phiếu bảo trì", AdminRoute.Assets),
    AdminMoreEntry("Quản lý khiếu nại", "Theo dõi và xử lý khiếu nại", AdminRoute.Complaints),
    AdminMoreEntry("Quản lý thông báo", "Gửi ưu đãi, nhắc hết hạn gói", AdminRoute.Notifications),
    AdminMoreEntry("Nhật ký hoạt động", "Theo dõi hoạt động hệ thống", AdminRoute.ActivityLogs),
    AdminMoreEntry("Video bài tập", "Tải lên, thay hoặc gỡ video hướng dẫn", AdminRoute.Exercises),
)

@Composable
private fun AdminMoreMenu(
    badges: Map<AdminRoute, Int>,
    expanded: Boolean,
    onDismiss: () -> Unit,
    onNavigate: (AdminRoute) -> Unit
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        containerColor = AdminColors.Surface,
        border = BorderStroke(1.dp, AdminColors.Border),
        tonalElevation = 0.dp,
        shadowElevation = 8.dp
    ) {
        DropdownMenuItem(
            text = {
                Text(
                    text = "QUẢN LÝ",
                    color = AdminColors.TextSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            },
            onClick = {},
            enabled = false
        )

        moreEntries.forEach { entry ->
            DropdownMenuItem(
                text = {
                    Column {
                        Text(
                            text = entry.title,
                            color = AdminColors.TextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(text = entry.subtitle, color = AdminColors.TextSecondary, fontSize = 12.sp)
                    }
                },
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val count = badges[entry.route] ?: 0
                        if (count > 0) {
                            AdminCountBadge(count)
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Icon(
                            imageVector = AdminIcons.ChevronRight,
                            contentDescription = null,
                            tint = AdminColors.TextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                },
                onClick = { onNavigate(entry.route) }
            )
        }
    }
}


/*
 * ================================================================
 * ICONS
 * ================================================================
 *
 * Vẽ bằng vector nét 1.8 giống icon tab của Member,
 * không cần thêm thư viện icon hay tài nguyên ảnh.
 */

private fun adminBarIcon(name: String): ImageVector =
    ImageVector.Builder(
        name = "admin_$name",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(fill = null, stroke = SolidColor(Color.White), strokeLineWidth = 1.8f) {
            when (name) {
                "dashboard" -> {
                    // Ngôi nhà — giống tab Trang chủ của Member.
                    moveTo(3f, 10f); lineTo(12f, 3f); lineTo(21f, 10f)
                    moveTo(5f, 9f); lineTo(5f, 21f); lineTo(10f, 21f)
                    lineTo(10f, 14f); lineTo(14f, 14f); lineTo(14f, 21f)
                    lineTo(19f, 21f); lineTo(19f, 9f)
                }
                "members" -> {
                    // Một người — giống tab Hồ sơ của Member.
                    moveTo(8f, 7f); curveTo(8f, 1f, 16f, 1f, 16f, 7f)
                    curveTo(16f, 13f, 8f, 13f, 8f, 7f); close()
                    moveTo(4f, 22f); lineTo(4f, 19f)
                    curveTo(4f, 12f, 20f, 12f, 20f, 19f); lineTo(20f, 22f)
                }
                "invoice" -> {
                    // Tờ hóa đơn.
                    moveTo(6f, 3f); lineTo(18f, 3f); lineTo(18f, 21f)
                    lineTo(15f, 19f); lineTo(12f, 21f); lineTo(9f, 19f); lineTo(6f, 21f); close()
                    moveTo(9f, 8f); lineTo(15f, 8f)
                    moveTo(9f, 12f); lineTo(15f, 12f)
                }
                "reports" -> {
                    // Biểu đồ cột.
                    moveTo(4f, 21f); lineTo(20f, 21f)
                    moveTo(7f, 18f); lineTo(7f, 12f)
                    moveTo(12f, 18f); lineTo(12f, 5f)
                    moveTo(17f, 18f); lineTo(17f, 9f)
                }
                else -> {
                    // Ba chấm "Thêm".
                    moveTo(4f, 12f); lineTo(6f, 12f)
                    moveTo(11f, 12f); lineTo(13f, 12f)
                    moveTo(18f, 12f); lineTo(20f, 12f)
                }
            }
        }
    }.build()

/** Chấm đỏ có số: số việc đang chờ xử lý. */
@Composable
private fun AdminCountBadge(count: Int, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 16.dp, minHeight = 16.dp)
            .clip(RoundedCornerShape(50))
            .background(AdminColors.Pink)
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = if (count > 99) "99+" else count.toString(),
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 12.sp
        )
    }
}

