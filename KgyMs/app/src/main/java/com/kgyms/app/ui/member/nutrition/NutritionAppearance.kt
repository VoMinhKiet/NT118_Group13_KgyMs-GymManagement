package com.kgyms.app.ui.member.nutrition

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.kgyms.app.ui.member.DashboardDarkPalette
import com.kgyms.app.ui.member.DashboardLightPalette
import com.kgyms.app.ui.member.LocalMemberDesign
import com.kgyms.app.ui.member.isMemberLightTheme
import com.kgyms.app.ui.member.memberColorScheme
import com.kgyms.app.ui.member.memberDesignColors
import com.kgyms.app.ui.member.nutritionFoundationPalette
import com.kgyms.app.ui.member.profile.LocalProfilePalette

internal val NutritionGold = Color(0xFFFFC33F)
internal val NutritionOrange = Color(0xFFFF7B29)

@Composable
internal fun NutritionAppearance(content: @Composable () -> Unit) {
    val old = LocalProfilePalette.current
    val dark = old.background.luminance() < .5f
    val inMemberDesign = LocalMemberDesign.current != null
    val design = memberDesignColors(dark)
    val inherited = if (inMemberDesign) {
        if (dark) DashboardDarkPalette else DashboardLightPalette
    } else old
    val palette = nutritionFoundationPalette(dark).copy(
        danger = inherited.danger, dangerBackground = inherited.dangerBackground,
        avatarStart = inherited.avatarStart, avatarEnd = inherited.avatarEnd,
    )
    // Preserve roles Nutrition inherited before the Member palette changed.
    val base = if (inMemberDesign) remember(dark) { memberColorScheme(dark) } else MaterialTheme.colorScheme
    val scheme = base.copy(
        primary = palette.accent, onPrimary = design.onPrimary,
        primaryContainer = palette.tint, onPrimaryContainer = palette.text,
        secondary = palette.accent, onSecondary = design.onPrimary,
        secondaryContainer = palette.tint, onSecondaryContainer = palette.text,
        background = palette.background, onBackground = palette.text,
        surface = palette.card, onSurface = palette.text,
        surfaceVariant = palette.tint, onSurfaceVariant = palette.muted,
        surfaceContainerLow = palette.card, surfaceContainer = palette.card,
        surfaceContainerHigh = palette.tint, surfaceContainerHighest = palette.tint,
        outline = palette.accent, outlineVariant = palette.border, surfaceTint = Color.Transparent,
    )
    CompositionLocalProvider(LocalMemberDesign provides null, LocalProfilePalette provides palette,
        LocalContentColor provides palette.text) {
        MaterialTheme(colorScheme = scheme) { com.kgyms.app.ui.member.MemberPressEffect(content) }
    }
}

@Composable
internal fun NutritionSearchField(query: String?, onChange: (String) -> Unit, onOpen: () -> Unit) {
    val p = LocalProfilePalette.current
    val prompt = com.kgyms.app.ui.member.profile.profileText("Tìm thực phẩm, món ăn…", "Find foods and dishes…")
    if (query == null) {
        Surface(onClick = onOpen, shape = CircleShape, color = p.card,
            border = androidx.compose.foundation.BorderStroke(1.dp, p.border),
            modifier = Modifier.fillMaxWidth().testTag("nutrition_open_library")) {
            Row(Modifier.heightIn(min = 52.dp).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Default.Search, null, tint = p.accent)
                Text(prompt, color = p.muted, style = MaterialTheme.typography.bodyMedium)
            }
        }
    } else {
        OutlinedTextField(query, onChange, Modifier.fillMaxWidth().testTag("nutrition_food_search"),
            singleLine = true, shape = CircleShape, placeholder = { Text(prompt) },
            leadingIcon = { Icon(Icons.Default.Search, null, tint = p.accent) },
            colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = p.card, focusedContainerColor = p.card,
                unfocusedBorderColor = p.border))
    }
}

@Composable
internal fun BotanicalPattern(modifier: Modifier = Modifier, strong: Boolean = true) {
    val color = if (!isMemberLightTheme()) Color(0xFFFFB38F)
        else if (strong) Color(0xFF96E68F) else Color(0xFF8EDDA2)
    Canvas(modifier) {
        val leaves = listOf(Triple(.62f, .14f, -58f), Triple(.73f, .04f, 40f),
            Triple(.89f, .25f, -35f), Triple(.98f, .41f, 35f), Triple(.87f, .70f, -50f),
            Triple(.77f, .94f, 32f), Triple(.99f, .96f, -30f), Triple(.43f, .34f, -32f))
        leaves.forEachIndexed { i, (x, y, angle) ->
            val center = Offset(x * size.width, y * size.height)
            val scale = if (i % 3 == 0) 1.2f else .78f
            val leaf = Size(size.width * .23f * scale, size.height * .10f * scale)
            rotate(angle, center) {
                drawOval(color.copy(alpha = if (strong) .14f else .19f),
                    center - Offset(leaf.width / 2, leaf.height / 2), leaf)
                drawLine(color.copy(alpha = .17f), center - Offset(leaf.width * .29f, 0f),
                    center + Offset(leaf.width * .29f, 0f), 1.dp.toPx())
            }
        }
    }
}
