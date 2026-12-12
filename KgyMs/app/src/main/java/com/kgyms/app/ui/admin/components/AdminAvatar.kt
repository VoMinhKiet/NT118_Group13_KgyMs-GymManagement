package com.kgyms.app.ui.admin.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.material3.Text

/**
 * Ảnh đại diện cho màn Admin: lấy ngay từ bộ nhớ nếu có ([cached]), không thì tải ở nền ([load]).
 * Trả null khi chưa có ảnh, để màn hiện chữ cái đầu.
 */
@Composable
fun rememberAdminAvatar(
    url: String,
    maxSide: Int,
    cached: (String, Int) -> ImageBitmap?,
    load: suspend (String, Int) -> ImageBitmap?
): ImageBitmap? {
    val image by produceState(cached(url, maxSide), url, maxSide) {
        if (value == null && url.isNotBlank()) value = load(url, maxSide)
    }
    return image
}

/** Xem ảnh đại diện cỡ lớn; chạm ra ngoài hoặc nút Đóng để tắt. */
@Composable
fun AdminAvatarViewer(image: ImageBitmap, name: String, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .clip(AdminCardShape)
                .background(AdminColors.Surface)
                .padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Image(
                bitmap = image,
                contentDescription = "Ảnh đại diện của $name",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxWidth().clip(AdminRowShape).testTag("admin_avatar_viewer")
            )
            Text(name, color = AdminColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            AdminOutlinedButton("Đóng", onClick = onDismiss)
        }
    }
}
