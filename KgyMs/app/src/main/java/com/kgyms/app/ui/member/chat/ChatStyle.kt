package com.kgyms.app.ui.member.chat

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kgyms.app.ui.member.memberAccentBrush
import com.kgyms.app.ui.member.profile.LocalProfilePalette
import com.kgyms.app.ui.member.profile.profileText as tr
import com.kgyms.app.ui.member.MemberIconButton as IconButton

/** Hình tròn chữ cái đầu tên (lấy hai từ cuối, hợp với tên tiếng Việt). */
@Composable
internal fun PeerAvatar(name: String, size: Dp = 44.dp) {
    val initials = name.trim().split(Regex("\\s+")).takeLast(2)
        .mapNotNull { it.firstOrNull()?.uppercaseChar() }.joinToString("").ifBlank { "PT" }
    Box(Modifier.size(size).background(memberAccentBrush(), CircleShape), contentAlignment = Alignment.Center) {
        Text(initials, color = Color.White, fontWeight = FontWeight.Bold, fontSize = (size.value / 2.8f).sp)
    }
}

/** Thanh đầu của các màn toàn màn hình: quay lại, ảnh đại diện, tên và dòng phụ. */
@Composable
internal fun PeerTopBar(title: String, subtitle: String, avatarName: String, onBack: () -> Unit) {
    val p = LocalProfilePalette.current
    Surface(color = p.card, contentColor = p.text, shadowElevation = 2.dp) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("Quay lại", "Back")) }
            PeerAvatar(avatarName, 40.dp)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, color = p.muted, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Thẻ bo góc dùng chung cho chat, giáo án và danh sách học viên. */
@Composable
internal fun SoftCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val p = LocalProfilePalette.current
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), color = p.card, contentColor = p.text,
        border = BorderStroke(1.dp, p.border)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}
