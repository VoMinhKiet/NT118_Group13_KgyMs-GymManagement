package com.kgyms.app.ui.admin.components

import androidx.compose.ui.draw.shadow
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.IconButton
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.invisibleToUser
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.Typeface
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kgyms.app.viewmodel.admin.AdminTone
import com.kgyms.app.viewmodel.admin.BarUi
import com.kgyms.app.viewmodel.admin.OptionUi

/*
 * ================================================================
 * Bộ component dùng chung cho mọi màn Admin.
 * Màn hình chỉ ghép các khối này với UiState từ ViewModel,
 * không tự vẽ lại card/nút/ô nhập.
 * ================================================================
 */

/** Màu ứng với sắc thái mà ViewModel trả về. */
val AdminTone.color: Color
    get() = when (this) {
        AdminTone.Brand -> AdminColors.Primary
        AdminTone.Positive -> AdminColors.Green
        AdminTone.Warning -> AdminColors.Yellow
        AdminTone.Critical -> AdminColors.Pink
        AdminTone.Info -> AdminColors.Cyan
        AdminTone.Neutral -> AdminColors.TextSecondary
    }

/** Cỡ chữ chung của Admin, để các màn đồng bộ. */
object AdminType {
    /** Chữ số kiểu bảng điểm: chữ cao, hẹp, đậm, các số rộng đều nhau. */
    val ScoreFamily: FontFamily = FontFamily(
        Typeface(android.graphics.Typeface.create("sans-serif-condensed", android.graphics.Typeface.BOLD))
    )

    fun score(size: TextUnit, color: Color) = TextStyle(
        color = color,
        fontSize = size,
        lineHeight = size * 1.05f,
        fontFamily = ScoreFamily,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.sp,
        fontFeatureSettings = "tnum"
    )

    val Tiny = 11.sp
    val Caption = 12.sp
    val Body = 13.sp
    val Title = 14.sp
    val Section = 16.sp
}

/* ============================ KHUNG TRANG ============================ */

/** Nền + cuộn dọc + lề chuẩn cho một màn Admin. */
@Composable
fun AdminPage(
    modifier: Modifier = Modifier,
    /** Nút nổi "+ Thêm …" ở góc dưới; null = không có. */
    fabText: String? = null,
    onFab: () -> Unit = {},
    fabTag: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    AdminPageFrame(modifier, fabText, onFab, fabTag) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            content()
            // Chừa chỗ để nút nổi không che mục cuối.
            if (fabText != null) Spacer(Modifier.height(80.dp))
        }
    }
}

/**
 * Giống [AdminPage] nhưng phần danh sách chỉ vẽ những dòng đang hiện trên màn hình,
 * để màn nhiều dữ liệu mở nhanh, cuộn mượt. [header] là phần đầu trang (thống kê, ô tìm, bộ lọc,
 * thông báo trống/lỗi); [content] thêm các dòng bằng items(...).
 */
@Composable
fun AdminLazyPage(
    modifier: Modifier = Modifier,
    fabText: String? = null,
    onFab: () -> Unit = {},
    fabTag: String? = null,
    header: @Composable ColumnScope.() -> Unit,
    content: LazyListScope.() -> Unit
) {
    val listState = rememberLazyListState()
    AdminPageFrame(modifier, fabText, onFab, fabTag, overlay = {
        AdminScrollToTop(listState, Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = if (fabText != null) 84.dp else 16.dp))
    }) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = if (fabText != null) 92.dp else 12.dp)
        ) {
            item(key = "admin_page_header", contentType = "header") { Column(content = header) }
            content()
        }
    }
}

