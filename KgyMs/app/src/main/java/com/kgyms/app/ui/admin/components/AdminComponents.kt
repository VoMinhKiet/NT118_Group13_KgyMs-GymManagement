package com.kgyms.app.ui.admin.components

import androidx.compose.foundation.LocalIndication
import androidx.compose.runtime.SideEffect
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import com.kgyms.app.ui.member.LegacyDashboardLightPalette
import com.kgyms.app.ui.member.MemberPinkGradient
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Brush
import com.kgyms.app.ui.member.profile.LocalProfilePalette
import com.kgyms.app.ui.member.profile.ProfilePalette
import android.app.Activity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.kgyms.app.ui.member.profile.ProfileAppearance

/*
 * ================================================================
 * ADMIN COLORS
 * ================================================================
 *
 * Hệ thống màu dùng chung cho toàn bộ Admin UI.
 *
 * Giao diện tối: bảng màu riêng "than đen + cam đất nung" (AdminDarkPalette).
 * Giao diện sáng: giữ trắng hồng giống Member (AdminLightPalette = LegacyDashboardLightPalette).
 *
 * Các screen khác không cần biết đang là Dark hay Light.
 * Chúng chỉ cần sử dụng AdminColors.xxx
 */

object AdminColors {

    /*
     * ============================================================
     * THEME STATE
     * ============================================================
     */

    var isDarkTheme by mutableStateOf(true)
        private set

    /** Bảng màu đang chuyển dần khi đổi sáng/tối; null = đã chuyển xong. */
    internal var transitionPalette: ProfilePalette? by mutableStateOf(null)

    internal val palette: ProfilePalette
        get() = transitionPalette ?: if (isDarkTheme) AdminDarkPalette else AdminLightPalette

    private fun pick(dark: Color, light: Color): Color =
        if (isDarkTheme) dark else light


    /*
     * ============================================================
     * PUBLIC COLORS
     * ============================================================
     */

    /** Nền màn hình — giống nền Member. */
    val Background: Color get() = palette.background

    /** Nền thẻ (card) — giống card Member. */
    val Surface: Color get() = palette.card

    /** Nền phụ: ô icon, chip đang chọn — giống tint của Member. */
    val SurfaceLight: Color get() = palette.tint

    /** Màu nhấn chính — giống accent của Member. */
    val Primary: Color get() = palette.accent

    /** Màu chữ/icon đặt trên nền Primary. */
    val OnPrimary: Color get() = Color.White

    /** Biến thể sáng của Primary, dùng cho chữ trên nền Primary nhạt. */
    val PrimaryLight: Color get() = pick(Color(0xFFF2B49A), Color(0xFFA0235C))

    /** Màu đậm của dải chuyển màu thương hiệu ở giao diện tối (cam đất nung → nâu cam). */
    val PrimaryDeep: Color get() = pick(Color(0xFFB4532F), Color(0xFFA0235C))

    val Cyan: Color get() = pick(Color(0xFF7CC6D0), Color(0xFF286B73))

    val Green: Color get() = pick(Color(0xFF8BD49C), Color(0xFF3F7A3A))

    /** Màu cảnh báo/nguy hiểm — giống danger của Member. */
    val Pink: Color get() = palette.danger

    val Yellow: Color get() = pick(Color(0xFFF5C85C), Color(0xFF8A5A00))

    val TextPrimary: Color get() = palette.text

    val TextSecondary: Color get() = palette.muted

    val TextDark: Color get() = pick(Color(0xFF7A756F), Color(0xFF9C8893))

    val Border: Color get() = palette.border


    /*
     * ============================================================
     * CHANGE THEME
     * ============================================================
     */

    fun setDarkTheme() {
        isDarkTheme = true
    }

    fun setLightTheme() {
        isDarkTheme = false
    }

    fun toggleTheme() {
        isDarkTheme = !isDarkTheme
    }
}


/*
 * ================================================================
 * ADMIN APPEARANCE
 * ================================================================
 *
 * Bọc toàn bộ Admin bằng cùng MaterialTheme mà Member dùng, để
 * AlertDialog, DropdownMenu, Switch, TextField... có cùng màu sắc.
 * Đồng thời đổi màu icon status bar / navigation bar theo theme
 * giống cách Member đang làm.
 */

