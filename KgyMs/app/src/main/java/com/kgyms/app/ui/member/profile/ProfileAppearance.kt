package com.kgyms.app.ui.member.profile

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.kgyms.app.ui.member.LegacyDashboardDarkPalette
import com.kgyms.app.ui.member.LegacyDashboardLightPalette
import com.kgyms.app.ui.member.MemberDashboardAppearance
import com.kgyms.app.ui.member.LegacyDashboardAppearance

internal data class ProfilePalette(
    val background: Color, val card: Color, val border: Color,
    val accent: Color, val text: Color, val muted: Color,
    val tint: Color, val danger: Color, val dangerBackground: Color,
    val avatarStart: Color, val avatarEnd: Color,
)

internal val DarkProfilePalette = LegacyDashboardDarkPalette
internal val LightProfilePalette = LegacyDashboardLightPalette
internal val LocalProfilePalette = staticCompositionLocalOf { DarkProfilePalette }
internal val LocalProfileLanguage = staticCompositionLocalOf { "vi" }

/** Appearance retained for Admin callers of the shared profile components. */
@Composable
internal fun ProfileAppearance(dark: Boolean, language: String, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalProfileLanguage provides language) {
        LegacyDashboardAppearance(dark, content)
    }
}


@Composable
internal fun MemberShellAppearance(dark: Boolean, language: String, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalProfileLanguage provides language) {
        MemberDashboardAppearance(dark, content)
    }
}

@Composable
internal fun profileText(vi: String, en: String): String =
    if (LocalProfileLanguage.current == "vi") vi else en
