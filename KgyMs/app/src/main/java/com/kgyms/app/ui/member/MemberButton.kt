package com.kgyms.app.ui.member

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.Button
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

@Composable
internal fun isMemberLightTheme(): Boolean = MaterialTheme.colorScheme.background.luminance() > 0.5f

/** Nền nhấn: chuyển màu hồng ở giao diện sáng, một màu chính ở giao diện tối. */
@Composable
internal fun memberAccentBrush(): Brush = when {
    LocalMemberVisualTheme.current -> androidx.compose.ui.graphics.SolidColor(
        if (isMemberLightTheme()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer,
    )
    isMemberLightTheme() -> Brush.horizontalGradient(MemberPinkGradient)
    else -> Brush.horizontalGradient(listOf(Color(0xFF5B3FA0), Color(0xFF3A2A66)))
}

/**
 * Nút chính của phía hội viên. Giao diện sáng tô hồng đậm dần sang nhạt; nút có màu riêng
 * (ví dụ Đăng xuất), nút bị khóa và giao diện tối giữ nguyên kiểu Material.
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
    val primary = MaterialTheme.colorScheme.primary
    val gradient = !LocalMemberVisualTheme.current && enabled && isMemberLightTheme() && (colors == null || colors.containerColor == primary)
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
