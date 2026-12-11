package com.kgyms.app.ui.member

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.kgyms.app.ui.member.profile.LocalProfilePalette
import com.kgyms.app.ui.member.profile.ProfilePalette

internal data class FitnessTone(val fill: Color, val surface: Color, val ink: Color)

internal data class FitnessColors(
    val accent: FitnessTone,
    val mint: FitnessTone,
    val sky: FitnessTone,
    val peach: FitnessTone,
)

private val lightFitness = FitnessColors(
    accent = FitnessTone(Color(0xFF7659F5), Color(0xFFF0EDFF), Color(0xFF6046D4)),
    mint = FitnessTone(Color(0xFF31C9A1), Color(0xFFDDF8EE), Color(0xFF176551)),
    sky = FitnessTone(Color(0xFF38BDF8), Color(0xFFE0F4FF), Color(0xFF155D7C)),
    peach = FitnessTone(Color(0xFFFFAD91), Color(0xFFFFECE5), Color(0xFF873F2B)),
)

private val darkFitness = FitnessColors(
    accent = FitnessTone(Color(0xFFCDAC92), Color(0xFF2C2C2C), Color(0xFFE2C2A9)),
    mint = FitnessTone(Color(0xFF5EE4BC), Color(0xFF22453F), Color(0xFF9DF5DB)),
    sky = FitnessTone(Color(0xFF67D4FF), Color(0xFF233F55), Color(0xFFB0E9FF)),
    peach = FitnessTone(Color(0xFFFFB49D), Color(0xFF513630), Color(0xFFFFD1C4)),
)

internal val LocalFitnessColors = staticCompositionLocalOf<FitnessColors?> { null }
internal val LocalMemberVisualTheme = staticCompositionLocalOf { false }

@Composable
internal fun fitnessColors(): FitnessColors = LocalFitnessColors.current
    ?: if (LocalProfilePalette.current.background.luminance() < .5f) darkFitness else lightFitness

@Composable
internal fun fitnessGridColumns(): Int =
    if (LocalConfiguration.current.screenWidthDp >= 360 && LocalDensity.current.fontScale <= 1.25f) 2 else 1

/** Nutrition keeps its semantic food and macro colors within the Member theme. */
@Composable
internal fun MemberFitnessAppearance(content: @Composable () -> Unit) {
    val dark = LocalMemberPreferences.current?.dark ?: (LocalProfilePalette.current.background.luminance() < .5f)
    MemberDashboardAppearance(dark) {
        CompositionLocalProvider(LocalFitnessColors provides if (dark) darkFitness else lightFitness, content = content)
    }
}

internal val MemberDarkSuccess = Color(0xFF41D9A2)
private val memberDarkElevated = Color(0xFF2C2C2C)

private val serviceDarkPalette = ProfilePalette(
    background = Color(0xFF191B26), card = Color(0xFF232635), border = Color(0xFF3C3E52),
    accent = Color(0xFFAB98FF), text = Color(0xFFF5F5FA), muted = Color(0xFFB0B3C7),
    tint = Color(0xFF332D48), danger = Color(0xFFFFB4AB), dangerBackground = Color(0xFF482925),
    avatarStart = Color(0xFF423661), avatarEnd = Color(0xFF282438),
)
internal val DashboardDarkPalette = ProfilePalette(
    background = Color(0xFF141414), card = Color(0xFF222222), border = Color(0xFF383838),
    accent = Color(0xFFFF914D), text = Color(0xFFFAFAFA), muted = Color(0xFFAFAFAF),
    tint = Color(0xFF3D2B20), danger = serviceDarkPalette.danger, dangerBackground = serviceDarkPalette.dangerBackground,
    avatarStart = memberDarkElevated, avatarEnd = Color(0xFF222222),
)

internal val DashboardLightPalette = ProfilePalette(
    background = Color(0xFFFAFAFD), card = Color.White, border = Color(0xFFEAE8F3),
    accent = Color(0xFF6046D4), text = Color(0xFF202334), muted = Color(0xFF656981),
    tint = Color(0xFFF0EDFF), danger = Color(0xFFB32645), dangerBackground = Color(0xFFFFE4EA),
    avatarStart = Color(0xFFE4DAFF), avatarEnd = Color(0xFFF0EDFF),
)

