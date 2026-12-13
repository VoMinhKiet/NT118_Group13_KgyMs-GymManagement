package com.kgyms.app.ui.admin.components

import androidx.compose.runtime.DisposableEffect
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kgyms.app.viewmodel.admin.AdminTone

/** Bảng trượt từ dưới lên dùng chung cho Admin (giống Member). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminSheet(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    DisposableEffect(Unit) {
        AdminOverlayTracker.openSheets++
        onDispose { AdminOverlayTracker.openSheets-- }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = AdminColors.Background
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding()
                .padding(horizontal = 20.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content
        )
    }
}

/** Hai nút ngang của bảng trượt: nút phụ viền, nút chính tô màu. */
@Composable
fun AdminSheetActions(
    dismissText: String,
    onDismiss: () -> Unit,
    confirmText: String,
    onConfirm: () -> Unit,
    tone: AdminTone = AdminTone.Brand,
    enabled: Boolean = true,
    confirmTag: String? = null,
    dismissTag: String? = null,
    dismissTone: AdminTone = AdminTone.Neutral
) {
    val dismissColor = if (dismissTone == AdminTone.Neutral) AdminColors.TextPrimary else dismissTone.color
    val haptic = rememberConfirmHaptic()
    val (dismissSource, dismissMuscle) = rememberAdminMuscle(AdminRowShape, content = dismissColor)
    val confirmColors = ButtonDefaults.buttonColors(
        containerColor = if (tone == AdminTone.Brand) AdminColors.Primary else tone.color,
        contentColor = if (tone != AdminTone.Brand && AdminColors.isDarkTheme) Color.Black else AdminColors.OnPrimary
    )
    // Nền nút do lớp hiệu ứng vẽ (để quả tạ, vết nứt nằm giữa nền và chữ), nên nền của Button để trong suốt.
    val (confirmSource, confirmMuscle) = rememberAdminMuscle(
        AdminRowShape,
        if (enabled) confirmColors.containerColor else confirmColors.disabledContainerColor,
        if (enabled) confirmColors.contentColor else confirmColors.disabledContentColor
    )
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedButton(
            onClick = onDismiss, enabled = enabled, shape = AdminRowShape,
            border = BorderStroke(1.dp, if (dismissTone == AdminTone.Neutral) AdminColors.Border else dismissColor),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = dismissColor),
            interactionSource = dismissSource,
            modifier = dismissMuscle.weight(1f).heightIn(min = 50.dp)
                .then(if (enabled) Modifier.adminStripesOverlay(dismissColor) else Modifier)
                .then(if (dismissTag != null) Modifier.testTag(dismissTag) else Modifier)
        ) { Text(dismissText) }
        Button(
            // Rung nhẹ khi xác nhận (lưu, xoá, khoá, ghi nhận buổi…).
            onClick = { haptic(); onConfirm() }, enabled = enabled, shape = AdminRowShape,
            colors = confirmColors.copy(containerColor = Color.Transparent, disabledContainerColor = Color.Transparent),
            interactionSource = confirmSource,
            modifier = confirmMuscle.weight(1f).heightIn(min = 50.dp)
                .then(if (enabled) Modifier.adminStripesOverlay(Color.White, alpha = 0.10f) else Modifier)
                .then(if (confirmTag != null) Modifier.testTag(confirmTag) else Modifier)
        ) { Text(confirmText, fontWeight = FontWeight.SemiBold) }
    }
}

/** Bảng xác nhận: biểu tượng, câu hỏi, giải thích và hai nút lớn. */
@Composable
fun AdminConfirmSheet(
    title: String,
    message: String,
    confirmText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    tone: AdminTone = AdminTone.Brand,
    dismissText: String = "Hủy",
    enabled: Boolean = true,
    confirmTag: String? = null,
    content: @Composable ColumnScope.() -> Unit = {}
) {
    AdminSheet(onDismiss) {
        val color = if (tone == AdminTone.Brand) AdminColors.Primary else tone.color
        Box(
            Modifier.align(Alignment.CenterHorizontally).size(60.dp).clip(CircleShape).background(color.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Text(if (tone == AdminTone.Critical) "!" else "?", color = color, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        }
        Text(title, Modifier.fillMaxWidth(), color = AdminColors.TextPrimary, fontSize = 19.sp,
            fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Text(message, Modifier.fillMaxWidth(), color = AdminColors.TextSecondary, fontSize = 14.sp, textAlign = TextAlign.Center)
        content()
        AdminSheetActions(dismissText, onDismiss, confirmText, onConfirm, tone, enabled, confirmTag)
    }
}
