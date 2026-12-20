package com.kgyms.app.ui.member

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kgyms.app.ui.member.profile.LocalProfilePalette
import com.kgyms.app.ui.member.profile.ProfilePalette

internal val MemberCardShape = RoundedCornerShape(22.dp)
internal val MemberCompactCardShape = RoundedCornerShape(18.dp)
internal val MemberFeatureInk = Color(0xFFF9FFFD)
internal val MemberDarkFeatureMuted = Color(0xFFFFF6EF)
internal val MemberFeatureMuted: Color
    @Composable get() = if (isMemberLightTheme()) Color(0xFFD6EAE6) else MemberDarkFeatureMuted
internal val MemberFeatureHighlight: Color
    @Composable get() = if (isMemberLightTheme()) Color(0xFFFFCD73) else Color(0xFFFFE09A)

internal data class MemberDesignColors(
    val palette: ProfilePalette,
    val onPrimary: Color,
    val neutralElevated: Color,
    val mediaMatte: Color,
    val success: FitnessTone,
    val activity: FitnessTone,
    val energy: FitnessTone,
)

// The Member palette is scoped separately from Admin.
private val lightFoundation = DashboardLightPalette.copy(
    background = Color(0xFFF8FBF8), card = Color.White, border = Color(0xFFDEEAE1),
    accent = Color(0xFF087846), tint = Color(0xFFE5F5E9),
    text = Color(0xFF112217), muted = Color(0xFF526659),
)
private val darkFoundation = ProfilePalette(
    background = Color(0xFF141414), card = Color(0xFF1E1E1E), border = Color(0xFF2E2E2E),
    accent = Color(0xFFE07A52), text = Color(0xFFF5F2EE), muted = Color(0xFFA39E97),
    tint = Color(0xFF33241D), danger = Color(0xFFFF7A8A), dangerBackground = Color(0xFF45202A),
    avatarStart = Color(0xFF33241D), avatarEnd = Color(0xFF262626),
)

internal fun nutritionFoundationPalette(dark: Boolean) = if (dark) darkFoundation else lightFoundation

private val lightDesign = MemberDesignColors(
    palette = lightFoundation.copy(
        background = Color(0xFFF0F5F3), border = Color(0xFFD2E0D9),
        avatarStart = Color(0xFFCDEBD7), avatarEnd = Color(0xFFF1F9F3),
    ),
    onPrimary = Color.White,
    neutralElevated = Color(0xFFE4EEE9),
    mediaMatte = Color(0xFFE5EBE7),
    success = FitnessTone(Color(0xFF25855E), Color(0xFFDEF3E6), Color(0xFF11603E)),
    activity = FitnessTone(Color(0xFF127382), Color(0xFFE1F2F4), Color(0xFF125B68)),
    energy = FitnessTone(Color(0xFFAE5B13), Color(0xFFFFF0D6), Color(0xFF814009)),
)

private val darkDesign = MemberDesignColors(
    palette = darkFoundation,
    onPrimary = Color(0xFF1A0A03),
    neutralElevated = Color(0xFF2A2A2A),
    mediaMatte = Color(0xFF242424),
    success = FitnessTone(Color(0xFF71E1A6), Color(0xFF1D4232), Color(0xFFA1EAC1)),
    activity = FitnessTone(Color(0xFF79D6DF), Color(0xFF1D3D43), Color(0xFFA2E9F0)),
    energy = FitnessTone(Color(0xFFFFC878), Color(0xFF4B3420), Color(0xFFFFD79C)),
)

internal fun memberDesignColors(dark: Boolean) = if (dark) darkDesign else lightDesign

