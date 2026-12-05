package com.kgyms.app.ui.admin.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Icon vector nét mảnh (1.8) theo phong cách Material Outlined, dùng chung cho Admin.
 * Tự vẽ để không phải thêm thư viện icon; màu do Icon(tint = ...) quyết định.
 */
object AdminIcons {

    val ChevronRight: ImageVector by lazy {
        stroke("chevron_right") { moveTo(9f, 6f); lineTo(15f, 12f); lineTo(9f, 18f) }
    }

    val ChevronLeft: ImageVector by lazy {
        stroke("chevron_left") { moveTo(15f, 6f); lineTo(9f, 12f); lineTo(15f, 18f) }
    }

    val Person: ImageVector by lazy {
        stroke("person") {
            moveTo(8f, 8f); curveTo(8f, 2.7f, 16f, 2.7f, 16f, 8f)
            curveTo(16f, 13.3f, 8f, 13.3f, 8f, 8f); close()
            moveTo(4f, 21f); curveTo(4f, 14.5f, 20f, 14.5f, 20f, 21f)
        }
    }

    val DarkMode: ImageVector by lazy {
        stroke("dark_mode") {
            moveTo(20f, 14.5f)
            curveTo(16f, 16f, 10.5f, 13.5f, 9.5f, 8.5f)
            curveTo(9f, 6.5f, 9.3f, 4.8f, 10f, 3.5f)
            curveTo(5.5f, 4.5f, 2.8f, 9f, 3.8f, 13.5f)
            curveTo(4.8f, 18f, 9.5f, 21f, 14f, 20f)
            curveTo(16.6f, 19.4f, 18.8f, 17.3f, 20f, 14.5f)
            close()
        }
    }

    val LightMode: ImageVector by lazy {
        stroke("light_mode") {
            moveTo(8f, 12f); curveTo(8f, 6.7f, 16f, 6.7f, 16f, 12f)
            curveTo(16f, 17.3f, 8f, 17.3f, 8f, 12f); close()
            moveTo(12f, 2f); lineTo(12f, 4f)
            moveTo(12f, 20f); lineTo(12f, 22f)
            moveTo(2f, 12f); lineTo(4f, 12f)
            moveTo(20f, 12f); lineTo(22f, 12f)
            moveTo(4.9f, 4.9f); lineTo(6.3f, 6.3f)
            moveTo(17.7f, 17.7f); lineTo(19.1f, 19.1f)
            moveTo(4.9f, 19.1f); lineTo(6.3f, 17.7f)
            moveTo(17.7f, 6.3f); lineTo(19.1f, 4.9f)
        }
    }

    val Logout: ImageVector by lazy {
        stroke("logout") {
            moveTo(10f, 4f); lineTo(5f, 4f); lineTo(5f, 20f); lineTo(10f, 20f)
            moveTo(10f, 12f); lineTo(20f, 12f)
            moveTo(16f, 8f); lineTo(20f, 12f); lineTo(16f, 16f)
        }
    }

    val Plus: ImageVector by lazy {
        stroke("plus") { moveTo(12f, 5f); lineTo(12f, 19f); moveTo(5f, 12f); lineTo(19f, 12f) }
    }

    val Alert: ImageVector by lazy {
        stroke("alert") { moveTo(12f, 4f); lineTo(21f, 20f); lineTo(3f, 20f); close(); moveTo(12f, 10f); lineTo(12f, 14f); moveTo(12f, 17f); lineTo(12f, 17.2f) }
    }

    val Badge: ImageVector by lazy {
        stroke("badge") { moveTo(4f, 6f); lineTo(20f, 6f); lineTo(20f, 20f); lineTo(4f, 20f); close(); moveTo(9f, 3f); lineTo(15f, 3f); lineTo(15f, 8f); lineTo(9f, 8f); close(); moveTo(8f, 15f); lineTo(16f, 15f) }
    }

    val Dumbbell: ImageVector by lazy {
        stroke("dumbbell") { moveTo(7f, 12f); lineTo(17f, 12f); moveTo(7f, 7f); lineTo(7f, 17f); moveTo(17f, 7f); lineTo(17f, 17f); moveTo(4f, 9f); lineTo(4f, 15f); moveTo(20f, 9f); lineTo(20f, 15f) }
    }

