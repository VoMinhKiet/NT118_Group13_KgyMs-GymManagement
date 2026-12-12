package com.kgyms.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.material3.lightColorScheme
import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val AppColorScheme = darkColorScheme(
    primary = PrimaryPurple,
    background = BackgroundDark,
    surface = SurfaceDark,
    onPrimary = Color(0xFF1A0A03),
    onBackground = TextWhite,
    onSurface = TextWhite,
    error = ErrorRed
)

private val AppLightColorScheme = lightColorScheme(
    primary = Color(0xFFC72D72),
    onPrimary = Color.White,
    background = Color(0xFFFFF9FC),
    onBackground = Color(0xFF271E25),
    surface = Color.White,
    onSurface = Color(0xFF271E25),
    surfaceVariant = Color(0xFFFCE2EE),
    onSurfaceVariant = Color(0xFF786571),
    outline = Color(0xFFF0DCE6),
    error = Color(0xFFB32645)
)

/** Đổi giao diện từ bất kỳ màn nào; null trong preview/test không gắn ở gốc. */
val LocalSetDarkTheme = staticCompositionLocalOf<((Boolean) -> Unit)?> { null }

@Composable
fun KgyMsTheme(
    dark: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val scheme = if (dark) AppColorScheme else AppLightColorScheme
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = scheme.background.toArgb()
            window.navigationBarColor = scheme.background.toArgb()
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !dark
            controller.isAppearanceLightNavigationBars = !dark
        }
    }

    MaterialTheme(
        colorScheme = scheme,
        typography = Typography,
        content = content
    )
}
