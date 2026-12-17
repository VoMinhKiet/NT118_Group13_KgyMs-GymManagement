package com.kgyms.app.ui.member.bot

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kgyms.app.ui.member.isMemberLightTheme
import com.kgyms.app.ui.member.profile.profileText as tr

/**
 * Gương mặt của Bob: một "bạn tập" mặt tròn đeo băng đô thể thao, mắt và nụ cười đơn giản.
 * Vẽ bằng Canvas để không cần ảnh, đổi màu theo theme.
 */
/** Cam đất nung #E07A52: màu của Bob ở cả giao diện sáng và tối. */
internal val BobOrange = Color(0xFFE07A52)

@Composable
internal fun BobChatLauncher(visible: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = fadeIn() + scaleIn(initialScale = 0.8f),
        exit = fadeOut() + scaleOut(targetScale = 0.8f),
    ) {
        BobChatButton(
            label = tr("Hỏi Bob", "Ask Bob"),
            description = tr("Mở trò chuyện với Bob", "Chat with Bob"),
            container = BobOrange,
            content = if (isMemberLightTheme()) Color.White else MaterialTheme.colorScheme.onPrimary,
            onClick = onClick,
            modifier = Modifier.testTag("bob_chat_bubble"),
            avatarColor = Color.White,
        )
    }
}

@Composable
fun BobAvatar(size: Dp, color: Color, modifier: Modifier = Modifier, ink: Color = Color.White) {
    Canvas(modifier.size(size)) {
        val s = this.size.minDimension
        val circle = Path().apply { addOval(androidx.compose.ui.geometry.Rect(0f, 0f, s, s)) }
        drawCircle(color, radius = s / 2f)
        clipPath(circle) {
            // Băng đô: dải sáng ngang trán, có vạch sọc giữa.
            drawRect(ink.copy(alpha = 0.92f), topLeft = Offset(0f, s * 0.2f), size = Size(s, s * 0.15f))
            drawRect(color.copy(alpha = 0.55f), topLeft = Offset(0f, s * 0.262f), size = Size(s, s * 0.026f))
        }
        // Mắt: hình viên thuốc dọc, trông thân thiện hơn chấm tròn.
        val eye = Size(s * 0.085f, s * 0.13f)
        listOf(0.37f, 0.63f).forEach { x ->
            drawRoundRect(ink, topLeft = Offset(s * x - eye.width / 2, s * 0.44f), size = eye,
                cornerRadius = CornerRadius(eye.width / 2))
        }
        // Nụ cười.
        drawArc(ink, startAngle = 25f, sweepAngle = 130f, useCenter = false,
            topLeft = Offset(s * 0.31f, s * 0.47f), size = Size(s * 0.38f, s * 0.26f),
            style = Stroke(width = s * 0.065f, cap = StrokeCap.Round))
    }
}

/** Nút mở chat với Bob ở Trang chủ: viên thuốc gồm mặt Bob và chữ "Hỏi Bob". */
@Composable
fun BobChatButton(label: String, description: String, container: Color, content: Color,
                  onClick: () -> Unit, modifier: Modifier = Modifier, avatarColor: Color = content) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = container,
        contentColor = content,
        shadowElevation = 6.dp,
        modifier = modifier.semantics { contentDescription = description },
    ) {
        Row(Modifier.padding(start = 6.dp, end = 18.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically) {
            BobAvatar(36.dp, color = avatarColor, ink = container)
            Spacer(Modifier.width(10.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun BobButtonPreview() {
    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        BobChatButton("Hỏi Bob", "Mở chat với Bob", Color(0xFFFF6A3D), Color.White, {})
        Spacer(Modifier.width(16.dp))
        BobAvatar(48.dp, Color(0xFFFF6A3D))
    }
}