@Composable
fun AdminAppearance(content: @Composable () -> Unit) {
    val dark = AdminColors.isDarkTheme
    val window = (LocalContext.current as? Activity)?.window
    val view = LocalView.current

    DisposableEffect(window, view, dark) {
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val previousStatus = controller?.isAppearanceLightStatusBars
        val previousNavigation = controller?.isAppearanceLightNavigationBars
        controller?.isAppearanceLightStatusBars = !dark
        controller?.isAppearanceLightNavigationBars = !dark
        onDispose {
            if (previousStatus != null) controller?.isAppearanceLightStatusBars = previousStatus
            if (previousNavigation != null) controller?.isAppearanceLightNavigationBars = previousNavigation
        }
    }

    // Đổi sáng/tối: màu nền, thẻ, chữ chuyển dần ~0,3 giây thay vì đổi phắt.
    val target = if (dark) AdminDarkPalette else AdminLightPalette
    val animated = animatePalette(target)
    // Gán ngay trong lúc vẽ (không đợi SideEffect) để khung hình đầu sau khi đổi không nháy màu mới.
    val transition = animated.takeIf { it != target }
    if (AdminColors.transitionPalette != transition) AdminColors.transitionPalette = transition

    // Giữ typography của Member. Giao diện sáng dùng nguyên màu trắng hồng của Member;
    // giao diện tối thay bằng bảng màu riêng của Admin.
    ProfileAppearance(dark = dark, language = "vi") {
        // Nhấn vào bất cứ thứ gì trong Admin: quả tạ rơi đập vỡ nút thay cho ripple (AdminMuscleIndication).
        val muscleContent: @Composable () -> Unit = {
            CompositionLocalProvider(LocalIndication provides AdminMuscleIndication.Default, content = content)
        }
        if (!dark) muscleContent() else AdminDarkTheme(muscleContent)
    }
}

/** Từng màu của bảng màu chuyển dần sang [target]. */
@Composable
private fun animatePalette(target: ProfilePalette): ProfilePalette {
    @Composable
    fun anim(color: Color, label: String): Color =
        animateColorAsState(color, tween(300), label = "admin_theme_$label").value
    return ProfilePalette(
        background = anim(target.background, "bg"), card = anim(target.card, "card"), border = anim(target.border, "border"),
        accent = anim(target.accent, "accent"), text = anim(target.text, "text"), muted = anim(target.muted, "muted"),
        tint = anim(target.tint, "tint"), danger = anim(target.danger, "danger"),
        dangerBackground = anim(target.dangerBackground, "danger_bg"),
        avatarStart = anim(target.avatarStart, "avatar_start"), avatarEnd = anim(target.avatarEnd, "avatar_end"),
    )
}

/** Giao diện tối của Admin: bảng màu than đen + cam đất nung, giữ typography đang có. */
@Composable
private fun AdminDarkTheme(content: @Composable () -> Unit) {
    run {
        val p = AdminColors.palette
        val scheme = remember {
            darkColorScheme(
                primary = p.accent, onPrimary = Color(0xFF1A0A03), primaryContainer = p.tint, onPrimaryContainer = p.accent,
                secondary = Color(0xFF7CC6D0), onSecondary = Color(0xFF0B3237),
                secondaryContainer = Color(0xFF1F3336), onSecondaryContainer = Color(0xFFB5E4EA),
                background = p.background, onBackground = p.text, surface = p.card, onSurface = p.text,
                surfaceVariant = p.tint, onSurfaceVariant = p.muted, outline = p.border,
                error = p.danger, errorContainer = p.dangerBackground,
            )
        }
        CompositionLocalProvider(LocalProfilePalette provides p) {
            MaterialTheme(colorScheme = scheme, typography = MaterialTheme.typography, content = content)
        }
    }
}

/*
 * ================================================================
 * BẢNG MÀU ADMIN: tối = than đen + cam đất nung, sáng = trắng hồng (Member)
 * ================================================================
 */

internal val AdminDarkPalette = ProfilePalette(
    background = Color(0xFF141414), card = Color(0xFF1E1E1E), border = Color(0xFF2E2E2E),
    accent = Color(0xFFE07A52), text = Color(0xFFF5F2EE), muted = Color(0xFFA39E97),
    tint = Color(0xFF33241D), danger = Color(0xFFFF7A8A), dangerBackground = Color(0xFF45202A),
    avatarStart = Color(0xFF33241D), avatarEnd = Color(0xFF262626),
)

/** Giao diện sáng giữ nguyên trắng hồng như Member. */
internal val AdminLightPalette = LegacyDashboardLightPalette

/** Dải chuyển màu thương hiệu (nút chính, đầu trang Tổng quan): tối = cam đất nung, sáng = hồng như cũ. */
val AdminBrandBrush: Brush
    get() = if (AdminColors.isDarkTheme) Brush.linearGradient(listOf(AdminColors.Primary, AdminColors.PrimaryDeep))
    else Brush.horizontalGradient(MemberPinkGradient)


/*
 * ================================================================
 * SHAPES (giống Member)
 * ================================================================
 */

/** Thẻ lớn: giống ProfileCard của Member. */
val AdminCardShape = RoundedCornerShape(20.dp)

/** Dòng danh sách / nút: giống ProfileSettingRow, ProfilePrimaryButton. */
val AdminRowShape = RoundedCornerShape(18.dp)
