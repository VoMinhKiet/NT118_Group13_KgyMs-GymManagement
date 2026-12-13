package com.kgyms.app.ui.member

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import com.kgyms.app.ui.admin.components.AdminMuscleIndication
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonColors
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import com.kgyms.app.ui.admin.components.adminStripesOverlay
import com.kgyms.app.ui.admin.components.rememberAdminMuscle
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance

/** Existing style for shared callers outside the scoped Member theme. */
internal val MemberPinkGradient = listOf(Color(0xFFC2185B), Color(0xFFF06292))

/** Bật hiệu ứng quả tạ đập vỡ cho cả vùng không thuộc giao diện Member (ví dụ nhóm đăng nhập). */
internal val LocalPressEffect = staticCompositionLocalOf { false }

@Composable
internal fun pressEffectOn(): Boolean = LocalMemberVisualTheme.current || LocalPressEffect.current

/** Mọi thứ bấm được bên trong có hiệu ứng quả tạ đập vỡ như Admin (thay cho ripple). */
@Composable
internal fun MemberPressEffect(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalIndication provides AdminMuscleIndication.Default, LocalPressEffect provides true, content = content)
}

@Composable
internal fun isMemberLightTheme(): Boolean = MaterialTheme.colorScheme.background.luminance() > 0.5f

/** Nền nhấn: chuyển màu hồng ở giao diện sáng, một màu chính ở giao diện tối. */
@Composable
internal fun memberAccentBrush(): Brush = when {
    LocalMemberVisualTheme.current -> memberBrandBrush()
    isMemberLightTheme() -> Brush.horizontalGradient(MemberPinkGradient)
    else -> Brush.horizontalGradient(listOf(Color(0xFF5B3FA0), Color(0xFF3A2A66)))
}

/**
 * Nút chính của phía hội viên. Trong giao diện Member (cam đất nung / hồng như Admin) nút là nền màu nhấn đặc,
 * có vạch chéo mờ và hiệu ứng quả tạ đập vỡ nút như Admin. Ngoài giao diện đó giữ kiểu cũ:
 * giao diện sáng tô hồng, giao diện tối giữ kiểu Material.
 */
@Composable
internal fun MemberButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = ButtonDefaults.shape,
    colors: ButtonColors? = null,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit,
) {
    if (pressEffectOn()) {
        val resolved = colors ?: ButtonDefaults.buttonColors()
        val container = if (enabled) resolved.containerColor else resolved.disabledContainerColor
        val textColor = if (enabled) resolved.contentColor else resolved.disabledContentColor
        // Nền do lớp hiệu ứng vẽ để quả tạ và vết nứt nằm giữa nền và chữ, nên nền của Button để trong suốt.
        val (source, muscle) = rememberAdminMuscle(shape, container, textColor)
        Button(
            onClick = onClick,
            modifier = muscle.then(modifier)
                .then(if (enabled && container != Color.Transparent) Modifier.adminStripesOverlay(Color.White, alpha = 0.10f) else Modifier),
            enabled = enabled,
            shape = shape,
            colors = resolved.copy(containerColor = Color.Transparent, disabledContainerColor = Color.Transparent),
            contentPadding = contentPadding,
            interactionSource = source,
            content = content,
        )
        return
    }
    val primary = MaterialTheme.colorScheme.primary
    val gradient = enabled && isMemberLightTheme() && (colors == null || colors.containerColor == primary)
    Button(
        onClick = onClick,
        modifier = if (gradient) modifier.minimumInteractiveComponentSize().clip(shape)
            .background(Brush.horizontalGradient(MemberPinkGradient)) else modifier,
        enabled = enabled,
        shape = shape,
        colors = if (gradient) ButtonDefaults.buttonColors(containerColor = Color.Transparent, contentColor = Color.White)
            else colors ?: ButtonDefaults.buttonColors(),
        contentPadding = contentPadding,
        content = content,
    )
}

/** Nút viền: trong giao diện Member có hiệu ứng quả tạ đập vỡ như Admin, ngoài đó là OutlinedButton thường. */
@Composable
internal fun MemberOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = ButtonDefaults.outlinedShape,
    colors: ButtonColors = ButtonDefaults.outlinedButtonColors(),
    border: BorderStroke? = ButtonDefaults.outlinedButtonBorder(enabled),
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit,
) {
    if (pressEffectOn()) {
        val (source, muscle) = rememberAdminMuscle(shape, content = if (enabled) colors.contentColor else colors.disabledContentColor)
        OutlinedButton(
            onClick = onClick, modifier = muscle.then(modifier), enabled = enabled, shape = shape, colors = colors,
            border = border, contentPadding = contentPadding, interactionSource = source, content = content,
        )
    } else {
        OutlinedButton(onClick, modifier, enabled, shape, colors, border = border, contentPadding = contentPadding, content = content)
    }
}

/** Nút chữ: trong giao diện Member có hiệu ứng quả tạ đập vỡ như Admin, ngoài đó là TextButton thường. */
@Composable
internal fun MemberTextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = ButtonDefaults.textShape,
    colors: ButtonColors = ButtonDefaults.textButtonColors(),
    contentPadding: PaddingValues = ButtonDefaults.TextButtonContentPadding,
    content: @Composable RowScope.() -> Unit,
) {
    if (pressEffectOn()) {
        val (source, muscle) = rememberAdminMuscle(shape, content = if (enabled) colors.contentColor else colors.disabledContentColor)
        TextButton(
            onClick = onClick, modifier = muscle.then(modifier), enabled = enabled, shape = shape, colors = colors,
            contentPadding = contentPadding, interactionSource = source, content = content,
        )
    } else {
        TextButton(onClick, modifier, enabled, shape, colors, contentPadding = contentPadding, content = content)
    }
}

/** Nút biểu tượng: trong giao diện Member có hiệu ứng quả tạ đập vỡ như Admin, ngoài đó là IconButton thường. */
@Composable
internal fun MemberIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: IconButtonColors = IconButtonDefaults.iconButtonColors(),
    content: @Composable () -> Unit,
) {
    if (pressEffectOn()) {
        val (source, muscle) = rememberAdminMuscle(CircleShape, content = if (enabled) colors.contentColor else colors.disabledContentColor)
        IconButton(onClick = onClick, modifier = muscle.then(modifier), enabled = enabled, colors = colors, interactionSource = source, content = content)
    } else {
        IconButton(onClick, modifier, enabled, colors, content = content)
    }
}