/** Nền, chữ chìm và nút nổi dùng chung cho [AdminPage] và [AdminLazyPage]. */
@Composable
private fun AdminPageFrame(
    modifier: Modifier,
    fabText: String?,
    onFab: () -> Unit,
    fabTag: String?,
    overlay: @Composable BoxScope.() -> Unit = {},
    body: @Composable () -> Unit
) {
    val appearOrder = remember { AdminAppearOrder() }
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(AdminColors.Background)
    ) {
        AdminWatermark(Modifier.align(Alignment.CenterEnd))
        CompositionLocalProvider(LocalAdminAppear provides appearOrder) { body() }
        overlay()
        if (fabText != null) {
            // Nền + bóng do lớp hiệu ứng / shadow bên ngoài vẽ, để quả tạ, vết nứt nằm giữa nền và chữ.
            val fabContent = if (AdminColors.isDarkTheme) Color.Black else AdminColors.OnPrimary
            val (fabSource, fabMuscle) = rememberAdminMuscle(AdminRowShape, AdminColors.Primary, fabContent)
            ExtendedFloatingActionButton(
                onClick = onFab,
                interactionSource = fabSource,
                containerColor = Color.Transparent,
                elevation = FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp),
                contentColor = fabContent,
                shape = AdminRowShape,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
                    .then(fabMuscle)
                    .shadow(6.dp, AdminRowShape, clip = false)
                    .adminStripesOverlay(Color.White, alpha = 0.12f, from = 0.5f)
                    .then(if (fabTag != null) Modifier.testTag(fabTag) else Modifier)
            ) {
                Icon(AdminIcons.Plus, null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(fabText, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/**
 * Chữ "KGYMS" chìm chạy dọc mép phải nền, ở yên khi cuộn trang.
 * Rất mờ, chỉ lộ ra ở khoảng trống giữa các thẻ.
 */
@Composable
fun AdminWatermark(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxHeight()
            .clipToBounds()
            .semantics { invisibleToUser() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "KGYMS",
            color = AdminColors.TextPrimary.copy(alpha = if (AdminColors.isDarkTheme) 0.045f else 0.06f),
            style = AdminType.score(132.sp, Color.Unspecified),
            letterSpacing = 10.sp,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .verticalText()
                .rotate(90f)
                .offset(y = 28.dp)
        )
    }
}

/** Đo chữ theo chiều ngang rồi đổi chỗ rộng/cao, để xoay 90° mà vẫn chiếm đúng khung dọc. */
private fun Modifier.verticalText() = layout { measurable, _ ->
    val placeable = measurable.measure(Constraints())
    layout(placeable.height, placeable.width) {
        placeable.place(
            x = -(placeable.width / 2 - placeable.height / 2),
            y = -(placeable.height / 2 - placeable.width / 2)
        )
    }
}

/** Tiêu đề nhóm, có khoảng cách phía trên. */
@Composable
fun AdminSection(title: String, modifier: Modifier = Modifier) {
    Spacer(modifier = Modifier.height(20.dp))
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(width = 4.dp, height = 16.dp).clip(RoundedCornerShape(2.dp)).background(AdminBrandBrush))
        Spacer(Modifier.width(8.dp))
        Text(
            text = title,
            color = AdminColors.TextPrimary,
            fontSize = AdminType.Section,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.1.sp
        )
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f).height(1.dp).background(AdminColors.Border))
    }
    Spacer(modifier = Modifier.height(10.dp))
}

/** Nhãn nhỏ phía trên một nhóm điều khiển. */
@Composable
fun AdminLabel(text: String) {
    Text(text = text, color = AdminColors.TextSecondary, fontSize = AdminType.Caption, fontWeight = FontWeight.Medium)
}

/**
 * Khung chờ khi đang tải: vài thẻ xám nhấp nháy nhẹ đúng hình dòng danh sách,
 * để trang không bị giật khi dữ liệu về.
 */
