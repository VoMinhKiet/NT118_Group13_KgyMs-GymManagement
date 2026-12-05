package com.kgyms.app.ui.admin.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/*
 * Vân trang trí "vạch chéo mờ" dùng chung cho nút, thẻ thống kê và dòng nhật ký Admin,
 * cùng kiểu với thẻ đầu trang Tổng quan. Chỉ vẽ thêm, không đổi kích thước hay bố cục.
 */

/** Độ mờ chuẩn: rất mờ, không ảnh hưởng đọc chữ. */
internal const val ADMIN_STRIPE_ALPHA = 0.07f

/** Vẽ vạch chéo ở phần bên phải (bắt đầu từ [from] chiều rộng), cắt theo góc bo [radius]. */
internal fun DrawScope.drawAdminStripes(
    color: Color,
    alpha: Float = ADMIN_STRIPE_ALPHA,
    from: Float = 0.6f,
    stroke: Dp = 3.dp,
    gap: Dp = 7.dp,
    radius: Dp = 0.dp,
) {
    val strokePx = stroke.toPx()
    val step = strokePx + gap.toPx()
    val clip = Path().apply {
        addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(radius.toPx())))
    }
    clipPath(clip) {
        var x = size.width * from
        while (x < size.width + size.height) {
            drawLine(color.copy(alpha = alpha), Offset(x, 0f), Offset(x - size.height, size.height), strokeWidth = strokePx)
            x += step
        }
    }
}

/** Vạch chéo vẽ dưới nội dung (đặt sau background trong chuỗi modifier). */
internal fun Modifier.adminStripes(
    color: Color,
    alpha: Float = ADMIN_STRIPE_ALPHA,
    from: Float = 0.6f,
    stroke: Dp = 3.dp,
    gap: Dp = 7.dp,
    radius: Dp = 0.dp,
): Modifier = drawBehind { drawAdminStripes(color, alpha, from, stroke, gap, radius) }

/** Vạch chéo vẽ đè lên trên (cho thành phần tự vẽ nền như Button, FAB, AdminCard). */
internal fun Modifier.adminStripesOverlay(
    color: Color,
    alpha: Float = ADMIN_STRIPE_ALPHA,
    from: Float = 0.6f,
    stroke: Dp = 3.dp,
    gap: Dp = 7.dp,
    radius: Dp = 18.dp,
): Modifier = drawWithContent {
    drawContent()
    drawAdminStripes(color, alpha, from, stroke, gap, radius)
}
