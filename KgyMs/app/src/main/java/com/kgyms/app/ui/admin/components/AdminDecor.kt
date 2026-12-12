package com.kgyms.app.ui.admin.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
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
    val clip = Path().apply {
        addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(radius.toPx())))
    }
    clipPath(clip) {
        drawPath(stripesPath(size.width, size.height, from, strokePx + gap.toPx()), color.copy(alpha = alpha), style = Stroke(strokePx))
    }
}

/** Mọi vạch chéo gộp thành một Path để vẽ bằng một lệnh thay vì hàng chục lệnh drawLine. */
private fun stripesPath(width: Float, height: Float, from: Float, step: Float): Path {
    val path = Path()
    var x = width * from
    while (x < width + height) {
        path.moveTo(x, 0f)
        path.lineTo(x - height, height)
        x += step
    }
    return path
}

/** Như [drawAdminStripes] nhưng dựng clip và Path một lần cho mỗi kích thước (dùng cho nút bấm vẽ lại liên tục). */
private fun Modifier.cachedStripes(
    color: Color, alpha: Float, from: Float, stroke: Dp, gap: Dp, radius: Dp, overContent: Boolean,
): Modifier = drawWithCache {
    val strokePx = stroke.toPx()
    val clip = Path().apply {
        addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(radius.toPx())))
    }
    val stripes = stripesPath(size.width, size.height, from, strokePx + gap.toPx())
    val tint = color.copy(alpha = alpha)
    val style = Stroke(strokePx)
    onDrawWithContent {
        if (!overContent) drawStripes(clip, stripes, tint, style)
        drawContent()
        if (overContent) drawStripes(clip, stripes, tint, style)
    }
}

private fun DrawScope.drawStripes(clip: Path, stripes: Path, tint: Color, style: Stroke) {
    clipPath(clip) { drawPath(stripes, tint, style = style) }
}

/** Vạch chéo vẽ dưới nội dung (đặt sau background trong chuỗi modifier). */
internal fun Modifier.adminStripes(
    color: Color,
    alpha: Float = ADMIN_STRIPE_ALPHA,
    from: Float = 0.6f,
    stroke: Dp = 3.dp,
    gap: Dp = 7.dp,
    radius: Dp = 0.dp,
): Modifier = cachedStripes(color, alpha, from, stroke, gap, radius, overContent = false)

/** Vạch chéo vẽ đè lên trên (cho thành phần tự vẽ nền như Button, FAB, AdminCard). */
internal fun Modifier.adminStripesOverlay(
    color: Color,
    alpha: Float = ADMIN_STRIPE_ALPHA,
    from: Float = 0.6f,
    stroke: Dp = 3.dp,
    gap: Dp = 7.dp,
    radius: Dp = 18.dp,
): Modifier = cachedStripes(color, alpha, from, stroke, gap, radius, overContent = true)