@Composable
fun AdminLoading(modifier: Modifier = Modifier, rows: Int = 3) {
    val pulse by rememberInfiniteTransition(label = "admin_loading").animateFloat(
        initialValue = 0.45f,
        targetValue = 0.9f,
        animationSpec = infiniteRepeatable(tween(750), RepeatMode.Reverse),
        label = "admin_loading_alpha"
    )
    val block = AdminColors.TextSecondary.copy(alpha = 0.14f)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = pulse }
            .semantics { contentDescription = "Đang tải" },
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        repeat(rows) { index ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(AdminCardShape)
                    .background(AdminColors.Surface)
                    .border(1.dp, AdminColors.Border, AdminCardShape)
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(40.dp).clip(CircleShape).background(block))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.fillMaxWidth(if (index % 2 == 0) 0.62f else 0.48f).height(12.dp)
                        .clip(RoundedCornerShape(6.dp)).background(block))
                    Box(Modifier.fillMaxWidth(if (index % 2 == 0) 0.4f else 0.55f).height(10.dp)
                        .clip(RoundedCornerShape(5.dp)).background(block))
                }
                Spacer(Modifier.width(12.dp))
                Box(Modifier.size(width = 52.dp, height = 18.dp).clip(RoundedCornerShape(9.dp)).background(block))
            }
        }
    }
}

/**
 * Thông báo trống / lỗi ở giữa danh sách: icon + lời nhắn + gợi ý (tuỳ chọn) + nút thao tác (tuỳ chọn).
 * Lỗi (Critical) tự thêm gợi ý kiểm tra mạng nếu không truyền [hint].
 */
@Composable
fun AdminMessage(
    text: String,
    tone: AdminTone = AdminTone.Neutral,
    hint: String? = null,
    icon: ImageVector? = null,
    actionText: String? = null,
    onAction: (() -> Unit)? = null
) {
    val isError = tone == AdminTone.Critical
    val accent = if (tone == AdminTone.Neutral) AdminColors.TextSecondary else tone.color
    val helper = hint ?: if (isError) "Kiểm tra kết nối mạng rồi mở lại màn này." else null
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(AdminCardShape)
            .background(AdminColors.Surface)
            .border(1.dp, if (isError) accent.copy(alpha = 0.35f) else AdminColors.Border, AdminCardShape)
            .padding(vertical = 22.dp, horizontal = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            Modifier.size(48.dp).clip(CircleShape).background(accent.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon ?: if (isError) AdminIcons.Alert else AdminIcons.Inbox, null, tint = accent, modifier = Modifier.size(24.dp))
        }
        Text(
            text = text,
            color = if (isError) accent else AdminColors.TextPrimary,
            fontSize = AdminType.Body,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center
        )
        if (helper != null) {
            Text(helper, color = AdminColors.TextSecondary, fontSize = AdminType.Caption, textAlign = TextAlign.Center)
        }
        if (actionText != null && onAction != null) {
            Spacer(Modifier.height(2.dp))
            AdminOutlinedButton(actionText, onClick = onAction, modifier = Modifier.fillMaxWidth(0.7f))
        }
    }
}

/* ============================ CARD / DÒNG ============================ */

@Composable
fun AdminCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val (press, pressScale) = rememberPressScale()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) pressScale else Modifier)
            .adminCardShadow(AdminCardShape)
            .clip(AdminCardShape)
            .background(AdminColors.Surface)
            .border(1.dp, AdminColors.Border, AdminCardShape)
            .then(if (onClick != null) Modifier.clickable(press, LocalIndication.current, onClick = onClick) else Modifier)
            .padding(14.dp),
        content = content
    )
}

