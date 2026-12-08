package com.kgyms.app.ui.admin.components

import androidx.compose.foundation.LocalIndication
import kotlin.math.sin
import kotlin.math.PI
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.animation.core.LinearEasing
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import androidx.compose.foundation.clickable
import androidx.compose.animation.scaleOut
import androidx.compose.animation.scaleIn
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.derivedStateOf
import androidx.compose.foundation.lazy.LazyListState
import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kgyms.app.viewmodel.admin.AdminTone
import kotlinx.coroutines.delay
import java.text.Normalizer
import java.util.Locale

/*
 * ================================================================
 * Các chi tiết "đánh bóng" dùng chung cho Admin: nhấn lún, số đếm chạy,
 * chấm nhấp nháy, thông báo có icon, màu chữ cái đầu, hiện dần, tô từ khoá,
 * rung nhẹ, bóng đổ. Chỉ thêm hiệu ứng, không đổi bố cục.
 * ================================================================
 */

/* ============================ NHẤN LÚN ============================ */

/**
 * Nguồn tương tác + modifier "giật": đúng lúc quả tạ rơi chạm nút (sau khi thả tay
 * [ADMIN_DUMBBELL_FALL_MS]), cả khối phồng lên ~4% và giật ngang 1 cái (~0,15s) rồi
 * đứng yên — như nút trong game Crash lúc nứt. Huỷ nhấn (cuộn danh sách) thì không giật.
 * Truyền [source] vào clickable và đặt modifier trước clip/background để cả nền cùng giật.
 */
@Composable
internal fun rememberPressScale(): Pair<MutableInteractionSource, Modifier> {
    val source = remember { MutableInteractionSource() }
    val kick = remember { Animatable(1f) }
    LaunchedEffect(source) {
        var pending: Job? = null
        source.interactions.collect { interaction ->
            when (interaction) {
                is PressInteraction.Press, is PressInteraction.Cancel -> {
                    pending?.cancel()
                    pending = launch { kick.snapTo(1f) }
                }
                is PressInteraction.Release -> {
                    pending?.cancel()
                    pending = launch {
                        delay(ADMIN_DUMBBELL_FALL_MS.toLong())
                        kick.snapTo(0f)
                        kick.animateTo(1f, tween(150, easing = LinearEasing))
                    }
                }
            }
        }
    }
    return source to Modifier.graphicsLayer {
        val t = kick.value
        val bump = sin(PI.toFloat() * t)
        scaleX = 1f + 0.04f * bump
        scaleY = 1f + 0.04f * bump
        translationX = 1.5.dp.toPx() * sin(t * 2f * PI.toFloat() * 2f) * (1f - t)
    }
}

/* ============================ BÓNG ĐỔ ============================ */

/** Bóng rất nhẹ cho thẻ ở giao diện sáng; giao diện tối giữ viền như cũ. Đặt trước clip/background. */
internal fun Modifier.adminCardShadow(shape: Shape, elevation: Dp = 3.dp): Modifier =
    if (AdminColors.isDarkTheme) this
    else shadow(elevation, shape, clip = false, ambientColor = Color(0x22000000), spotColor = Color(0x33000000))

/* ============================ SỐ ĐẾM CHẠY ============================ */

private val NUMBER = Regex("""\d[\d.,]*""")

/**
 * Chữ có số chạy từ 0 lên khi mở màn (giống bảng điểm). Chỉ số đầu tiên trong chuỗi chạy,
 * phần chữ xung quanh giữ nguyên; giữ cách nhóm "1.234.000" của chuỗi gốc.
 */
@Composable
fun AdminCountUpText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    maxLines: Int = 1,
) {
    val match = NUMBER.find(text)
    val raw = match?.value.orEmpty()
    // Chỉ chạy số nguyên có nhóm hàng nghìn bằng dấu chấm (vd 12, 1.234.000); số thập phân hiện thẳng.
    val target = raw.takeIf { it.isNotEmpty() && !it.contains(',') && Regex("""\d{1,3}(\.\d{3})*""").matches(it) }
        ?.replace(".", "")?.toLongOrNull()
    if (match == null || target == null) {
        Text(text, style = style, modifier = modifier, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
        return
    }
    val order = LocalAdminAppear.current
    val progress = remember { Animatable(if (order == null || order.isFresh()) 0f else 1f) }
    // Chạy khi mở màn; nếu lúc đầu là 0 (dữ liệu chưa về) thì chạy lại khi có số thật.
    LaunchedEffect(target > 0) {
        if (target > 0 && progress.value < 1f) progress.animateTo(1f, tween(750, easing = FastOutSlowInEasing))
    }
    val current = (target * progress.value).toLong()
    val grouped = if (raw.contains('.')) String.format(Locale.GERMANY, "%,d", current) else current.toString()
    Text(
        text = text.replaceRange(match.range, grouped),
        style = style,
        modifier = modifier,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis
    )
}

/* ============================ CHẤM NHẤP NHÁY ============================ */

/** Chấm xanh có quầng nhấp nháy: dữ liệu đang trực tiếp (người đang ở gym). */
@Composable
fun AdminLiveDot(modifier: Modifier = Modifier, size: Dp = 8.dp, color: Color = AdminColors.Green) {
    val pulse by rememberInfiniteTransition(label = "admin_live").animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1400), RepeatMode.Restart), label = "admin_live_pulse"
    )
    Box(
        modifier
            .size(size)
            .drawBehind {
                val r = this.size.minDimension / 2f
                drawCircle(color.copy(alpha = 0.45f * (1f - pulse)), radius = r * (1f + 1.4f * pulse))
                drawCircle(color, radius = r)
            }
            .testTag("admin_live_dot")
    )
}