internal fun memberColorScheme(dark: Boolean): ColorScheme {
    if (!dark) return lavenderMemberColorScheme(dark = false)
    val p = DashboardDarkPalette
    return darkColorScheme(
        primary = p.accent, onPrimary = p.background, primaryContainer = p.tint, onPrimaryContainer = p.accent,
        secondary = p.accent, onSecondary = p.background, secondaryContainer = p.tint, onSecondaryContainer = p.accent,
        tertiary = MemberDarkSuccess, onTertiary = Color(0xFF112C27),
        tertiaryContainer = darkFitness.mint.surface, onTertiaryContainer = darkFitness.mint.ink,
        primaryFixed = p.accent, primaryFixedDim = p.accent, onPrimaryFixed = p.background, onPrimaryFixedVariant = p.background,
        secondaryFixed = p.accent, secondaryFixedDim = p.accent, onSecondaryFixed = p.background, onSecondaryFixedVariant = p.background,
        tertiaryFixed = MemberDarkSuccess, tertiaryFixedDim = MemberDarkSuccess,
        onTertiaryFixed = p.background, onTertiaryFixedVariant = p.background,
        background = p.background, onBackground = p.text,
        surface = p.card, onSurface = p.text, surfaceVariant = memberDarkElevated, onSurfaceVariant = p.muted,
        surfaceDim = p.background, surfaceBright = memberDarkElevated, surfaceTint = Color.Transparent,
        surfaceContainerLowest = p.background, surfaceContainerLow = p.card, surfaceContainer = p.card,
        surfaceContainerHigh = memberDarkElevated, surfaceContainerHighest = memberDarkElevated,
        outline = p.muted, outlineVariant = p.border,
        inverseSurface = memberDarkElevated, inverseOnSurface = p.text, inversePrimary = p.accent,
        error = p.danger, errorContainer = p.dangerBackground,
    )
}

private fun lavenderMemberColorScheme(dark: Boolean): ColorScheme {
    val p = if (dark) serviceDarkPalette else DashboardLightPalette
    val tones = if (dark) darkFitness else lightFitness
    val base = if (dark) darkColorScheme() else lightColorScheme()
    val onPrimary = if (dark) Color(0xFF201634) else Color.White
    return base.copy(
        primary = if (dark) p.accent else tones.accent.fill, onPrimary = onPrimary,
        primaryContainer = p.tint, onPrimaryContainer = p.accent,
        secondary = p.accent, onSecondary = onPrimary, secondaryContainer = p.tint, onSecondaryContainer = p.text,
        tertiary = tones.mint.fill, onTertiary = Color(0xFF112C27),
        tertiaryContainer = tones.mint.surface, onTertiaryContainer = tones.mint.ink,
        background = p.background, onBackground = p.text,
        surface = p.card, onSurface = p.text, surfaceVariant = p.tint, onSurfaceVariant = p.muted,
        surfaceTint = p.accent, surfaceContainerLowest = p.background,
        surfaceContainerLow = p.card, surfaceContainer = p.card, surfaceContainerHigh = p.card,
        surfaceContainerHighest = p.tint, outline = p.border, outlineVariant = p.border,
        inverseSurface = p.text, inverseOnSurface = p.background,
        inversePrimary = if (dark) DashboardLightPalette.accent else serviceDarkPalette.accent,
        error = p.danger, errorContainer = p.dangerBackground,
    )
}

@Composable
internal fun memberElevatedSurface(default: Color): Color =
    LocalMemberDesign.current?.neutralElevated
        ?: if (LocalProfilePalette.current === DashboardDarkPalette) memberDarkElevated else default

/** Keep the existing appearance of service screens hosted inside the Member shell. */
@Composable
internal fun PreserveMemberServiceAppearance(content: @Composable () -> Unit) {
    val inheritedPalette = LocalProfilePalette.current
    val inMemberDesign = LocalMemberDesign.current != null
    val useServicePalette = inheritedPalette === DashboardDarkPalette || inMemberDesign
    if (useServicePalette) {
        val dark = inheritedPalette.background.luminance() < .5f
        val palette = if (dark) serviceDarkPalette else DashboardLightPalette
        val scheme = remember(dark) { lavenderMemberColorScheme(dark) }
        CompositionLocalProvider(
            LocalMemberDesign provides null,
            LocalProfilePalette provides palette,
            LocalContentColor provides palette.text,
        ) {
            MaterialTheme(colorScheme = scheme, content = content)
        }
    } else {
        content()
    }
}