/**
 * Một dòng danh sách: vạch màu theo trạng thái (tùy chọn) + tiêu đề + mô tả + mũi tên khi bấm được.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AdminListRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    meta: String? = null,
    tone: AdminTone? = null,
    titleColor: Color = AdminColors.TextPrimary,
    trailingText: String? = null,
    showChevron: Boolean = true,
    /** Tên người: hiện vòng tròn chữ cái đầu thay cho vạch màu. */
    avatarName: String? = null,
    /** Ảnh đại diện; có ảnh thì hiện ảnh thay cho chữ cái đầu. */
    avatarImage: ImageBitmap? = null,
    onLongClick: (() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    /** Biểu tượng trong vòng tròn màu (khi không phải tên người). */
    icon: ImageVector? = null,
    /** Nút thao tác hiện ngay trên thẻ. */
    actions: (@Composable ColumnScope.() -> Unit)? = null,
    /** Trang trí theo loại (dòng nhật ký): nền nhạt, vệt màu mép trái và vạch chéo mờ. Không đổi bố cục. */
    accent: AdminTone? = null,
    /** Từ khoá đang tìm: phần chữ khớp được tô màu nhấn. */
    highlight: String = "",
    /** Đang ở gym: chấm xanh nhấp nháy ở góc ảnh đại diện. */
    live: Boolean = false
) {
    val (press, pressScale) = rememberPressScale()
    val accentColor = accent?.let { if (it == AdminTone.Neutral) AdminColors.TextSecondary else it.color }
    val clickable = onClick != null || onLongClick != null
    Column(
        modifier = modifier
            .adminAppear()
            .fillMaxWidth()
            .then(if (clickable) pressScale else Modifier)
            .adminCardShadow(AdminCardShape)
            .clip(AdminCardShape)
            .background(AdminColors.Surface)
            .then(
                if (accentColor != null) Modifier
                    .background(accentColor.copy(alpha = 0.06f))
                    .drawBehind {
                        drawRect(accentColor.copy(alpha = 0.85f), size = Size(4.dp.toPx(), size.height))
                        drawAdminStripes(accentColor, from = 0.72f, stroke = 4.dp, gap = 9.dp)
                    }
                else Modifier
            )
            .border(1.dp, AdminColors.Border, AdminCardShape)
            .then(
                if (clickable) Modifier.combinedClickable(
                    interactionSource = press,
                    indication = LocalIndication.current,
                    onClick = { onClick?.invoke() },
                    onLongClick = onLongClick
                ) else Modifier
            )
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
        if (avatarName != null) {
            Box(Modifier.size(40.dp)) {
                if (avatarImage != null) {
                    AdminAvatarImage(avatarImage, avatarName, 40.dp)
                } else {
                    // Mỗi người một màu cố định theo tên, đỡ đơn điệu khi chưa có ảnh.
                    val color = adminAvatarColor(avatarName)
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(color.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = avatarName.trim().split(" ").last().take(1).uppercase(),
                            color = color,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                if (live) {
                    Box(
                        Modifier.align(Alignment.BottomEnd).size(13.dp).clip(CircleShape).background(AdminColors.Surface),
                        contentAlignment = Alignment.Center
                    ) { AdminLiveDot(size = 8.dp) }
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
        } else if (icon != null) {
            AdminIconCircle(icon, tone ?: AdminTone.Brand)
            Spacer(modifier = Modifier.width(12.dp))
        } else if (tone != null) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(tone.color)
            )
            Spacer(modifier = Modifier.width(12.dp))
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = adminHighlight(title, highlight, AdminColors.Primary),
                color = titleColor,
                fontSize = AdminType.Title,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = adminHighlight(subtitle, highlight, AdminColors.Primary),
                    color = AdminColors.TextSecondary,
                    fontSize = AdminType.Caption,
                    lineHeight = 16.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!meta.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(text = meta, color = AdminColors.TextDark, fontSize = 11.sp, maxLines = 1)
            }
        }

        if (trailingText != null) {
            Spacer(modifier = Modifier.width(8.dp))
            AdminBadge(trailingText, tone ?: AdminTone.Neutral)
        }

        if (clickable && showChevron) {
            Spacer(modifier = Modifier.width(4.dp))
            Icon(
                imageVector = AdminIcons.ChevronRight,
                contentDescription = null,
                tint = AdminColors.TextSecondary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
        actions?.invoke(this)
    }
}

/** Biểu tượng trong vòng tròn nhuộm màu theo sắc thái. */
@Composable
fun AdminIconCircle(icon: ImageVector, tone: AdminTone, modifier: Modifier = Modifier) {
    val color = if (tone == AdminTone.Neutral) AdminColors.TextSecondary else tone.color
    Box(modifier.size(44.dp).clip(CircleShape).background(color.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(22.dp))
    }
}

/** Đầu trang chi tiết: chữ cái đầu, tên, dòng phụ và nhãn trạng thái. */
@Composable
fun AdminProfileHeader(
    name: String,
    subtitle: String,
    statusLabel: String,
    tone: AdminTone,
    /** Ảnh đại diện; null thì hiện chữ cái đầu. */
    avatar: ImageBitmap? = null,
    /** Bấm vào ảnh (vd mở xem ảnh lớn); chỉ dùng khi có ảnh. */
    onAvatarClick: (() -> Unit)? = null,
    extra: @Composable ColumnScope.() -> Unit = {}
) {
    AdminCard {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (avatar != null) {
                AdminAvatarImage(
                    avatar, name, 84.dp,
                    Modifier
                        .border(2.dp, tone.color.copy(alpha = 0.5f), CircleShape)
                        .then(if (onAvatarClick != null) Modifier.clickable(onClick = onAvatarClick) else Modifier)
                        .testTag("admin_profile_avatar")
                )
            } else Box(Modifier.size(72.dp).clip(CircleShape).background(adminAvatarColor(name).copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center) {
                Text(name.trim().split(" ").last().take(1).uppercase(), color = adminAvatarColor(name),
                    fontSize = 28.sp, fontWeight = FontWeight.Bold)
            }
            Text(name, color = AdminColors.TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Text(subtitle, color = AdminColors.TextSecondary, fontSize = 13.sp, textAlign = TextAlign.Center)
            AdminBadge(statusLabel, tone)
            extra()
        }
    }
}

/** Ảnh đại diện tròn, cắt vừa khung. */
@Composable
fun AdminAvatarImage(image: ImageBitmap, name: String, size: Dp, modifier: Modifier = Modifier) {
    Image(
        bitmap = image,
        contentDescription = "Ảnh đại diện của $name",
        contentScale = ContentScale.Crop,
        modifier = modifier.size(size).clip(CircleShape)
    )
}

/** Dòng "nhãn — giá trị" cho màn chi tiết. */
@Composable
fun AdminKeyValueRow(
    label: String,
    value: String,
    tone: AdminTone? = null,
    onClick: (() -> Unit)? = null
) {
    val (press, flex) = rememberPressScale()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .then(if (onClick != null) flex else Modifier)
            .clip(AdminRowShape)
            .background(AdminColors.Surface)
            .border(1.dp, AdminColors.Border, AdminRowShape)
            .then(if (onClick != null) Modifier.clickable(press, LocalIndication.current, onClick = onClick) else Modifier)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = AdminColors.TextSecondary,
            fontSize = 13.sp,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value,
            color = tone?.color ?: AdminColors.TextPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1.4f)
        )
        if (onClick != null) {
            Spacer(modifier = Modifier.width(4.dp))
            Icon(AdminIcons.ChevronRight, null, tint = AdminColors.TextSecondary, modifier = Modifier.size(18.dp))
        }
    }
}

/* ============================ SỐ LIỆU ============================ */

@Composable
fun AdminStatCard(
    title: String,
    value: String,
    modifier: Modifier = Modifier,
    caption: String? = null,
    tone: AdminTone = AdminTone.Brand,
    onClick: (() -> Unit)? = null,
    /** Số liệu trực tiếp (người đang ở gym): chấm xanh nhấp nháy cạnh tiêu đề. */
    live: Boolean = false
) {
    val color = if (tone == AdminTone.Neutral) AdminColors.TextSecondary else tone.color
    val (press, pressScale) = rememberPressScale()
    Column(
        modifier = modifier
            .heightIn(min = 92.dp)
            .then(if (onClick != null) pressScale else Modifier)
            .adminCardShadow(AdminCardShape)
            .clip(AdminCardShape)
            .background(AdminColors.Surface)
            .background(color.copy(alpha = 0.08f))
            .adminStripes(color, alpha = 0.08f, from = 0.55f, stroke = 5.dp, gap = 11.dp)
            .border(1.dp, color.copy(alpha = 0.28f), AdminCardShape)
            .then(if (onClick != null) Modifier.clickable(press, LocalIndication.current, onClick = onClick) else Modifier)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(text = title, color = AdminColors.TextSecondary, fontSize = 12.sp, maxLines = 2, modifier = Modifier.weight(1f, fill = false))
            if (live) {
                Spacer(Modifier.width(6.dp))
                AdminLiveDot(size = 7.dp)
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        AdminCountUpText(value, AdminType.score(28.sp, color))
        if (!caption.isNullOrBlank()) {
            Text(
                text = caption,
                color = AdminColors.TextSecondary,
                fontSize = 11.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** Hai thẻ số liệu nằm ngang. */
@Composable
fun AdminStatRow(content: @Composable (Modifier) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        content(Modifier.weight(1f))
    }
}

@Composable
fun AdminBarChartCard(
    title: String,
    bars: List<BarUi>,
    modifier: Modifier = Modifier,
    trailing: String? = null,
    explanation: String? = null,
    onClick: (() -> Unit)? = null
) {
    // Cột mọc từ dưới lên khi mở màn; cột cuối (hôm nay) tô nổi bằng dải màu thương hiệu.
    val grow = remember { Animatable(0f) }
    LaunchedEffect(bars.isNotEmpty()) {
        if (bars.isNotEmpty()) grow.animateTo(1f, tween(700, easing = FastOutSlowInEasing))
    }
    AdminCard(modifier = modifier, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = title,
                color = AdminColors.TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            if (trailing != null) {
                Text(text = trailing, color = AdminColors.TextSecondary, fontSize = 12.sp)
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(132.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            bars.forEachIndexed { index, bar ->
                val today = index == bars.lastIndex && bar.highlighted
                Column(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Column(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom
                    ) {
                        if (bar.highlighted) {
                            Text(bar.valueLabel, color = AdminColors.TextSecondary, fontSize = 10.sp, maxLines = 1)
                            Spacer(modifier = Modifier.height(2.dp))
                        }
                        Box(
                            modifier = Modifier
                                .width(22.dp)
                                .height((92 * bar.ratio.coerceIn(0.04f, 1f) * grow.value).dp)
                                .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                                .background(
                                    when {
                                        today -> AdminBrandBrush
                                        bar.highlighted -> SolidColor(AdminColors.Primary.copy(alpha = 0.55f))
                                        else -> SolidColor(AdminColors.SurfaceLight)
                                    }
                                )
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(text = bar.label, color = if (today) AdminColors.Primary else AdminColors.TextDark, fontSize = 11.sp,
                        fontWeight = if (today) FontWeight.Bold else FontWeight.Normal, textAlign = TextAlign.Center)
                }
            }
        }
        if (explanation != null) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(explanation, color = AdminColors.TextSecondary, fontSize = 12.sp, lineHeight = 17.sp)
        }
    }
}

/* ============================ NÚT ============================ */

@Composable
fun AdminPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    loading: Boolean = false,
    enabled: Boolean = true,
    tag: String? = null
) {
    val active = enabled && !loading
    val (press, pressScale) = rememberPressScale()
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(50.dp)
            .then(pressScale)
            .clip(AdminRowShape)
            .background(
                when {
                    !active -> SolidColor(AdminColors.SurfaceLight)
                    else -> AdminBrandBrush
                }
            )
            .then(if (active) Modifier.adminStripes(Color.White, alpha = 0.10f) else Modifier)
            .clickable(press, LocalIndication.current, enabled = active, onClick = onClick)
            .then(if (tag != null) Modifier.testTag(tag) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        if (loading) {
            CircularProgressIndicator(color = AdminColors.Primary, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
        } else {
            Text(
                text = text,
                color = if (active) AdminColors.OnPrimary else AdminColors.TextSecondary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

/** Nút viền; tone = Critical cho thao tác xóa. */
@Composable
fun AdminOutlinedButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tone: AdminTone = AdminTone.Brand,
    loading: Boolean = false,
    enabled: Boolean = true,
    tag: String? = null
) {
    val active = enabled && !loading
    val color = tone.color
    val (press, pressScale) = rememberPressScale()
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(50.dp)
            .then(pressScale)
            .clip(AdminRowShape)
            .border(1.dp, if (active) color else AdminColors.Border, AdminRowShape)
            .then(if (active) Modifier.adminStripes(color) else Modifier)
            .clickable(press, LocalIndication.current, enabled = active, onClick = onClick)
            .then(if (tag != null) Modifier.testTag(tag) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        if (loading) {
            CircularProgressIndicator(color = color, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
        } else {
            Text(
                text = text,
                color = if (active) color else AdminColors.TextSecondary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

/* ============================ NHẬP LIỆU ============================ */

@Composable
fun AdminTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    keyboardType: KeyboardType = KeyboardType.Text,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    tag: String? = null
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, fontSize = 12.sp) },
        singleLine = singleLine,
        minLines = if (singleLine) 1 else 3,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        visualTransformation = visualTransformation,
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = AdminColors.TextPrimary,
            unfocusedTextColor = AdminColors.TextPrimary,
            focusedBorderColor = AdminColors.Primary,
            unfocusedBorderColor = AdminColors.Border,
            focusedLabelColor = AdminColors.Primary,
            unfocusedLabelColor = AdminColors.TextSecondary,
            cursorColor = AdminColors.Primary,
            focusedContainerColor = AdminColors.Surface,
            unfocusedContainerColor = AdminColors.Surface
        ),
        modifier = modifier
            .fillMaxWidth()
            .then(if (tag != null) Modifier.testTag(tag) else Modifier)
    )
}

/** Nhóm chip chọn 1 (hoặc nhiều, khi [isSelected] trả true cho nhiều key). Cuộn ngang khi dài. */
@Composable
fun AdminChipGroup(
    options: List<OptionUi>,
    isSelected: (String) -> Boolean,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tagPrefix: String? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        options.forEach { option ->
            val selected = isSelected(option.key)
            val alpha = if (enabled) 1f else 0.45f
            val (press, flex) = rememberPressScale()
            Box(
                modifier = Modifier
                    .then(flex)
                    .clip(RoundedCornerShape(16.dp))
                    .background((if (selected) AdminColors.SurfaceLight else AdminColors.Surface).copy(alpha = alpha))
                    .border(
                        1.dp,
                        (if (selected) AdminColors.Primary else AdminColors.Border).copy(alpha = alpha),
                        RoundedCornerShape(16.dp)
                    )
                    .clickable(press, LocalIndication.current, enabled = enabled) { onSelect(option.key) }
                    .then(if (tagPrefix != null) Modifier.testTag("${tagPrefix}_${option.key.ifBlank { "all" }}") else Modifier)
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Text(
                    text = option.label,
                    color = (if (selected) AdminColors.Primary else AdminColors.TextSecondary).copy(alpha = alpha),
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1
                )
            }
        }
    }
}

/** Ô tìm kiếm có viền, dùng AdminSearchInput sẵn có. */
@Composable
fun AdminSearchBox(value: String, onValueChange: (String) -> Unit, placeholder: String, tag: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(AdminRowShape)
            .background(AdminColors.Surface)
            .border(1.dp, AdminColors.Border, AdminRowShape)
            .padding(start = 12.dp, end = 4.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(AdminIcons.Search, null, tint = AdminColors.TextSecondary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Box(Modifier.weight(1f)) { AdminSearchInput(value, onValueChange, placeholder, tag) }
            if (value.isNotEmpty()) {
                val (clearSource, clearMuscle) = rememberAdminMuscle(CircleShape)
                IconButton(onClick = { onValueChange("") }, interactionSource = clearSource,
                    modifier = clearMuscle.size(36.dp).testTag("${tag}_clear")) {
                    Icon(AdminIcons.Close, contentDescription = "Xoá từ khoá", tint = AdminColors.TextSecondary, modifier = Modifier.size(18.dp))
                }
            } else {
                Spacer(Modifier.width(10.dp))
            }
        }
    }
}

/** Nhãn trạng thái dạng viên thuốc. */
@Composable
fun AdminBadge(text: String, tone: AdminTone) {
    Text(
        text = text,
        color = tone.color,
        fontSize = AdminType.Tiny,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(tone.color.copy(alpha = 0.14f))
            .border(1.dp, tone.color.copy(alpha = 0.22f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 3.dp)
    )
}