/* ============================ MÀU CHỮ CÁI ĐẦU ============================ */

private val avatarPalette = listOf(
    Color(0xFFE07A52), Color(0xFF6F8FB8), Color(0xFF4FA3A5), Color(0xFF8E7CB0),
    Color(0xFFC9A45C), Color(0xFF7A9A7E), Color(0xFFD06A8C), Color(0xFF5C9BD6),
)

/** Màu cố định theo tên, để mỗi người có vòng tròn chữ cái đầu riêng. */
fun adminAvatarColor(name: String): Color {
    val key = name.trim().lowercase(Locale.ROOT)
    if (key.isEmpty()) return AdminColors.Primary
    return avatarPalette[Math.floorMod(key.hashCode(), avatarPalette.size)]
}

/* ============================ HIỆN DẦN ============================ */

/**
 * Thứ tự hiện của các dòng trong một màn: dòng đầu tiên mốc thời gian, các dòng vẽ trong
 * 1,2 giây sau đó được đánh số lần lượt để hiện dần. Dòng vẽ muộn hơn (cuộn, cập nhật) hiện ngay.
 */
class AdminAppearOrder {
    private var first = 0L
    private var count = 0

    fun next(): Int {
        val now = android.os.SystemClock.uptimeMillis()
        if (first == 0L) first = now
        return if (now - first < 1_200) count++ else -1
    }

    /** Màn vừa mở (chưa quá 1,2 giây từ dòng đầu tiên): dùng để số chỉ đếm chạy lúc mở, không chạy lại khi cuộn. */
    fun isFresh(): Boolean = first == 0L || android.os.SystemClock.uptimeMillis() - first < 1_200
}

val LocalAdminAppear = staticCompositionLocalOf<AdminAppearOrder?> { null }

/** Dòng hiện mờ dần + trượt nhẹ lên, lần lượt cách nhau 35ms (tối đa 10 dòng đầu). */
@Composable
internal fun Modifier.adminAppear(): Modifier {
    val order = LocalAdminAppear.current
    val index = remember { order?.next() ?: -1 }
    val animate = index in 0 until 10
    val progress = remember { Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (progress.value < 1f) {
            delay(index * 35L)
            progress.animateTo(1f, tween(260, easing = FastOutSlowInEasing))
        }
    }
    if (!animate) return this
    return graphicsLayer {
        alpha = progress.value
        translationY = (1f - progress.value) * 14.dp.toPx()
    }
}

/* ============================ TÔ TỪ KHOÁ ============================ */

private fun String.folded() = Normalizer.normalize(this, Normalizer.Form.NFD)
    .replace(Regex("\\p{M}+"), "").replace('đ', 'd').replace('Đ', 'D').lowercase(Locale.ROOT)

/** Tô màu nhấn phần chữ khớp từ khoá (không phân biệt dấu, hoa thường). */
fun adminHighlight(text: String, query: String, color: Color): AnnotatedString {
    val q = query.trim()
    if (q.isEmpty()) return AnnotatedString(text)
    val folded = text.folded()
    val needle = q.folded()
    // Bỏ dấu có thể làm lệch độ dài; khi đó không tô để tránh tô sai chỗ.
    if (folded.length != text.length || needle.isEmpty()) return AnnotatedString(text)
    return buildAnnotatedString {
        append(text)
        var from = 0
        while (true) {
            val i = folded.indexOf(needle, from)
            if (i < 0) break
            addStyle(SpanStyle(color = color, fontWeight = FontWeight.Bold), i, i + needle.length)
            from = i + needle.length
        }
    }
}

/* ============================ RUNG NHẸ ============================ */

/** Rung rất nhẹ khi xác nhận thao tác quan trọng (lưu, xoá, ghi nhận). */
@Composable
internal fun rememberConfirmHaptic(): () -> Unit {
    val view = LocalView.current
    return remember(view) {
        {
            val type = if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY
            view.performHapticFeedback(type)
        }
    }
}