    val Card: ImageVector by lazy {
        stroke("card") { moveTo(3f, 6f); lineTo(21f, 6f); lineTo(21f, 18f); lineTo(3f, 18f); close(); moveTo(3f, 10f); lineTo(21f, 10f); moveTo(7f, 14.5f); lineTo(11f, 14.5f) }
    }

    val Receipt: ImageVector by lazy {
        stroke("receipt") { moveTo(6f, 3f); lineTo(18f, 3f); lineTo(18f, 21f); lineTo(15f, 19f); lineTo(12f, 21f); lineTo(9f, 19f); lineTo(6f, 21f); close(); moveTo(9f, 8f); lineTo(15f, 8f); moveTo(9f, 12f); lineTo(15f, 12f) }
    }

    val Chat: ImageVector by lazy {
        stroke("chat") { moveTo(4f, 5f); lineTo(20f, 5f); lineTo(20f, 16f); lineTo(10f, 16f); lineTo(5f, 20f); lineTo(5f, 16f); lineTo(4f, 16f); close(); moveTo(8f, 10.5f); lineTo(16f, 10.5f) }
    }

    val Bell: ImageVector by lazy {
        stroke("bell") { moveTo(6f, 17f); lineTo(6f, 10f); curveTo(6f, 2f, 18f, 2f, 18f, 10f); lineTo(18f, 17f); moveTo(4f, 17f); lineTo(20f, 17f); moveTo(10f, 20.5f); lineTo(14f, 20.5f) }
    }

    val Clock: ImageVector by lazy {
        stroke("clock") { moveTo(3f, 12f); curveTo(3f, 0f, 21f, 0f, 21f, 12f); curveTo(21f, 24f, 3f, 24f, 3f, 12f); close(); moveTo(12f, 7f); lineTo(12f, 12f); lineTo(16f, 14f) }
    }

    val Play: ImageVector by lazy {
        stroke("play") { moveTo(4f, 5f); lineTo(20f, 5f); lineTo(20f, 19f); lineTo(4f, 19f); close(); moveTo(10f, 9f); lineTo(15f, 12f); lineTo(10f, 15f); close() }
    }

    val Calendar: ImageVector by lazy {
        stroke("calendar") { moveTo(4f, 6f); lineTo(20f, 6f); lineTo(20f, 20f); lineTo(4f, 20f); close(); moveTo(4f, 10f); lineTo(20f, 10f); moveTo(8f, 3f); lineTo(8f, 7f); moveTo(16f, 3f); lineTo(16f, 7f) }
    }

    /** Ba chấm dọc: mở menu thao tác. */
    val More: ImageVector by lazy {
        stroke("more") {
            moveTo(12f, 5f); lineTo(12f, 5.2f)
            moveTo(12f, 12f); lineTo(12f, 12.2f)
            moveTo(12f, 19f); lineTo(12f, 19.2f)
        }
    }

    /** Khay rỗng: dùng cho màn trống. */
    val Inbox: ImageVector by lazy {
        stroke("inbox") {
            moveTo(4f, 13f); lineTo(6.5f, 5f); lineTo(17.5f, 5f); lineTo(20f, 13f)
            lineTo(20f, 19f); lineTo(4f, 19f); close()
            moveTo(4f, 13f); lineTo(9f, 13f); lineTo(10f, 15.5f); lineTo(14f, 15.5f); lineTo(15f, 13f); lineTo(20f, 13f)
        }
    }

    val Check: ImageVector by lazy {
        stroke("check") { moveTo(5f, 12.5f); lineTo(10f, 17.5f); lineTo(19f, 7f) }
    }

    val Search: ImageVector by lazy {
        stroke("search") {
            moveTo(4f, 10.5f); curveTo(4f, 2f, 17f, 2f, 17f, 10.5f)
            curveTo(17f, 19f, 4f, 19f, 4f, 10.5f); close()
            moveTo(15.2f, 15.2f); lineTo(20f, 20f)
        }
    }

    val Close: ImageVector by lazy {
        stroke("close") { moveTo(6f, 6f); lineTo(18f, 18f); moveTo(18f, 6f); lineTo(6f, 18f) }
    }

    val ArrowUp: ImageVector by lazy {
        stroke("arrow_up") { moveTo(12f, 19f); lineTo(12f, 5f); moveTo(6f, 11f); lineTo(12f, 5f); lineTo(18f, 11f) }
    }

    private fun stroke(name: String, block: PathBuilder.() -> Unit): ImageVector =
        ImageVector.Builder(
            name = "admin_$name",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
                pathBuilder = block
            )
        }.build()
}