@Composable
/** Previous Member presentation for shared consumers and screens outside the Member design scope. */
internal fun MemberDashboardAppearance(
    dark: Boolean = LocalMemberPreferences.current?.dark ?: (LocalProfilePalette.current.background.luminance() < 0.5f),
    content: @Composable () -> Unit,
) {
    val p = if (dark) DashboardDarkPalette else DashboardLightPalette
    val colors = remember(dark) { memberColorScheme(dark) }
    CompositionLocalProvider(LocalMemberDesign provides null, LocalMemberVisualTheme provides true,
        LocalProfilePalette provides p, LocalContentColor provides p.text) {
        MaterialTheme(colorScheme = colors, content = content)
    }
}

// Shared profile widgets still use this appearance in Admin.
internal val LegacyDashboardDarkPalette = ProfilePalette(
    background = Color(0xFF0E131B), card = Color(0xFF181F2A), border = Color(0xFF2B3443),
    accent = Color(0xFFBEACF5), text = Color(0xFFF2F4F8), muted = Color(0xFFADB7C8),
    tint = Color(0xFF302942), danger = Color(0xFFFFB4AB), dangerBackground = Color(0xFF482925),
    avatarStart = Color(0xFF353047), avatarEnd = Color(0xFF24383F),
)
internal val LegacyDashboardLightPalette = ProfilePalette(
    background = Color(0xFFFFF9FC), card = Color.White, border = Color(0xFFF0DCE6),
    accent = Color(0xFFC72D72), text = Color(0xFF271E25), muted = Color(0xFF786571),
    tint = Color(0xFFFCE2EE), danger = Color(0xFFB32645), dangerBackground = Color(0xFFFFE4EA),
    avatarStart = Color(0xFFFFDCEB), avatarEnd = Color(0xFFFFF0F6),
)

@Composable
internal fun LegacyDashboardAppearance(
    dark: Boolean = LocalMemberPreferences.current?.dark ?: (LocalProfilePalette.current.background.luminance() < 0.5f),
    content: @Composable () -> Unit,
) {
    val p = if (dark) LegacyDashboardDarkPalette else LegacyDashboardLightPalette
    val colors = remember(dark) {
        if (dark) darkColorScheme(
            primary = p.accent, onPrimary = Color(0xFF201536), primaryContainer = p.tint, onPrimaryContainer = p.accent,
            secondary = Color(0xFF93CDD1), onSecondary = Color(0xFF103539),
            secondaryContainer = Color(0xFF213A41), onSecondaryContainer = Color(0xFFB8E7E9),
            tertiary = Color(0xFFB8D7A8), onTertiary = Color(0xFF203719),
            tertiaryContainer = Color(0xFF2C3B2B), onTertiaryContainer = Color(0xFFCCE8C0),
            background = p.background, onBackground = p.text, surface = p.card, onSurface = p.text,
            surfaceVariant = p.tint, onSurfaceVariant = p.muted, outline = p.border,
            error = p.danger, errorContainer = p.dangerBackground,
        ) else lightColorScheme(
            primary = p.accent, onPrimary = Color.White, primaryContainer = p.tint, onPrimaryContainer = p.accent,
            secondary = Color(0xFF9C3D68), onSecondary = Color.White,
            secondaryContainer = Color(0xFFFFE8F2), onSecondaryContainer = Color(0xFF7A2A4F),
            tertiary = Color(0xFF486A37), onTertiary = Color.White,
            tertiaryContainer = Color(0xFFE8F0E0), onTertiaryContainer = Color(0xFF3C5E2C),
            background = p.background, onBackground = p.text, surface = p.card, onSurface = p.text,
            surfaceVariant = p.tint, onSurfaceVariant = p.muted, outline = p.border,
            error = p.danger, errorContainer = p.dangerBackground,
        )
    }
    val inherited = MaterialTheme.typography
    val typography = remember(inherited) {
        inherited.copy(
            headlineSmall = TextStyle(fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.SemiBold),
            titleLarge = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold),
            titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 23.sp, fontWeight = FontWeight.SemiBold),
            titleSmall = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium),
            bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 21.sp),
            bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 18.sp),
            labelLarge = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold),
            labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
            labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 15.sp, fontWeight = FontWeight.Medium),
        )
    }
    CompositionLocalProvider(LocalProfilePalette provides p) {
        MaterialTheme(colorScheme = colors, typography = typography, content = content)
    }
}