internal fun memberDesignColorScheme(dark: Boolean): ColorScheme {
    val design = memberDesignColors(dark)
    val p = design.palette
    val activity = design.activity
    val success = design.success
    return memberColorScheme(dark).copy(
        primary = p.accent, onPrimary = design.onPrimary,
        primaryContainer = p.tint, onPrimaryContainer = p.accent,
        primaryFixed = lightDesign.palette.tint, primaryFixedDim = lightDesign.palette.avatarStart,
        onPrimaryFixed = lightDesign.palette.text, onPrimaryFixedVariant = lightDesign.palette.accent,
        secondary = activity.fill, onSecondary = design.onPrimary,
        secondaryContainer = activity.surface, onSecondaryContainer = activity.ink,
        secondaryFixed = lightDesign.activity.surface, secondaryFixedDim = lightDesign.activity.surface,
        onSecondaryFixed = lightDesign.palette.text, onSecondaryFixedVariant = lightDesign.activity.ink,
        tertiary = success.fill, onTertiary = design.onPrimary,
        tertiaryContainer = success.surface, onTertiaryContainer = success.ink,
        tertiaryFixed = lightDesign.success.surface, tertiaryFixedDim = lightDesign.success.surface,
        onTertiaryFixed = lightDesign.palette.text, onTertiaryFixedVariant = lightDesign.success.ink,
        background = p.background, onBackground = p.text,
        surface = p.card, onSurface = p.text,
        surfaceVariant = design.neutralElevated, onSurfaceVariant = p.muted,
        surfaceDim = p.background, surfaceBright = design.neutralElevated,
        surfaceContainerLowest = p.background,
        surfaceContainerLow = p.card, surfaceContainer = p.card,
        surfaceContainerHigh = design.neutralElevated, surfaceContainerHighest = design.neutralElevated,
        outline = p.muted, outlineVariant = p.border, surfaceTint = Color.Transparent,
        inverseSurface = p.text, inverseOnSurface = p.background,
        // Preserve the light snackbar action independently of the dark accent.
        inversePrimary = if (dark) Color(0xFF98401E) else Color(0xFF82E7AA),
        error = p.danger, errorContainer = p.dangerBackground,
    )
}

internal val LocalMemberDesign = staticCompositionLocalOf<MemberDesignColors?> { null }

@Composable
internal fun memberDesign(): MemberDesignColors = LocalMemberDesign.current
    ?: memberDesignColors(LocalProfilePalette.current.background.luminance() < .5f)

@Composable
internal fun MemberIconTile(icon: Int, tone: FitnessTone, size: Dp = 42.dp) {
    Box(Modifier.size(size).background(tone.surface, RoundedCornerShape(13.dp)), contentAlignment = Alignment.Center) {
        Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(size * .57f), tint = tone.ink)
    }
}

/** Saturated feature surface for key Member summaries. */
@Composable
internal fun MemberFeatureCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val gradient = memberBrandColors()
    Surface(modifier.fillMaxWidth(), shape = MemberCardShape, color = gradient.first(),
        contentColor = MemberFeatureInk, shadowElevation = 3.dp) {
        Box {
            Canvas(Modifier.matchParentSize().background(Brush.linearGradient(gradient))) {
                val center = Offset(size.width * .97f, size.height * .18f)
                val step = size.width * .105f
                for (ring in 1..3) {
                    drawCircle(MemberFeatureInk.copy(alpha = .13f), ring * step, center, style = Stroke(1.2.dp.toPx()))
                }
            }
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
        }
    }
}

@Composable
internal fun MemberDesignAppearance(
    dark: Boolean = LocalMemberPreferences.current?.dark ?: (LocalProfilePalette.current.background.luminance() < .5f),
    content: @Composable () -> Unit,
) {
    val design = memberDesignColors(dark)
    if (LocalMemberDesign.current === design) {
        content()
    } else {
        val scheme = remember(dark) { memberDesignColorScheme(dark) }
        CompositionLocalProvider(
            LocalMemberDesign provides design,
            LocalMemberVisualTheme provides true,
            LocalProfilePalette provides design.palette,
            LocalContentColor provides design.palette.text,
        ) {
            MaterialTheme(colorScheme = scheme) { MemberPressEffect(content) }
        }
    }
}

/** Màu gói PT trong giao diện xanh lá của Member; null ngoài Member (Admin giữ màu gốc). */
@Composable
internal fun memberPtColor(): Color? = LocalMemberDesign.current?.activity?.fill

@Composable
internal fun memberPtBrush(): Brush? = LocalMemberDesign.current?.let {
    Brush.horizontalGradient(if (isMemberLightTheme()) listOf(it.activity.ink, it.activity.fill) else listOf(Color(0xFF1C6672), Color(0xFF123F4A)))
}

/** Dải màu thương hiệu đã dùng trong giao diện Member. */
internal val MemberDarkFeatureGradient = listOf(Color(0xFFB4532F), Color(0xFF913D24))

@Composable
internal fun memberBrandColors(): List<Color> =
    if (isMemberLightTheme()) listOf(Color(0xFF104D48), Color(0xFF09615A), Color(0xFF154849))
    else MemberDarkFeatureGradient

@Composable
internal fun memberBrandBrush(): Brush = Brush.linearGradient(memberBrandColors())