/* ============================ THÔNG BÁO CÓ ICON ============================ */

/** Thông báo ngắn sau thao tác; hiện ở đáy màn Admin thay cho Toast. */
@Stable
class AdminToastState {
    var message by mutableStateOf<String?>(null)
        private set
    var serial by mutableStateOf(0)
        private set

    fun show(text: String) {
        message = text
        serial++
    }

    fun dismiss() {
        message = null
    }
}

/** Số bảng trượt đang mở: khi có bảng trượt, thông báo dùng Toast hệ thống để không bị bảng che. */
internal object AdminOverlayTracker {
    var openSheets by mutableIntStateOf(0)
}

/** null = không có chỗ hiện (vd preview) thì AdminMessageEffect dùng Toast như cũ. */
val LocalAdminToast = staticCompositionLocalOf<AdminToastState?> { null }

@Composable
fun ProvideAdminToast(state: AdminToastState, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalAdminToast provides state, content = content)
}

/** Đoán thông báo là lỗi hay thành công từ nội dung (ViewModel trả về chuỗi). */
internal fun isErrorMessage(text: String): Boolean {
    val t = text.folded().trim()
    val starts = listOf("khong", "loi", "that bai", "vui long", "chua the", "chua co", "chon it nhat", "can nhap", "hay nhap")
    val contains = listOf("co loi", "bi loi", "gap loi", "that bai", "thu lai", "khong the", "khong du", "khong tim thay",
        "khong hop le", "het thoi gian", "vuot qua")
    return starts.any { t.startsWith(it) } || contains.any { t.contains(it) }
}

/** Ô thông báo nổi ở đáy: icon + màu xanh (thành công) hoặc đỏ (lỗi), tự ẩn sau 2,8 giây. */
@Composable
fun AdminToastHost(state: AdminToastState, modifier: Modifier = Modifier) {
    val text = state.message
    LaunchedEffect(state.serial) {
        if (state.message != null) {
            delay(2_800)
            state.dismiss()
        }
    }
    var last by remember { mutableStateOf("") }
    if (text != null) last = text
    AnimatedVisibility(
        visible = text != null,
        enter = fadeIn(tween(160)) + slideInVertically(tween(220)) { it / 2 },
        exit = fadeOut(tween(160)) + slideOutVertically(tween(200)) { it / 2 },
        modifier = modifier
    ) {
        val error = isErrorMessage(last)
        val tone = if (error) AdminTone.Critical else AdminTone.Positive
        val color = tone.color
        Row(
            Modifier
                .padding(horizontal = 16.dp)
                .fillMaxWidth()
                .shadow(8.dp, AdminRowShape, clip = false)
                .clip(AdminRowShape)
                .background(AdminColors.Surface)
                .background(color.copy(alpha = 0.10f))
                .border(1.dp, color.copy(alpha = 0.45f), AdminRowShape)
                .padding(horizontal = 14.dp, vertical = 12.dp)
                .testTag("admin_toast"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(28.dp).clip(CircleShape).background(color.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(if (error) AdminIcons.Alert else AdminIcons.Check, null, tint = color, modifier = Modifier.size(16.dp))
            }
            Spacer(Modifier.width(10.dp))
            Text(last, color = AdminColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 3)
        }
    }
}

/* ============================ LÊN ĐẦU TRANG ============================ */

/** Nút tròn ↑ hiện khi danh sách đã cuộn xuống quá vài dòng; bấm để cuộn mượt về đầu. */
@Composable
internal fun AdminScrollToTop(state: LazyListState, modifier: Modifier = Modifier) {
    val show by remember(state) { derivedStateOf { state.firstVisibleItemIndex > 3 } }
    val scope = rememberCoroutineScope()
    AnimatedVisibility(
        visible = show,
        enter = fadeIn(tween(160)) + scaleIn(tween(160), initialScale = 0.7f),
        exit = fadeOut(tween(140)) + scaleOut(tween(140), targetScale = 0.7f),
        modifier = modifier
    ) {
        val (press, flex) = rememberPressScale()
        Box(
            Modifier
                .size(44.dp)
                .then(flex)
                .shadow(6.dp, CircleShape, clip = false)
                .clip(CircleShape)
                .background(AdminColors.Surface)
                .border(1.dp, AdminColors.Border, CircleShape)
                .clickable(press, LocalIndication.current) { scope.launch { state.animateScrollToItem(0) } }
                .testTag("admin_scroll_top"),
            contentAlignment = Alignment.Center
        ) {
            Icon(AdminIcons.ArrowUp, contentDescription = "Lên đầu trang", tint = AdminColors.Primary, modifier = Modifier.size(20.dp))
        }
    }
}

