package com.kgyms.app.ui.components

import com.kgyms.app.ui.member.MemberPinkGradient
import com.kgyms.app.ui.member.LocalMemberVisualTheme
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun KgyMsButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    backgroundColor: Color = MaterialTheme.colorScheme.primary,
    isOutlined: Boolean = false,
    // Nút viền nằm trên nền trang nên chữ/viền theo màu chữ của nền; màu trắng sẽ chìm vào nền sáng.
    textColor: Color = if (isOutlined) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onPrimary,
    enabled: Boolean = true
) {
    if (isOutlined) {
        OutlinedButton(
            onClick = onClick,
            enabled = enabled,
            modifier = modifier
                .fillMaxWidth()
                .height(56.dp),
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = textColor
            ),
            border = BorderStroke(1.dp, textColor),
            shape = RoundedCornerShape(28.dp)
        ) {
            Text(
                text = text,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    } else {
        val gradient = !LocalMemberVisualTheme.current && enabled && backgroundColor == MaterialTheme.colorScheme.primary &&
            MaterialTheme.colorScheme.background.luminance() > 0.5f
        Button(
            onClick = onClick,
            enabled = enabled,
            modifier = modifier
                .fillMaxWidth()
                .height(56.dp)
                .then(
                    if (gradient) Modifier.background(Brush.horizontalGradient(MemberPinkGradient), RoundedCornerShape(28.dp))
                    else Modifier
                ),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (gradient) Color.Transparent else backgroundColor,
                contentColor = textColor
            ),
            shape = RoundedCornerShape(28.dp)
        ) {
            Text(
                text = text,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
